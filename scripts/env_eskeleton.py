from pathlib import Path

skeleton = """
FIREBASE_API_KEY=
FIREBASE_AUTH_DOMAIN=
FIREBASE_DATABASE_URL=
FIREBASE_STORAGE_BUCKET=
WIFI_SSID=
WIFI_PASSWORD=
""".lstrip()

if not Path(".env").exists():
    Path(".env").write_text(skeleton)
    print("created .env")
else:
    print(".env already exists, skipped")
