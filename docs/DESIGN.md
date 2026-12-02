# Mimosa design

This document is the canonical source of truth for Mimosa. It defines the product contract, the existing visual system, and confirmed gaps. Descriptions marked **current** describe the initial Android MVP; descriptions marked **target** are specifications for future implementation, not claims of shipped behavior. When supporting documents conflict, this document takes precedence.

## Product overview

Mimosa is a local-first Android app for adding subtitles to spoken vlogs. Qwen3-ASR 0.6B performs recognition on the device, and Android Media3 provides playback and video export. The interface is English. Transcript text preserves the original spoken language; an English interface does not imply translation.

The primary result is one MP4 with burned-in subtitles, ready to open or share. Successful exports must be smaller than **100 MB (100,000,000 bytes)**. Preserve source orientation and aspect ratio, scale the short edge to at most **720 pixels** without upscaling, and apply **1.5× audio gain**. Use H.264 video and AAC audio. Preserve the original recording.

Recordings, decoded audio, and transcripts never leave the device. The manifest requests Internet permission only for the optional user-initiated in-app model download: the open-source Qwen3-ASR 0.6B archive from the official Sherpa-ONNX release and GitHub's release-asset CDN. Local model import, recognition, editing, and export do not use Internet; importing or recognizing a recording must never upload it.

### Model setup

Mimosa ships as one APK: `mimosa-0.0.2-arm64-v8a.apk`, about 56 MB, with application ID `dev.nekoium.mimosa`, version code 2, and version name `0.0.2`. No model files are packaged. The recognizer loads verified model files from `filesDir` via `ModelImport`. Updating preserves an existing model directory and saved project; an installation whose previous APK contained its only model copy needs setup after the update, without deleting its project.

The launcher uses transparent `ic_launcher.png` mipmaps at 48, 72, 96, 144 and 192 pixels, rendered directly from `assets/mimosa.svg`. Like Allium, the manifest sets only `android:icon`, with no adaptive icon or separate `roundIcon`; the flower fills about 88% of the canvas rather than an adaptive safe circle. A launcher may still apply its own legacy-icon treatment.

Until the six files listed in [model-manifest.json](model-manifest.json) are present in `filesDir/sherpa-onnx-qwen3-asr-0.6B-int8-2026-03-25/` with exact sizes, show a centered primary pill **Download speech model** with a secondary plain text **Import model from file** action below it. Keep the existing palette and typography, without cards, settings, or extra idle-screen descriptions. A muted `?` button (`#64717E`, 48 dp accessible touch target, labeled **Model file help**) sits beside **Import model from file**. It opens a compact floating help popover explaining the official archive name and approximate 879 MB download size. **Download in browser** closes the popover and opens `ModelImport.DOWNLOAD_URL` via `Intent.ACTION_VIEW`; a missing browser reports `No browser found`. Tapping outside or pressing Back dismisses the popover.

**Download speech model** downloads `ModelImport.DOWNLOAD_URL` directly into `filesDir/speech-model.tar.bz2.part`. Follow HTTP redirects while retaining `Range: bytes=<existing>-` on resumed requests. Append only a valid `206 Partial Content` response whose range and size match the saved prefix; restart cleanly on `200 OK` or an inconsistent range. Keep partial bytes on pause, network failure, or process death. A completed archive can be reused when the server returns `416` with its matching total size. Show **Downloading model…**, percentage and a progress bar, or an indeterminate bar before the size is known, with **Pause**. Tapping the primary button again resumes. Once downloaded, show **Importing model…** with percentage, progress and **Cancel**. Delete the temporary archive immediately after verified installation; discard corrupt archives so retry can download a clean copy.

**Import model from file** opens the system file picker (`*/*`, because file managers rarely map `.tar.bz2` to a MIME type). It uses no Internet and never deletes the user's source archive. Both paths stream-extract into `<model>.import` in `filesDir`, drop the top-level folder, ignore unrelated files, reject absolute, backslash and `..` paths, check the exact size and SHA-256 of all six files, and rename the staging folder into place. Remove extraction staging on success, failure and cancellation. A failed import leaves any existing project intact and shows a concise retry error.

The archive is 878,702,423 bytes and the installed model is 987,015,347 bytes; setup needs about 1.9 GB free before the temporary archive is removed. After setup, transition directly to **Import video**, or the preserved project editor. `tools/install-model.mjs` remains available for debug development.

### Non-goals

- Cloud transcription, cloud uploads, accounts, synchronization, remote LLM calls, or a chat box.
- Translation or automatic rewriting of the speaker's language.
- A general video editor, multi-track production suite, subtitle sidecar workflow, or settings-heavy workspace.
- Manual subtitle timeline adjustment in the current milestone; this is explicitly deferred.
- Background processing guarantees or broad format and device support beyond what is validated.

## UI and visual design principles

Preserve the current native Compose and fixed light Material3 system. Do not introduce dynamic colors or a dark theme as part of gap work.

| Role | Value |
| --- | --- |
| Canvas | `#F7F8FA` |
| Primary text | `#202C38` |
| Primary action | `#305C75` |
| Muted text | `#64717E` |
| Hairline divider | `#DDE2E8` |
| Preview surround | `#E9EDF2` |

Use Android system sans-serif with system CJK fallback. Do not bundle proprietary desktop fonts.

| Text role | Size |
| --- | --- |
| Toolbar header | `24sp` |
| Transcript label | `18sp` |
| Manuscript body | `17sp`, `28sp` line height |
| Timestamps | `12sp` |
| Processing and saved status | `14sp` |

The toolbar is **72dp** high. The manuscript is a flat, generously spaced editable surface, with hairline dividers between transcript rows. Timestamps sit alongside text and seek playback. Avoid decorative cards, gradients, secondary explanations, technical status clutter, and settings bloat. Let the video and manuscript explain the workflow.

The preview occupies **42% of window height**, capped at **390dp**. When the keyboard opens, reduce it to **140dp** to preserve editing room. Preserve aspect ratio and center the video in its preview surround. Video corners are **8dp**. Existing system picker, keyboard, accessibility semantics, and open/share intents remain the interaction foundation.

Preview and export must use equivalent subtitle layout and rendering. Keep the first-line vertical anchor fixed when captions switch between one and two lines; do not vertically recenter each cue.

## Current screen and state inventory

The current application is a single-activity editor. These names describe observable states; they are not a claim that the code already has a formal state machine.

| State | Current behavior |
| --- | --- |
| `Empty` | Toolbar and one central **Import video** action. |
| `Importing` | System picker selection is copied into private app storage; actions are unavailable while busy. |
| `Transcribing` | Local ASR runs with a short status and progress indicator; editing and export are disabled. |
| `Editor` | Video preview, timestamp seeking, editable manuscript, **Change video**, and **Export video**. Text edits save directly. |
| `Keyboard` | Editor with a 140dp preview and native keyboard; transcript remains scrollable. |
| `Exporting` | Media3 produces the MP4 and displays progress; editing is disabled until completion. |
| `Saved` | **Video saved** with system **Open** and **Share** actions; later text edits invalidate the previous export action. |
| `Error` | A concise inline import, recognition, save, or export failure; retain recoverable source and transcript data. |

Current import behavior calls `recognize()` inside `Session.importVideo()` after copying and saving the source. It therefore starts transcription automatically. A **Transcribe** fallback can appear for a project with no segments, but it is not the target confirmation gate. Built-in recording and interactive subtitle style controls do not exist yet. The app label and editor header are **Mimosa**, and exports go to `Movies/Mimosa`. The application ID, namespace, and Kotlin package are `dev.nekoium.mimosa`.

## Target experience flow

```text
Entry (Import or Record)
  -> Import selection OR Record (Built-in Camera)
  -> Source Preview + Explicit Start Gate
  -> Local ASR + Clause-Aware Segmentation
  -> Editor + Preview Style Adjustment (Position & Size)
  -> Export & Open/Share
  -> Future: Timeline Adjuster [Deferred]
```

Both entry routes converge on the same paused source preview. **Start** is the explicit commitment to transcription. Canceling or replacing a pending source must not silently replace an existing editable project. Keep processing states concise, and keep the manuscript directly editable after recognition.

## Confirmed gaps and specifications

### 1. Built-in video recording

**Status: target, unimplemented.** Add a camera route to the entry screen beside import. The full flow is **Record -> Preview/Confirm -> Transcribe -> Edit -> Style Preview -> Export**.

Request camera and microphone permissions only when entering recording. Provide familiar record, stop, retake, confirm, and cancel actions without adding a configuration dashboard. Handle denied permissions and canceled recordings without discarding an existing project.

After recording, show the same paused source preview and explicit **Start** gate used for imported video. Release camera, microphone, and recorder resources before loading the ASR model or performing other heavy processing. Only the confirmed source becomes the active transcription project. The editor and export path remain shared between recording and import.

Acceptance requires recording with audio, previewing, retaking or canceling, starting local recognition, editing, previewing subtitle style, and exporting a valid MP4. Camera lifecycle recovery and permission denial must leave a usable screen.

### 2. Video selection preview and explicit Start

**Status: target, unimplemented.** Remove the automatic `recognize()` call from `Session.importVideo()`. Selecting a video should lead to a paused preview with **Start** and a clear way to choose another source or cancel.

A temporary local copy is allowed when needed for playback. Keep pending-source state separate from the saved editable project until confirmation. Read and validate source metadata for preview without loading Qwen or beginning recognition. Show the chosen recording so the user can verify it before committing processing time.

**Start** commits the pending source and begins local ASR exactly once. Disable duplicate starts while importing or recognizing. Handle invalid media, cancellation, and navigation without losing the previous project. A selected source must never transcribe automatically.

### 3. Subtitle segmentation and timing fix

**Status: confirmed quality gap; implementation remains unchanged in the initial public snapshot.** Subtitle cues can split mid-sentence because ASR chunking, text grouping, wrapping, and timing are coupled in the current Android pipeline.

#### Current root causes

1. **Blind ASR cuts.** `Asr.ranges` looks for the quietest 100ms energy window between 10 and 18 seconds after each chunk start, then cuts near its midpoint. It uses no speech detector, no minimum silence threshold, and no overlap. Even continuous speech must be cut somewhere. Independent recognition loses neighboring context and can fabricate sentence-final `。` at a chunk edge. The recognizer, rather than `Asr.ranges` itself, emits that punctuation.
2. **Range-isolated cue generation.** `Subtitles.cues` uses `segments.flatMap`. Each range gets its own token list, wrapping, flush, and timing budget. End-of-range text is forced into a cue even when the next range continues the same clause. Editing text cannot restore context across this structural boundary.
3. **Greedy two-line fill.** The current wrapper appends words until measured width is exhausted, flushes every two lines, and uses basic punctuation and length thresholds. It has no clause scoring or lookback to choose a better break and no balancing pass across the two lines.
4. **Uniform character timing.** Cue duration is allocated proportionally using Kotlin `String.length` within each ASR range. This measures UTF-16 code units, not actual speech duration, words, pauses, or edited-to-original alignment. Insertions, deletions, Latin text, emoji, and mixed scripts can shift estimated timing.

The desktop `vlog-subtitles` reference pipeline uses **full-clip context, Silero VAD, global monotonic edit-alignment, and balanced two-line wrapping**. This comparison supplies the target algorithmic properties; it does not imply those components are already present on Android. The desktop source is not bundled here.

#### Android fix specification

- Use VAD and real silence evidence when selecting boundaries. Add overlapping recognition context around unavoidable boundaries, and reconcile the overlap to avoid duplicated or dropped words. A quietest window alone is not sufficient evidence of silence.
- Separate ASR windows from display cues. Preserve original recognized text and source-time anchors, assemble a global transcript, and align edited text monotonically against that transcript. Derive cues from the aligned text rather than flushing at every ASR range boundary.
- Prefer whole clauses before filling width. Score punctuation and linguistic boundaries, use lookback to avoid an orphaned continuation, and balance up to two lines. Use `Paint.measureText` for the actual font and style. Protect phrases, numeric units, and Latin words or tokens; define a safe fallback for a token wider than the available frame.
- Keep cue times finite, ordered, inside source duration, and non-overlapping. Handle blank and deleted text, inserted text, repeated phrases, and uncertain alignment without fabricating word-level precision. Preserve user edits and the original transcript.
- Use the same cue layout in preview and export. Add regression fixtures for a clause crossing an ASR boundary, false terminal punctuation, overlap reconciliation, mixed CJK/Latin and units, large edits, and balanced one- and two-line captions.

The runtime currently provides no useful word timestamps. Until an acoustic alignment method is validated, document estimated timing honestly; do not label interpolation as forced alignment.

### 4. Preview-time subtitle position and size adjustment

**Status: target, unimplemented.** Allow direct manipulation in the video preview to move subtitle text and change its size. Keep controls close to the preview and avoid a separate settings screen.

Introduce a persisted normalized `SubtitleStyle` with `x`, `top`, `font`, and `width` ratios. `x` is the horizontal text anchor divided by video-frame width; `top` is the first-line top anchor divided by video-frame height; `font` and `width` are relative to video-frame width. These coordinates describe the video content, not the surrounding letterbox or device screen.

Map touch gestures through the actual displayed video rectangle. Apply the same ratios to the final oriented `VideoExport` Media3 canvas. Resizing the preview, showing the keyboard, changing device orientation, or exporting at another resolution must preserve the intended position and size. Clamp controls to useful, safe bounds and keep the first-line anchor fixed as line count changes.

The existing defaults correspond to approximately `x = 535/1080`, `top = 1450/1920`, `font = 90/1080`, and `width = 740/1080`. Preserve these as the initial style unless a reviewed design change replaces them.

`SubtitleRenderer` currently caches cues by canvas width and is constructed from transcript segments. Style changes must invalidate layout when font or usable width changes; transcript changes must also rebuild the relevant layout. Use all layout inputs as cache keys, or recreate the renderer cleanly. Anchor-only movement may reuse measured line breaks. Any style change invalidates the previous export result and saves with the project.

Validate preview/export parity with portrait, landscape, and rotated media; one- and two-line captions; keyboard transitions; restored projects; and minimum and maximum supported text sizes.

### 5. Mimosa rebranding

**Status: implemented for the app.** The Android application ID, namespace, and package are `dev.nekoium.mimosa`. The app label and editor title are **Mimosa**, the launcher icon is the Pom-pom mark, and exports use `Movies/Mimosa`. Store metadata is not prepared. The initial MVP used the app label **Vlog Subtitles** and the editor title **Subtitles**.

The icon is the gold Pom-pom mark (`#EDAE1C`, `#F6CA4C`, `#B8740B`). Standalone SVGs are in `assets/`: `mimosa.svg` (color), `mimosa-black.svg`, and `mimosa-white.svg`. The launcher uses the transparent PNG mipmaps described above, not an adaptive icon. The editor title keeps 24sp semibold text in the 72dp toolbar.

The application ID changed from `app.vlog.subtitles` to `dev.nekoium.mimosa`. Android treats this as a different app: a phone that has the old package installs both side by side, and the new app starts with no project, no model, and no access to the old app's private files. Old projects stay in the old app. The Qwen3-ASR model (987,015,347 bytes) must be imported again for the new ID (in the app, or with `tools/install-model.mjs` on a debug build), and a source video must be imported again to continue a project. The MVP exported to `Movies/VlogSubtitles`; those files remain in shared storage and are not moved. New exports use `Movies/Mimosa`. The Gradle `rootProject.name` is `Mimosa`.


### 6. Timeline adjustment [Future / Deferred]

**Status: future, explicitly outside the current milestone.** A manual subtitle timeline adjuster may eventually let users move cue boundaries and inspect timing. Do not add timeline tracks, handles, extra editor modes, or timing controls while implementing recording, source confirmation, segmentation quality, style adjustment, or branding.

A later design must address interaction, minimum duration, adjacent cue conflicts, undo, persistence, and preview/export consistency before implementation. This placeholder is not a commitment to a release date.

## Supporting documents

- [Implementation notes](implementation.md): current architecture and development constraints.
- [Native screen](native-screen.md): concise visual reference derived from this document.
- [Model manifest](model-manifest.json): model provenance, file sizes, and SHA-256 hashes.
- [Third-party notices](../THIRD_PARTY_NOTICES.md): dependency and model licensing.
- [Contributing](../CONTRIBUTING.md): setup, installation, and verification.

Public issues should reference this document and state whether they change current behavior or implement a target gap. Never present a target feature as already available.
