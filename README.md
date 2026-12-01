# Mimosa

<img src="assets/mimosa.svg" alt="Mimosa" width="96" height="96">

Turn a spoken vlog into one subtitled video on your Android phone. Import a recording, edit its transcript, preview the captions, and export an MP4.

Mimosa transcribes locally with Qwen3-ASR 0.6B and renders video with Android Media3. Recordings, audio, and transcripts stay on your device. The app does not request Internet permission or use a remote transcription service. No account is required. Its interface is English; transcription preserves the original spoken language.

## Use

1. Select **Import video** and choose a recording in the system file picker. Transcription currently starts automatically.
2. Edit the transcript directly. Tap a timestamp to play that part of the recording.
3. Select **Export video**, then **Open** or **Share**. You can edit again and export another version.

Successful exports are below **100 MB (100,000,000 bytes)**. Output preserves aspect ratio and orientation, scales the short edge to at most **720p** without upscaling, and applies **1.5× audio gain**. Videos are saved to `Movies/Mimosa`. Your original recording is preserved.

## Install

This is a source-built Android MVP. A general installation package and automatic model download are not available yet. You need Android 10 or later, an arm64 processor, and enough free storage for the speech model and recordings.

Follow the [build and installation instructions](CONTRIBUTING.md) to prepare JDK 17, Android SDK 36, Gradle, and the speech runtime. Then build and install:

```powershell
$env:ANDROID_SERIAL = 'YOUR_DEVICE_SERIAL'
node tools/build.mjs :app:assembleDebug
node tools/adb.mjs install -r app/build/outputs/apk/debug/app-debug.apk
```

Before the first transcription, download and install the model through ADB as described in those instructions. The model occupies approximately **987 MB** and is excluded from the APK and Git repository. Downloads happen on your development computer; the app processes recordings locally.

## Current limitations

- Intended for short spoken vlogs. Longer recordings, other devices, and additional input formats have not been fully validated.
- Recognition can contain mistakes, repetitions, and filler words. Caption boundaries may split sentences, and timings are estimated within audio chunks. You can edit transcript text; manual timing is unavailable.
- Import starts transcription immediately. A source preview with an explicit **Start** action, built-in recording, and subtitle position and size controls are planned.
- Keep the app in the foreground while processing. Background completion is not guaranteed.
- There is one active editable project. Imported recordings are copied into app storage; older import copies are not automatically removed.
- Captions use Android system fonts and CJK fallback.
- The Android application ID and package are `dev.nekoium.mimosa`. The initial MVP used the label **Vlog Subtitles**, package `app.vlog.subtitles`, and export folder `Movies/VlogSubtitles`. Earlier exports stay in that folder; a phone with the old app keeps it installed beside Mimosa.

## Project and support

The [canonical design](docs/DESIGN.md) describes the current app and the target experience. Report bugs or request features through [GitHub Issues](https://github.com/nekoium/Mimosa/issues). Avoid attaching private recordings or transcripts to public issues.

## License

Application source is available under the [MIT License](LICENSE). The Qwen model, speech runtime, and Android dependencies retain their own licenses; see [third-party notices](docs/third-party-notices.md).
