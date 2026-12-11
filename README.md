# Lumbre Unesum

## Setup project

### Requeriments
* mise
* firebase
* gcloud
* git

### Setup enviroment
Clone the repo
```bash
git clone https://github.com/xderrisk/lumbre-unesum.git
```
Setup flet project
```bash
mise run setup
```
On .env write credentials and execute
```bash
mise run vaults
```

### Setup hlk-ld2410c with esp-32s
burn generic firmware to esp-32s
```bash
uv run esptool --port /dev/ttyUSB0 --baud 460800 write_flash 0x1000 ESP32_GENERIC.bin
```
upload library for ld2410c
```bash
mise run setup-ld2410c
```
Scheme conection
```mermaid
flowchart LR
    subgraph ESP32S["ESP-32S"]
        5V["5V"]
        GND["GND"]
        P17["GPIO17"]
        P16["GPIO16"]
    end

    subgraph LD2410C["HLK-LD2410C"]
        VCC["VCC"]
        GND2["GND"]
        RX["RX"]
        TX["TX"]
    end

    5V --> VCC
    GND --> GND2
    P17 --> RX
    P16 --> TX
```
## Run the app

### uv

Run as a desktop app:

```bash
mise run run
```

Run live android
```bash
mise run run-android
```

## Build the app

### Android

```bash
mise run apk
```
