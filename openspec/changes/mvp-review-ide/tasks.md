# Tasks: mvp-review-ide

## 1. Setup
- [x] 1.1 Bazel module, local-JDK toolchain, JUnit console test runner, `make test` → PLT-1.1
- [x] 1.2 `scripts/check-traceability.sh` + exemptions → PLT-1.2

## 2. Workspace
- [x] 2.1 `Workspace`, ignore rules, lazy `FileNode` → WSP-1.1, 1.2, 1.3
- [x] 2.2 Launch arguments (folder or file) → WSP-1.4
- [x] 2.3 Quick-open index + `FuzzyMatcher` → WSP-2.1, 2.2
- [x] 2.4 Refresh expanded folders on focus → WSP-3.1

## 3. Editor
- [x] 3.1 `TextFiles` load/save (binary detection, encoding, line endings, atomic write) → EDT-1.1, 1.2, 1.3, 2.1
- [x] 3.2 `EditorBuffer` dirty state, undo/redo, tab reuse → EDT-1.4, 2.2, 2.3
- [x] 3.3 Lexers + `LineStates` + `SyntaxView` → EDT-3.1, 3.2, 3.3, 3.4
- [x] 3.4 `Finder`, go to line → EDT-4.1, 4.2
- [x] 3.5 `ExternalChange` policy → EDT-5.1, 5.2, 5.3

## 4. Markdown
- [x] 4.1 `MarkdownRenderer` blocks + inlines → MDV-1.2, 1.3, 1.4
- [x] 4.2 Preview pane, view modes, link handling → MDV-1.1, 1.5, 1.6

## 5. Java intellisense
- [x] 5.1 `JavaProject` discovery → JIN-1.1, 1.2, 1.3
- [x] 5.2 Completion → JIN-2.1 … 2.7
- [x] 5.3 Definition → JIN-3.1, 3.2, 3.3
- [x] 5.4 Problems + `AnalysisQueue` → JIN-4.1, 4.2, 4.3

## 6. Performance and packaging
- [x] 6.1 JVM flags in launcher, `make bench` → PRF-1.1, 1.2, 1.4
- [x] 6.2 Large-file test → PRF-1.3
- [x] 6.3 `make dist`, installer, install test → PLT-2.1
- [x] 6.4 Publish as Claude artifact (D6)
