## ADDED Requirements

### Requirement: JIN-6 Library jars from the build tool's cache or classpath file
For Maven, Gradle and Bazel projects the IDE SHALL find library jars without running the build tool (D5, D19): from a classpath file the user's build wrote when there is one, otherwise by matching the project's imports to jars in the build tool's local cache.

#### Scenario: JIN-6.1 Builds are detected from the folder
- GIVEN `svc/pom.xml`, `apps/backend/build.gradle.kts` with `apps/backend/settings.gradle.kts`, and `MODULE.bazel` at the root
- WHEN the project is scanned
- THEN it has a Maven build in `svc`, a Gradle build in `apps/backend` and a Bazel build at the root

#### Scenario: JIN-6.2 Imported packages are found in the cache, newest version, with what their POM needs
- GIVEN a Gradle project importing `org.springframework.jdbc.core.simple.JdbcClient` and `reactor.core.publisher.Mono`; a Gradle cache holding `spring-jdbc` 7.0.9 and 7.0.10 (7.0.10's POM needs `spring-core` 7.0.10, and `junit` for tests only), `spring-core` 7.0.10 and 7.0.11, `reactor-core` 3.6.4 without a POM, `reactor-extra` 3.6.4, `junit` and `okio`
- WHEN the project is scanned
- THEN the classpath has `spring-jdbc-7.0.10.jar`, `spring-core-7.0.10.jar`, `reactor-core-3.6.4.jar` and `reactor-extra-3.6.4.jar` (same group and version, as no POM says otherwise), and not `spring-jdbc` 7.0.9, `spring-core` 7.0.11, `junit` or `okio`

#### Scenario: JIN-6.3 JDK and project packages are never looked up
- GIVEN a Maven project importing `java.util.List` and its own `com.acme.util.Strings`, and a Maven cache jar holding `com/acme/util`
- WHEN the project is scanned
- THEN that jar is not on the classpath

#### Scenario: JIN-6.4 The build's classpath file wins over the guess
- GIVEN a Gradle project with `build/agenticide-classpath.txt` listing an existing jar and a missing one, and a cache that would match its imports
- WHEN the project is scanned
- THEN the classpath is the existing jar only, and the project says it came from the classpath file

#### Scenario: JIN-6.5 Maven's one-line file and Bazel's relative paths are read
- GIVEN `target/agenticide-classpath.txt` holding `a.jar:b.jar` (absolute), and `bazel-bin/agenticide-classpath.txt` holding `external/m/y.jar` and `bazel-out/cfg/bin/liblib.jar`
- WHEN the project is scanned
- THEN `a.jar`, `b.jar` and `y.jar` (under the `bazel-<name>` link) are on the classpath, and `liblib.jar` is not

#### Scenario: JIN-6.6 A new classpath file is picked up without reopening
- GIVEN a scanned Gradle project without a classpath file
- WHEN `build/agenticide-classpath.txt` is written, or later changed
- THEN the project reports itself out of date, so the next analysis rescans

#### Scenario: JIN-6.7 Each build gets its exact-classpath command
- GIVEN the builds of JIN-6.1, with `gradlew` in `apps/backend`
- WHEN Code ▸ Exact Java Classpath… lists the commands
- THEN Maven's runs `mvn … compile dependency:build-classpath -Dmaven.main.skip=true …` in `svc`, Gradle's runs `./gradlew … --init-script … agenticideClasspath` in `apps/backend`, and Bazel's runs `bazel cquery 'deps(//...)' … --output=files` at the root, each writing `agenticide-classpath.txt`

#### Scenario: JIN-6.8 The cache index is reused
- GIVEN a cache indexed by an earlier scan
- WHEN the project is scanned again with one jar added
- THEN only the new jar is opened
