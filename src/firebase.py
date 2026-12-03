import json
from pathlib import Path
import pyrebase

def connect_firebase(vault_dir):
    firebase = pyrebase.initialize_app(vault_dir["firebase"])
    db = firebase.database()
    return db
