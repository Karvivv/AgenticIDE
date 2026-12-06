# Change: build-tool-classpath

Status: Implemented, awaiting founder review. Founder, 2026-12-05, on a Gradle project (sportshub) whose Spring imports showed as unresolved: "Option 1 looks hacky solution" (reading the Spring Boot jar), then "The solution of auto resolve classpath should work for maven, gradle and bazel", "I dont want this to be IDE as well. Copying from terminal or guessing based on terminal is fine for me based on folder structure", and "yes go ahead and do it".
Covers: `JIN-6`

## Why
On Maven and Gradle projects every library name is an "unresolved" hint, because the jars live in the build tool's cache outside the project, and AgenticIDE never runs the build tool (D5). A reviewer then gets no completion, definition or real problems for library code.

## What changes
- **The build tool is detected from the folder:** `pom.xml` (Maven), `build.gradle(.kts)` (Gradle), `MODULE.bazel` / `WORKSPACE` (Bazel), at any depth.
- **Guess, automatically:** for each package the project imports, AgenticIDE finds the jar in Maven's (`~/.m2/repository`) or Gradle's (`~/.gradle/caches/modules-2`) cache that contains it, takes the newest version, and adds what that jar's POM (kept beside it in the cache) says it needs. Bazel keeps today's `bazel-<name>/external` jars. Nothing is downloaded: only jars an earlier build put on this Mac are found.
- **Exact, on request:** Code ▸ Exact Java Classpath… shows one command per detected build, with Copy. You (or your agent) run it in the terminal; it writes `agenticide-classpath.txt` into the build's output folder (`target/`, `build/`, `bazel-bin/`). AgenticIDE reads it and, when it exists, uses it instead of the guess. Writing or rewriting it is picked up on the next analysis, without reopening.
- The status bar says where the jars came from ("guessed from Gradle's cache", "from the classpath file").

## Out of scope
Running any build tool from AgenticIDE (D5 stays); downloading jars; resolving versions from `build.gradle` / `pom.xml` / BOMs; Kotlin, Scala and other JVM languages; Android's variant classpaths (an Android project runs the Gradle command without error but writes nothing).
