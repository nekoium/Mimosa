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
bash ios/smoke.sh .local/model.tar.bz2 .local/demo.mp4
ffprobe -v error -show_entries stream=codec_name,width,height:format=size,duration .local/ios/evidence/result.mp4
ffmpeg -v error -xerror -err_detect explode -i .local/ios/evidence/result.mp4 -f null -
```

The acceptance script creates and deletes its own iPhone 17 / iOS 26.5 simulator, without opening Simulator.app. Only the separate `smoke` build has test hooks. It checks corrupt archive rejection, verified installation, automatic local recognition, an edit, reopening from disk, export and saved-action invalidation. It retains the synthetic export, editor screenshot and build log in `.local/ios/evidence`. It does not test the live download, external file providers, the share sheet, provisioning, memory limits or sustained performance on hardware. Never supply private media or commit generated evidence.
