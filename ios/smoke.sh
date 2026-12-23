#!/bin/bash
# Requires a synthetic spoken MP4 and the official or equivalently repacked model archive.
set -euo pipefail
cd "$(dirname "$0")/.."
[[ -f ${1:?model.tar.bz2} && -f ${2:?synthetic.mp4} ]]
base="$PWD/.local/ios"
mkdir -p "$base/evidence"
: > "$base/evidence/stages.log"
bash ios/build.sh smoke >"$base/evidence/build.log" 2>&1 || { tail -40 "$base/evidence/build.log" >&2; exit 1; }
id=$(xcrun simctl create "Mimosa-smoke-$$" com.apple.CoreSimulator.SimDeviceType.iPhone-17 com.apple.CoreSimulator.SimRuntime.iOS-26-5)
cleanup() {
  if [[ -n ${docs:-} && -f $docs/stages.log ]]; then cp "$docs/stages.log" "$base/evidence/stages.log" || true; fi
  xcrun simctl shutdown "$id" || true
  xcrun simctl delete "$id"
}
trap cleanup EXIT
xcrun simctl boot "$id"
xcrun simctl bootstatus "$id" >/dev/null
bundle=dev.nekoium.mimosa.smoke
xcrun simctl install "$id" "$base/smoke/Mimosa.app"
docs=$(xcrun simctl get_app_container "$id" "$bundle" data)/Documents
mkdir -p "$docs"
cp "$1" "$docs/model.tar.bz2"
cp "$2" "$docs/demo.mp4"
xcrun simctl launch "$id" "$bundle" --synthetic >/dev/null
previous=''
for ((i=0; i<300; i++)); do
  state=$(head -c 160 "$docs/state" 2>/dev/null || true)
  if [[ $state != "$previous" ]]; then echo "$state" | tee -a "$base/evidence/stages.log"; previous="$state"; fi
  case "$state" in
    'PASS frames='*)
      test -s "$docs/result.mp4"
      cp "$docs/result.mp4" "$base/evidence/"
      xcrun simctl io "$id" screenshot "$base/evidence/editor.png"
      if [[ ${3:-} == --ui ]]; then
        xcrun simctl terminate "$id" "$bundle"
        export CLANG_MODULE_CACHE_PATH="$base/cache" TMPDIR="$base/tmp"
        xcodebuild test -project ios/UITests/MimosaUI.xcodeproj -scheme MimosaUI \
          -derivedDataPath "$base/UITests" -destination "platform=iOS Simulator,id=$id" \
          -parallel-testing-enabled NO -jobs 2 -disableAutomaticPackageResolution \
          > "$base/evidence/ui.log" 2>&1 || { tail -40 "$base/evidence/ui.log" >&2; exit 1; }
        grep -q 'Executed 2 tests, with 0 failures' "$base/evidence/ui.log"
      fi
      exit 0 ;;
    FAIL*) exit 1 ;;
  esac
  sleep 2
done
echo "Timed out at stage: ${previous:-launch}" | tee -a "$base/evidence/stages.log" >&2
exit 1
