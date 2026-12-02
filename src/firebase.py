import json
from pathlib import Path
import pyrebase

with open(Path(__file__).parent / "vault.json") as f:
    vault = json.load(f)

firebase = pyrebase.initialize_app(vault["firebase"])
db = firebase.database()
