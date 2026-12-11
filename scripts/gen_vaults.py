import json
import os
from pathlib import Path
from dotenv import load_dotenv

load_dotenv()

backend_url = os.getenv("CLOUD_FUNTIONS_URL", "")

flet_vault = {
    "firebase": {
        "apiKey": os.getenv("FIREBASE_API_KEY", ""),
        "authDomain": os.getenv("FIREBASE_AUTH_DOMAIN", ""),
        "databaseURL": os.getenv("FIREBASE_DATABASE_URL", ""),
        "storageBucket": os.getenv("FIREBASE_STORAGE_BUCKET", ""),
    },
    "backend": {"baseUrl": backend_url},
}
Path("src/assets/vault.json").write_text(
    json.dumps(flet_vault, indent=2, ensure_ascii=False)
)

ld_vault = {
    "firebase": {
        "apiKey": os.getenv("FIREBASE_API_KEY", ""),
        "databaseURL": os.getenv("FIREBASE_DATABASE_URL", ""),
    },
    "wifi": {
        "ssid": os.getenv("WIFI_SSID", ""),
        "password": os.getenv("WIFI_PASSWORD", ""),
    },
    "backend": {"baseUrl": backend_url},
    "device": {"provision_secret": os.getenv("DEVICE_PROVISION_SECRET", "")},
}
Path("ld2410c/vault.json").write_text(
    json.dumps(ld_vault, indent=2, ensure_ascii=False)
)

print("Vaults generated")
