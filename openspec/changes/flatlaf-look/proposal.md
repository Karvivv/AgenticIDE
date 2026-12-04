# Change: flatlaf-look

Status: Implemented, awaiting founder review. Founder: "Okay first implement multi window and then try FlatLaf" (2026-12-05); after trying it in the app: "This is good and go ahead". Recorded as D13 and ADR-0002.
Covers: `EDT-7.4`

## Why
The editor, sidebar and tabs were hand-styled (D8), but menus, dialogs, text fields, buttons and tooltips still came from Java's Aqua look: dated, and light even in Dark mode.

## What changes
- FlatLaf 3.8's macOS light or dark theme, chosen by the palette that follows macOS (D8), tuned to the palette's accent, sidebar, tab and selection colours. The editor keeps its own colours. If FlatLaf can't start, the app falls back to the previous styling.
- The hand-made tab, tree, scroll bar and divider painting steps aside under FlatLaf.
- Packaging: FlatLaf pinned by SHA-256 in `MODULE.bazel` and merged into the app jar. The plain-text installer carries it as base64 with the same checksum (offline install). `THIRD-PARTY-NOTICES.txt` goes in the app bundle.

## Out of scope
FlatLaf's extra theme packs; a unified macOS title bar (full window content).
