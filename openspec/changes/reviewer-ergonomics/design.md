# Design: reviewer-ergonomics

## Library sources (JIN-3.3–3.6)
- `ide.java.LibrarySources` turns a library `TypeElement` (outermost type of the target) into a file on disk:
  1. **JDK:** `<java.home>/lib/src.zip`, entry `<module>/<package path>/<Type>.java` (module from `Elements.getModuleOf`). The analyser runs on the IDE's own JDK, so the zip matches the classes javac resolved.
  2. **Jar:** the class file's `jar:` URI names the jar; look for `<name>-sources.jar` or `<name>-src.jar` beside it, or (Gradle cache layout) in sibling hash folders of its parent.
  3. **Outline:** otherwise generate Java-like text from `javax.lang.model` (package, type header, fields, constructors, methods, nested types), headed by a comment saying it is generated from the compiled class.
- The text is written once to `~/Library/Caches/AgenticIDE/library-sources/<origin>/<package path>/<Type>.java` (origin: `jdk-<java.version>`, `<jar name>-<hash of path+mtime>` or `outline-…`), marked read-only. Using a real file keeps tabs, Copy Path, Copy Reference and pasting into Claude Code working unchanged; the cache only holds what the user opened.
- The declaration offset comes from parsing that text (parse only, no attribution) and matching by name, kind and parameter count, the same matcher used for project files.
- **Read-only tabs:** `EditorBuffer` gets a read-only flag (anything under the cache root). The editor is not editable, Save is refused with a status message, and problems analysis is skipped (a JDK file compiled as project source would be all noise). Go to definition still works inside it.

## Find Usages (JIN-5)
- Resolve the element at the caret as go to definition does, then build a key: type → qualified name; method/constructor → owner + name + erased parameter types; field → owner + name. Locals and parameters are matched by identity, in the current file only.
- Candidates: `.java` files under the source roots whose text contains the name as a word, plus the current file's in-memory text. They are attributed in batches of 150 per `JavacTask`, sharing one symbol table per batch to bound memory.
- Each identifier, member select, member reference and `new` whose name matches is resolved with `Trees.getElement` and compared by key. The declaration itself is not listed.
- Result: `Usages(label, List<Usage(path, offset, line, lineText)>)`, sorted by path then offset. It runs on the analysis thread, and the panel shows "Searching…" until it is done.

## Copy references (EDT-6, WSP-4)
- `ide.workspace.PathRefs` (UI-free): relative path when inside the workspace, else absolute; reference `path:line` (1-based), or `path:a-b` when a selection spans lines (an end at column 0 of a line excludes that line).
- Reveal in Finder: `Desktop.browseFileDirectory` (it only opens Finder, nothing of the project runs).

## Theme (EDT-3.5, EDT-7)
- `Theme` holds two `Palette`s:
  - **LIGHT** (GitHub Light): keyword `#CF222E`, string `#0A3069`, number/constant `#0550AE`, method `#8250DF`, type `#953800`, annotation `#116329`, comment `#6E7781`, on `#FFFFFF`.
  - **DARK** (One Dark on IntelliJ New UI greys): keyword `#C678DD`, string `#98C379`, number `#D19A66`, method `#61AFEF`, type `#E5C07B`, constant `#56B6C2`, annotation `#E06C75`, comment `#7F848E`, on `#1E1F22`; sidebar `#2B2D30`.
  - `Theme.ACTIVE` is fixed at class load: `-Dide.theme`, else `Appearance.systemIsDark()`.
- **Appearance:** reads `~/Library/Preferences/.GlobalPreferences.plist` and looks for the exact key `AppleInterfaceStyle` (in binary plists a 19-byte ASCII string is `0x5F 0x10 0x13` + bytes, which tells it apart from `AppleInterfaceStyleSwitchesAutomatically`). No `defaults` process (D5). It is checked once at launch, with no live switching.
- **Name colouring:** the lexer guesses from the text only: `ALL_CAPS` is a constant, `Capitalised` a type, and a name before `(` a method. Module-info words (`module`, `requires`…) are not keywords elsewhere.
- **Fonts:** Aqua defaults every Swing font to Lucida Grande, so `Styles.systemFont()` swaps each `*font` default for `.AppleSystemUIFont` (SF) at the same size. Code uses SF Mono, loaded from `/System/Library/Fonts/SFNSMono.ttf` (part of macOS, not bundled); JetBrains Mono wins if installed, and Menlo is the fallback.
- **Line spacing:** `SyntaxView` wraps `PlainView.metrics` in `SpacedMetrics` (+3 px above and below). PlainView takes line height and baseline from it; widths are unchanged; the gutter uses the same height.
- **Chrome:** flat `TabbedPaneUI` (accent underline), thin split dividers and scroll bars, sidebar renderer with painted file-type icons, status bar with a top border. Find bar, quick open, completion and the Markdown preview CSS use the palette (Aqua would draw text fields white in dark mode).
- A test checks WCAG contrast in both palettes: 4.5:1 for text, 3:1 for comments, line numbers and selected text, 2:1 for selected comments.
