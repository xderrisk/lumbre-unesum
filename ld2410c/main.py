import json
import network
import time

def load_vault():
    with open("vault.json") as f:
        return json.load(f)

def connect_wifi(ssid, password):
    wlan = network.WLAN(network.STA_IF)
    wlan.active(True)
    wlan.connect(ssid, password)
    time.sleep(5)
    print(wlan.isconnected())

def main():
    vault = load_vault()
    connect_wifi(vault["wifi"]["ssid"], vault["wifi"]["password"])

if __name__ == "__main__":
    main()
