# Third-party notices

Mimosa's own source code is licensed under the [MIT License](LICENSE). The speech runtime (Sherpa-ONNX) and the Qwen3-ASR 0.6B model weights are licensed under the Apache License 2.0. The MIT license does not relicense model weights or dependencies.

## Attribution

- **Qwen3-ASR-0.6B**: © Alibaba Cloud / Qwen Team (QwenLM), Apache License 2.0. https://github.com/QwenLM/Qwen3-ASR
- **Qwen3-ASR-onnx**: ONNX export of Qwen3-ASR by Wasser1462 (zengshuishui), https://github.com/Wasser1462/Qwen3-ASR-onnx and https://modelscope.cn/models/zengshuishui/Qwen3-ASR-onnx. Sherpa-ONNX distributes the INT8 conversion used here (`sherpa-onnx-qwen3-asr-0.6B-int8-2026-03-25`).
- **Sherpa-ONNX**: © k2-fsa authors, Apache License 2.0. https://github.com/k2-fsa/sherpa-onnx

The APK does not bundle model weights. Users choose either an in-app download of the open-source Qwen3-ASR 0.6B archive from the [official Sherpa-ONNX release](https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-qwen3-asr-0.6B-int8-2026-03-25.tar.bz2), or local file import without Internet. Internet permission is used only for that user-initiated model download, including GitHub's release-asset CDN; recordings, audio, and transcripts never leave the device. Installation verifies the size and SHA-256 of six unmodified files: `conv_frontend.onnx`, `encoder.int8.onnx`, `decoder.int8.onnx`, and `tokenizer/{merges.txt,tokenizer_config.json,vocab.json}`. Copies of upstream license texts ship inside the APK under assets `licenses/` and in [docs/licenses](docs/licenses).

## Components

| Component | Version / distribution | License | Source |
| --- | --- | --- | --- |
| Qwen3-ASR 0.6B weights | Sherpa INT8 conversion named `2026-03-25`, downloaded from Sherpa `asr-models` release | Apache 2.0, original Qwen release | https://github.com/QwenLM/Qwen3-ASR |
| Sherpa-ONNX Android AAR | `com.github.k2-fsa:sherpa-onnx:1.12.34`, JitPack | Apache 2.0 | https://github.com/k2-fsa/sherpa-onnx/tree/v1.12.34 |
| Sherpa-ONNX iOS | `sherpa-onnx-v1.12.34-ios-no-tts.tar.bz2`, static XCFramework | Apache 2.0 | https://github.com/k2-fsa/sherpa-onnx/releases/tag/v1.12.34 |
| ONNX Runtime | Native library inside the pinned Sherpa AAR or iOS archive (1.17.1 on iOS) | MIT | https://github.com/microsoft/onnxruntime |
| Jetpack Compose, AndroidX and Media3 | Pinned in Gradle build files | Apache 2.0 | https://android.googlesource.com/platform/frameworks/support/ and https://github.com/androidx/media |
| Apache Commons Compress | 1.27.1, with transitive Commons IO, Codec and Lang; reads the `.tar.bz2` model archive | Apache 2.0 | https://commons.apache.org/proper/commons-compress/ |
| Kotlin | 2.1.21 | Apache 2.0 | https://github.com/JetBrains/kotlin |
| Guava | Media3 transitive dependency | Apache 2.0 | https://github.com/google/guava |
| Android system fonts | Supplied by Android on the device; no font files redistributed | Platform-provided | Android font fallback |

Qwen conversion provenance is documented in the model archive README: weights from https://modelscope.cn/models/zengshuishui/Qwen3-ASR-onnx/files and exporter https://github.com/Wasser1462/Qwen3-ASR-onnx. The exporter source is not bundled; its repository did not expose a root LICENSE at the checked URL. The original Qwen model and Sherpa licenses were independently retrieved and retained in `docs/licenses`; the model archive README is retained locally with the downloaded model. No claim is made that the export scripts have an additional license grant.

Copies of the Qwen, Sherpa and ONNX Runtime license text are included in APK assets and the iOS app bundle under `licenses/`. Neither app bundles weights. Microsoft YaHei is not bundled or copied from Windows. Subtitle screenshots therefore show Android's sans-serif Chinese fallback, not an exact YaHei match.

Build tools and media-validation tools are development dependencies. FFmpeg is not shipped in the app. Models, original recordings, derived audio and test exports are excluded from Git.

## Apache License 2.0

This is the standard license text that applies to Sherpa-ONNX, Qwen3-ASR-0.6B and the other Apache 2.0 components above.

```text
Apache License
                           Version 2.0, January 2004
                        http://www.apache.org/licenses/

   TERMS AND CONDITIONS FOR USE, REPRODUCTION, AND DISTRIBUTION

   1. Definitions.

      "License" shall mean the terms and conditions for use, reproduction,
      and distribution as defined by Sections 1 through 9 of this document.

      "Licensor" shall mean the copyright owner or entity authorized by
      the copyright owner that is granting the License.

      "Legal Entity" shall mean the union of the acting entity and all
      other entities that control, are controlled by, or are under common
      control with that entity. For the purposes of this definition,
      "control" means (i) the power, direct or indirect, to cause the
      direction or management of such entity, whether by contract or
      otherwise, or (ii) ownership of fifty percent (50%) or more of the
      outstanding shares, or (iii) beneficial ownership of such entity.

      "You" (or "Your") shall mean an individual or Legal Entity
      exercising permissions granted by this License.

      "Source" form shall mean the preferred form for making modifications,
      including but not limited to software source code, documentation
      source, and configuration files.

      "Object" form shall mean any form resulting from mechanical
      transformation or translation of a Source form, including but
      not limited to compiled object code, generated documentation,
      and conversions to other media types.

      "Work" shall mean the work of authorship, whether in Source or
      Object form, made available under the License, as indicated by a
      copyright notice that is included in or attached to the work
      (an example is provided in the Appendix below).

      "Derivative Works" shall mean any work, whether in Source or Object
      form, that is based on (or derived from) the Work and for which the
      editorial revisions, annotations, elaborations, or other modifications
      represent, as a whole, an original work of authorship. For the purposes
      of this License, Derivative Works shall not include works that remain
      separable from, or merely link (or bind by name) to the interfaces of,
      the Work and Derivative Works thereof.

      "Contribution" shall mean any work of authorship, including
      the original version of the Work and any modifications or additions
      to that Work or Derivative Works thereof, that is intentionally
      submitted to Licensor for inclusion in the Work by the copyright owner
      or by an individual or Legal Entity authorized to submit on behalf of
      the copyright owner. For the purposes of this definition, "submitted"
      means any form of electronic, verbal, or written communication sent
      to the Licensor or its representatives, including but not limited to
      communication on electronic mailing lists, source code control systems,
      and issue tracking systems that are managed by, or on behalf of, the
      Licensor for the purpose of discussing and improving the Work, but
      excluding communication that is conspicuously marked or otherwise
      designated in writing by the copyright owner as "Not a Contribution."

      "Contributor" shall mean Licensor and any individual or Legal Entity
      on behalf of whom a Contribution has been received by Licensor and
      subsequently incorporated within the Work.

   2. Grant of Copyright License. Subject to the terms and conditions of
      this License, each Contributor hereby grants to You a perpetual,
      worldwide, non-exclusive, no-charge, royalty-free, irrevocable
      copyright license to reproduce, prepare Derivative Works of,
      publicly display, publicly perform, sublicense, and distribute the
      Work and such Derivative Works in Source or Object form.

   3. Grant of Patent License. Subject to the terms and conditions of
      this License, each Contributor hereby grants to You a perpetual,
      worldwide, non-exclusive, no-charge, royalty-free, irrevocable
      (except as stated in this section) patent license to make, have made,
      use, offer to sell, sell, import, and otherwise transfer the Work,
      where such license applies only to those patent claims licensable
      by such Contributor that are necessarily infringed by their
      Contribution(s) alone or by combination of their Contribution(s)
      with the Work to which such Contribution(s) was submitted. If You
      institute patent litigation against any entity (including a
      cross-claim or counterclaim in a lawsuit) alleging that the Work
      or a Contribution incorporated within the Work constitutes direct
      or contributory patent infringement, then any patent licenses
      granted to You under this License for that Work shall terminate
      as of the date such litigation is filed.

   4. Redistribution. You may reproduce and distribute copies of the
      Work or Derivative Works thereof in any medium, with or without
      modifications, and in Source or Object form, provided that You
      meet the following conditions:

      (a) You must give any other recipients of the Work or
          Derivative Works a copy of this License; and

      (b) You must cause any modified files to carry prominent notices
          stating that You changed the files; and

      (c) You must retain, in the Source form of any Derivative Works
          that You distribute, all copyright, patent, trademark, and
          attribution notices from the Source form of the Work,
          excluding those notices that do not pertain to any part of
          the Derivative Works; and

      (d) If the Work includes a "NOTICE" text file as part of its
          distribution, then any Derivative Works that You distribute must
          include a readable copy of the attribution notices contained
          within such NOTICE file, excluding those notices that do not
          pertain to any part of the Derivative Works, in at least one
          of the following places: within a NOTICE text file distributed
          as part of the Derivative Works; within the Source form or
          documentation, if provided along with the Derivative Works; or,
          within a display generated by the Derivative Works, if and
          wherever such third-party notices normally appear. The contents
          of the NOTICE file are for informational purposes only and
          do not modify the License. You may add Your own attribution
          notices within Derivative Works that You distribute, alongside
          or as an addendum to the NOTICE text from the Work, provided
          that such additional attribution notices cannot be construed
          as modifying the License.

      You may add Your own copyright statement to Your modifications and
      may provide additional or different license terms and conditions
      for use, reproduction, or distribution of Your modifications, or
      for any such Derivative Works as a whole, provided Your use,
      reproduction, and distribution of the Work otherwise complies with
      the conditions stated in this License.

   5. Submission of Contributions. Unless You explicitly state otherwise,
      any Contribution intentionally submitted for inclusion in the Work
      by You to the Licensor shall be under the terms and conditions of
      this License, without any additional terms or conditions.
      Notwithstanding the above, nothing herein shall supersede or modify
      the terms of any separate license agreement you may have executed
      with Licensor regarding such Contributions.

   6. Trademarks. This License does not grant permission to use the trade
      names, trademarks, service marks, or product names of the Licensor,
      except as required for reasonable and customary use in describing the
      origin of the Work and reproducing the content of the NOTICE file.

   7. Disclaimer of Warranty. Unless required by applicable law or
      agreed to in writing, Licensor provides the Work (and each
      Contributor provides its Contributions) on an "AS IS" BASIS,
      WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or
      implied, including, without limitation, any warranties or conditions
      of TITLE, NON-INFRINGEMENT, MERCHANTABILITY, or FITNESS FOR A
      PARTICULAR PURPOSE. You are solely responsible for determining the
      appropriateness of using or redistributing the Work and assume any
      risks associated with Your exercise of permissions under this License.

   8. Limitation of Liability. In no event and under no legal theory,
      whether in tort (including negligence), contract, or otherwise,
      unless required by applicable law (such as deliberate and grossly
      negligent acts) or agreed to in writing, shall any Contributor be
      liable to You for damages, including any direct, indirect, special,
      incidental, or consequential damages of any character arising as a
      result of this License or out of the use or inability to use the
      Work (including but not limited to damages for loss of goodwill,
      work stoppage, computer failure or malfunction, or any and all
      other commercial damages or losses), even if such Contributor
      has been advised of the possibility of such damages.

   9. Accepting Warranty or Additional Liability. While redistributing
      the Work or Derivative Works thereof, You may choose to offer,
      and charge a fee for, acceptance of support, warranty, indemnity,
      or other liability obligations and/or rights consistent with this
      License. However, in accepting such obligations, You may act only
      on Your own behalf and on Your sole responsibility, not on behalf
      of any other Contributor, and only if You agree to indemnify,
      defend, and hold each Contributor harmless for any liability
      incurred by, or claims asserted against, such Contributor by reason
      of your accepting any such warranty or additional liability.

   END OF TERMS AND CONDITIONS

   APPENDIX: How to apply the Apache License to your work.

      To apply the Apache License to your work, attach the following
      boilerplate notice, with the fields enclosed by brackets "[]"
      replaced with your own identifying information. (Don't include
      the brackets!)  The text should be enclosed in the appropriate
      comment syntax for the file format. We also recommend that a
      file or class name and description of purpose be included on the
      same "printed page" as the copyright notice for easier
      identification within third-party archives.

   Copyright [yyyy] [name of copyright owner]

   Licensed under the Apache License, Version 2.0 (the "License");
   you may not use this file except in compliance with the License.
   You may obtain a copy of the License at

       http://www.apache.org/licenses/LICENSE-2.0

   Unless required by applicable law or agreed to in writing, software
   distributed under the License is distributed on an "AS IS" BASIS,
   WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
   See the License for the specific language governing permissions and
   limitations under the License.
```
