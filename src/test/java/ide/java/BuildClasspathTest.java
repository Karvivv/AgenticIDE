package ide.java;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BuildClasspathTest {
  /** A jar holding empty class entries (enough for the package index). */
  static Path jar(Path file, String... classes) throws IOException {
    Files.createDirectories(file.getParent());
    try (OutputStream out = Files.newOutputStream(file);
        ZipOutputStream z = new ZipOutputStream(out)) {
      for (String c : classes) {
        z.putNextEntry(new ZipEntry(c.replace('.', '/') + ".class"));
        z.closeEntry();
      }
    }
    return file;
  }

  static void write(Path file, String text) throws IOException {
    Files.createDirectories(file.getParent());
    Files.writeString(file, text);
  }

  static JarCache.Roots caches(Path dir) {
    return new JarCache.Roots(dir.resolve("m2"), dir.resolve("gradle"), dir.resolve("index"));
  }

  static Path gradleJar(Path caches, String group, String artifact, String version, String... classes)
      throws IOException {
    return jar(caches.resolve("gradle/" + group + "/" + artifact + "/" + version + "/abc123/" + artifact + "-" + version
        + ".jar"), classes);
  }

  static List<String> names(JavaProject p) {
    List<String> out = new ArrayList<>();
    for (Path j : p.classpath()) out.add(j.getFileName().toString());
    return out;
  }

  static final String REPO =
      "package app.coachlog.ai;\n\nimport java.util.List;\nimport org.springframework.jdbc.core.simple.JdbcClient;\n"
          + "\nclass AiGovernance { JdbcClient jdbc; }\n";

  @Test
  @DisplayName("JIN-6.1 builds are detected from the folder")
  void detect(@TempDir Path dir) throws IOException {
    write(dir.resolve("svc/pom.xml"), "<project/>");
    write(dir.resolve("apps/backend/build.gradle.kts"), "");
    write(dir.resolve("apps/backend/settings.gradle.kts"), "");
    write(dir.resolve("MODULE.bazel"), "");
    write(dir.resolve("node_modules/x/pom.xml"), "<project/>"); // dependency folders are skipped
    write(dir.resolve("svc/src/main/java/A.java"), "class A {}");
    List<String> found = new ArrayList<>();
    for (BuildTools.Build b : JavaProject.scan(dir, caches(dir)).builds()) {
      found.add(b.tool() + " " + dir.relativize(b.dir()));
    }
    assertEquals(List.of("BAZEL ", "GRADLE apps/backend", "MAVEN svc"), found);
    assertEquals(3, BuildTools.find(dir).size());
  }

  static void pom(Path caches, String group, String artifact, String version, String deps) throws IOException {
    write(caches.resolve("gradle/" + group + "/" + artifact + "/" + version + "/def456/" + artifact + "-" + version
        + ".pom"), "<project><parent><groupId>p</groupId><artifactId>parent</artifactId></parent>"
        + "<dependencyManagement><dependencies><dependency><groupId>org.managed</groupId><artifactId>m</artifactId>"
        + "</dependency></dependencies></dependencyManagement><dependencies>" + deps + "</dependencies></project>");
  }

  static String dep(String group, String artifact, String version, String scope) {
    return "<dependency><groupId>" + group + "</groupId><artifactId>" + artifact + "</artifactId>"
        + (version == null ? "" : "<version>" + version + "</version>")
        + (scope == null ? "" : "<scope>" + scope + "</scope>") + "</dependency>";
  }

  @Test
  @DisplayName("JIN-6.2 imported packages are found in the cache, newest version, with what their POM needs")
  void guess(@TempDir Path dir, @TempDir Path home) throws IOException {
    write(dir.resolve("build.gradle.kts"), "");
    write(dir.resolve("src/main/java/app/coachlog/ai/AiGovernance.java"), REPO + "import reactor.core.publisher.Mono;\n");
    gradleJar(home, "org.springframework", "spring-jdbc", "7.0.9", "org.springframework.jdbc.core.simple.JdbcClient");
    gradleJar(home, "org.springframework", "spring-jdbc", "7.0.10", "org.springframework.jdbc.core.simple.JdbcClient");
    pom(home, "org.springframework", "spring-jdbc", "7.0.10",
        dep("org.springframework", "spring-core", "${project.version}", null) + dep("junit", "junit", "4.13", "test")
            + dep("org.managed", "m", null, null));
    gradleJar(home, "org.springframework", "spring-core", "7.0.10", "org.springframework.core.Ordered");
    gradleJar(home, "org.springframework", "spring-core", "7.0.11", "org.springframework.core.Ordered");
    gradleJar(home, "junit", "junit", "4.13", "org.junit.Test");
    gradleJar(home, "org.managed", "m", "1.0", "org.managed.M");
    // No POM: brings its own group and version.
    gradleJar(home, "io.projectreactor", "reactor-core", "3.6.4", "reactor.core.publisher.Mono");
    gradleJar(home, "io.projectreactor", "reactor-extra", "3.6.4", "reactor.extra.X");
    gradleJar(home, "com.squareup.okio", "okio", "3.9.0", "okio.Buffer");
    JavaProject p = JavaProject.scan(dir, caches(home));
    assertEquals(List.of("reactor-core-3.6.4.jar", "reactor-extra-3.6.4.jar", "m-1.0.jar", "spring-core-7.0.10.jar",
        "spring-jdbc-7.0.10.jar"), names(p));
    assertTrue(p.classpathSource().contains("guessed from Gradle's cache"), p.classpathSource());
    assertTrue(JarCache.compareVersions("7.0.0", "7.0.0-RC1") > 0);
    assertTrue(JarCache.compareVersions("7.0.10", "7.0.9") > 0);
    assertTrue(JarCache.compareVersions("7.0", "7.0.1") < 0);
  }

  @Test
  @DisplayName("JIN-6.3 JDK and project packages are never looked up")
  void notLookedUp(@TempDir Path dir, @TempDir Path home) throws IOException {
    write(dir.resolve("pom.xml"), "<project/>");
    write(dir.resolve("src/main/java/com/acme/App.java"),
        "package com.acme;\nimport java.util.List;\nimport com.acme.util.Strings;\nclass App {}");
    write(dir.resolve("src/main/java/com/acme/util/Strings.java"), "package com.acme.util;\npublic class Strings {}");
    jar(home.resolve("m2/com/acme/acme-util/1.0/acme-util-1.0.jar"), "com.acme.util.Strings");
    jar(home.resolve("m2/org/fake/jdk/1.0/jdk-1.0.jar"), "java.util.List");
    JavaProject p = JavaProject.scan(dir, caches(home));
    assertEquals(List.of(), names(p));
    assertEquals(Set.of("java.util", "com.acme.util"), JarCache.importedPackages(
        "import java.util.List;\nimport static com.acme.util.Strings.trim;\n// import org.gone.X;\n"));
  }

  @Test
  @DisplayName("JIN-6.4 the build's classpath file wins over the guess")
  void fileWins(@TempDir Path dir, @TempDir Path home) throws IOException {
    write(dir.resolve("build.gradle"), "");
    write(dir.resolve("src/main/java/app/coachlog/ai/AiGovernance.java"), REPO);
    gradleJar(home, "org.springframework", "spring-jdbc", "7.0.10", "org.springframework.jdbc.core.simple.JdbcClient");
    Path exact = jar(home.resolve("elsewhere/spring-jdbc-7.0.11.jar"), "org.springframework.jdbc.core.simple.JdbcClient");
    write(dir.resolve("build/" + BuildTools.CLASSPATH_FILE), exact + "\n" + home.resolve("missing.jar") + "\n");
    JavaProject p = JavaProject.scan(dir, caches(home));
    assertEquals(List.of(exact), p.classpath());
    assertEquals("from the build's classpath file", p.classpathSource());
  }

  @Test
  @DisplayName("JIN-6.5 Maven's one-line file and Bazel's relative paths are read")
  void formats(@TempDir Path dir, @TempDir Path outputBase) throws IOException {
    write(dir.resolve("pom.xml"), "<project/>");
    write(dir.resolve("MODULE.bazel"), "");
    write(dir.resolve("src/A.java"), "class A {}");
    Path a = jar(outputBase.resolve("jars/a.jar"));
    Path b = jar(a.resolveSibling("b.jar"));
    write(dir.resolve("target/" + BuildTools.CLASSPATH_FILE), a + ":" + b + "\n");
    // bazel-<name> and bazel-bin are links into Bazel's output base.
    Path execroot = Files.createDirectories(outputBase.resolve("execroot/_main"));
    jar(execroot.resolve("external/m/y.jar"));
    jar(execroot.resolve("bazel-out/cfg/bin/liblib.jar"));
    Path bin = Files.createDirectories(execroot.resolve("bazel-out/cfg/bin"));
    Files.createSymbolicLink(dir.resolve("bazel-proj"), execroot);
    Files.createSymbolicLink(dir.resolve("bazel-bin"), bin);
    write(bin.resolve(BuildTools.CLASSPATH_FILE), "bazel-out/cfg/bin/liblib.jar\nexternal/m/y.jar\n");
    JavaProject p = JavaProject.scan(dir, caches(outputBase));
    assertEquals(List.of("a.jar", "b.jar", "y.jar"), names(p));
    assertEquals(dir.resolve("bazel-proj/external/m/y.jar"), p.classpath().get(2));
  }

  @Test
  @DisplayName("JIN-6.6 a new classpath file is picked up without reopening")
  void picksUp(@TempDir Path dir, @TempDir Path home) throws IOException {
    write(dir.resolve("build.gradle.kts"), "");
    write(dir.resolve("src/main/java/A.java"), "class A {}");
    JavaProject p = JavaProject.scan(dir, caches(home));
    assertFalse(p.classpathFilesChanged());
    Path f = dir.resolve("build/" + BuildTools.CLASSPATH_FILE);
    write(f, "");
    assertTrue(p.classpathFilesChanged());
    JavaProject again = JavaProject.scan(dir, caches(home));
    assertFalse(again.classpathFilesChanged());
    Files.setLastModifiedTime(f, FileTime.fromMillis(Files.getLastModifiedTime(f).toMillis() + 5000));
    assertTrue(again.classpathFilesChanged());
  }

  @Test
  @DisplayName("JIN-6.7 each build gets its exact-classpath command")
  void commands(@TempDir Path dir) throws IOException {
    write(dir.resolve("svc/pom.xml"), "<project/>");
    write(dir.resolve("svc/core/pom.xml"), "<project/>");
    write(dir.resolve("apps/backend/build.gradle.kts"), "");
    write(dir.resolve("apps/backend/settings.gradle.kts"), "");
    write(dir.resolve("apps/backend/gradlew"), "");
    write(dir.resolve("apps/backend/lib/build.gradle.kts"), "");
    write(dir.resolve("MODULE.bazel"), "");
    Path script = BuildTools.writeGradleInitScript(dir.resolve("cache"));
    assertTrue(Files.readString(script).contains("tasks.register(\"agenticideClasspath\")"));
    List<BuildTools.Command> cs = BuildTools.commands(dir, BuildTools.find(dir), script);
    List<String> where = new ArrayList<>();
    for (BuildTools.Command c : cs) where.add(c.tool() + " " + dir.relativize(c.dir()));
    assertEquals(List.of("MAVEN svc", "GRADLE apps/backend", "BAZEL "), where);
    assertEquals("cd " + dir.resolve("svc") + " && mvn -q compile dependency:build-classpath -Dmaven.main.skip=true"
        + " -Dmdep.includeScope=test -Dmdep.outputFile=target/agenticide-classpath.txt", cs.get(0).text());
    assertEquals("cd " + dir.resolve("apps/backend") + " && ./gradlew -q --init-script " + script
        + " agenticideClasspath", cs.get(1).text());
    assertTrue(cs.get(2).text().contains("bazel cquery 'deps(//...)' --noimplicit_deps --output=files"));
    assertTrue(cs.get(2).text().endsWith("bazel-bin)/agenticide-classpath.txt\""));
    assertEquals("'/a b/it'\\''s'", BuildTools.quote(Path.of("/a b/it's")));
  }

  @Test
  @DisplayName("JIN-6.8 the cache index is reused")
  void indexReused(@TempDir Path home) throws IOException {
    gradleJar(home, "org.a", "a", "1.0", "org.a.A");
    gradleJar(home, "org.b", "b", "1.0", "org.b.B");
    JarCache first = JarCache.gradle(caches(home));
    assertEquals(2, first.load().size());
    assertEquals(2, first.opened);
    gradleJar(home, "org.c", "c", "1.0", "org.c.C");
    JarCache second = JarCache.gradle(caches(home));
    List<JarCache.Jar> jars = second.load();
    assertEquals(3, jars.size());
    assertEquals(1, second.opened);
    assertTrue(jars.stream().anyMatch(j -> j.packages().contains("org.c")));
  }
}
