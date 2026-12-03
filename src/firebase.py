import json
from pathlib import Path
import pyrebase

def connect_firebase(vault_dir):
    firebase = pyrebase.initialize_app(vault_dir["firebase"])
    db = firebase.database()
    return db

def fetch_sensors_sync(vault_data: dict) -> list[dict]:
    client = connect_firebase(vault_data)
    raw = client.child("sensors").get().val() or {}
    return [
        {"id": sensor_id, "name": data.get("name"), "status": data.get("status")}
        for sensor_id, data in raw.items()
    ]
