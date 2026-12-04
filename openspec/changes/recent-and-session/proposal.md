# Change: recent-and-session

Status: Implemented, awaiting founder review. Scope requested by the founder on 2026-12-05: "why is the open folder 1990 style? Also can we have recently opened? And open always the last opened one by default when we open the app?"
Covers: `WSP-1.5`, `WSP-1.6`, `WSP-1.7`

## Why
- File ▸ Open Folder used Swing's own file chooser, which looks decades old next to macOS.
- There was no list of recently opened projects.
- The app already reopened the last folder from Finder, Spotlight or the Dock. But `agenticide` with no argument opened the terminal's current folder, and the open files were never restored.

## What changes
- **Native folder picker (WSP-1.7):** Open Folder uses the macOS panel (`java.awt.FileDialog` in folder mode).
- **Recent folders (WSP-1.5):** File ▸ Open Recent and the welcome screen list the last 10 folders, newest first. Folders that no longer exist are hidden, and Clear Recently Opened empties the list.
- **Reopen the last session (WSP-1.6):** each folder remembers its open tabs, the selected tab and the caret in each. They come back when the folder opens again, including at launch. Files that were deleted are skipped. `agenticide` with no argument reopens the last folder; `agenticide .` opens the current one.

## Out of scope
Recent single files; unsaved edits across restarts (only saved files reopen); the Dock's own recent-items menu.

## Founder approvals
Requested in session (2026-12-05). The agent chose: 10 folders, sessions restored per folder, the CLI default changed to the last folder. Recorded as D11.
