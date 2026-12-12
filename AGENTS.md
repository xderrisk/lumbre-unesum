# AGENTS.md

Lumbre: Flet app showing UNESUM classroom occupancy, ESP32 MicroPython sensor firmware, and a Firebase (Realtime DB + Cloud Functions v2) backend. Task runner is `mise`.

## Conventions

- Write everything in English: code, identifiers, comments, docs, commits, and agent replies. The only exception is user-facing UI text, which goes in `src/assets/locales/en.json` (base) with translations overlaid from files like `es.json`; never hardcode UI strings in control code.

## Domain rules

- The app is read-only for normal users: they only view sensor/classroom status. Only an authenticated admin may add or remove sensors. "Admin" means the `admin: true` custom claim in the Firebase ID token, checked in `src/dialogs.py` at login and enforced again by `linkDevice`/`unlinkDevice`.
- The ESP32 is write-only: it reports presence to `device_data/<uid>` and must never read commands or config back from the database (the only read it makes is its own `sensors/device_<id>/last_seen`, used to seed `ts`). It can only authenticate after an admin has registered its MAC (`deviceAuth` returns 404 otherwise, 403 if blocked).
- A sensor card is `disconnected` while its last `ts` is older than 60s; otherwise it follows `presence` (`occupied`/`free`). Those status keys are mapped to UI text via `statusOccupied`/`statusFree`/`statusDisconnected` in the locales. `src/main.py` re-reads the sensors every 60s, in addition to the pyrebase streams.
- Sensor ownership lives in `sensors/device_<id>`; don't add a second source of truth for which sensors exist. Removing a sensor deletes its metadata, readings, and user link.
- Grant the admin claim with the private `setAdminClaim` function (create admins with `createUser`); there is no UI for it.

## Setup

- `mise run setup` installs deps (`uv sync`), creates `.env` from `scripts/env_eskeleton.py`, and downloads `ld2410c/ld2410.py`. `mise run setup-ld2410c` installs the driver and `urequests` on the board.
- Fill `.env`, then `mise run vaults`. It generates `src/assets/vault.json` and `ld2410c/vault.json` from `.env`; both are gitignored and the app fails at startup without `src/assets/vault.json`. Re-run after any `.env` change.
- Deployment tasks read extra `.env` vars not in the skeleton: `DEVICE_PROVISION_SECRET`, `PROJECT_ID`, `COMPUTE_SA`, `REGION`, `CLOUD_FUNTIONS_URL`.
- `ld2410c/ld2410.py` is downloaded, gitignored, and shared with the board. Don't edit it; change the upstream pin in `mise.toml` instead.

## Commands

- `mise run run` / `mise run run-android` — desktop / live Android.
- `mise run apk`, then `mise run install` or `install32` — build and install split-per-ABI APKs (`build/apk/lumbre-arm64-v8a.apk`, `lumbre-armeabi-v7a.apk`).
- `mise run ldrun` — copy `ld2410c/*` to the board and open the REPL. `mise run device-mac` prints the board MAC.
- `mise run functions-install` (pnpm in `functions/`), `mise run deploy-functions`, `mise run set-provision-secret`.
- `firebase deploy --only database` to publish `database.rules.json` (referenced from `firebase.json`).
- `.firebaserc` is gitignored, so a fresh clone needs `mise run firebase-use` before Firebase commands.
- `gcloud-functions-public` only covers `deviceAuth`/`linkDevice`/`unlinkDevice`; `setAdminClaim`/`createUser` use `invoker: "private"` and need gcloud auth. Run `gcloud-iam-token-creator` once so `deviceAuth` can mint custom tokens.
- Tests: `uv run pytest` (asyncio auto, `testpaths = tests`, `pythonpath = src`). It needs the Flutter Linux toolchain (cmake, ninja, pkg-config) and currently fails: `tests/test_main.py` is the untouched Flet counter sample, not app coverage.
- No lint, typecheck, or formatter config exists; don't invent one.

## Layout and wiring

- `src/main.py` is the entrypoint (`[tool.flet.app] path = "src"`, `ft.run(main)`). Assets come from `src/assets` or `$FLET_ASSETS_DIR`. Locales: `en.json` is the base, other languages are overlaid on top, so add every key to `en.json`.
- `src/firebase.py` and `src/dialogs.py` are imported flat (`import firebase`), not as a `src.` package, because pytest adds `src` to `pythonpath`.
- `src/assets/vault.json` holds Firebase credentials; never commit or log its contents.
- `ld2410c/main.py` is ESP32 firmware: UART1 at 256000 baud, TX GPIO16 / RX GPIO17, WiFi with reconnect loop, NTP clock sync (needed for token expiry), `deviceAuth` login, then a PUT of `{presence, ts}` to `device_data` when presence changes or at most every 20s, with the ID token (`ts` starts at the sensor's `last_seen` and then advances with the monotonic tick counter, because the board clock is unreliable). It needs `urequests` (`mise run setup-ld2410c` installs it) and `backend.baseUrl` + `device.provision_secret` in `ld2410c/vault.json`.
- `functions/index.js`: `deviceAuth` normalizes the MAC, requires pre-registered metadata, and returns a custom token; `linkDevice` (creates missing sensor metadata; accepts an optional `name` from the admin) / `unlinkDevice` require the admin claim and normalize MACs. DB layout: `sensors/device_<id>` (`owner`, `blocked`, `status`, `name`, `last_seen`), `user_devices/<uid>/<deviceUid>`, `device_data/device_<id>` (`presence`, `ts`). Realtime DB rules live in `database.rules.json`: `sensors`/`device_data` are publicly readable, only the owning device can write `device_data`, `user_devices` is owner-only and written only by functions.
- `src/firebase.py` calls the Cloud Functions over plain `requests` using `vault.json`'s `backend.baseUrl`; `requests` is currently only a transitive dependency (via pyrebase4). It also streams `sensors`/`device_data` (via pyrebase `stream()`) to trigger a sensor list reload when data changes.
- `build/` is generated Flutter/Flet output, gitignored. Never edit it; regenerate via mise tasks.

## Flet 1.x quirks

- This repo uses the Flet 1.x async API: `ft.run(main)`, `page.show_dialog()` / `page.pop_dialog()`, `page.run_task()`. Old 0.x patterns (`ft.app`, `page.dialog.open`) are wrong here.
- pyrebase is synchronous; wrap calls in `asyncio.to_thread`, as the existing code does, to avoid blocking the UI loop.
