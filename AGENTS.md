# AGENTS.md

Lumbre: Flet app showing UNESUM classroom occupancy, ESP32 MicroPython sensor firmware, and a Firebase (Realtime DB + Cloud Functions v2) backend. Task runner is `mise`.

## Domain rules

- The app is read-only for normal users: they only view sensor/classroom status. Only an authenticated admin may add or remove sensors from the app, so any write UI must be gated on the login state in `src/dialogs.py` (`current_user`).
- The ESP32 is write-only: it reports its status to Firebase and must never read commands or config back from the database.
- Sensor ownership lives in `sensors/device_<id>`; don't add a second source of truth for which sensors exist.
- Add/remove sensor UI is not implemented yet (the admin dialog currently only logs in). Treat the rules above as the intended design, not current behavior.

## Setup

- `mise run setup` installs deps (`uv sync`), creates `.env` from `scripts/env_eskeleton.py`, and downloads `ld2410c/ld2410.py`.
- Fill `.env`, then `mise run vaults`. It generates `src/assets/vault.json` and `ld2410c/vault.json` from `.env`; both are gitignored and the app fails at startup without `src/assets/vault.json`. Re-run after any `.env` change.
- Deployment tasks read extra `.env` vars not in the skeleton: `DEVICE_PROVISION_SECRET`, `PROJECT_ID`, `COMPUTE_SA`, `REGION`, `CLOUD_FUNTIONS_URL`.
- `ld2410c/ld2410.py` is downloaded, gitignored, and shared with the board. Don't edit it; change the upstream pin in `mise.toml` instead.

## Commands

- `mise run run` / `mise run run-android` — desktop / live Android.
- `mise run apk`, then `mise run install` or `install32` — build and install split-per-ABI APKs (`build/apk/lumbre-arm64-v8a.apk`, `lumbre-armeabi-v7a.apk`).
- `mise run ldrun` — copy `ld2410c/*` to the board and open the REPL. `mise run device-mac` prints the board MAC.
- `mise run functions-install` (pnpm in `functions/`), `mise run deploy-functions`, `mise run set-provision-secret`.
- `.firebaserc` is gitignored, so a fresh clone needs `mise run firebase-use` before Firebase commands.
- After deploying the HTTP functions, run `mise run gcloud-functions-public` (and `gcloud-iam-token-creator` once) so `deviceAuth`/`linkDevice`/`unlinkDevice` are publicly invokable.
- Tests: `uv run pytest` (asyncio auto, `testpaths = tests`, `pythonpath = src`). It needs the Flutter Linux toolchain (cmake, ninja, pkg-config) and currently fails: `tests/test_main.py` is the untouched Flet counter sample, not app coverage.
- No lint, typecheck, or formatter config exists; don't invent one.

## Layout and wiring

- `src/main.py` is the entrypoint (`[tool.flet.app] path = "src"`, `ft.run(main)`). Assets come from `src/assets` or `$FLET_ASSETS_DIR`. Locales: `en.json` is the base, other languages are overlaid on top, so add every key to `en.json`.
- `src/firebase.py` and `src/dialogs.py` are imported flat (`import firebase`), not as a `src.` package, because pytest adds `src` to `pythonpath`.
- `src/assets/vault.json` holds Firebase credentials; never commit or log its contents.
- `ld2410c/main.py` is ESP32 firmware: UART1 at 256000 baud, TX GPIO16 / RX GPIO17, WiFi with reconnect loop. Uploading status to Firebase is not implemented yet — `upload_firebase` only prints.
- `functions/index.js`: `deviceAuth` creates `device_<id>` metadata and a custom token (requires the `DEVICE_PROVISION_SECRET` secret); `linkDevice`/`unlinkDevice` use the caller's Firebase ID token. DB layout: `sensors/device_<id>` (`owner`, `blocked`, `status`, `name`), `user_devices/<uid>/<deviceUid>`, `device_data/device_<id>`.
- `build/` is generated Flutter/Flet output, gitignored. Never edit it; regenerate via mise tasks.

## Flet 1.x quirks

- This repo uses the Flet 1.x async API: `ft.run(main)`, `page.show_dialog()` / `page.pop_dialog()`, `page.run_task()`. Old 0.x patterns (`ft.app`, `page.dialog.open`) are wrong here.
- pyrebase is synchronous; wrap calls in `asyncio.to_thread`, as the existing code does, to avoid blocking the UI loop.
