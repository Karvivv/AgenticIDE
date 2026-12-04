package ide.java;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ide.editor.CodeEditor;
import ide.editor.EditorBuffer;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.stream.Stream;
import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Library sources (JIN-3.4..3.6) and find usages (JIN-5). */
class LibraryUsagesTest {
  @TempDir Path tmp;

  private static final String UTIL =
      "package com.lib;\n\npublic class Util {\n  public static final int LIMIT = 3;\n"
          + "  public String greet(String name) { return \"hi \" + name; }\n"
          + "  public int greet(int n) { return n; }\n  private void hidden() {}\n}\n";

  /** Compiles {@link #UTIL} into {@code lib/util.jar} inside the workspace, optionally with a sources jar. */
  private Path workspaceWithJar(boolean withSources) throws IOException {
    Path ws = Files.createDirectories(tmp.resolve("ws"));
    Path srcDir = Files.createDirectories(tmp.resolve("utilsrc/com/lib"));
    Path classes = Files.createDirectories(tmp.resolve("classes"));
    Files.writeString(srcDir.resolve("Util.java"), UTIL);
    JavaCompiler javac = ToolProvider.getSystemJavaCompiler();
    assertEquals(0, javac.run(null, null, null, "-d", classes.toString(), srcDir.resolve("Util.java").toString()));
    Path lib = Files.createDirectories(ws.resolve("lib"));
    jar(lib.resolve("util.jar"), "com/lib/Util.class", Files.readAllBytes(classes.resolve("com/lib/Util.class")));
    if (withSources) jar(lib.resolve("util-sources.jar"), "com/lib/Util.java", UTIL.getBytes(StandardCharsets.UTF_8));
    Files.createDirectories(ws.resolve("src/com/acme"));
    return ws;
  }

  private static void jar(Path jar, String entry, byte[] bytes) throws IOException {
    try (OutputStream o = Files.newOutputStream(jar); JarOutputStream out = new JarOutputStream(o)) {
      out.putNextEntry(new JarEntry(entry));
      out.write(bytes);
      out.closeEntry();
    }
  }

  private Definition.Source goTo(Path ws, String member) throws IOException {
    String text = "package com.acme;\nimport com.lib.Util;\nclass Use { Object m() { return new Util()." + member + "; } }";
    Path file = ws.resolve("src/com/acme/Use.java");
    Files.writeString(file, text);
    try (JavaAnalyzer a = new JavaAnalyzer(JavaProject.scan(ws), new LibrarySources(tmp.resolve("cache"), null))) {
      Definition d = a.definition(file, text, text.indexOf(member) + 1);
      return assertInstanceOf(Definition.Source.class, d, d.toString());
    }
  }

  @Test
  @DisplayName("JIN-3.4 a jar symbol opens its sources jar read-only at the method")
  void sourcesJar() throws IOException {
    Path ws = workspaceWithJar(true);
    Definition.Source s = goTo(ws, "greet(\"x\")");
    assertEquals(UTIL, Files.readString(s.file()));
    assertTrue(s.file().toString().contains("util.jar-"), s.file().toString());
    assertEquals(UTIL.indexOf("greet(String"), s.offset(), "the String overload, not greet(int)");
    assertFalse(Files.isWritable(s.file()));
  }

  @Test
  @DisplayName("JIN-3.5 without any source a read-only outline opens at the method")
  void outline() throws IOException {
    Path ws = workspaceWithJar(false);
    Definition.Source s = goTo(ws, "greet(2)");
    String text = Files.readString(s.file());
    assertTrue(text.startsWith("// Outline of com.lib.Util, generated from the compiled class"), text);
    assertTrue(text.contains("package com.lib;"), text);
    assertTrue(text.contains("public class Util {"), text);
    assertTrue(text.contains("public static final int LIMIT = 3;"), text);
    assertTrue(text.contains("public String greet(String "), text);
    assertFalse(text.contains("hidden"), "private members are left out: " + text);
    int intOverload = text.indexOf("public int greet(int ");
    assertTrue(intOverload >= 0, text);
    assertEquals(intOverload + "public int ".length(), s.offset(), "caret on the greet(int) name");
  }

  @Test
  @DisplayName("JIN-3.6 library files are read-only: not editable and never saved")
  void readOnly() throws IOException {
    Path file = Files.writeString(tmp.resolve("String.java"), "class String {}\n");
    EditorBuffer b = EditorBuffer.open(file);
    b.setReadOnly(true);
    CodeEditor editor = new CodeEditor(b);
    assertFalse(editor.isEditable());
    IOException e = assertThrows(IOException.class, b::save);
    assertTrue(e.getMessage().contains("read-only"), e.getMessage());
    assertEquals("class String {}\n", Files.readString(file));
  }

  // ---- JIN-5

  private static final String GREETER =
      "package com.acme;\n\npublic class Greeter {\n  public String greet() { return \"hi\"; }\n}\n";
  private static final String OTHER =
      "package com.acme;\n\npublic class Other {\n  public String greet() { return \"yo\"; }\n}\n";
  private static final String A = "package com.acme;\n\nclass A {\n  void m() { new Greeter().greet(); }\n}\n";
  private static final String B =
      "package com.acme;\n\nclass B {\n  void m(Greeter g, Other o) {\n    g.greet();\n    o.greet();\n"
          + "    java.util.function.Supplier<String> s = g::greet;\n  }\n}\n";

  private Path usagesProject() throws IOException {
    Path pkg = Files.createDirectories(tmp.resolve("uws/src/com/acme"));
    Files.writeString(pkg.resolve("Greeter.java"), GREETER);
    Files.writeString(pkg.resolve("Other.java"), OTHER);
    Files.writeString(pkg.resolve("A.java"), A);
    Files.writeString(pkg.resolve("B.java"), B);
    Files.writeString(pkg.resolve("C.java"), "package com.acme;\n\nclass C {\n  int total() { int total = 1; return total; }\n}\n");
    return pkg;
  }

  private static List<String> where(Usages u) {
    return u.items().stream().map(x -> x.file().getFileName() + ":" + x.line() + ":" + x.lineText()).toList();
  }

  private JavaAnalyzer analyzer(Path pkg) {
    return new JavaAnalyzer(JavaProject.scan(pkg.getParent().getParent().getParent()),
        new LibrarySources(tmp.resolve("cache"), null));
  }

  @Test
  @DisplayName("JIN-5.1 a method's usages across project files, without its declaration")
  void methodUsages() throws IOException {
    Path pkg = usagesProject();
    try (JavaAnalyzer a = analyzer(pkg)) {
      Usages u = a.usages(pkg.resolve("Greeter.java"), GREETER, GREETER.indexOf("greet()") + 2);
      assertEquals("com.acme.Greeter.greet()", u.target());
      assertEquals(
          List.of("A.java:4:void m() { new Greeter().greet(); }", "B.java:5:g.greet();",
              "B.java:7:java.util.function.Supplier<String> s = g::greet;"),
          where(u));
      Usages.Usage first = u.items().get(0);
      assertEquals(A.indexOf("greet()"), first.offset());
    }
  }

  @Test
  @DisplayName("JIN-5.2 another symbol with the same name is not listed")
  void otherSymbol() throws IOException {
    Path pkg = usagesProject();
    try (JavaAnalyzer a = analyzer(pkg)) {
      Usages u = a.usages(pkg.resolve("B.java"), B, B.indexOf("o.greet") + 3);
      assertEquals("com.acme.Other.greet()", u.target());
      assertEquals(List.of("B.java:6:o.greet();"), where(u));
    }
  }

  @Test
  @DisplayName("JIN-5.3 a local variable's usages stay in its file")
  void localUsages() throws IOException {
    Path pkg = usagesProject();
    String text = "package com.acme;\n\nclass D {\n  int m() {\n    int total = 0;\n    total++;\n    return total;\n  }\n}\n";
    Path d = Files.writeString(pkg.resolve("D.java"), text);
    try (JavaAnalyzer a = analyzer(pkg)) {
      Usages u = a.usages(d, text, text.indexOf("total++") + 1);
      assertEquals(List.of("D.java:6:total++;", "D.java:7:return total;"), where(u));
    }
  }

  @Test
  @DisplayName("JIN-5.4 unsaved edits in the current file are searched")
  void unsavedEdits() throws IOException {
    Path pkg = usagesProject();
    String edited = A.replace("new Greeter().greet(); }", "new Greeter().greet(); }\n  void n(Greeter g) { g.greet(); }");
    try (JavaAnalyzer a = analyzer(pkg)) {
      Usages u = a.usages(pkg.resolve("A.java"), edited, edited.indexOf("g.greet") + 3);
      List<String> w = where(u);
      assertTrue(w.contains("A.java:5:void n(Greeter g) { g.greet(); }"), w.toString());
      assertTrue(w.contains("A.java:4:void m() { new Greeter().greet(); }"), w.toString());
      assertEquals(4, w.size(), w.toString());
      try (Stream<Path> files = Files.list(pkg)) {
        assertTrue(files.noneMatch(p -> p.toString().endsWith(".class")), "nothing is compiled to disk");
      }
    }
  }
}
