# Language

Write everything in English: code, identifiers, comments, docs, commits, and agent replies. The only exception is user-facing UI text, which goes in `app/src/main/res/values/strings.xml` (English base) with the Spanish translation in `values-es/strings.xml`; never hardcode UI strings in composables.

# Lumbre

Android app (Kotlin + Jetpack Compose) showing UNESUM classroom occupancy, backed by Firebase (Realtime DB + Cloud Functions v2, unchanged from the Flet prototype in `xderrisk/lumbre-unesum-prototype`). ESP32 MicroPython firmware lives in `ld2410c/`; Cloud Functions in `functions/`. Task runner for backend/firmware is `mise`; Android builds use the Gradle wrapper directly.

## Domain rules

- The app is read-only for normal users: they only view sensor/classroom status. Only an authenticated admin may add or remove sensors. "Admin" means the `admin: true` custom claim in the Firebase ID token, checked at login (force-refreshed in `SensorRepository.signInAdmin`) and enforced again by `linkDevice`/`unlinkDevice`. Grant the admin claim with the private `setAdminClaim` function (create admins with `createUser`, both called with a gcloud identity token); there is no UI for it.
- The ESP32 is write-only: it reports presence to `device_data/<uid>` and must never read commands or config back from the database (the only read it makes is its own `sensors/device_<id>/last_seen`, used to seed `ts`). It can only authenticate after an admin has registered its MAC (`deviceAuth` returns 404 otherwise, 403 if blocked).
- A sensor card is `disconnected` while its last `ts` is older than 60s; otherwise it follows `presence` (`occupied`/`free`). The ViewModel re-derives statuses on a 10s tick in addition to the RTDB listeners, so silent sensors flip to `disconnected` shortly after the 60s threshold without a database write. While the phone itself is offline (`.info/connected`), derivation freezes at the last data arrival and the UI shows a waiting-for-connection notice instead of flipping every sensor to `disconnected`.
- Grades/parallels catalog (`paralelos/{gradoId}` with `orden` at both levels, parallels nested inside) and per-lab assignments (`assignments/{sensorId}`) live in RTDB: admins manage the catalog and set/clear assignments from the phone (direct writes, admin-claim rules — no Cloud Function), and cards on phone/TV display the assignment label (e.g. "Quinto C") when present. Deleting a grade/parallel that a lab currently uses is blocked (assignments of deleted/blocked sensors don't count — `unlinkDevice` also removes both assignment nodes). Writes are admin-only by rules; reads are public.
- Teachers (`docentes/{id}` = `{nombre, materias: {subjectId: {nombre, orden}}}`, alphabetical; legacy single `materia` teachers are normalized to a one-subject list on read) and per-lab teacher assignments (`docenteAssignments/{sensorId}`, one teacher+subject per lab) follow the same pattern: admin-managed from the phone, public reads, admin-claim writes, deletion of a teacher/subject blocked while assigned, and the "Name · Subject" label shows on phone/TV cards.
- Sensor ownership lives in `sensors/device_<id>` (`owner`, `blocked`, `name`, `last_seen`); don't add a second source of truth for which sensors exist. Removing a sensor deletes its metadata, readings, and user link.
- Blocked sensors, and sensors whose id is not `device_<normalized MAC from meta.device_id>`, are skipped when building the list (see `model/Sensor.kt` `buildSensors`/`normalizeMac`).
- Known dead data (kept for parity, clean up separately): the `user_devices/` node and the `sensors/<id>.status` field are written by the functions but read by nothing.

## Setup

- `mise run setup` installs Python deps (`uv sync`, firmware tooling only), creates `.env` from `scripts/env_eskeleton.py`, and downloads `ld2410c/ld2410.py`. `mise run setup-ld2410c` installs the driver and `urequests` on the board.
- Fill `.env`, then `mise run vaults`. It generates only `ld2410c/vault.json` (gitignored) from `.env`; re-run after any `.env` change. The Android app does not use a vault: Firebase config is `app/google-services.json` (gitignored; download it from the Firebase console for `ec.edu.unesum.lumbre` — a fresh clone won't build without it) and the Cloud Functions base URL is the `backend.baseUrl` property in `local.properties` (gitignored), exposed as `BuildConfig.BACKEND_BASE_URL`.
- `.env` vars: `FIREBASE_API_KEY`, `FIREBASE_DATABASE_URL`, `WIFI_SSID`, `WIFI_PASSWORD`, `CLOUD_FUNCTIONS_URL`, `DEVICE_PROVISION_SECRET`, `PROJECT_ID`, `COMPUTE_SA`. (Legacy `.env` files may use the misspelled `CLOUD_FUNTIONS_URL`; `gen_vaults.py` accepts both.)
- `ld2410c/ld2410.py` is downloaded, gitignored, and shared with the board. Don't edit it; change the upstream pin in `mise.toml` instead.
- Java is pinned to 25 in `mise.toml` (project-local, overriding any global `java = "latest"`): Gradle 9.6 fails to compile build scripts on Java 27 ("Unsupported class file major version 71"), and `gradle/gradle-daemon-jvm.properties` also pins 25. Run Gradle from a mise-activated shell (or set the IDE's Gradle JVM to the mise JDK 25 at `~/.local/share/mise/installs/java/25`).

## Commands

- Android: `./gradlew installDebug` to build and install on a device/emulator; `./gradlew assembleRelease` for a release build; `./gradlew testDebugUnitTest` for unit tests.
- `mise run ldrun` — copy `ld2410c/*` to the board and open the REPL. `mise run device-mac` prints the board MAC.
- `mise run functions-install` (pnpm in `functions/`), `mise run deploy-functions`, `mise run set-provision-secret`.
- `firebase deploy --only database` to publish `database.rules.json` (referenced from `firebase.json`).
- `.firebaserc` is gitignored, so a fresh clone needs `mise run firebase-use` before Firebase commands.
- The public functions (`deviceAuth`/`linkDevice`/`unlinkDevice`) declare `invoker: "public"`, so `firebase deploy` grants unauthenticated invocation; no gcloud `run.invoker` grant is needed. `mise run gcloud-iam-token-creator` is a one-time setup that scopes `tokenCreator` to the functions' service account so `deviceAuth` can mint custom tokens. `setAdminClaim`/`createUser` use `invoker: "private"` and need gcloud auth to call.

## Layout and wiring

- `app/src/main/java/ec/edu/unesum/lumbre/MainActivity.kt` — the only activity; Compose UI (sensor grid, login and add-device dialogs) lives there. On Android TV / TV boxes (Leanback feature or TV uiMode) it instead shows `ui/TvScreen.kt`: read-only media carousel (left) + oversized classroom grid (right), with no login/add/delete UI. Carousel media is synced from Firebase Storage guided by the RTDB `media` manifest (`data/MediaRepository.kt`): the phone admin uploads/deletes via the admin-only Media manager screen, the TV signs in anonymously, downloads files into its app-private `media/` directory, and deletes locals that leave the manifest — so playback works fully offline once downloaded. Storage rules (`storage.rules`) and the `media` RTDB node allow authenticated reads; writes require the `admin` claim. The manifest declares the Leanback feature as optional, `LEANBACK_LAUNCHER`, and a TV banner; no media permissions are needed. The theme is Material 3 Expressive (`MaterialExpressiveTheme` + `MotionScheme.expressive()` in `ui/theme/Theme.kt`, dynamic color preserved); Material3 is pinned to 1.5.0 because 1.4.0 (from the BOM) keeps the expressive APIs internal to Kotlin.
- `data/SensorRepository.kt` — RTDB listeners (`callbackFlow`) combined into `RawSensors`, Firebase Auth (admin claim check, fresh ID token per backend call), and plain HTTPS posts to `linkDevice`/`unlinkDevice`. `ui/LumbreViewModel.kt` holds UI state and the 10s status tick. `model/Sensor.kt` holds the sensor model, `normalizeMac`, `deriveStatus` (60s staleness), and `buildSensors` — keep them pure so unit tests stay dependency-free.
- No DI or navigation library: the repository is constructed manually in the ViewModel default parameter, and dialogs are driven from the single screen's state.
- `ld2410c/main.py` is ESP32 firmware: UART1 at 256000 baud, TX GPIO16 / RX GPIO17, WiFi with reconnect loop, NTP clock sync (needed for token expiry), `deviceAuth` login, then a PUT of `{presence, ts}` to `device_data` when presence changes or at most every 20s, with the ID token (`ts` starts at the sensor's `last_seen` and then advances with the monotonic tick counter, because the board clock is unreliable). It needs `urequests` (`mise run setup-ld2410c` installs it) and `backend.baseUrl` + `device.provision_secret` in `ld2410c/vault.json`.
- `functions/index.js`: `deviceAuth` normalizes the MAC, requires pre-registered metadata, and returns a custom token; `linkDevice` (creates missing sensor metadata; accepts an optional `name` from the admin) / `unlinkDevice` require the admin claim and normalize MACs. DB layout: `sensors/device_<id>` (`owner`, `blocked`, `status`, `name`, `last_seen`), `user_devices/<uid>/<deviceUid>`, `device_data/device_<id>` (`presence`, `ts`). Realtime DB rules live in `database.rules.json`: `sensors`/`device_data` are publicly readable, only the owning device can write `device_data`, `user_devices` is owner-only and written only by functions.
- `functions/package.json` engines pin Node 24 (also pinned in `mise.toml`).

## Notes

- Never commit or log the contents of `.env`, `ld2410c/vault.json`, or `local.properties`.
- The `applicationId` (`ec.edu.unesum.lumbre`) must match the `package_name` in `app/google-services.json`, or the build fails.
- No lint, typecheck, or formatter config exists; don't invent one.
- Release signing: `lumbre-upload.jks` + `keystore.properties` in the repo root (both gitignored — back them up outside the machine; losing them forces uninstalls on update). `app/build.gradle.kts` only wires the release signing config when `keystore.properties` exists. `versionName` follows release tags (e.g. `0.1.0-alpha.1`); bump `versionCode` on every published build.
