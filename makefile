ENV_ROOT = .env
VAULT_FLET = src/vault.py
VAULT_LD2410C = ld2410c/vault.py

ifneq (,$(wildcard $(ENV_ROOT)))
	include $(ENV_ROOT)
	export
endif

.PHONY: run apk install install32 vaults

FORCE:

vaults: $(VAULT_FLET) $(VAULT_LD2410C)

$(VAULT_FLET): $(ENV_ROOT) FORCE
	@mkdir -p $(dir $@)
	@printf 'firebase_config = {\n    "apiKey":"%s",\n    "authDomain":"%s",\n    "databaseURL":"%s",\n    "storageBucket":"%s",\n}\n' \
		"$(FIREBASE_API_KEY)" \
		"$(FIREBASE_AUTH_DOMAIN)" \
		"$(FIREBASE_DATABASE_URL)" \
		"$(FIREBASE_STORAGE_BUCKET)" > $@
	@echo "generated $@"

$(VAULT_LD2410C): $(ENV_ROOT) FORCE
	@mkdir -p $(dir $@)
	@printf 'FIREBASE_API_KEY = "%s"\n' "$(FIREBASE_API_KEY)" > $@
	@echo "generated $@"

run:
	uv run flet run
apk:
	uv run flet build apk
install:
	adb install ./build/apk/lumbre-arm64-v8a.apk
install32:
	adb install ./build/apk/lumbre-armeabi-v7a.apk
