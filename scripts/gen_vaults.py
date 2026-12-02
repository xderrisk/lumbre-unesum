import json
import os
from pathlib import Path
from dotenv import load_dotenv

load_dotenv()

flet_vault = {
    "firebase": {
        "apiKey": os.getenv("FIREBASE_API_KEY", ""),
        "authDomain": os.getenv("FIREBASE_AUTH_DOMAIN", ""),
        "databaseURL": os.getenv("FIREBASE_DATABASE_URL", ""),
        "storageBucket": os.getenv("FIREBASE_STORAGE_BUCKET", ""),
    },
}
Path("src/assets/vault.json").write_text(
    json.dumps(flet_vault, indent=2, ensure_ascii=False)
)

ld_vault = {
    "firebase": {
        "apiKey": os.getenv("FIREBASE_API_KEY", ""),
    },
    "wifi": {
        "ssid": os.getenv("WIFI_SSID", ""),
        "password": os.getenv("WIFI_PASSWORD", ""),
    },
}
Path("ld2410c/vault.json").write_text(
    json.dumps(ld_vault, indent=2, ensure_ascii=False)
)

print("Vaults generated")
