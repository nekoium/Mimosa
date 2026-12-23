# <img src="assets/mimosa.svg" width="40" height="40" align="top" alt=""> Mimosa

### Say it once, read it on screen.

Mimosa adds subtitles to your spoken vlogs on your Android phone. Import a recording, fix the transcript, and export one MP4 with the captions burned in.

Speech recognition runs on the device with Qwen3-ASR 0.6B. Your recordings, audio, and transcripts never leave the phone. Internet permission is used only if you choose to download the speech model inside the app.

For the native iPhone client, see [iOS build and verification](ios/README.md). The download and installation instructions below are for Android.

## See it in use

Both screenshots come from a synthetic 10-second demo clip that was transcribed on a phone. The first shows the transcript after editing; the second shows the finished export.

| Edit the transcript | Export and share |
| --- | --- |
| <img src="docs/images/mimosa-editor.png" width="320" alt="Mimosa showing a demo clip with a caption over the video and an editable transcript below"> | <img src="docs/images/mimosa-saved.png" width="320" alt="Mimosa after export, showing Video saved with Open and Share actions"> |

## Get started

Mimosa needs **Android 10 or later** and an **arm64-v8a** phone. Download [version 0.0.2](https://github.com/nekoium/Mimosa/releases/tag/v0.0.2): `mimosa-0.0.2-arm64-v8a.apk` (about 56 MB). Compare it with `SHA256SUMS.txt` from the same release before you install.

Set up the speech model once, with either option:

- **Download speech model** downloads the open-source Qwen3-ASR 0.6B archive directly inside Mimosa from the [official Sherpa-ONNX release](https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-qwen3-asr-0.6B-int8-2026-03-25.tar.bz2). You can pause and tap the button again to resume, including after reopening the app. Mimosa installs and verifies all six files, then immediately deletes its temporary archive.
- **Import model from file** opens the system picker for an already-downloaded `sherpa-onnx-qwen3-asr-0.6B-int8-2026-03-25.tar.bz2`. This option does not use Internet. The **?** beside it opens file guidance and a **Download in browser** link to the official archive. Mimosa verifies and installs the files without deleting your original archive.

The download is about **879 MB**, and the installed model occupies about **987 MB**. Allow about **1.9 GB** of free space during setup. Downloading and importing show progress and can be paused or canceled. An interrupted download keeps its partial archive for retry; an invalid archive is discarded.

After setup, **Import video** appears and everything works offline. Updates retain your existing model and project. If an older installation stored the model only inside its APK, set up the model once after updating; your saved project is kept.

### Build from source

Install JDK 17, Android SDK platform 36 with build tools 36.0.0, and Node.js. Gradle 8.13 is required. [CONTRIBUTING.md](CONTRIBUTING.md) lists the downloads and the ignored `.local/` folder that holds them.

Gradle expects the Sherpa-ONNX 1.12.34 Android library at `.local/downloads/sherpa.aar`. It is not in the repository. Download it as described in CONTRIBUTING.md and set `sdk.dir` in your own `local.properties`.

```powershell
node tools/build.mjs :app:assembleDebug :app:testDebugUnitTest :app:testReleaseUnitTest
$env:ANDROID_SERIAL = 'YOUR_DEVICE_SERIAL'
node tools/adb.mjs install -r app/build/outputs/apk/debug/app-debug.apk
```

No model files are needed to build or run JVM tests. Debug builds can also take the model from your computer, which skips setup. Open the app once, then run:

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

Recordings, audio, and transcripts never leave your phone. Mimosa needs no account and uses no remote transcription service. It requests Internet permission only for the optional in-app model download from the official Sherpa-ONNX release (including GitHub's release-asset CDN). Local file import, recognition, editing, and export do not use Internet.

- Mimosa targets short spoken vlogs. Longer recordings, other devices, and other input formats are not validated.
- Recognition can contain mistakes, repetitions, and filler words. A transcript may start with a stray `<asr_text>` tag, which you can delete. The demo above had that tag removed and a misheard product name corrected.
- Caption timing is estimated within each audio chunk, and a sentence can split across captions. Manual timing is not available.
- Keep the app in the foreground while it works. There is one editable project at a time.
- The interface is English. Transcription keeps the language that was spoken.
- The Android application ID is `dev.nekoium.mimosa`. The earlier MVP used `app.vlog.subtitles`, so a phone with that app keeps it installed beside Mimosa.

## Feedback

[Suggest an improvement](https://github.com/nekoium/Mimosa/issues). Do not attach private recordings or transcripts to public issues.

## License

Mimosa is available under the [MIT License](LICENSE). The Qwen3-ASR model weights and the Sherpa-ONNX runtime are Apache-2.0, and other dependencies keep their own licenses; see [third-party notices](THIRD_PARTY_NOTICES.md).
