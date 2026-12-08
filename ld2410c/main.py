from machine import UART, Pin
from ld2410 import LD2410
import asyncio
import json
import network
import time

uart = UART(1, baudrate=256000, tx=Pin(16), rx=Pin(17))
sensor = LD2410(uart)
status = int

def load_vault():
    with open("vault.json") as f:
        return json.load(f)

async def connect_wifi(ssid, password):
    wlan = network.WLAN(network.STA_IF)
    wlan.active(True)
    wlan.disconnect()
    print(f"Conecting to {ssid}...")
    wlan.connect(ssid, password)
    time.sleep(5)
    print(wlan.isconnected())

async def read_sensor():
    global status
    while True:
        uart.read()
        data = sensor.read_presence()
        if data:
            status = data.target_state
            print(status)
        await asyncio.sleep(1)

async def upload_firebase():
    global status
    while True:
        if status == 0:
            print("free")
        else:
            print("occupied")
        await asyncio.sleep(10)

async def main():
    vault = load_vault()
    ssid = vault["wifi"]["ssid"]
    password = vault["wifi"]["password"]
    await connect_wifi(ssid, password)

    sensor_task = asyncio.create_task(read_sensor())
    firebase_task = asyncio.create_task(upload_firebase())
    await asyncio.gather(sensor_task, firebase_task)

if __name__ == "__main__":
    asyncio.run(main())
