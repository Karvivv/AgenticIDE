# Design: build-tool-classpath

All of it is UI-free in `ide.java` and runs inside the existing project scan, on the analysis thread.

## Detecting builds (`BuildTools`)
The scan already walks the workspace (skipping `build`, `target`, `node_modules`, …). It now also records build files:

| File | Build | Classpath file it reads | Where the command runs |
|---|---|---|---|
| `pom.xml` | Maven | `<module>/target/agenticide-classpath.txt` | the top `pom.xml` folder (the reactor) |
| `build.gradle`, `build.gradle.kts` | Gradle | `<module>/build/agenticide-classpath.txt` | the nearest folder up with `settings.gradle(.kts)` or `gradlew` |
| `MODULE.bazel`, `WORKSPACE`, `WORKSPACE.bazel` | Bazel | `<root>/bazel-bin/agenticide-classpath.txt` | that folder |

## The classpath file
One path per line, or `:`-separated (Maven's `dependency:build-classpath` writes one line). Relative paths are resolved against the module folder, then against its `bazel-*` links (Bazel prints `external/…` relative to its execroot). Kept: existing `.jar` files that are not `-sources`, `-src`, `-javadoc`, header or interface jars, and not under `bazel-out/` (the project's own outputs; its sources are already there). If any classpath file exists, the cache guess and the `bazel-<name>/external` walk are skipped for the whole project (one classpath serves the workspace), so the dialog lists every build's command; jars inside the workspace are always kept (JIN-1.2).

The commands (Code ▸ Exact Java Classpath…):
- **Maven:** `cd <root> && mvn -q compile dependency:build-classpath -Dmaven.main.skip=true -Dmdep.includeScope=test -Dmdep.outputFile=target/agenticide-classpath.txt` (`./mvnw` when present). Built into Maven. `dependency:build-classpath` alone fails in a multi-module build when one module depends on another that was never installed; running the `compile` phase with the compiler skipped lets Maven resolve sibling modules inside the build without compiling anything, so code that doesn't compile still gets its classpath. Checked with Maven 3.10.2 on a two-module build with a broken source file.
- **Gradle:** `cd <root> && ./gradlew -q --init-script ~/Library/Caches/AgenticIDE/classpath.gradle agenticideClasspath` (`gradle` without a wrapper). AgenticIDE writes the init script when the dialog opens. It adds the task to every project, so a build that mixes Java with Android or Kotlin-only projects still runs it; only Java projects write their compile and test-compile jars. The build files are not changed. Checked with Gradle 9.8.2, with and without the configuration cache.
- **Bazel:** `cd <root> && bazel cquery 'deps(//...)' --noimplicit_deps --output=files 2>/dev/null | grep '\.jar$' > "$(bazel info bazel-bin)/agenticide-classpath.txt"`.

Staleness: the project remembers each classpath file it looked for and its modified time. Before an analysis, at most every 2 s, `JavaService` checks them; if one appeared, changed or vanished, it rebuilds the analyser (as after an idle release, PRF-1.5).

## The guess (`JarCache`)
- **Imports:** the package of every `import` in the project's `.java` files (the leading lower-case segments: `org.springframework.jdbc.core.simple` from `…simple.JdbcClient`). Packages of the JDK (`ModuleFinder.ofSystem()`) and of the project's own sources are skipped.
- **Index:** for each jar in the cache, the packages it holds classes in (POMs are found on the same walk, not indexed). It is saved in `~/Library/Caches/AgenticIDE/jar-index/<maven|gradle>.tsv` with each jar's size and modified time, so later scans open only new or changed jars. The caches here hold 89 and 195 jars; a first index takes well under a second.
- **Pick:** for each imported package, the jars that hold it; per artifact (Gradle: `group/artifact`; Maven: the folder above the version) the newest version (numeric parts compared as numbers, a release above its `-M1`/`-RC`/`-SNAPSHOT`).
- **What those jars need:** javac also needs the classes a library's signatures mention (`reactor-core` needs `reactive-streams`, another group). Both caches keep each jar's POM beside it, so the pick follows the POM's dependencies, transitively: compile and runtime ones, not test, provided, system or optional ones, ignoring `<dependencyManagement>`, `<build>`, `<profiles>` and `<parent>`. The version the POM names is used when cached, else the newest cached one (versions from a parent's properties are unknown). A jar without a POM brings the jars of its own group and version instead.
- It is a guess: versions can differ from the build's. The status bar says so and points to the exact command.

## Footprint
No new dependency, no process, no network. The index is a few hundred KB on disk and in memory while scanning; the scan stays on the analysis thread.
