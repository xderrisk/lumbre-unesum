from pathlib import Path

skeleton = """
FIREBASE_API_KEY=
FIREBASE_DATABASE_URL=
WIFI_SSID=
WIFI_PASSWORD=
CLOUD_FUNCTIONS_URL=
DEVICE_PROVISION_SECRET=
PROJECT_ID=
COMPUTE_SA=
""".lstrip()

if not Path(".env").exists():
    Path(".env").write_text(skeleton)
    print("created .env")
else:
    print(".env already exists, skipped")
