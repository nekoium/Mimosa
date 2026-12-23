#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/.."
mode=${1:-simulator}
flags=(-O)
case "$mode" in
  simulator|smoke) sdk=iphonesimulator; target=arm64-apple-ios17.0-simulator; slice=ios-arm64_x86_64-simulator ;;
  device) sdk=iphoneos; target=arm64-apple-ios17.0; slice=ios-arm64 ;;
  *) echo 'Usage: bash ios/build.sh [simulator|smoke|device]' >&2; exit 2 ;;
esac
if [[ $mode == smoke ]]; then flags=(-Onone -D SMOKE); fi
base="$PWD/.local/ios"
export CLANG_MODULE_CACHE_PATH="$base/cache" TMPDIR="$base/tmp"
mkdir -p "$base/$mode" "$CLANG_MODULE_CACHE_PATH" "$TMPDIR"
archive="$base/sherpa.tar.bz2"
if [[ ! -f $archive ]]; then
  curl --fail --location --proto '=https' --retry 2 --continue-at - -o "$archive.part" \
    https://github.com/k2-fsa/sherpa-onnx/releases/download/v1.12.34/sherpa-onnx-v1.12.34-ios-no-tts.tar.bz2
  mv "$archive.part" "$archive"
fi
echo "749498b2d44e86515357a8f0a6fdb05f4a73e790d2d3b67691a65c43aa644b89  $archive" | shasum -a 256 -c -
runtime="$base/build-ios-no-tts"
if [[ ! -f $runtime/.complete ]]; then
  tar xjf "$archive" -C "$base"
  touch "$runtime/.complete"
fi
sherpa="$runtime/sherpa-onnx.xcframework/$slice"
ort="$runtime/ios-onnxruntime/onnxruntime.xcframework/$slice"
out="$base/$mode"
app="$out/Mimosa.app"
mkdir -p "$app"
cp ios/Info.plist docs/model-manifest.json THIRD_PARTY_NOTICES.md "$app/"
cp -R docs/licenses "$app/"
if [[ $mode == smoke ]]; then
  plutil -replace CFBundleIdentifier -string dev.nekoium.mimosa.smoke "$app/Info.plist"
fi
for scale in 2 3; do
  sips -z $((60 * scale)) $((60 * scale)) app/src/main/res/mipmap-xxxhdpi/ic_launcher.png \
    --out "$app/Flower@${scale}x.png" >/dev/null
done
sdkroot=$(xcrun --sdk "$sdk" --show-sdk-path)
xcrun --sdk "$sdk" clang -isysroot "$sdkroot" -target "$target" -O2 -I "$runtime/sherpa-onnx.xcframework/Headers" -c ios/Native.c -o "$out/Native.o"
xcrun --sdk "$sdk" swiftc -sdk "$sdkroot" -target "$target" -swift-version 5 -enable-bare-slash-regex \
  -module-cache-path "$CLANG_MODULE_CACHE_PATH" -import-objc-header ios/Native.h "${flags[@]}" \
  ios/*.swift "$out/Native.o" "$sherpa/libsherpa-onnx.a" "$ort/onnxruntime.a" \
  -lc++ -lbz2 -framework Accelerate -framework CoreML -o "$app/Mimosa"
if [[ $mode != device ]]; then codesign --force --sign - "$app"; fi
echo "$app"
