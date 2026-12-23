# Mimosa for iPhone

Native SwiftUI / AVFoundation client for iOS 17+, arm64. No Windows client exists in this repository. This port follows the current Android workflow, not the deferred roadmap in `docs/DESIGN.md`. The shared model manifest and APK launcher art are build inputs. The app contains no model, account, analytics, camera or microphone access.

## Build on Apple Silicon

Select Xcode with an iOS SDK and run from the repository root:

```sh
bash ios/build.sh simulator
bash ios/build.sh device  # unsigned, not installable without provisioning
```

The script fetches the upstream Sherpa-ONNX 1.12.34 iOS no-TTS archive, checks its SHA-256, and links the bundled static ONNX Runtime and system libbz2. For offline builds place that archive at `.local/ios/sherpa.tar.bz2`. Outputs, caches and temporary files live under `.local/ios`. The simulator app is ad hoc signed. With an explicitly selected, booted test simulator:

```sh
xcrun simctl install "$SIMULATOR_UDID" .local/ios/simulator/Mimosa.app
xcrun simctl launch "$SIMULATOR_UDID" dev.nekoium.mimosa
```

## Workflow and storage

Choose the optional resumable download or select the original `.tar.bz2` in Files. The app checks all six extracted sizes and SHA-256 digests before promoting staging. The only in-app network operation is the user-initiated model request to GitHub and its release CDN. Keep Mimosa in the foreground. Choose **Import video** in Files; recognition starts automatically. Tap a timestamp to play, edit, then **Export video**. Open or share the result, or find it under On My iPhone → Mimosa. Only finished exports are placed in Documents. Private application support storage holds the verified model, one working recording and `project.json`; it is excluded from backup. Source paths are resolved by basename within that folder so container relocation does not break projects. The JSON uses Android's `source`, `revision`, `segments` and `start/end/original/text` fields. No automatic cross-device migration is provided.

## Synthetic acceptance

On a host with FFmpeg and libflite create a test clip, or supply a synthetic MP4 with spoken audio:

```sh
mkdir -p .local
ffmpeg -f lavfi -i 'color=0x205070:s=640x360:r=24:d=6' \
  -f lavfi -i 'flite=text=Hello world. This is a short video about a beautiful flower.:voice=slt' \
  -af apad -shortest -c:v libx264 -pix_fmt yuv420p -c:a aac .local/demo.mp4
mkdir -p .local/evidence
bash ios/smoke.sh .local/model.tar.bz2 .local/demo.mp4
node tools/verify-exports.mjs .local/demo.mp4 .local/ios/evidence/result.mp4
cp -R .local/ios/evidence .local/ios/landscape
cp .local/evidence/media-validation.json .local/ios/landscape/

# Repeat with a 90° display transform (recent FFmpeg).
ffmpeg -display_rotation:v:0 90 -i .local/demo.mp4 -c copy .local/portrait.mp4
bash ios/smoke.sh .local/model.tar.bz2 .local/portrait.mp4
node tools/verify-exports.mjs .local/portrait.mp4 .local/ios/evidence/result.mp4
```

For a two-minute multi-segment run, loop the short synthetic input. The optional `--ui` phase runs a simulator-only XCTest target against the app installed by the script. It taps a timestamp, types an edit, exports, opens the AVKit preview, opens and dismisses the system share sheet without sending anything, and cancels and reopens Files to select the fixture. Use the English simulator locale. Never run the UI target against an existing personal simulator.

```sh
ffmpeg -stream_loop 19 -i .local/demo.mp4 -t 120 -vf fps=24 \
  -af 'aresample=async=1:first_pts=0,apad' -c:v libx264 -preset veryfast -threads 2 \
  -pix_fmt yuv420p -c:a aac .local/long.mp4
bash ios/smoke.sh .local/model.tar.bz2 .local/long.mp4 --ui
node tools/verify-exports.mjs .local/long.mp4 .local/ios/evidence/result.mp4
```

`TransferSmoke.swift` injects a private `URLProtocol` only in the simulator smoke build. It uses a 1 MiB synthetic payload with a 256 KiB checkpoint to exercise the actual download delegate, cancellation, retained-prefix resume, disconnect, 503, ignored ranges, inconsistent 206 lengths and offsets, 416 and oversized files. It never contacts GitHub. Setup cancellation, staging cleanup and retry use the real local model archive; an unreadable replacement video must leave the edited project intact. The UI phase has a separate `ui.log`; a successful in-app `stages.log` alone does **not** prove UI automation passed.

The acceptance script creates and deletes its own iPhone 17 / iOS 26.5 simulator, without opening Simulator.app. Only the separate `smoke` build has test hooks. It checks corrupt archive rejection, verified installation, nonempty local recognition, edit persistence after reopening from disk, saved-action invalidation, and full H.264/AAC decoding. It compares decoded pixels to the edited caption’s white glyphs and checks for audible PCM. The fixture should contain speech, be at least one second long and have a dark background. The script retains the synthetic export, editor screenshot, `stages.log` and `build.log` in `.local/ios/evidence`. `tools/verify-exports.mjs` can run separately on a machine with Node and FFmpeg; it strictly decodes both tracks, checks size, duration, geometry and codecs, and writes gain and hash measurements to `.local/evidence/media-validation.json`. It does not test the live download, third-party file providers, sending to actual share recipients, provisioning, memory limits or sustained performance on hardware. Never supply private media or commit generated evidence.
