<p align="center">
  <img src="docs/logo-unesum.png" alt="UNESUM" width="180">
</p>

<h1 align="center">Lumbre</h1>

<p align="center">
  Classroom occupancy system for <b>UNESUM</b> — ESP32 presence sensors, an Android phone app,
  and an Android TV display with a media carousel, all synced through Firebase.
</p>

<p align="center">
  <a href="https://github.com/xderrisk/lumbre-unesum/releases/tag/v0.1.0-alpha.1">
    <img src="https://img.shields.io/badge/Download-v0.1.0--alpha.1-2ea44f?style=for-the-badge&logo=android&logoColor=white" alt="Download the latest prerelease">
  </a>
</p>

<p align="center">
  <img src="https://img.shields.io/github/v/release/xderrisk/lumbre-unesum?include_prereleases&sort=semver&label=Latest%20prerelease" alt="Latest prerelease">
  <img src="https://img.shields.io/badge/Platform-Android%20phone%20%2B%20Android%20TV-blue" alt="Android phone plus Android TV">
  <img src="https://img.shields.io/badge/Kotlin-2.2%2B-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin">
  <img src="https://img.shields.io/badge/Firebase-RTDB%20%2B%20Auth%20%2B%20Storage%20%2B%20Functions-orange?logo=firebase&logoColor=white" alt="Firebase">
  <img src="https://img.shields.io/badge/Tooling-mise-blueviolet" alt="mise">
</p>

<p align="center">
  <img src="docs/screenshots/phone.png" alt="Phone app: classroom status" width="270">
  <img src="docs/screenshots/tv-layout.png" alt="TV app: media carousel and classroom status" width="520">
</p>

## Features

- **Classroom occupancy on the phone:** live status cards (Occupied / Free / Disconnected) fed by ESP32 + LD2410C presence sensors. Normal users are read-only.
- **Admin mode (phone, login required):** admins (Firebase custom claim) can register/remove sensors by MAC address and manage TV media.
- **Android TV / TV Box display:** media carousel (images and videos) on the left, oversized classroom grid on the right. No login or management UI on TV — it only receives.
- **Media sync built in:** the phone admin uploads/removes media from the app; files travel through Firebase Storage + a Realtime Database manifest and land in the TV's own storage, so playback continues offline once downloaded.
- **English/Spanish UI:** English base strings with a full Spanish translation (`values-es`).

```mermaid
flowchart LR
    ESP32["ESP32 + LD2410C<br/>(MicroPython firmware)"] -->|presence + ts| RTDB[("Firebase<br/>Realtime Database")]
    Phone["Android phone app<br/>(admin uploads media/<br/>registers sensors)"] -->|HTTPS functions| Functions["Cloud Functions<br/>deviceAuth · linkDevice · unlinkDevice"]
    Phone -->|upload/delete| Storage[("Firebase Storage")]
    Phone -->|media manifest| RTDB
    Functions --> RTDB
    RTDB -->|live status| Phone
    RTDB -->|live status + manifest| TV["Android TV app<br/>(downloads media,<br/>plays offline)"]
    Storage -->|download| TV
```

## Requirements

Most tooling is version-pinned per project with **[mise](https://mise.jdx.dev)** (`mise.toml`):
Java 25, Node 24, pnpm, Python 3.13 and uv are installed automatically inside this repo.

| Tool | Needed for | Notes |
| --- | --- | --- |
| **mise** | Tool versions + task runner (`setup`, `ldrun`, `deploy-functions`, …) | Install from mise.jdx.dev; then run `mise install` in the repo. Project pins **Java 25** — Gradle 9.6 fails to compile build scripts on Java 27, so always run Gradle from a mise-activated shell or via `mise exec -- ./gradlew …`. |
| **Android SDK** | Building/installing the APK (`adb`, build-tools) | Android Studio's bundled SDK works; `local.properties` carries `sdk.dir`. Android Studio itself is optional — everything below runs from the terminal. |
| **Firebase CLI** | Deploying functions/database/storage rules | Log in once with `firebase login`. |
| **gcloud CLI** | One-time IAM setup + calling private admin functions | `gcloud auth login`; see Backend setup. |
| **Git + GitHub CLI (`gh`)** | Source control / publishing releases | Optional for building; `gh` is used to publish releases. |
| **Physical devices** | Phone and/or Android TV box with USB/Wireless debugging | Or an Android emulator for the phone. TV features need a Leanback device/emulator. |
| **ESP32 board** (optional) | Real presence sensors | Any ESP32 with an HLK-LD2410C radar sensor on UART1 (GPIO16/17). |

## Setup from scratch

```bash
git clone https://github.com/xderrisk/lumbre-unesum.git
cd lumbre-unesum
mise install            # Java 25, Node, pnpm, Python, uv per mise.toml
mise run setup          # Python deps for firmware tooling, creates .env, downloads the LD2410C driver
```

### 1. Firebase app config (required to build)

The Android build needs `app/google-services.json`. In the
[Firebase console](https://console.firebase.google.com), open your project (Storage must be
enabled — create the default bucket once, e.g. click *Get Started* in Storage), add an
Android app with package name `ec.edu.unesum.lumbre`, and download the file into `app/`.
It is gitignored; a fresh clone without it will not build.

Also enable **Authentication → Sign-in method → Anonymous** (the TV app uses it silently
to download media), and make sure **Email/Password** stays enabled for the phone admin login.

### 2. Local properties and environment

```bash
# local.properties (gitignored) — SDK path (usually written by Android Studio/mise setup)
sdk.dir=/path/to/Android/Sdk
# Cloud Functions base URL, e.g. https://us-central1-<project>.cloudfunctions.net
backend.baseUrl=https://us-central1-<project>.cloudfunctions.net
```

Fill `.env` (created by `mise run setup`) with Firebase/Firebase-derived values
(`FIREBASE_API_KEY`, `FIREBASE_DATABASE_URL`, Wi-Fi credentials for the ESP32,
`CLOUD_FUNCTIONS_URL`, `DEVICE_PROVISION_SECRET`, `PROJECT_ID`, `COMPUTE_SA`), then:

```bash
mise run vaults   # generates ld2410c/vault.json for the ESP32 (gitignored)
```

> Storage passwords in `.env` (e.g. Wi-Fi) may contain `$`/`#` — the vault generator parses
> `.env` literally on purpose; quoting values is also fine.

### 3. Run on the phone

```bash
adb devices                                   # phone connected (USB or wireless debugging)
mise exec -- ./gradlew :app:installDebug      # build + install + launch
```

- Normal users just view occupancy — no login needed.
- To become admin: create the account and grant the claim with the private functions
  (called with a gcloud identity token):
  `createUser` (email/password) then `setAdminClaim` (`admin: true`), via
  `curl -H "Authorization: Bearer $(gcloud auth print-identity-token)" -d '{"email":"…","password":"…"}' <functions-url>/createUser`.
  Then log in on the phone: the Media, Add-device, and per-card Delete actions appear.

### 4. Run on Android TV / TV Box

```bash
adb -s <tv-serial> install app/build/outputs/apk/debug/app-debug.apk
adb -s <tv-serial> shell am start -a android.intent.action.MAIN \
  -c android.intent.category.LEANBACK_LAUNCHER -n ec.edu.unesum.lumbre/.MainActivity
```

The same APK detects Leanback/TV mode and shows the read-only carousel + classroom grid.
Launch it from the TV home screen like any TV app (banner included).

### 5. Sensors (ESP32)

```bash
mise run device-mac        # print the board MAC
# In the phone app (admin): Media is not needed — use + (Add device) to register the MAC.
mise run setup-ld2410c     # install LD2410C driver + urequests on the board (once)
mise run ldrun             # copy ld2410c/* to the board and open the REPL
```

The board authenticates through `deviceAuth` (404 until its MAC is registered in the app,
403 if blocked), then reports presence to `device_data`. A card turns **Disconnected**
when its last report is older than 60 s.

### 6. Backend deployment

```bash
mise run firebase-use          # link .firebaserc (gitignored) to your project, once
mise run set-provision-secret  # DEVICE_PROVISION_SECRET secret for deviceAuth
mise run deploy-functions      # Cloud Functions (deviceAuth, link/unlink, admin helpers)
firebase deploy --only database,storage   # RTDB + Storage rules
mise run gcloud-iam-token-creator         # one-time: lets deviceAuth mint custom tokens
```

## Build a release

Release signing uses a local upload key: `lumbre-upload.jks` + `keystore.properties` in the
repo root (both gitignored — **back them up outside this machine**; losing them forces
uninstalls on update). Without them, release builds are unsigned.

```bash
./gradlew :app:assembleRelease    # signed universal APK (phone + TV)
```

Publishing a GitHub prerelease: bump `versionName`/`versionCode` in `app/build.gradle.kts`,
tag `vX.Y.Z-prerelease.N`, push, then
`gh release create <tag> --prerelease --title "Lumbre <tag>" --notes-file notes.md app-release.apk`.

## Project structure

```
app/                  Android app (phone + TV in one APK)
  src/main/java/ec/edu/unesum/lumbre/
    MainActivity.kt   Phone UI: status grid, login, media manager
    ui/TvScreen.kt    TV layout: media carousel + classroom grid
    data/             Firebase repositories (sensors/auth, media sync)
    model/            Sensor model + pure status/MAC logic
    ui/theme/         Material 3 Expressive theme
functions/            Cloud Functions v2 (device auth, link/unlink, admin helpers)
ld2410c/              ESP32 MicroPython firmware (LD2410C presence sensor)
scripts/              .env skeleton + firmware vault generator
database.rules.json   Realtime Database rules
storage.rules         Firebase Storage rules (media)
mise.toml             Tool versions + tasks (setup, firmware, deploy)
docs/                 Logo and screenshots used above
```

## Testing

```bash
./gradlew :app:testDebugUnitTest   # MAC normalization, status derivation, media filtering
```

## Troubleshooting

- **`Unsupported class file major version 71`** — Gradle is running on Java 27. Use JDK 25:
  run Gradle via `mise exec` or from a mise-activated shell in this repo.
- **Build fails on missing `google-services.json`** — see step 1 above.
- **Link/unlink or media upload fails in-app** — `backend.baseUrl` is probably empty in
  `local.properties` (rebuild after setting it; use `--no-configuration-cache` if stale).
- **TV shows “No media available”** — check the phone Media manager list and that the TV
  has internet for the first download; playback is offline afterwards.
- **Sensor stuck on Disconnected** — the board must be registered by an admin first
  (`deviceAuth` 404), reachable Wi-Fi, and reporting every ≤20 s heartbeat.
- **App looks frozen after the phone sleeps** — statuses intentionally freeze while the
  phone itself is offline and refresh on reconnect; also exempt the app from Samsung
  battery optimization (Settings → Apps → Lumbre → Battery → Unrestricted).

## Credits

<div align="center">
  <img src="docs/logo-cti.png" alt="Carrera de Tecnología de la Información (CTi) - UNESUM" width="100">
  <br>
  <sub>Carrera de Tecnología de la Información · Universidad Estatal del Sur de Manabí (UNESUM)</sub>
</div>
