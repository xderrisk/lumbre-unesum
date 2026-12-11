import json
from pathlib import Path
import pyrebase

def connect_firebase(vault_dir):
    return pyrebase.initialize_app(vault_dir["firebase"])

def fetch_sensors_sync(vault_data: dict) -> list[dict]:
    client = connect_firebase(vault_data).database()
    raw = client.child("sensors").get().val() or {}
    return [
        {"id": sensor_id, "name": data.get("name"), "status": data.get("status")}
        for sensor_id, data in raw.items()
    ]

def login(vault_data: dict, email: str, password: str) -> dict:
    return connect_firebase(vault_data).auth().sign_in_with_email_and_password(
        email, password
    )
