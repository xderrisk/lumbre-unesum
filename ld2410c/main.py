from machine import UART, Pin
from ld2410 import LD2410
import asyncio
import json
import network
import ntptime
import time
import ubinascii
import urequests

uart = UART(1, baudrate=256000, tx=Pin(16), rx=Pin(17))
sensor = LD2410(uart)
wlan = network.WLAN(network.STA_IF)
presence = False
last_presence = False
last_upload_ticks = 0
HEARTBEAT_MS = 20000
ts_base = None
ts_seed_ticks = 0
id_token = ""
expires_at = 0.0
# The board clock is unreliable, so ts starts at last_seen and then advances
# with the monotonic tick counter (one heartbeat = ~20s).
# getattr: these are MicroPython-only and type stubs for CPython don't know them.
ticks_ms = getattr(time, "ticks_ms")
ticks_diff = getattr(time, "ticks_diff")


def load_vault():
    with open("vault.json") as f:
        return json.load(f)


def device_id():
    mac = ubinascii.hexlify(wlan.config("mac")).decode().upper()
    return ":".join(mac[i:i + 2] for i in range(0, len(mac), 2))


def request_json(method, url, payload=None, headers=None):
    res = method(
        url,
        data=json.dumps(payload) if payload is not None else None,
        headers=headers or {"Content-Type": "application/json"},
    )
    try:
        status = res.status_code
        body = res.text
    finally:
        res.close()
    try:
        return status, json.loads(body)
    except ValueError:
        return status, body


def exchange_custom_token(vault, custom_token):
    global id_token, expires_at
    status, data = request_json(
        urequests.post,
        f"https://identitytoolkit.googleapis.com/v1/accounts:signInWithCustomToken"
        f"?key={vault['firebase']['apiKey']}",
        {"token": custom_token, "returnSecureToken": True},
    )
    if status != 200:
        raise RuntimeError(f"signInWithCustomToken {status}: {data}")
    id_token = data["idToken"]
    expires_at = time.time() + int(data["expiresIn"])


def authenticate(vault):
    base_url = vault["backend"]["baseUrl"].rstrip("/")
    status, data = request_json(
        urequests.post,
        f"{base_url}/deviceAuth",
        {
            "device_id": device_id(),
            "provision_secret": vault["device"]["provision_secret"],
        },
    )
    if status == 403:
        return False
    if status == 404:
        return None
    if status != 200:
        raise RuntimeError(f"deviceAuth {status}: {data}")
    exchange_custom_token(vault, data["custom_token"])
    return True


def last_seen_ts(vault):
    url = f"{vault['firebase']['databaseURL'].rstrip('/')}/sensors/device_{device_id()}.json"
    status, data = request_json(urequests.get, url)
    if status != 200 or not data or "last_seen" not in data:
        raise RuntimeError(f"last_seen fetch {status}: {data}")
    return data["last_seen"]


def current_ts(vault):
    global ts_base, ts_seed_ticks
    ticks = ticks_ms()
    if ts_base is None:
        ts_base = last_seen_ts(vault)
        ts_seed_ticks = ticks
    return ts_base + ticks_diff(ticks, ts_seed_ticks)


def upload(vault, presence):
    url = (
        f"{vault['firebase']['databaseURL'].rstrip('/')}"
        f"/device_data/device_{device_id()}.json?auth={id_token}"
    )
    status, data = request_json(
        urequests.put,
        url,
        {"presence": presence, "ts": current_ts(vault)},
    )
    if status != 200:
        raise RuntimeError(f"upload {status}: {data}")


async def connect_wifi(ssid, password):
    wlan.active(True)
    await asyncio.sleep(1)
    while True:
        if wlan.isconnected():
            await asyncio.sleep(5)
            continue
        if wlan.status() == network.STAT_CONNECTING:
            await asyncio.sleep(1)
            continue
        try:
            wlan.disconnect()
        except OSError:
            pass
        print(f"Connecting to {ssid}...")
        try:
            wlan.connect(ssid, password)
        except OSError as exc:
            print(f"WiFi connect error: {exc}")
            await asyncio.sleep(5)
            continue
        for _ in range(15):
            if wlan.isconnected():
                break
            await asyncio.sleep(1)
        if wlan.isconnected():
            print(f"Connected to {ssid}")
        else:
            print(f"Failed to connect (status {wlan.status()}). Retrying...")
            await asyncio.sleep(5)


async def read_sensor():
    global presence

    while True:
        uart.read()
        try:
            presence = sensor.read_presence().presence()
        except Exception as exc:
            print(f"sensor error: {exc}")
        await asyncio.sleep(0.2)


async def upload_firebase(vault):
    global id_token, last_presence, last_upload_ticks
    while not wlan.isconnected():
        await asyncio.sleep(1)

    try:
        ntptime.settime()
        print("NTP synced")
    except Exception as exc:
        print(f"NTP failed: {exc}")

    while True:
        try:
            if not wlan.isconnected():
                await asyncio.sleep(1)
                continue
            if not id_token or time.time() >= expires_at - 60:
                # deviceAuth exige que la app haya registrado el sensor.
                result = authenticate(vault)
                if result is False:
                    print("Device is blocked")
                    return
                if result is None:
                    print("Device not registered in the app")
                    await asyncio.sleep(20)
                    continue
            now_ticks = ticks_ms()
            if presence != last_presence or (
                last_upload_ticks
                and ticks_diff(now_ticks, last_upload_ticks) >= HEARTBEAT_MS
            ):
                upload(vault, presence)
                last_presence = presence
                last_upload_ticks = now_ticks
                print(f"uploaded presence={presence}")
        except Exception as exc:
            print(f"upload error: {exc}")
            id_token = ""
        # Short poll so presence changes are uploaded promptly; uploads
        # themselves only happen on change or the 20s heartbeat above.
        await asyncio.sleep(2)


async def main():
    vault = load_vault()
    ssid = vault["wifi"]["ssid"]
    password = vault["wifi"]["password"]

    wifi_task = asyncio.create_task(connect_wifi(ssid, password))
    sensor_task = asyncio.create_task(read_sensor())
    firebase_task = asyncio.create_task(upload_firebase(vault))
    await asyncio.gather(sensor_task, firebase_task, wifi_task)


if __name__ == "__main__":
    asyncio.run(main())
