SHELL := /bin/bash
.DEFAULT_GOAL := help

# --- Disposable build, cache and test paths ------------------------------------------
# WORKSPACE_TMP_BASE wins. In CI: RUNNER_TEMP, then inherited TMPDIR, then /tmp.
# Locally: /workspace/tmp when writable, otherwise inherited TMPDIR or /tmp.
# Everything lands under <base>/nomad-unistroke; nothing is written into the checkout
# except dist/.
INHERITED_TMP := $(if $(TMPDIR),$(TMPDIR),/tmp)
CI_ENABLED := $(filter-out 0 false,$(strip $(CI)))
TEMP_BASE := $(if $(WORKSPACE_TMP_BASE),$(WORKSPACE_TMP_BASE),$(if $(CI_ENABLED),$(if $(RUNNER_TEMP),$(RUNNER_TEMP),$(INHERITED_TMP)),$(shell test -w /workspace/tmp && echo /workspace/tmp || echo '$(INHERITED_TMP)')))
PROJECT_TMP := $(TEMP_BASE)/nomad-unistroke
export TMPDIR := $(PROJECT_TMP)/tests
export GRADLE_USER_HOME := $(PROJECT_TMP)/cache/gradle
export ANDROID_USER_HOME := $(PROJECT_TMP)/cache/android-user
# Use an existing SDK when one is configured; otherwise `make sdk` installs one here.
export ANDROID_HOME ?= $(if $(ANDROID_SDK_ROOT),$(ANDROID_SDK_ROOT),$(PROJECT_TMP)/cache/android-sdk)
export NOMAD_BUILD_ROOT := $(PROJECT_TMP)/build
export NOMAD_TEST_MAVEN_CACHE := $(PROJECT_TMP)/cache/maven
# Debug signing key: keep it outside the checkout and outside disposable storage, so
# later builds install over earlier ones. Android creates it on first build if absent.
export NOMAD_SIGNING_KEY ?= $(HOME)/.local/share/nomad-unistroke/signing/debug.keystore

GRADLE = bash ./gradlew --project-cache-dir $(PROJECT_TMP)/cache/project --no-daemon
VERSION := $(shell sed -n 's/.*versionName = "\(.*\)".*/\1/p' app/build.gradle.kts)
APK_DIR := $(NOMAD_BUILD_ROOT)/app/outputs/apk
SHA256 := $(shell command -v sha256sum || echo "shasum -a 256")

# Android command-line tools used by `make sdk` (Linux and macOS).
CMDLINE_TOOLS_VERSION := 11076708
SDK_PACKAGES := "platform-tools" "platforms;android-35" "build-tools;35.0.0"

.PHONY: help doctor sdk prepare build test lint check release dist install \
        instrument-build instrument clean

help: ## Show this help
	@echo "Nomad Unistroke $(VERSION)"
	@grep -E '^[a-z-]+:.*## ' $(MAKEFILE_LIST) | sed 's/:.*## /\t/' | awk -F'\t' '{printf "  make %-17s %s\n", $$1, $$2}'
	@echo
	@echo "Build output: $(PROJECT_TMP)   APKs: dist/"

doctor: ## Check Java, Bun and the Android SDK
	@ok=1; \
	java -version 2>&1 | grep -q 'version "21' && echo "java 21: ok" || { echo "java: need JDK 21 (found: $$(java -version 2>&1 | head -1))"; ok=0; }; \
	command -v bun >/dev/null && echo "bun $$(bun --version): ok" || { echo "bun: not found (https://bun.sh)"; ok=0; }; \
	test -d "$(ANDROID_HOME)/platforms/android-35" && test -d "$(ANDROID_HOME)/build-tools/35.0.0" \
	  && echo "android sdk: ok ($(ANDROID_HOME))" || { echo "android sdk: missing platform 35 / build-tools 35.0.0 in $(ANDROID_HOME); run make sdk"; ok=0; }; \
	test $$ok = 1

sdk: ## Install the Android SDK packages this build needs into ANDROID_HOME
	@mkdir -p "$(ANDROID_HOME)/cmdline-tools" "$(PROJECT_TMP)/cache"
	@if [ ! -x "$(ANDROID_HOME)/cmdline-tools/latest/bin/sdkmanager" ]; then \
	  os=$$(uname -s | sed 's/Darwin/mac/;s/Linux/linux/'); \
	  zip="$(PROJECT_TMP)/cache/cmdline-tools.zip"; \
	  curl -fsSL -o "$$zip" "https://dl.google.com/android/repository/commandlinetools-$$os-$(CMDLINE_TOOLS_VERSION)_latest.zip"; \
	  rm -rf "$(ANDROID_HOME)/cmdline-tools/latest" "$(PROJECT_TMP)/cache/cmdline-tools"; \
	  unzip -q "$$zip" -d "$(PROJECT_TMP)/cache"; \
	  mv "$(PROJECT_TMP)/cache/cmdline-tools" "$(ANDROID_HOME)/cmdline-tools/latest"; \
	fi
	yes | "$(ANDROID_HOME)/cmdline-tools/latest/bin/sdkmanager" --sdk_root="$(ANDROID_HOME)" --licenses >/dev/null
	"$(ANDROID_HOME)/cmdline-tools/latest/bin/sdkmanager" --sdk_root="$(ANDROID_HOME)" $(SDK_PACKAGES)

prepare:
	@mkdir -p $(TMPDIR) $(GRADLE_USER_HOME) $(ANDROID_USER_HOME) $(NOMAD_BUILD_ROOT) $(NOMAD_TEST_MAVEN_CACHE) $(PROJECT_TMP)/logs

build: prepare ## Build the debug APK (dist/nomad-unistroke-debug.apk)
	$(GRADLE) :app:assembleDebug
	@mkdir -p dist
	cp $(APK_DIR)/debug/app-debug.apk dist/nomad-unistroke-debug.apk

test: prepare ## Run Bun resource checks and Robolectric tests
	bun test tests
	$(GRADLE) :app:testDebugUnitTest

lint: prepare ## Run Android lint
	$(GRADLE) :app:lintDebug

check: test lint build instrument-build ## Everything CI runs: tests, lint, debug and instrumentation APKs

release: prepare ## Build the release APK (signed if NOMAD_RELEASE_* variables are set)
	$(GRADLE) :app:assembleRelease
	@mkdir -p dist
	@if [ -f $(APK_DIR)/release/app-release.apk ]; then \
	  cp $(APK_DIR)/release/app-release.apk dist/nomad-unistroke-$(VERSION).apk; \
	  echo "signed: dist/nomad-unistroke-$(VERSION).apk"; \
	else \
	  cp $(APK_DIR)/release/app-release-unsigned.apk dist/nomad-unistroke-$(VERSION)-unsigned.apk; \
	  echo "unsigned (set NOMAD_RELEASE_KEYSTORE, _KEYSTORE_PASSWORD, _KEY_ALIAS, _KEY_PASSWORD to sign)"; \
	fi

dist: build ## Copy the debug APK and a source archive to dist/ with version names and checksums
	cp dist/nomad-unistroke-debug.apk dist/nomad-unistroke-$(VERSION)-debug.apk
	git archive --prefix=nomad-unistroke-$(VERSION)/ -o dist/nomad-unistroke-$(VERSION)-source.tar.gz HEAD
	cd dist && $(SHA256) nomad-unistroke-$(VERSION)-debug.apk nomad-unistroke-$(VERSION)-source.tar.gz > nomad-unistroke-$(VERSION).sha256
	@cat dist/nomad-unistroke-$(VERSION).sha256

install: build ## Install the debug APK on the connected device (adb)
	adb install -r dist/nomad-unistroke-debug.apk

instrument-build: prepare ## Build the device instrumentation APK (does not run it)
	$(GRADLE) :app:assembleDebugAndroidTest
	@mkdir -p dist
	cp $(APK_DIR)/androidTest/debug/app-debug-androidTest.apk dist/nomad-unistroke-instrumentation.apk

instrument: prepare ## Run device tests; needs ALLOW_IME_TEST=1 and a disposable device
	@test "$(ALLOW_IME_TEST)" = "1" || { echo 'Use ALLOW_IME_TEST=1 on a disposable device; this temporarily changes the selected IME.'; exit 1; }
	$(GRADLE) :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.allowImeChange=true

clean: ## Remove build output and test scratch (keeps caches and dist/)
	rm -rf '$(PROJECT_TMP)/build' '$(PROJECT_TMP)/tests'
