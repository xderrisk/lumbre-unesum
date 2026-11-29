import os
import pyrebase
from fvault import firebase_config

firebase = pyrebase.initialize_app(firebase_config)
db = firebase.database()
