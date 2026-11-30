# Native screen reference

[DESIGN.md](DESIGN.md) is the canonical specification. This document summarizes the current visual system; it does not supersede the target flow or gap specifications.

The MVP is one native Compose editor: import, transcript and preview, then MP4 export. The UI is English and preserves the spoken language in transcript text. The current app label is **Vlog Subtitles** and the editor header is **Subtitles**; visible Mimosa branding is pending.

Use fixed light Material3: canvas `#F7F8FA`, text `#202C38`, primary `#305C75`, muted text `#64717E`, divider `#DDE2E8`, and preview surround `#E9EDF2`. Use Android sans-serif with system CJK fallback: 24sp header, 18sp transcript label, 17sp manuscript with 28sp line height, 12sp timestamps, and 14sp status. The toolbar is 72dp high.

The empty screen contains one centered import action. With a project, the video sits above a flat scrollable manuscript. The preview uses 42% of window height capped at 390dp, shrinks to 140dp with the keyboard, preserves video aspect ratio, and has 8dp corners. Timestamps seek playback; text edits save directly. The toolbar offers change video and export. Processing shows a short status and progress indicator. Completion offers system open/share actions for the single MP4.

Use generous manuscript spacing and hairline row dividers. Avoid decorative cards, gradients, secondary descriptions, model screens, and technical labels. Use native picker, keyboard, accessibility semantics, and media actions. The same Canvas renderer serves preview and export, with a fixed first-line caption anchor.

Recording, the paused source preview and explicit Start gate, and direct subtitle position and size adjustment are target additions. Preserve the existing visual restraint when implementing them. Use native Android screenshots to review layout, including the keyboard state.
