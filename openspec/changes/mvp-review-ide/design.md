# Design: mvp-review-ide

Architecture, performance techniques and budget: `docs/architecture/overview.md`. This file records the parts that need more detail.

## Java project model (JIN-1)
- **Source roots:** walk the workspace, skipping ignored folders (`.git`, `bazel-*`, `node_modules`, `build`, `target`, `out`, `.gradle`, `dist`). In each folder that holds `.java` files, read one file's `package` line. Root = folder minus the package path. If the path doesn't end with the package, the folder itself is the root.
- **Classpath:** `*.jar` files inside the workspace, plus jars under the `bazel-<name>/external` output symlink if it exists (Maven deps that Bazel already downloaded), skipping `-sources.jar`. Nothing is built or downloaded (D5).

## Analysis (JIN-2..4)
- Every request builds a `JavacTask` over the editor's **in-memory text**. The task shares one `StandardJavaFileManager` (sourcepath = roots, classpath = jars) and uses the options `-proc:none -implicit:none -Xlint:none -XDshould-stop.at=FLOW -XDshould-stop.ifError=FLOW`, so attribution runs even with syntax errors.
- **Completion:** the identifier prefix before the caret is replaced with a placeholder name (and `;` added if needed) so incomplete code still parses. The scanner finds the placeholder's tree path:
  - `expr.<placeholder>`: members of `expr`'s type (`Elements.getAllMembers`), filtered by `Trees.isAccessible`; static-only when `expr` names a type; array → `length`; package → its types.
  - `<placeholder>`: walk `Trees.getScope` for locals, parameters and enclosing-class members; also imported types, same-package types, `java.lang`, keywords and primitive types.
  - Ranking: case-sensitive prefix match, then locals, members, types, keywords; 200 items at most.
- **Definition:** find the smallest identifier or member-select tree at the caret and call `Trees.getElement`. If its declaration is in this file, jump to the declared name. Otherwise use `Elements.getFileObjectOf`: for a source file on disk, parse it and find the declaration by enclosing class names and the member name, using the parameter count to pick among overloads. For a class file, report the qualified name without navigating.
- **Problems:** diagnostics for this file only.
  - Codes `compiler.err.cant.resolve*`, `compiler.err.doesnt.exist` and `compiler.err.cant.access` are shown as *unresolved* (grey dotted underline), because the classpath may be incomplete (D5).
  - Everything else is shown as an *error* (red wavy underline) or a *warning*.
- **Scheduling:** `AnalysisQueue` is one daemon thread. Each request carries a generation number, a newer request supersedes queued ones, and results apply on the EDT only if the generation is still current.

## Markdown (MDV-1)
- A block parser covers ATX/setext headings, paragraphs, fenced and indented code, blockquotes, nested ordered/unordered lists, task lists, GFM tables and horizontal rules.
- The inline scanner covers code spans, `**`/`__`, `*`/`_` (not intraword for `_`), `~~`, links, images, autolinks, backslash escapes and hard breaks. All text is HTML-escaped; raw HTML is shown as text.
- Images are shown only for local files. Remote images become a link with their alt text, so nothing is loaded.
- Links: a relative path opens the file in the IDE, and `http(s)` links open in the browser.

## Ignore rules
- Tree: hide `.git`, `.hg`, `.svn`, `.DS_Store` and `bazel-*`.
- Quick open and the Java scan also skip `node_modules`, `build`, `target`, `out`, `dist` and `.gradle`.
- `.gitignore` is not read (it would cost speed and add complexity).

## Packaging (PLT-2)
- `make dist` produces `dist/AgenticIDE.jar` (Bazel deploy jar) and `dist/install.sh`.
- `dist/agenticide-install.txt` (for the Claude artifact, which can't serve binaries) holds the sources and `install.sh`. It compiles them with the user's `javac --release 21` and then runs the same installer.
- The installer finds a JDK 21+ (`/usr/libexec/java_home -v 21+`, or Homebrew `openjdk`). It copies the jar into `~/Applications/AgenticIDE.app/Contents/Resources` and writes `Info.plist` and a launcher with the PRF-1 JVM flags. It also links `~/.local/bin/agenticide` so the app can be opened from a terminal: `agenticide .`
