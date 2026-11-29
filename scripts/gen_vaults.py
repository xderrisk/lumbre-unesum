import os
from pathlib import Path
from dotenv import load_dotenv

load_dotenv()

Path("src").mkdir(exist_ok=True)
Path("src/fvault.py").write_text(f'''
firebase_config = {{
    "apiKey": "{os.getenv("FIREBASE_API_KEY", "")}",
    "authDomain": "{os.getenv("FIREBASE_AUTH_DOMAIN", "")}",
    "databaseURL": "{os.getenv("FIREBASE_DATABASE_URL", "")}",
    "storageBucket": "{os.getenv("FIREBASE_STORAGE_BUCKET", "")}",
}}
'''.lstrip())

Path("ld2410c").mkdir(exist_ok=True)
Path("ld2410c/lvault.py").write_text(f'''
FIREBASE_API_KEY = "{os.getenv("FIREBASE_API_KEY", "")}"
WIFI_SSID = "{os.getenv("WIFI_SSID", "")}"
WIFI_PASSWORD = "{os.getenv("WIFI_PASSWORD", "")}"
'''.lstrip())

print("Vaults generated")
