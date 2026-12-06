# Open Questions for the Founder

Answers are recorded here, or in the relevant ADR/spec, and then removed from the open list. The agent will not guess these.

## Decided (2026-11-28)
- **D1: "md5 viewing" in mvp.txt means Markdown preview**, not MD5 checksums. It works for every project, Java or not.
- **D2: Intellisense is for Java only.** Bazel files (`BUILD`, `*.bzl`, `MODULE.bazel`) get syntax colouring only. Other projects get viewing, editing and Markdown preview without intellisense.
- **D3: Java intellisense uses the javac API that ships with the JDK** (exact types, no extra dependencies, ~100–300 MB). It was chosen over Eclipse JDT LS (500 MB–1 GB+) and a names-only index (guesswork). As a result the IDE needs a JDK 21+, not just a JRE.
- **D4: The UI toolkit is Swing** (ships with the JDK, fastest start, lowest memory), chosen over JavaFX and SWT.
- **D5 (from mvp.txt): Nothing is run.** No run, debug, build, test runner or terminal. The IDE never starts the opened project's build tools (not even `bazel query`) and makes no network calls. The Java classpath is built only from files already on disk. *Consequence:* on a project whose dependencies were never downloaded, unresolved names are shown as "unresolved" hints, not as errors (JIN-4.2).
- **D6: Share it with other macOS users as a Claude artifact** (an install page shared as a Claude artifact, private until shared). Artifacts can't serve jars or zips, so the page hands out `agenticide-install.txt` (the published page still serves the older `reviewide-install.txt` until it is republished): a plain-text shell script holding the Java sources that compiles them with the user's JDK 21+ and installs `~/Applications/AgenticIDE.app`. `make dist` also builds the jar + `install.sh` for direct sharing. *Agent note:* bundling a JDK would exceed the artifact size limit.

## Decided (2026-12-03, change `reviewer-ergonomics`)
- **D7: Go to definition on JDK and library classes opens their source read-only.** It uses the JDK's own `lib/src.zip`, or a `-sources.jar`/`-src.jar` beside a jar. Without source it shows an outline of signatures built from the compiled class. Files are cached under `~/Library/Caches/AgenticIDE/library-sources`. `.class` files in the tree stay refused as binary (not asked for).
- **D8: Modern, colourful theme that follows macOS Light/Dark** (revised 2026-12-04 after "feels very old, not colourful"). Vivid light (GitHub Light colours) and vivid dark (One Dark colours) palettes, chosen at launch by the macOS appearance. Types, methods and constants are coloured too. SF system font replaces Aqua's Lucida Grande; code in SF Mono with more line spacing. Window chrome, menus and dialogs stay native.
- **D9: Right-click menus.** Editor: copy path / relative path / `path:line` reference (for pasting into Claude Code), go to definition, find usages, select in tree, reveal in Finder. Tree: copy path / relative path, reveal in Finder. No tab menu; no rename/delete/new file.

## Decided (2026-12-04)
- **D10: The product is called AgenticIDE** (was the working name ReviewIDE, Q2). App `~/Applications/AgenticIDE.app`, command `agenticide`, cache `~/Library/Caches/AgenticIDE`. It has its own icon, drawn in code (`ide.app.AppIcon`), so no image file is shipped and the plain-text installer can still build it. The old `ReviewIDE.app` is not removed automatically.

## Decided (2026-12-05, change `recent-and-session`)
- **D11: Reopen where you left off.** Open Folder uses the native macOS folder panel. File ▸ Open Recent and the welcome screen list the last 10 folders. Each folder remembers its open tabs, the selected tab and the carets, and they come back when it reopens. `agenticide` with no argument reopens the last folder; `agenticide .` opens the current one. Unsaved edits are not kept across restarts.

## Decided (2026-12-05, change `multi-window`)
- **D12: Multiple windows, one project each.** Opening a folder while a project is open asks "This Window / New Window", with "Don't ask again" (File ▸ Ask Where to Open Folders turns it back on). A folder already open is brought forward. Every window open at quit comes back at launch. All windows share one process with a 512 MB heap cap, and a window unused for 10 minutes releases its Java analysis (it rebuilds on demand), so the memory budget stays at ≤ 350 MB for one project.

## Decided (2026-12-05, change `flatlaf-look`)
- **D13: Use FlatLaf for the look** (ADR-0002), after a trial in the app ("This is good"). It is the app's only runtime dependency (1.05 MB, Apache-2.0), pinned by checksum and carried inside the plain-text installer so installing stays offline. It costs about 0.25 s at startup under heavy load; menus, dialogs and fields now follow the light/dark theme.

## Decided (2026-12-05, publishing)
- **D14: Publish the repo on GitHub, public, under a new organisation, with the Apache License 2.0** (the same licence as FlatLaf). README, NOTICE (third-party credits), CONTRIBUTING and SECURITY added. No CI for now; tests run locally with `make test`. Before the first push, the private install-page link was scrubbed from history.

## Decided (2026-12-05, change `navigation-history`)
- **D15: Back and Forward like a browser.** Founder: "implement go back and go forward for easier navigation". Go ▸ Back (⌘[) and Forward (⌘]), as in Xcode, Safari and IntelliJ on macOS, plus the mouse's back/forward buttons. Every jump (definition, usages, quick open, tree, go to line) remembers where it left, per window, up to 100 places, not saved across restarts.

## Decided (2026-12-05, change `open-in-browser`)
- **D16: Open HTML pages in the Mac's browser, not inside AgenticIDE.** Founder: "go ahead and support open in browser", after weighing an embedded browser (+100–400 MB, a new dependency) against handing the file to the browser (no extra memory). File ▸ Open in Browser (⌥⌘B) and the right-click menus open `.html`, `.htm` and `.xhtml` files with the browser macOS uses for web pages. The page's scripts and anything it loads run in that browser, not in AgenticIDE, which still runs nothing and makes no network calls (D5 holds for the app); no warning is shown. The browser shows the saved file; AgenticIDE never saves on its behalf.

## Decided (2026-12-05, change `review-comments`)
- **D17: Review comments for agents, copied or sent straight into Claude Code.** Founder: "if I dont like the code while viewing the diff" … "Go ahead and implement option1 and option3 both", then "Comments first, diff next". Comment for Agent… (⇧⌘M) turns a selection plus what the reviewer writes into one text (reference, quoted lines, comment) to **Copy**, or to **Send to Claude** through a Claude Code channel (research preview) served by `agenticide --channel`. Claude Code starts that bridge itself after the user registers it once (`claude mcp add`) and starts Claude Code with the development-channel flag; AgenticIDE only connects to the bridge's owner-only local socket. So AgenticIDE still runs nothing and makes no network calls (D5 holds for the app). The git diff view comes next as its own change, and comments will work in it.

## Decided (2026-12-05, change `inline-comment-card`)
- **D18: The comment box is a card under the code, not a window.** Founder: "This feels very old pop up style?", then chose "Inline under the code" over a title-bar sheet or a bottom bar. A rounded card with a shadow opens right under the selected lines (above them near the bottom), with a placeholder, ⌘↩ to send (or copy when no session listens) and Esc to close. When no session listens for the project, it names the folder where Claude Code does listen.

## Decided (2026-12-05, change `build-tool-classpath`)
- **D19: Library jars come from the build tool's cache or from a file the user's build writes; AgenticIDE still runs nothing.** Founder, on a Gradle project whose Spring imports were unresolved: reading the jars packed inside a built Spring Boot jar "looks hacky", "the solution of auto resolve classpath should work for maven, gradle and bazel", and "I dont want this to be IDE as well. Copying from terminal or guessing based on terminal is fine for me based on folder structure". So: the build tool is detected from `pom.xml`, `build.gradle(.kts)` and `MODULE.bazel`/`WORKSPACE`. By default the jars are guessed: each imported package is matched to a jar in Maven's or Gradle's local cache (newest version, plus what its POM says it needs), and Bazel keeps its `external` folder. For exact versions, Code ▸ Exact Java Classpath… shows one command per build to copy; run in a terminal, it writes `agenticide-classpath.txt` into the build's output folder, and AgenticIDE uses that file instead of the guess and picks up changes to it on its own. AgenticIDE never starts Maven, Gradle or Bazel and downloads nothing (D5 holds); a cache an earlier build never filled stays unresolved until the user's own build fills it.

## Open
- **Q1: Confirm the agent-proposed viewing aids** marked "agent" in `docs/product/mvp-scope.md`: quick open (WSP-2), tree refresh on focus (WSP-3), find/go to line (EDT-4) and reload on external change (EDT-5). Keep them, or remove some to stay closer to "nothing else"?
- **Q3: Signed app.** Should there later be a notarised `.app` with a bundled JDK (an Apple Developer account at US$99/yr, and a download of ~45 MB outside artifacts)? For now users install a JDK themselves (`brew install openjdk@21`).
