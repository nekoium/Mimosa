# Building and contributing

The product contract and planned gaps are documented in [docs/DESIGN.md](docs/DESIGN.md). The Android application ID, namespace, and Kotlin package are `dev.nekoium.mimosa`. The app label is **Mimosa**, the launcher icon is the Pom-pom mark from `assets/mimosa.svg`, and exports go to `Movies/Mimosa`; see issue 5 in the design for the migration from the earlier `app.vlog.subtitles` package.

## Build

Requirements: JDK 17, Android SDK platform 36 and build tools 36.0.0, Node.js, and Gradle 8.13. Keep generated files, models, test media, and signing material in ignored `.local/` or build output.

The Windows development helper uses `.local/jdk-17.0.2` and `.local/gradle-8.13`. Download and extract them without changing global tool configuration:

```powershell
node tools/download.mjs https://repo.huaweicloud.com/openjdk/17.0.2/openjdk-17.0.2_windows-x64_bin.zip .local/downloads/jdk-huawei.zip
node tools/download.mjs https://repo.huaweicloud.com/gradle/gradle-8.13-bin.zip .local/downloads/gradle.zip
Expand-Archive .local/downloads/jdk-huawei.zip .local
Expand-Archive .local/downloads/gradle.zip .local
node tools/download.mjs https://jitpack.io/com/github/k2-fsa/sherpa-onnx/1.12.34/sherpa-onnx-1.12.34.aar .local/downloads/sherpa.aar
```

Set `sdk.dir` in ignored `local.properties` to your Android SDK. Then:

```powershell
node tools/build.mjs :app:assembleDebug :app:testDebugUnitTest :app:testReleaseUnitTest
node --test tools/adb-config.test.mjs
```

The helper sets project-local Gradle and Android user directories, uses JDK 17, and passes `--no-daemon`. With your own JDK 17 and SDK setup, use `./gradlew --no-daemon test` or `gradlew.bat --no-daemon test`. The debug APK is `app/build/outputs/apk/debug/app-debug.apk`; it uses a local debug key and is not a public release build.

There is one APK, with no model assets. No model files are needed to build or run unit tests. Run `:app:testDebugUnitTest :app:testReleaseUnitTest` to exercise subtitle logic, archive verification and the resumable downloader against an embedded local HTTP server. Release artifacts are named `mimosa-<version>-arm64-v8a.apk` and `SHA256SUMS.txt`. Never commit model files.

## Sign a release

`assembleDebug` and the unit tests never need signing material. `:app:assembleRelease` signs the APK only when `MIMOSA_SIGNING_STORE_FILE` is set; without it the release APK is unsigned. Keep the PKCS12 keystore and its passwords outside the repository and pass them through the environment of the Gradle process:

| Variable | Meaning |
| --- | --- |
| `MIMOSA_SIGNING_STORE_FILE` | Path to the PKCS12 keystore |
| `MIMOSA_SIGNING_STORE_PASSWORD` | Keystore password |
| `MIMOSA_SIGNING_KEY_ALIAS` | Key alias |
| `MIMOSA_SIGNING_KEY_PASSWORD` | Key password |

Never write these values into files, logs, issues, or release notes. Verify a signed APK with `apksigner verify --print-certs`.

## Select a device

Every device helper requires an explicit serial through `ANDROID_SERIAL` or `--serial <device-serial>` (also `--serial=<device-serial>`). There is no default device. Find your serial with `adb devices -l`, then select a device you control:

```powershell
$env:ANDROID_SERIAL = 'YOUR_DEVICE_SERIAL'
node tools/adb.mjs get-state
node tools/adb.mjs install -r app/build/outputs/apk/debug/app-debug.apk
node tools/adb.mjs shell am start -n dev.nekoium.mimosa/.MainActivity
```

The helpers resolve `adb` from `PATH`. Set `ADB_PATH` to the full executable path if it is not on `PATH`. `--serial` overrides `ANDROID_SERIAL`; for example, `node tools/capture.mjs --serial YOUR_DEVICE_SERIAL editor`. These rules apply to `adb.mjs`, `capture.mjs`, `device-test.mjs`, `install-model.mjs`, and `measure.mjs`.

## Install the speech model

In the app, choose **Download speech model** for a resumable in-app download from the official Sherpa-ONNX release, or **Import model from file** for an existing archive without Internet. Both paths verify all six files. The following developer-only path installs directly into a debug build:

```powershell
node tools/download.mjs https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-qwen3-asr-0.6B-int8-2026-03-25.tar.bz2 .local/downloads/model.tar.bz2
New-Item -ItemType Directory -Force .local/models
tar -xjf .local/downloads/model.tar.bz2 -C .local/models
node tools/model-manifest.mjs
node tools/install-model.mjs
```

Install and open the debug app before installing the model. The installer requires the selected device to be connected and authorized for ADB. It streams model files into the debug app's internal storage using `run-as`, verifies remote size and SHA-256, and does not clear app data. The generated manifest is saved under `.local/evidence`; compare it with [the reference manifest](docs/model-manifest.json). The PowerShell wrapper `tools/install-model.ps1` inherits `ANDROID_SERIAL` and `ADB_PATH`.

## Verify on Android

Native verification uses ADB, UIAutomator, and screenshots. `node tools/measure.mjs <phase>` samples app PSS, battery temperature, and system thermal status every 10 seconds for 15 minutes. Battery temperature is not a CPU temperature measurement. Validate output videos with `ffprobe` and a complete `ffmpeg -v error -xerror -err_detect explode -i <video> -f null -` decode. Keep private evidence under `.local/evidence`.

The application manifest requests INTERNET only for the user-initiated model download. Recordings, audio, and transcripts never leave the device. Inspect installed permissions and the merged manifest when changing dependencies or network behavior.

`ModelSetupDeviceTest` is an opt-in acceptance test for an installation without a model. Push a synthetic spoken clip to the app's external files as `v003-synthetic.mp4`, then run that class explicitly. It checks setup choices, real download pause/resume, verified installation and temporary archive deletion, preserved project data, actual local recognition, and a decoded export. It deletes its source fixture and public export. On a signed release, sign the instrumentation APK with the same release key before installing it. Keep screenshots and generated evidence private. For a slow phone network, `-e downloadProxyPort <port>` routes only the instrumented process through an HTTP proxy forwarded with `adb reverse`; HTTPS still uses the official URL and normal certificate validation, and the test restores its previous proxy selector afterward. `-e syntheticOnly true` reruns recognition and export with an already-installed model and a fresh synthetic fixture.

The native acceptance harness needs a separately supplied spoken-vlog fixture: first import and transcribe a test recording, build `:app:assembleDebugAndroidTest`, install the test APK with `node tools/adb.mjs install -r -t <test-apk>`, and run `node tools/device-test.mjs`. Read `DeviceWorkflowTest.kt` for its transcript assertions before choosing a fixture. It edits the first segment, exports A and B, reopens the saved project, and exports a final version. It changes the active test project and removes its own marked public exports. Private recordings are not included in this repository.

## Background jobs and local files

For Windows background jobs use `node tools/background.mjs <log-name> <node-script> [arguments]`. It launches PowerShell and child processes hidden and writes project-local logs. Node process launches must set `windowsHide:true`; PowerShell `Start-Process` must set `-WindowStyle Hidden`. Output redirection alone does not hide console windows.

Keep personal notes and archived drafts under ignored `.local/`. Do not commit device identifiers, workstation paths, credentials, recordings, generated models, or signing keys. Public issue reports should use synthetic or explicitly shareable examples.
