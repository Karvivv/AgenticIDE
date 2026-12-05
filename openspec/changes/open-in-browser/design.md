# Design: open-in-browser

## Decisions
- **Hand the file to macOS, don't embed a browser.** `Desktop.browse(file URI)` asks Launch Services to open the page with the app registered for web pages, normally the default browser. AgenticIDE starts no process of its own, loads nothing and keeps its memory unchanged (PRF budget untouched). Alternatives rejected: Swing's `JEditorPane` (HTML 3.2 only, agent pages render broken), JavaFX WebView (+100–200 MB, new dependency), JCEF (+200–400 MB), WKWebView through native glue (native code in a pure-Java app).
- **D5 holds for the app.** A page's scripts and any files it loads run in the user's browser, under the browser's own sandbox, not in AgenticIDE (D16). No warning is shown.
- **Saved version only.** The browser reads the file from disk. Saving on the user's behalf would change a file they are reviewing, so instead the status bar notes "as last saved" when the tab has unsaved edits.
- **Off the UI thread.** The Launch Services call runs on a virtual thread; the status message comes back on the EDT.
- **Logic in `ide.workspace.WebPages`** (UI-free, tested headless): which files qualify, the file URI, and the status text.

## Shortcut
⌥⌘B: "B" for browser, next to ⌘B (go to definition, alt) without clashing. No other menu uses it.
