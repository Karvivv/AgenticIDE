# Change: multi-window

Status: Implemented, awaiting founder review. Requested 2026-12-05: "When open folder option is clicked it should ask whether it should open here or new window. Is multi window option present?" The founder answered three questions, recorded as D12.
Covers: `WSP-5`, `PRF-1.5`

## Why
AgenticIDE had one window, and opening a folder replaced the open project. Reviewers often keep two projects side by side, for example a service and its client.

## What changes
- **Several windows, one project each (WSP-5):** File ▸ New Window (⇧⌘N) and Close Window (⇧⌘W), plus a Window menu listing the open projects.
- **Where to open (WSP-5.1):** opening a folder while a project is open asks "This Window / New Window", with "Don't ask again". File ▸ Ask Where to Open Folders turns the question back on. A folder already open in another window brings that window forward (WSP-5.2). With no project open, the current window is used.
- **Windows come back (WSP-5.3):** every window open at quit reopens at launch, each with its tabs (WSP-1.6). Launching with a path opens just that path.
- **Memory (PRF-1.5):** all windows share one process with a 512 MB heap cap. A window unused for 10 minutes releases its Java analysis, which rebuilds on the next request (about half a second).

## Out of scope
Several windows on the same project; moving tabs between windows; native macOS window tabs.

## Founder approvals
D12 (2026-12-05): ask with "Don't ask again"; reopen every window; free idle windows' intellisense, with the memory budget unchanged.
