import os
import pyrebase
from vault import firebase_config

firebase = pyrebase.initialize_app(firebase_config)
db = firebase.database()
