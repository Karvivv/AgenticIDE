# ADR-0001: Swing + JDK javac API, no runtime dependencies

Status: Accepted · 2026-11-28 (D3, D4)

## Context
The founder's only criteria are speed and low resource use (mvp.txt). The reference machine is an M1 with 8 GB.

## Decision
- UI in Swing; Java analysis via `javax.tools.JavaCompiler` + `com.sun.source` (`JavacTask`, `Trees`, `Scope`).
- Markdown is rendered by a small in-house renderer to Swing's HTML 3.2 subset. There is no CommonMark library, and it loads no remote content.
- Build with Bazel (`rules_java`), compiling for Java 21 against the local JDK; JUnit's console jar is the only test dependency, pinned by SHA-256.

## Consequences
- Startup is roughly JVM + Swing (sub-second warm). The jar is ~200 KB.
- The Markdown subset is ours to maintain (GFM tables, task lists, fences, emphasis, links, images).
- The app needs a JDK (for `jdk.compiler`), not a JRE.
- If intellisense ever needs more than javac gives (refactoring, cross-project indexes), revisit with a founder decision.
