# Change: fix-dock-icon

Status: Implemented, awaiting founder review. Founder, 2026-12-05: "First few seconds whenever it is opened, it is opened with older icon and then refreshing to newer icon".
Covers: `PLT-3.3`

## Why
The app's launcher is a shell script that starts `java`. Until the window was on screen, the Dock showed Java's generic icon; then `Main.dockIcon()` set the AgenticIDE icon, so the icon visibly switched after a few seconds.

## What changes
- The launcher passes `-Xdock:icon=…/AgenticIDE.icns` (and `-Dagenticide.bundled=true`), so the JVM shows the app icon from its first moment.
- `Main.dockIcon()` only sets the icon when not running from the app bundle (`make run`), so the installed app's icon never changes after launch.
