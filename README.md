# AgenticIDE

A desktop IDE for **reviewing** code: view, edit, Java intellisense and Markdown preview. Nothing else, so it starts in under a second and stays under ~200 MB (`mvp.txt`, `docs/product/mvp-scope.md`).

| | |
|---|---|
| **View** | file tree, tabs, quick open (⌘P), find (⌘F), go to line (⌘L) |
| **Edit** | undo/redo, save keeping encoding and line endings, reload when an agent changes a file |
| **Java** | completion (`.` or ⌃Space), go to definition (⌘-click, F12; JDK and library classes open read-only), find usages (⌥F7), problems underlined |
| **Look** | follows macOS Light/Dark; colourful syntax (types, methods, constants); SF fonts |
| **Windows** | one project per window (⇧⌘N); asks This/New Window when opening a folder; all windows come back at launch |
| **Right-click** | Copy Path (⇧⌘C), Copy Relative Path, Copy Reference `path:line` (⌥⇧⌘C) to paste into Claude Code, Find Usages, Select in Tree, Reveal in Finder |
| **Markdown** | live preview beside the source (⇧⌘V cycles split / preview / source), for any project |

It never runs, builds or debugs anything, and it makes no network calls (D5).

## Install on a Mac (other users)
1. Install a JDK 21 or newer if you don't have one: `brew install openjdk@21`
2. Get the installer from the AgenticIDE install page (a Claude artifact) and run `bash ~/Downloads/agenticide-install.txt`. It compiles the sources with your JDK and installs the app. Or, with the files from `make dist`: put `AgenticIDE.jar` and `install.sh` in one folder and run `bash install.sh`
3. Open **AgenticIDE** from `~/Applications`, or from a terminal: `agenticide /path/to/project` (`agenticide` alone reopens the last folder)

## Develop
Prerequisites: a JDK 21+ and Bazel (`brew install bazelisk`).

```bash
make run          # open the IDE on this repo (make run DIR=/path/to/project)
make test         # bazel test //... + scenario traceability
make dist         # dist/AgenticIDE.jar + dist/install.sh
make test-install # install into a temp folder and launch it
make bench        # startup time and memory against the PRF-1 budget
```

How work is done here: `AGENTS.md` (spec-driven, OpenSpec). Specs: `openspec/`.
