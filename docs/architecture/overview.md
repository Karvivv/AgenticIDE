# Architecture Overview

Status: **Implemented** · 2026-11-28

## Shape
One Swing process; its only runtime dependency is FlatLaf, for the look (ADR-0001, ADR-0002). Five packages under `src/main/java/ide/`:

| Package | Responsibility | UI-free core (unit-tested) |
|---|---|---|
| `ide.app` | `Main`, main window, menus/shortcuts, quick-open dialog | `LaunchTarget` (argument parsing) |
| `ide.workspace` | Folder model, ignore rules, file tree, quick-open index | `Workspace`, `FileNode`, `FuzzyMatcher` |
| `ide.editor` | Buffers, tabs, syntax view, gutter, find bar, external-change handling | `TextFiles`, `EditorBuffer`, `JavaLexer`, `StarlarkLexer`, `LineStates`, `Finder`, `ExternalChange` |
| `ide.markdown` | Markdown → HTML, preview pane | `MarkdownRenderer`, `Links` |
| `ide.java` | Project model, javac-backed analysis | `JavaProject`, `JavaAnalyzer`, `AnalysisQueue` |
| `ide.review` | Review comments; the Claude Code channel bridge (`agenticide --channel`, its own small JVM) and finding a session | `ReviewComment`, `Json`, `ChannelBridge`, `ClaudeSessions` |

## Speed and memory techniques
- **Painting:** a `PlainView` subclass colours only the visible lines. It lexes one line at a time and keeps a per-line start state (block comments, text blocks), invalidated from the edited line onward. There are no style runs in the document, so a 5 MB file costs about its own text in memory.
- **Lazy everything:** the tree reads a folder only when it is expanded; the quick-open index and Java project scan run once in the background; javac starts only when a `.java` file is opened.
- **Analysis:** one background thread, debounced (400 ms after typing), and the latest request wins. One `StandardJavaFileManager` is reused so jar indexes stay warm. javac runs only up to attribution (`-proc:none -implicit:none`), on the edited file only; other files are read from the source path on demand.
- **Large files:** above 5 MB there's no colouring or analysis; above 1 MB of Markdown, no preview.
- **JVM:** Serial GC, `-Xmx512m`, heap returned to the OS when idle, and an auto-created CDS archive for a fast warm start (`packaging/agenticide`).

## Budget (reference Mac: M1, 8 GB) — PRF-1
| Measure | Budget |
|---|---|
| Launch → window visible (warm) | ≤ 1 s |
| Resident memory, this repo open, one Java file analysed | ≤ 350 MB |
| Open a 5 MB text file | ≤ 500 ms |
| Completion popup after `.` (warm) | ≤ 300 ms |

`make bench` measures the first two; unit tests check the third.

### Measured (2026-11-28, founder Mac while busy: Android emulator running, load average 5–11)
| Measure | Result | Budget |
|---|---|---|
| Warm launch → window, best of 4 | 914 ms (median 1043 ms; empty Swing window on the same Mac: ~440 ms) | ≤ 1 s |
| Resident memory with a Java file analysed | 139–219 MB | ≤ 350 MB |
| First Java analysis after launch | ~1.7–2.1 s from process start | — |
| 5 MB file open | < 500 ms (unit test) | ≤ 500 ms |
| App size | 1.3 MB jar, of which FlatLaf is about 1.05 MB (ADR-0002) | — |

Notes: most of the launch time is the JDK's own AWT and look-and-feel start-up. The CDS archive is written when the app quits normally, so the very first launch after installing is slower (~2–5 s). Re-run `make bench` on an idle machine for a clean number.
