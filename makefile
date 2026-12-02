.PHONY: setup setup-ld2410c vaults run run-android apk install install32 ldrun

setup:
	uv sync
	uv run scripts/env_eskeleton.py
setup-ld2410c:
	uv run mpremote mip install github:melastmohican/micropython-ld2410
vaults:
	uv run scripts/gen_vaults.py
run:
	uv run flet run
run-android:
	uv run flet run --android
apk:
	uv run flet build apk
install:
	adb install ./build/apk/lumbre-arm64-v8a.apk
install32:
	adb install ./build/apk/lumbre-armeabi-v7a.apk
ldrun:
	uv run mpremote cp ld2410c/* : + reset + repl
