<p align="center">
  <img src="docs/images/icon.png" width="128" alt="AgenticIDE icon">
</p>

<h1 align="center">AgenticIDE</h1>

<p align="center">
  <b>A fast, lightweight macOS IDE for reviewing the code your AI agents write.</b><br>
  View, edit, Java intellisense and Markdown preview. Nothing else.
</p>

<p align="center">
  <img src="docs/images/light.png" width="860" alt="AgenticIDE in light mode: a Java file with Find Usages results">
</p>

## Why
When agents write the code, your job is to read it. Full IDEs spend seconds and gigabytes on running,
debugging and indexing that a reviewer never uses. AgenticIDE does only what review needs, and opens its
window in under a second on a warm start.

- **Exact Java intellisense** from the JDK's own compiler: completion, go to definition (including into
  JDK and library sources), find usages and problems.
- **Nothing runs.** It never builds, runs or debugs your project, never starts its build tools, and makes
  no network calls. The classpath comes only from files already on disk: Maven's and Gradle's caches, Bazel's
  external folder, or a classpath file your build writes when you ask it to.
- **Small.** One process, about 250 MB with a Java project open; one runtime dependency (FlatLaf, for the look).

## Features
| | |
|---|---|
| **View** | File tree, tabs, quick open (⌘P), find (⌘F), go to line (⌘L), Back and Forward through your jumps (⌘[ ⌘] or the mouse's side buttons) |
| **Edit** | Undo/redo; saving keeps encoding and line endings; files an agent changes on disk reload |
| **Java** | Completion (`.` or ⌃Space), go to definition (⌘-click, F12; JDK and library classes open read-only), find usages (⌥F7), problems underlined. Library jars for Maven, Gradle and Bazel projects are found in their caches by import; Code ▸ Exact Java Classpath… gives the one command that writes the exact list |
| **Markdown** | Live preview beside the source (⇧⌘V cycles split / preview / source), for any project |
| **Right-click** | Copy Path (⇧⌘C), Copy Relative Path, Copy Reference `path:line` (⌥⇧⌘C) to paste into Claude Code or any agent, Find Usages, Select in Tree, Reveal in Finder, and Open in Browser (⌥⌘B) for HTML pages an agent wrote |
| **Windows** | One project per window (⇧⌘N); asks This/New Window when you open a folder; every window and its tabs come back at launch |
| **Review comments** | Select lines, Comment for Agent… (⇧⌘M), write what's wrong, then **Copy** (reference, quoted lines and your comment) or **Send to Claude** straight into a running Claude Code session |
| **Look** | Follows macOS Light/Dark; colourful syntax; SF fonts |

<p align="center">
  <img src="docs/images/dark-markdown.png" width="860" alt="AgenticIDE in dark mode with the Markdown preview">
</p>

## Install
You need macOS 12 or later and a **JDK 21 or newer** (a full JDK, since intellisense uses its compiler):
`brew install openjdk@21`.

Build it from source with Bazel (`brew install bazelisk`), then install:

```bash
git clone https://github.com/Karvivv/agenticide.git && cd agenticide
make dist                  # builds dist/AgenticIDE.jar, dist/install.sh and dist/agenticide-install.txt
bash dist/install.sh       # creates ~/Applications/AgenticIDE.app and the `agenticide` command
```

`dist/agenticide-install.txt` is a single plain-text installer that carries the sources and compiles them
with the user's own JDK (no Bazel needed). It is handy for sharing the app with someone else.

Open **AgenticIDE** from Spotlight or `~/Applications`, or from a terminal:

```bash
agenticide /path/to/project   # a folder or a file
agenticide                    # reopens your last projects
```

Uninstall: delete `~/Applications/AgenticIDE.app`, `~/.local/bin/agenticide` and `~/Library/Caches/AgenticIDE`.

### Send review comments to Claude Code
**Send to Claude** uses a [Claude Code channel](https://code.claude.com/docs/en/channels) (a research preview).
Set it up once (Help ▸ Connect Claude Code… in the app has these with copy buttons):

```bash
claude mcp add --scope user agenticide -- ~/.local/bin/agenticide --channel
claude --dangerously-load-development-channels server:agenticide   # in your project folder
```

Claude Code starts `agenticide --channel`, a small bridge, for that session. AgenticIDE hands it your comments
over a local socket only your user can open, and Claude gets each one as a message. Channels need a claude.ai
login or a Console API key. Without a session, **Copy** works with any agent.

## Develop
```bash
make run          # open the IDE on this repo (make run DIR=/path/to/project)
make test         # bazel test //... + scenario traceability
make test-install # install into a temp folder and launch it
make bench        # startup time and memory against the budget
```

Work here is spec-driven: every behaviour is a requirement with scenarios in [`openspec/`](openspec/), and
every scenario has a test named after its ID. Start with [`CONTRIBUTING.md`](CONTRIBUTING.md) and
[`AGENTS.md`](AGENTS.md). The architecture and performance budget are in
[`docs/architecture/`](docs/architecture/), and product decisions in [`docs/open-questions.md`](docs/open-questions.md).

## Status
Version 0.1.0, macOS only, early. Java is the only language with intellisense; other files get viewing,
editing and syntax colouring for Bazel/Starlark.

## License
[Apache License 2.0](LICENSE). Third-party notices: [`NOTICE`](NOTICE).
