.PHONY: setup vaults run apk install install32

setup:
	uv run scripts/env_eskeleton.py
vaults:
	uv run scripts/gen_vaults.py
run:
	uv run flet run
apk:
	uv run flet build apk
install:
	adb install ./build/apk/lumbre-arm64-v8a.apk
install32:
	adb install ./build/apk/lumbre-armeabi-v7a.apk
