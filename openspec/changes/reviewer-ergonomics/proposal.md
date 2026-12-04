# Change: reviewer-ergonomics

Status: Implemented, awaiting founder review. Scope approved in session (2026-12-03): answers to three questions, recorded as D7–D9
Covers: `JIN-3` (modified), `JIN-5`, `EDT-3.5`, `EDT-6`, `EDT-7`, `WSP-4`, `PLT-3`

## Why
Founder feedback after trying the MVP (2026-12-03):
- "All the Java native class files were unable to open": ⌘-click/F12 on a JDK or library type (e.g. `String`) only printed "no source on disk".
- "Right click should give basic usage … copy path, so that they can paste to Claude Code, find usages of the function."
- "Colors are too bad. Felt like 1990 UI."

## What changes
- **Library sources (D7):** go to definition on a JDK or jar symbol opens its source **read-only**: from the running JDK's `lib/src.zip`, or a `-sources.jar`/`-src.jar` beside the jar. Without any source it opens a read-only **outline** (signatures only) built from the compiled class with javac's own model. Changes JIN-3.3.
- **Find Usages (JIN-5, D9):** project-wide, exact (javac-attributed) usages of the symbol at the caret, listed in a bottom panel; click to open.
- **Context menus (D9):**
  - Editor (EDT-6): Cut/Copy/Paste, Copy Path, Copy Relative Path, Copy Reference (`path:line` or `path:first-last`), Go to Definition, Find Usages, Select in Tree, Reveal in Finder.
  - File tree (WSP-4): Copy Path, Copy Relative Path, Reveal in Finder.
- **Modern theme following macOS (D8, EDT-3.5, EDT-7):** vivid light (GitHub Light colours) and vivid dark (One Dark colours) palettes, chosen by the macOS appearance at launch. Types, methods and constants are coloured too. The UI uses SF instead of Aqua's default Lucida Grande, and code uses SF Mono with more line spacing. Window chrome, menus and dialogs stay native macOS.

- **Name and icon (D10, PLT-3):** the app is renamed AgenticIDE (was the working name ReviewIDE) and gets an icon: a violet-to-magenta rounded square with white code brackets and a golden "agent" sparkle. It is drawn in code (`ide.app.AppIcon`), and the installer packs it into `AgenticIDE.icns` with macOS's `iconutil`.

## Out of scope
Tab context menu (not chosen); switching theme while running (it follows macOS at launch); opening `.class` files from the tree; rename/delete/new file; refactoring (D5).

## Founder approvals
- D7, D8, D9 (`docs/open-questions.md`).
- Writes a small app cache under `~/Library/Caches/AgenticIDE/library-sources` (only files the user navigates to). No new dependencies, no network, nothing run (D5 holds).
