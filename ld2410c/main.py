import json
import network
import time

def load_vault():
    with open("vault.json") as f:
        return json.load(f)

def connect_wifi(ssid, password):
    wlan = network.WLAN(network.STA_IF)
    wlan.active(True)
    wlan.disconnect()
    print(f"Conecting to {ssid}...")
    wlan.connect(ssid, password)
    time.sleep(5)
    print(wlan.isconnected())

def main():
    vault = load_vault()
    ssid = vault["wifi"]["ssid"]
    password = vault["wifi"]["password"]
    connect_wifi(ssid, password)

if __name__ == "__main__":
    main()
