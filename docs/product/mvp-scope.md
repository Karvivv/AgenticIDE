# MVP Scope

Status: **Implemented, awaiting founder review** · 2026-11-28 · source: `mvp.txt`

> "In AI world people neither code nor debug. They only review. For review all we need is viewing/editing/intellisense."
> The only criteria: **superfast and less resources.**

Feature IDs are stable and match the OpenSpec requirement IDs.

## Capability areas (stable prefixes)
| Prefix | Capability | Spec |
|---|---|---|
| `WSP` | Workspace: open a folder, file tree, quick open | `workspace` |
| `EDT` | Editor: view, edit, save, colouring, find | `editor` |
| `MDV` | Markdown preview (D1) | `markdown` |
| `JIN` | Java intellisense (D2, D3) | `java-intellisense` |
| `PRF` | Performance and resource budget | `performance` |
| `PLT` | Platform: Bazel build, tests, macOS package (D6) | `platform` |

## MVP (one phase)
"Source" says where each item comes from: **mvp.txt** (asked for by the founder) or **agent** (proposed as the minimum for viewing code; founder to confirm, Q1).

| ID | Feature | Priority | Source |
|---|---|---|---|
| `WSP-1` | Open a folder (or a file) and browse it in a lazy file tree | Must | mvp.txt (view) |
| `WSP-2` | Quick open a file by fuzzy name (⌘P) | Should | agent |
| `WSP-3` | Tree picks up files added or removed on disk when the window regains focus | Should | agent (AI agents write files while you review) |
| `EDT-1` | Open any text file in a tab; binary files are refused | Must | mvp.txt (view) |
| `EDT-2` | Edit, undo/redo, save (keeps encoding and line endings) | Must | mvp.txt (editing) |
| `EDT-3` | Syntax colouring for Java and Bazel/Starlark files | Must | mvp.txt (view), D2 |
| `EDT-4` | Find in file (⌘F) and go to line (⌘L) | Should | agent |
| `EDT-5` | Files changed on disk reload (or ask, if you have unsaved edits) | Should | agent |
| `MDV-1` | Markdown preview beside the source, for every project | Must | mvp.txt (D1) |
| `JIN-1` | Java project model from files on disk (source roots, jars) | Must | mvp.txt (intellisense) |
| `JIN-2` | Code completion | Must | mvp.txt |
| `JIN-3` | Go to definition (⌘-click, F12) | Must | mvp.txt |
| `JIN-4` | Problems: errors underlined with messages | Must | mvp.txt |
| `PRF-1` | Resource budget: fast start, small heap, nothing blocks typing | Must | mvp.txt |
| `PLT-1` | Bazel build and test with scenario traceability | Must | mvp.txt (Bazel) |
| `PLT-2` | macOS package that other Mac users can install | Must | founder, 2026-11-28 (D6) |

## After MVP feedback (change `reviewer-ergonomics`, 2026-12-03)
| ID | Feature | Priority | Source |
|---|---|---|---|
| `JIN-3` (changed) | Go to definition opens JDK/library source read-only, or an outline | Must | founder (D7) |
| `JIN-5` | Find usages of a Java symbol, project-wide | Must | founder (D9) |
| `EDT-6` | Editor right-click menu: copy path / relative path / `path:line` reference, definition, usages, reveal | Must | founder (D9) |
| `EDT-3.5` | Colour types, methods and constants too | Must | founder (D8) |
| `EDT-7` | Modern colourful theme, light or dark following macOS; SF fonts; line spacing | Must | founder (D8) |
| `WSP-1.5..1.7` | Native folder picker, recent folders, reopen the last session | Must | founder (D11) |
| `EDT-8` | Back and Forward through jumps (⌘[ ⌘], mouse buttons) | Must | founder (D15) |
| `WSP-5` | Multiple windows: ask This/New Window, reopen all windows at launch | Must | founder (D12) |
| `PRF-1.5` | Idle windows release their Java analysis | Must | founder (D12) |
| `PLT-3` | Named AgenticIDE, with its own app icon | Must | founder (D10) |
| `WSP-4` | File tree right-click menu: copy path / relative path, reveal in Finder | Must | founder (D9) |
| `REV-1` | Comment for Agent: selection + comment, copied as reference, quoted lines and text (⇧⌘M) | Must | founder (D17) |
| `REV-2` | Send the comment straight into a running Claude Code session (channel, research preview) | Must | founder (D17) |
| `WSP-6` | Open HTML pages in the Mac's browser (⌥⌘B, right-click) | Must | founder (D16) |
| `JIN-6` | Library jars for Maven, Gradle and Bazel projects: guessed from the build tool's cache by import, or exact from a classpath file the user's build writes (Code ▸ Exact Java Classpath…) | Must | founder (D19) |

## Explicitly out (D5)
Running, debugging, building, test runners, terminals, version-control UI, refactoring, plugins, intellisense for non-Java languages (D2), network access.

**Measure:** time from launch to window, resident memory with a project open, completion latency (`make bench`, budget in `docs/architecture/overview.md`).
