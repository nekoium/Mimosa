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
node tools/build.mjs :app:assembleSlimDebug test
node --test tools/adb-config.test.mjs
```

The helper sets project-local Gradle and Android user directories, uses JDK 17, and passes `--no-daemon`. With your own JDK 17 and SDK setup, use `./gradlew test` or `gradlew.bat test`. Output APKs: `app/build/outputs/apk/slim/debug/app-slim-debug.apk` and `app/build/outputs/apk/full/debug/app-full-debug.apk`. The development APK uses a local debug key and is not a public release build.

## Build flavors

| Flavor | Task | Contents |
| --- | --- | --- |
| `slim` | `:app:assembleSlimRelease` | No model. About 56 MB. Needs no model files to build or test. |
| `full` | `:app:assembleFullRelease` | Bundles the Qwen3-ASR 0.6B files as uncompressed assets. About 1 GB. |

The `full` flavor reads the model from `.local/models/sherpa-onnx-qwen3-asr-0.6B-int8-2026-03-25` (see "Install the speech model" for the download), or from another folder given by `-PmimosaModelDir=<dir>` or the `MIMOSA_MODEL_DIR` environment variable. The build fails if any of the six runtime files is missing or has the wrong size. `test_wavs` and `README.md` are not packaged. Never commit model files. Run `:app:testSlimDebugUnitTest :app:testFullDebugUnitTest` for unit tests; release APKs are named `mimosa-<version>-arm64-v8a.apk` (slim) and `mimosa-<version>-arm64-v8a-full.apk` (full).

## Sign a release

`assembleSlimDebug` and the unit tests never need signing material. `:app:assembleSlimRelease` and `:app:assembleFullRelease` sign the APK only when `MIMOSA_SIGNING_STORE_FILE` is set; without it the release APK is unsigned. Keep the PKCS12 keystore and its passwords outside the repository and pass them through the environment of the Gradle process:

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
node tools/adb.mjs install -r app/build/outputs/apk/slim/debug/app-slim-debug.apk
node tools/adb.mjs shell am start -n dev.nekoium.mimosa/.MainActivity
```

The helpers resolve `adb` from `PATH`. Set `ADB_PATH` to the full executable path if it is not on `PATH`. `--serial` overrides `ANDROID_SERIAL`; for example, `node tools/capture.mjs --serial YOUR_DEVICE_SERIAL editor`. These rules apply to `adb.mjs`, `capture.mjs`, `device-test.mjs`, `install-model.mjs`, and `measure.mjs`.

## Install the speech model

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

The application manifest omits INTERNET. Inspect the installed package permissions and merged manifest when changing dependencies or network behavior.

The native acceptance harness needs a separately supplied spoken-vlog fixture: first import and transcribe a test recording, build `:app:assembleDebugAndroidTest`, install the test APK with `node tools/adb.mjs install -r -t <test-apk>`, and run `node tools/device-test.mjs`. Read `DeviceWorkflowTest.kt` for its transcript assertions before choosing a fixture. It edits the first segment, exports A and B, reopens the saved project, and exports a final version. It changes the active test project and removes its own marked public exports. Private recordings are not included in this repository.

## Background jobs and local files

For Windows background jobs use `node tools/background.mjs <log-name> <node-script> [arguments]`. It launches PowerShell and child processes hidden and writes project-local logs. Node process launches must set `windowsHide:true`; PowerShell `Start-Process` must set `-WindowStyle Hidden`. Output redirection alone does not hide console windows.

Keep personal notes and archived drafts under ignored `.local/`. Do not commit device identifiers, workstation paths, credentials, recordings, generated models, or signing keys. Public issue reports should use synthetic or explicitly shareable examples.
