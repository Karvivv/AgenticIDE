# Change: mvp-review-ide

Status: Implemented, awaiting founder review (founder: "implement mvp.txt in spec based format", 2026-11-28)
Covers: `WSP-1..3`, `EDT-1..5`, `MDV-1`, `JIN-1..4`, `PRF-1`, `PLT-1..2`

## Why
People who work with AI agents mostly review code: they read it, make small edits, and need intellisense to follow types and definitions. Full IDEs spend seconds and gigabytes on running, debugging and indexing that a reviewer never uses. mvp.txt asks for an IDE that does only viewing, editing, intellisense and Markdown viewing, and does them superfast with few resources.

## What changes
- A Swing desktop app (`ide.Main`), built with Bazel, with no runtime dependencies (ADR-0001).
- Workspace: open a folder, lazy file tree, quick open, refresh on focus.
- Editor: tabs, editing with undo and save that keeps encoding and line endings, Java/Starlark colouring, find, go to line, reload on external change.
- Markdown: a side-by-side preview for every project (D1). It renders no raw HTML and loads no remote images.
- Java intellisense (D2, D3): source roots and jars found on disk; completion, go to definition and problems, via the JDK's javac API on a background thread.
- Performance budget and `make bench` (PRF-1).
- `make dist` builds a jar and an install script for other Mac users, shared as a Claude artifact (D6).

## Out of scope
Running, debugging, building or testing the opened project; terminals; VCS UI; refactoring; plugins; non-Java intellisense (D2); network access (D5); signed/notarised app bundle (Q3).

## Founder approvals
- Agent-proposed viewing aids WSP-2, WSP-3, EDT-4, EDT-5 (Q1).
- Test-only dependency: JUnit console jar 6.1.3 from Maven Central (pinned SHA-256). No runtime dependencies.
- Distribution via Claude artifact (D6; requested 2026-11-28).
