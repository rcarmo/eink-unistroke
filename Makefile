SHELL := /bin/bash
INHERITED_TMP := $(if $(TMPDIR),$(TMPDIR),/tmp)
CI_ENABLED := $(filter-out 0 false,$(strip $(CI)))
TEMP_BASE := $(if $(WORKSPACE_TMP_BASE),$(WORKSPACE_TMP_BASE),$(if $(CI_ENABLED),$(if $(RUNNER_TEMP),$(RUNNER_TEMP),$(INHERITED_TMP)),$(shell test -w /workspace/tmp && echo /workspace/tmp || echo '$(INHERITED_TMP)')))
PROJECT_TMP := $(TEMP_BASE)/nomad-unistroke
export TMPDIR := $(PROJECT_TMP)/tests
export GRADLE_USER_HOME := $(PROJECT_TMP)/cache/gradle
export ANDROID_USER_HOME := $(PROJECT_TMP)/cache/android-user
export ANDROID_HOME ?= $(PROJECT_TMP)/cache/android-sdk
export NOMAD_BUILD_ROOT := $(PROJECT_TMP)/build
export NOMAD_TEST_MAVEN_CACHE := $(PROJECT_TMP)/cache/maven
export NOMAD_SIGNING_KEY ?= $(HOME)/.local/share/nomad-unistroke/signing/debug.keystore
GRADLE = bash ./gradlew --project-cache-dir $(PROJECT_TMP)/cache/project --no-daemon
.PHONY: prepare build test lint check install clean instrument-build instrument
prepare:
	@mkdir -p $(TMPDIR) $(GRADLE_USER_HOME) $(ANDROID_USER_HOME) $(NOMAD_BUILD_ROOT) $(NOMAD_TEST_MAVEN_CACHE) $(PROJECT_TMP)/logs
build: prepare
	$(GRADLE) :app:assembleDebug
	@mkdir -p dist
	cp $(NOMAD_BUILD_ROOT)/app/outputs/apk/debug/app-debug.apk dist/nomad-unistroke-debug.apk
test: prepare
	bun test tests
	$(GRADLE) :app:testDebugUnitTest
lint: prepare
	$(GRADLE) :app:lintDebug
instrument-build: prepare
	$(GRADLE) :app:assembleDebugAndroidTest
	@mkdir -p dist
	cp $(NOMAD_BUILD_ROOT)/app/outputs/apk/androidTest/debug/app-debug-androidTest.apk dist/nomad-unistroke-instrumentation.apk
instrument: prepare
	@test "$(ALLOW_IME_TEST)" = "1" || { echo 'Use ALLOW_IME_TEST=1 on a disposable device; this temporarily changes the selected IME.'; exit 1; }
	$(GRADLE) :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.allowImeChange=true
check: test lint build instrument-build
install: build
	adb install -r dist/nomad-unistroke-debug.apk
clean:
	rm -rf '$(PROJECT_TMP)/build' '$(PROJECT_TMP)/tests'
