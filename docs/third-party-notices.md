# Third-party notices

The application source is MIT licensed. The following components retain their own licenses; the MIT app license does not relicense model weights or dependencies.

| Component | Version / distribution | License | Source |
| --- | --- | --- | --- |
| Qwen3-ASR 0.6B weights | Sherpa INT8 conversion named `2026-03-25`, downloaded from Sherpa `asr-models` release | Apache 2.0, original Qwen release | https://github.com/QwenLM/Qwen3-ASR |
| Sherpa-ONNX Android AAR | `com.github.k2-fsa:sherpa-onnx:1.12.34`, JitPack | Apache 2.0 | https://github.com/k2-fsa/sherpa-onnx/tree/v1.12.34 |
| ONNX Runtime | Native library inside the pinned Sherpa AAR | MIT | https://github.com/microsoft/onnxruntime |
| Jetpack Compose, AndroidX and Media3 | Pinned in Gradle build files | Apache 2.0 | https://android.googlesource.com/platform/frameworks/support/ and https://github.com/androidx/media |
| Apache Commons Compress | 1.27.1, with transitive Commons IO, Codec and Lang; reads the `.tar.bz2` model archive | Apache 2.0 | https://commons.apache.org/proper/commons-compress/ |
| Kotlin | 2.1.21 | Apache 2.0 | https://github.com/JetBrains/kotlin |
| Guava | Media3 transitive dependency | Apache 2.0 | https://github.com/google/guava |
| Android system fonts | Supplied by Android on the device; no font files redistributed | Platform-provided | Android font fallback |

Qwen conversion provenance is documented in the model archive README: weights from https://modelscope.cn/models/zengshuishui/Qwen3-ASR-onnx/files and exporter https://github.com/Wasser1462/Qwen3-ASR-onnx. The exporter source is not bundled; its repository did not expose a root LICENSE at the checked URL. The original Qwen model and Sherpa licenses were independently retrieved and retained in `docs/licenses`; the model archive README is retained locally with the downloaded model. No claim is made that the export scripts have an additional license grant.

Copies of the Qwen, Sherpa and ONNX Runtime license text are included in APK assets under `licenses/`. Microsoft YaHei is not bundled or copied from Windows. Subtitle screenshots therefore show Android's sans-serif Chinese fallback, not an exact YaHei match.

Build tools and media-validation tools are development dependencies. FFmpeg is not shipped in the app. Models, original recordings, derived audio and test exports are excluded from Git.
