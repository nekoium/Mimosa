# <img src="assets/mimosa.svg" width="40" height="40" align="top" alt=""> Mimosa

### Say it once, read it on screen.

Mimosa adds subtitles to your spoken vlogs on your Android phone. Import a recording, fix the transcript, and export one MP4 with the captions burned in.

Speech recognition runs on the device with Qwen3-ASR 0.6B. Your recording, audio, and text never leave the phone, and the app has no Internet permission.

## See it in use

Both screenshots come from a synthetic 10-second demo clip that was transcribed on a phone. The first shows the transcript after editing; the second shows the finished export.

| Edit the transcript | Export and share |
| --- | --- |
| <img src="docs/images/mimosa-editor.png" width="320" alt="Mimosa showing a demo clip with a caption over the video and an editable transcript below"> | <img src="docs/images/mimosa-saved.png" width="320" alt="Mimosa after export, showing Video saved with Open and Share actions"> |

## Get started

Mimosa needs **Android 10 or later** and an **arm64-v8a** phone. Download [version 0.0.1](https://github.com/nekoium/Mimosa/releases/tag/v0.0.1) and install `mimosa-0.0.1-arm64-v8a.apk`. Compare it with `SHA256SUMS.txt` from the same release before you install.

The speech model is not in the APK. It occupies about **987 MB**, and the app has no download feature yet. The current model installer copies the files with `adb run-as`, which Android allows only for debuggable builds. This means **the 0.0.1 release APK installs and opens, but it cannot transcribe until model delivery is added**. To transcribe today, build the debug app from source and install the model with the steps below.

### Build from source

Install JDK 17, Android SDK platform 36 with build tools 36.0.0, and Node.js. Gradle 8.13 is required. [CONTRIBUTING.md](CONTRIBUTING.md) lists the downloads and the ignored `.local/` folder that holds them.

Gradle expects the Sherpa-ONNX 1.12.34 Android library at `.local/downloads/sherpa.aar`. It is not in the repository. Download it as described in CONTRIBUTING.md and set `sdk.dir` in your own `local.properties`.

```powershell
node tools/build.mjs :app:assembleDebug test
$env:ANDROID_SERIAL = 'YOUR_DEVICE_SERIAL'
node tools/adb.mjs install -r app/build/outputs/apk/debug/app-debug.apk
```

Open the app once, then install the model from your computer:

```powershell
node tools/model-manifest.mjs
node tools/install-model.mjs
```

The installer checks size and SHA-256 on both sides and does not clear app data. Every helper needs an explicit device serial and never picks a default phone.

A signed release build is a separate step. `:app:assembleRelease` signs the APK only when `MIMOSA_SIGNING_STORE_FILE`, `MIMOSA_SIGNING_STORE_PASSWORD`, `MIMOSA_SIGNING_KEY_ALIAS`, and `MIMOSA_SIGNING_KEY_PASSWORD` are set in the environment. Without them the release APK is unsigned. Keep these values out of files, logs, and issues.

## Import, edit, export

1. Select **Import video** and choose a recording. Transcription starts automatically.
2. Edit the transcript directly. Tap a timestamp to play that part of the recording.
3. Select **Export video**, then **Open** or **Share**. You can edit again and export another version.

Exports are smaller than **100 MB**. Output keeps the aspect ratio and orientation, scales the short edge to at most **720p** without upscaling, and applies **1.5× audio gain**. Videos are saved to `Movies/Mimosa`, and your original recording stays untouched.

## Design and roadmap

[docs/DESIGN.md](docs/DESIGN.md) describes the current app and the target experience. Planned work is tracked in [GitHub issues](https://github.com/nekoium/Mimosa/issues): a source preview with an explicit **Start** action, built-in recording, subtitle position and size controls, better caption breaks, and manual timing.

## Privacy and limitations

Everything happens on your phone. The app does not request Internet permission, needs no account, and uses no remote transcription service.

- Mimosa targets short spoken vlogs. Longer recordings, other devices, and other input formats are not validated.
- Recognition can contain mistakes, repetitions, and filler words. A transcript may start with a stray `<asr_text>` tag, which you can delete. The demo above had that tag removed and a misheard product name corrected.
- Caption timing is estimated within each audio chunk, and a sentence can split across captions. Manual timing is not available.
- Keep the app in the foreground while it works. There is one editable project at a time.
- The interface is English. Transcription keeps the language that was spoken.
- The Android application ID is `dev.nekoium.mimosa`. The earlier MVP used `app.vlog.subtitles`, so a phone with that app keeps it installed beside Mimosa.

## Feedback

[Suggest an improvement](https://github.com/nekoium/Mimosa/issues). Do not attach private recordings or transcripts to public issues.

## License

Mimosa is available under the [MIT License](LICENSE). The Qwen model, speech runtime, and Android dependencies keep their own licenses; see [third-party notices](docs/third-party-notices.md).
