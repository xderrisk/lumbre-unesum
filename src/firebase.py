import time

import pyrebase
import requests

BACKEND_URL = None

# A sensor that has not written a fresh ts within this window is disconnected.
STALE_MS = 60_000


def connect_firebase(vault_dir):
    global BACKEND_URL
    BACKEND_URL = vault_dir["backend"]["baseUrl"]
    return pyrebase.initialize_app(vault_dir["firebase"])


def fetch_sensors_sync(vault_data: dict) -> list[dict]:
    db = connect_firebase(vault_data).database()
    sensors = db.child("sensors").get().val() or {}
    device_data = db.child("device_data").get().val() or {}

    result = []
    for sensor_id, meta in sensors.items():
        device_id = _mac(meta.get("device_id", ""))
        if meta.get("blocked") or sensor_id != f"device_{device_id}":
            continue
        entry = device_data.get(sensor_id) or {}
        presence = entry.get("presence")
        last_ts = entry.get("ts")
        if last_ts is None or int(time.time() * 1000) - last_ts > STALE_MS:
            status = "disconnected"
        else:
            status = "occupied" if presence else "free"
        result.append(
            {
                "id": sensor_id,
                "name": meta.get("name", sensor_id),
                "status": status,
                "owner": meta.get("owner"),
            }
        )
    return result


def watch_db(vault_data: dict, on_change) -> None:
    db = connect_firebase(vault_data).database()

    def handler(_):
        on_change()

    db.child("sensors").stream(handler)
    db.child("device_data").stream(handler)


def login(vault_data: dict, email: str, password: str) -> dict:
    return connect_firebase(vault_data).auth().sign_in_with_email_and_password(email, password)


def _mac(value: str) -> str:
    chars = "".join(c for c in value.removeprefix("device_").upper() if c in "0123456789ABCDEF")
    return ":".join(chars[i:i + 2] for i in range(0, len(chars), 2))


def _post(path: str, payload: dict) -> dict:
    r = requests.post(f"{BACKEND_URL}{path}", json=payload, timeout=10)
    if not r.ok:
        raise RuntimeError(f"{r.status_code}: {r.text}")
    return r.json()


def link_device(device_id: str, user: dict, name: str = "") -> dict:
    return _post(
        "/linkDevice",
        {"device_id": _mac(device_id), "user_id_token": user["idToken"], "name": name},
    )


def unlink_device(device_id: str, user: dict) -> dict:
    return _post(
        "/unlinkDevice",
        {"device_id": _mac(device_id), "user_id_token": user["idToken"]},
    )
