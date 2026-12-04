package ide.java;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ide.editor.Language;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.io.TempDir;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class JavaTest {
  private Path ws;
  private Path src;
  private JavaAnalyzer analyzer;
  private Path cache;

  /** A stand-in for the JDK's lib/src.zip (JIN-3.3), so the test doesn't depend on the JDK's packaging. */
  static Path fakeJdkSources(Path dir) throws IOException {
    Path zip = dir.resolve("src.zip");
    try (java.util.zip.ZipOutputStream out = new java.util.zip.ZipOutputStream(Files.newOutputStream(zip))) {
      out.putNextEntry(new java.util.zip.ZipEntry("java.base/java/lang/String.java"));
      out.write(STRING_SOURCE.getBytes(java.nio.charset.StandardCharsets.UTF_8));
      out.closeEntry();
    }
    return zip;
  }

  static final String STRING_SOURCE =
      "package java.lang;\n\npublic final class String {\n  public int length() { return 0; }\n"
          + "  public int indexOf(int ch) { return -1; }\n  public int indexOf(String str) { return -1; }\n}\n";

  @BeforeAll
  void project(@TempDir Path tmp) throws IOException {
    ws = Files.createDirectories(tmp.resolve("ws"));
    cache = tmp.resolve("cache");
    src = Files.createDirectories(ws.resolve("app/src/main/java/com/acme"));
    Files.writeString(src.resolve("Greeter.java"),
        "package com.acme;\n\npublic class Greeter {\n  public String greet() { return \"hi\"; }\n}\n");
    Files.writeString(src.resolve("Other.java"),
        "package com.acme;\n\npublic class Other {\n  private int secret;\n  public int open;\n}\n");
    analyzer = new JavaAnalyzer(JavaProject.scan(ws), new LibrarySources(cache, fakeJdkSources(tmp)));
  }

  @AfterAll
  void close() throws IOException {
    analyzer.close();
  }

  /** Completion at the '|' marker in {@code code}, as a file in the com.acme source root. */
  private List<Completion> complete(String code) {
    int at = code.indexOf('|');
    String text = code.substring(0, at) + code.substring(at + 1);
    Completion.Result r = analyzer.complete(src.resolve("Edited.java"), text, at);
    assertFalse(JavaAnalyzer.leaks(r.items()), "placeholder leaked");
    return r.items();
  }

  private static List<String> labels(List<Completion> items) {
    return items.stream().map(Completion::label).toList();
  }

  private static List<String> names(List<Completion> items) {
    return items.stream().map(Completion::name).toList();
  }

  // ---- JIN-1

  @Test
  @DisplayName("JIN-1.1 source roots are found from package declarations")
  void sourceRoots(@TempDir Path dir) throws IOException {
    Path a = Files.createDirectories(dir.resolve("a/src/main/java/com/x"));
    Files.writeString(a.resolve("A.java"), "/* package fake; */\npackage com.x;\nclass A {}");
    Files.createDirectories(dir.resolve("b"));
    Files.writeString(dir.resolve("b/B.java"), "class B {}");
    JavaProject p = JavaProject.scan(dir);
    assertEquals(List.of(dir.resolve("a/src/main/java"), dir.resolve("b")), p.sourceRoots());
  }

  @Test
  @DisplayName("JIN-1.2 jars in the workspace and Bazel's external folder are on the classpath")
  void classpath(@TempDir Path dir, @TempDir Path bazelOutputBase) throws IOException {
    Files.createDirectories(dir.resolve("src"));
    Files.writeString(dir.resolve("src/M.java"), "class M {}");
    for (String jar : List.of("lib/x.jar", "lib/x-sources.jar", "node_modules/z.jar")) {
      Files.createDirectories(dir.resolve(jar).getParent());
      Files.write(dir.resolve(jar), new byte[] {});
    }
    // bazel-<name> is a symlink into Bazel's output base, outside the workspace.
    Path execroot = Files.createDirectories(bazelOutputBase.resolve("execroot/_main/external/m"));
    Files.write(execroot.resolve("y.jar"), new byte[] {});
    Files.createSymbolicLink(dir.resolve("bazel-proj"), bazelOutputBase.resolve("execroot/_main"));
    JavaProject p = JavaProject.scan(dir);
    List<String> rel = new ArrayList<>();
    for (Path j : p.classpath()) rel.add(dir.relativize(j).toString());
    assertEquals(List.of("lib/x.jar", "bazel-proj/external/m/y.jar"), rel);
  }

  @Test
  @DisplayName("JIN-1.3 non-Java projects get no analysis")
  void nonJava(@TempDir Path dir) throws IOException {
    Files.writeString(dir.resolve("README.md"), "# hi");
    Files.writeString(dir.resolve("BUILD.bazel"), "");
    JavaProject p = JavaProject.scan(dir);
    assertFalse(p.hasJava());
    assertTrue(p.classpath().isEmpty());
    for (String f : List.of("README.md", "notes.txt", "BUILD.bazel", "x.bzl")) {
      assertTrue(Language.of(Path.of(f), 1) != Language.JAVA, f + " is never analysed");
    }
  }

  // ---- JIN-2

  @Test
  @DisplayName("JIN-2.1 members of a variable's type after a dot")
  void membersAfterDot() {
    List<String> l = labels(complete("package com.acme;\nclass E1 { void m() { String s = \"\"; s.| } }"));
    assertTrue(l.contains("length()"), l.toString());
    assertTrue(l.contains("substring(int)"), l.toString());
    assertTrue(l.contains("isEmpty()"), l.toString());
  }

  @Test
  @DisplayName("JIN-2.2 the typed prefix filters")
  void prefix() {
    List<String> n = names(complete("package com.acme;\nclass E2 { void m() { String s = \"\"; s.sub| } }"));
    assertFalse(n.isEmpty());
    assertTrue(n.stream().allMatch(x -> x.toLowerCase().startsWith("sub")), n.toString());
    assertTrue(n.contains("substring") && n.contains("subSequence"), n.toString());
    assertFalse(n.contains("length"));
  }

  @Test
  @DisplayName("JIN-2.3 static members after a type name")
  void statics() {
    List<String> n = names(complete("package com.acme;\nclass E3 { double m() { return Math.|; } }"));
    assertTrue(n.contains("max") && n.contains("abs") && n.contains("PI"), n.toString());
    assertFalse(n.contains("hashCode"), "no instance methods on a type");
  }

  @Test
  @DisplayName("JIN-2.4 names in scope without a dot, locals first")
  void scope() {
    List<Completion> items =
        complete("package com.acme;\nimport java.util.List;\nclass E4 { String name;\n"
            + "  void m(int count) { int total = 0;\n    |\n  }\n}");
    List<String> n = names(items);
    for (String expected : List.of("count", "total", "name", "List", "String", "return", "Greeter")) {
      assertTrue(n.contains(expected), expected + " missing from " + n);
    }
    assertTrue(n.indexOf("count") < n.indexOf("name") && n.indexOf("total") < n.indexOf("name"), n.toString());
  }

  @Test
  @DisplayName("JIN-2.5 types from other project files complete")
  void projectTypes() {
    List<String> l = labels(complete("package com.acme;\nclass E5 { void m() { new Greeter().| } }"));
    assertTrue(l.contains("greet()"), l.toString());
  }

  @Test
  @DisplayName("JIN-2.6 incomplete code still completes")
  void incomplete() {
    List<String> l = labels(complete("package com.acme;\nclass E6 {\n  void m() {\n    String s = \"\";\n    s.|"));
    assertTrue(l.contains("length()"), l.toString());
  }

  @Test
  @DisplayName("JIN-2.7 inaccessible members are not offered")
  void accessibility() {
    List<String> n = names(complete("package com.acme;\nclass E7 { void m(Other other) { other.| } }"));
    assertTrue(n.contains("open"), n.toString());
    assertFalse(n.contains("secret"), n.toString());
  }

  // ---- JIN-3

  @Test
  @DisplayName("JIN-3.1 go to a local variable in the same file")
  void localDefinition() {
    String text = "package com.acme;\nclass F { void m() { int total = 0; total++; } }";
    Path file = src.resolve("F.java");
    Definition d = analyzer.definition(file, text, text.indexOf("total++") + 2);
    Definition.Source s = assertInstanceOf(Definition.Source.class, d);
    assertEquals(file.toAbsolutePath(), s.file());
    assertEquals(text.indexOf("total = 0"), s.offset());
  }

  @Test
  @DisplayName("JIN-3.2 go to a project method in another file")
  void crossFileDefinition() throws IOException {
    String text = "package com.acme;\nclass G { void m() { new Greeter().greet(); } }";
    Definition d = analyzer.definition(src.resolve("G.java"), text, text.indexOf("greet()") + 1);
    Definition.Source s = assertInstanceOf(Definition.Source.class, d);
    assertEquals(src.resolve("Greeter.java").toRealPath(), s.file().toRealPath());
    String greeter = Files.readString(src.resolve("Greeter.java"));
    assertEquals(greeter.indexOf("greet()"), s.offset());
  }

  @Test
  @DisplayName("JIN-3.3 a JDK symbol opens the JDK source read-only at its declaration")
  void jdkDefinition() throws IOException {
    String text = "package com.acme;\nclass H { int m() { return \"x\".length() + \"x\".indexOf(\"y\"); } }";
    Definition d = analyzer.definition(src.resolve("H.java"), text, text.indexOf("length") + 1);
    Definition.Source s = assertInstanceOf(Definition.Source.class, d);
    assertTrue(s.file().endsWith(Path.of("java.base/java/lang/String.java")), s.file().toString());
    assertTrue(LibrarySources.isLibraryFile(cache.toAbsolutePath().normalize(), s.file()), "under the cache");
    assertEquals(STRING_SOURCE, Files.readString(s.file()));
    assertFalse(Files.isWritable(s.file()), "cached library file is read-only");
    assertEquals(STRING_SOURCE.indexOf("length()"), s.offset());

    Definition overload = analyzer.definition(src.resolve("H.java"), text, text.indexOf("indexOf") + 1);
    assertEquals(STRING_SOURCE.indexOf("indexOf(String"), assertInstanceOf(Definition.Source.class, overload).offset(),
        "the overload with matching parameter types");
  }

  // ---- JIN-4

  @Test
  @DisplayName("JIN-4.1 syntax and type errors are underlined")
  void errors() {
    String text = "package com.acme;\nclass I { void m() { int x = \"a\"; int y = 1 } }";
    List<Problem> p = analyzer.problems(src.resolve("I.java"), text);
    assertTrue(p.stream().allMatch(x -> x.kind() == Problem.Kind.ERROR), p.toString());
    assertTrue(p.stream().anyMatch(x -> x.start() == text.indexOf("\"a\"")), "type error at \"a\": " + p);
    int afterOne = text.indexOf("= 1") + 3;
    assertTrue(p.stream().anyMatch(x -> Math.abs(x.start() - afterOne) <= 1), "missing ';' near " + afterOne + ": " + p);
    assertTrue(p.stream().allMatch(x -> !x.message().isBlank()));
  }

  @Test
  @DisplayName("JIN-4.2 unresolved names are hints, not errors")
  void unresolved() {
    String text = "package com.acme;\nimport com.missing.Thing;\nclass J { Thing t; }";
    List<Problem> p = analyzer.problems(src.resolve("J.java"), text);
    assertFalse(p.isEmpty());
    assertTrue(p.stream().allMatch(x -> x.kind() == Problem.Kind.UNRESOLVED), p.toString());
    assertTrue(analyzer.problems(src.resolve("K.java"), "package com.acme;\nclass K { }").isEmpty());
  }

  @Test
  @DisplayName("JIN-4.3 only the latest analysis result is applied")
  void latestWins() throws InterruptedException {
    try (AnalysisQueue q = new AnalysisQueue()) {
      List<String> delivered = new ArrayList<>();
      CountDownLatch done = new CountDownLatch(1);
      q.submit("tab", () -> {
        Thread.sleep(200);
        return "first";
      }, delivered::add, Runnable::run);
      q.submit("tab", () -> "second", r -> {
        delivered.add(r);
        done.countDown();
      }, Runnable::run);
      assertTrue(done.await(2, TimeUnit.SECONDS));
      Thread.sleep(50);
      assertEquals(List.of("second"), delivered);
    }
  }

  @Test
  @DisplayName("PRF-1.5 an idle window releases its Java analysis; the next request rebuilds it")
  void idleRelease() throws InterruptedException {
    assertFalse(JavaService.idleReleaseDue(true, 0, JavaService.IDLE_RELEASE_MILLIS * 2), "never while in use");
    assertFalse(JavaService.idleReleaseDue(false, 1_000, 1_000 + JavaService.IDLE_RELEASE_MILLIS - 1));
    assertTrue(JavaService.idleReleaseDue(false, 1_000, 1_000 + JavaService.IDLE_RELEASE_MILLIS));

    String text = "package com.acme;\nclass R { void m() { int x = \"a\"; } }";
    try (JavaService service = new JavaService(ws, Runnable::run)) {
      List<List<Problem>> results = new java.util.concurrent.CopyOnWriteArrayList<>();
      CountDownLatch first = new CountDownLatch(1);
      service.problems("tab", src.resolve("R.java"), text, p -> {
        results.add(p);
        first.countDown();
      });
      assertTrue(first.await(30, TimeUnit.SECONDS));
      assertTrue(service.isLoaded());
      service.release();
      for (int i = 0; i < 300 && service.isLoaded(); i++) Thread.sleep(10);
      assertFalse(service.isLoaded(), "released");
      CountDownLatch second = new CountDownLatch(1);
      service.problems("tab", src.resolve("R.java"), text, p -> {
        results.add(p);
        second.countDown();
      });
      assertTrue(second.await(30, TimeUnit.SECONDS));
      assertTrue(service.isLoaded(), "rebuilt on demand");
      assertEquals(results.get(0), results.get(1), "same result after the rebuild");
      assertFalse(results.get(0).isEmpty());
    }
  }
}
