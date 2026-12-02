# Android implementation notes

[DESIGN.md](DESIGN.md) is the canonical product and design specification. These notes describe the current MVP; target gaps in that specification are not implemented yet.

## Recognition and project storage

`Asr.kt` uses Sherpa-ONNX 1.12.34 with the Qwen3-ASR 0.6B INT8 `2026-03-25` distribution. `Audio.kt` decodes through Android MediaCodec and resamples to 16 kHz mono. Recognition runs on CPU over quiet-boundary audio ranges, normally 10–18 seconds, with a short final tail merged into the preceding range. The current implementation has no VAD or overlapping context. INTERNET permission is used only when the user chooses the in-app model download from the official Sherpa-ONNX release; recordings, audio, and transcripts never leave the device.

`Project.kt` persists the copied source and raw/editable timed segments atomically. `Session.kt` manages import, recognition, text editing, and export state. Import currently saves the selected source and starts recognition immediately. The explicit preview and Start gate is a documented gap.

Runtime model files occupy 987,015,347 bytes in the app's private files directory (`filesDir`), which is separate for each application ID. The development installer streams Base64 through hidden ADB processes and checks size and SHA-256 on both sides; Windows ADB text stdin can truncate binary input at Ctrl-Z. No recording or model is sent to a processing service.

## Caption layout and timing

`Subtitles.kt` generates cues independently for each ASR segment. Android word boundaries, measured glyph width, punctuation thresholds, and a greedy two-line limit determine layout. Timing is proportional to text length inside each recognized audio range. The runtime does not provide word timestamps suitable for forced alignment. Large edits can shift estimated phrase timing, and ASR boundaries can split a continuing sentence.

`SubtitleRenderer.kt` shares Android Canvas rendering between playback and encoded video. The first-line anchor stays fixed for one- and two-line captions. Position and size currently use fixed ratios; direct preview adjustment and broader cache keys are specified in the canonical design.

## Native editor and export

`MainActivity.kt` contains one Compose editor with import state, video preview, editable manuscript, timestamp seeking, export, and system open/share actions. The editor header and app label are **Mimosa**, and exports are saved through MediaStore to `Movies/Mimosa`. The application ID and package are `dev.nekoium.mimosa`. The launcher icon uses transparent PNG mipmaps rendered from `assets/mimosa.svg`.

`VideoExport.kt` uses Media3 Transformer with H.264/AAC. It preserves aspect ratio and rotation, caps the short edge at 720 pixels without upscaling, estimates bitrate against the 100 MB limit, checks output size, and retries once with a lower ceiling when needed. Export applies 1.5× gain to mono/stereo audio, publishes the successful MP4 through MediaStore, and removes the temporary encoder file.

## Development constraints

The build uses Android SDK 36, JDK 17, Gradle 8.13, AGP 8.10.1, and Kotlin 2.1.21. See [CONTRIBUTING.md](../CONTRIBUTING.md) for reproducible setup and explicit ADB device selection.

The native workflow harness edits Compose fields through fresh Android accessibility nodes, checks saved edits and raw-text preservation, and creates repeated exports. Fresh nodes avoid stale references during recomposition. Private fixtures, screenshots, recordings, logs, build caches, downloaded models, and signing material belong in ignored local storage, not in the public repository.
