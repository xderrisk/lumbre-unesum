import json
import os
from pathlib import Path

# mise injects .env into the task environment; CLOUD_FUNTIONS_URL is the
# legacy (misspelled) name kept as a fallback for existing .env files.
backend_url = os.getenv("CLOUD_FUNCTIONS_URL") or os.getenv("CLOUD_FUNTIONS_URL", "")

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

print("Vault generated")
