import json
import os
from pathlib import Path


def load_env() -> dict[str, str]:
    # Parse .env literally instead of trusting the injected environment:
    # dotenv-style parsers interpolate $VAR in unquoted values, which
    # corrupts secrets containing '$' (e.g. Wi-Fi passwords).
    values: dict[str, str] = {}
    path = Path(".env")
    if path.exists():
        for line in path.read_text().splitlines():
            line = line.strip()
            if not line or line.startswith("#") or "=" not in line:
                continue
            key, value = line.split("=", 1)
            value = value.strip()
            if len(value) >= 2 and value[0] == value[-1] and value[0] in ("'", '"'):
                value = value[1:-1]
            values[key.strip()] = value
    return values


env = load_env()


def get(key: str) -> str:
    return env.get(key) or os.environ.get(key, "")


# CLOUD_FUNTIONS_URL is the legacy (misspelled) name in existing .env files.
backend_url = get("CLOUD_FUNCTIONS_URL") or get("CLOUD_FUNTIONS_URL")

ld_vault = {
    "firebase": {
        "apiKey": get("FIREBASE_API_KEY"),
        "databaseURL": get("FIREBASE_DATABASE_URL"),
    },
    "wifi": {
        "ssid": get("WIFI_SSID"),
        "password": get("WIFI_PASSWORD"),
    },
    "backend": {"baseUrl": backend_url},
    "device": {"provision_secret": get("DEVICE_PROVISION_SECRET")},
}
Path("ld2410c/vault.json").write_text(
    json.dumps(ld_vault, indent=2, ensure_ascii=False)
)

print("Vault generated")
