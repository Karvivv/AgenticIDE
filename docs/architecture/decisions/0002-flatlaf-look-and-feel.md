# ADR-0002: FlatLaf for the look and feel

Status: Accepted · 2026-12-05 (founder tried it in the app: "This is good"; amends ADR-0001's "no runtime dependencies"; D13)

## Context
After D8 the editor, sidebar and tabs were hand-styled, but everything else (right-click menus, dialogs, text fields, buttons, tooltips) still came from Java's Aqua look, which looks dated and stays light in Dark mode. Restyling each Swing component by hand costs code and still falls short of a modern look.

## Decision
- Use FlatLaf 3.8 (`com.formdev:flatlaf`, Apache-2.0, one 1.05 MB jar, no transitive dependencies) with its macOS light and dark themes, picked by the palette that follows the macOS appearance (D8). The editor keeps its own palette; FlatLaf's accent, tree, tab and scroll bar settings are tuned to match (`Styles.lookAndFeel`).
- It is pinned by SHA-256 in `MODULE.bazel` and merged into the app jar. The plain-text installer (D6) carries it as base64 with the same checksum, so installing stays offline.
- If FlatLaf fails to start, the app falls back to the previous Aqua styling.
- FlatLaf's macOS native library is switched off (`flatlaf.useNativeLibrary=false`): it is extracted and loaded on every launch (about 0.2 s), and only serves features the app doesn't use.

## Consequences
- Menus, dialogs, fields and buttons match the theme in both light and dark; less hand-made painting to maintain.
- The app jar grows by about 1 MB (FlatLaf includes small native helpers for Windows and Linux that the Mac doesn't use), and the plain-text installer by about 1.4 MB.
- Startup: in alternating runs under the same heavy load, the window opened about 0.25 s later than without FlatLaf (median 1.24 s vs 0.99 s); FlatLaf's own setup costs nothing measurable, the time goes to building the window's components. Memory is unchanged (about 180–245 MB). `make bench` keeps checking PRF-1.2 and PRF-1.4.
- FlatLaf's licence is kept in the jar (`META-INF/LICENSE`), and the app bundle carries `THIRD-PARTY-NOTICES.txt`.
