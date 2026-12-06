# Tasks: build-tool-classpath

- [x] 1.1 `BuildTools`: detect Maven, Gradle and Bazel builds from the folder; their commands → JIN-6.1, 6.7
- [x] 1.2 Read `agenticide-classpath.txt` (lines or `:`, relative Bazel paths); it wins over guesses → JIN-6.4, 6.5
- [x] 1.3 `JarCache`: package index of the Maven and Gradle caches, saved and reused → JIN-6.8
- [x] 1.4 Guess jars from imports: newest version, plus what their POMs need, never JDK or project packages → JIN-6.2, 6.3
- [x] 1.5 `JavaService` rebuilds when a classpath file appears or changes → JIN-6.6
- [x] 2.1 Code ▸ Exact Java Classpath… with Copy; Gradle init script; status bar names the source
- [x] 3.1 Docs: D19, `mvp-scope.md`, README, AGENTS
