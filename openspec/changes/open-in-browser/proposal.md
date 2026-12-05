# Change: open-in-browser

Status: Implemented, awaiting founder review. Founder, 2026-12-05: "go ahead and support open in browser".
Covers: `WSP-6`

## Why
Agents often write HTML pages (reports, mock-ups, docs). Reading their source is not enough to review them; you need to see them rendered. An embedded browser would add 100–400 MB and a new dependency, which goes against "superfast, few resources". The browser already on the Mac renders them better, for no extra memory in AgenticIDE.

## What changes
- **Open in Browser** (⌥⌘B) for `.html`, `.htm` and `.xhtml` files: in the File menu, in the editor's right-click menu, and in the file tree's right-click menu.
- The file opens in the browser macOS uses for web pages, as if double-clicked in Finder. The browser shows the file as saved on disk; with unsaved edits the status bar says so, and nothing is saved automatically.
- After the agent changes the page, reload it in the browser.

## Out of scope
A browser or HTML preview inside AgenticIDE; live reload; choosing a browser other than the macOS default; colouring HTML source.
