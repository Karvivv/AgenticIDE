# Change: navigation-history

Status: Implemented, awaiting founder review. Founder, 2026-12-05: "can you also implement go back and go forward for easier navigation?"
Covers: `EDT-8`

## Why
Reviewing means jumping around: into a definition, through usages, into the JDK, and back. There was no way back except finding the place again.

## What changes
- Each window remembers the places you jumped from: go to definition (⌘-click, F12), a Find Usages result, quick open, the file tree, Open Recent, Finder and go to line.
- **Go ▸ Back** (⌘[) and **Go ▸ Forward** (⌘]), plus the mouse's back and forward buttons. A new jump after going back clears Forward, as in a browser.
- Places in deleted files are skipped. History is per window and per project, holds 100 places, and isn't saved across restarts. Restoring a session is not a jump.

## Out of scope
Trackpad swipe gestures (Swing doesn't receive them); a list of recent places.
