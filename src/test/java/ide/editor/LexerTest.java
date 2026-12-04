package ide.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.swing.text.PlainDocument;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class LexerTest {
  /** token text → type */
  private static Map<String, Lexer.Token> tokens(Lexer lexer, String line, int state) {
    Map<String, Lexer.Token> out = new LinkedHashMap<>();
    lexer.lex(line, state, (s, e, t) -> out.put(line.substring(s, e), t));
    return out;
  }

  @Test
  @DisplayName("EDT-3.1 Java tokens are classified")
  void javaTokens() {
    Map<String, Lexer.Token> t = tokens(new JavaLexer(), "@Override public int x = 42; // hi \"s\"", 0);
    assertEquals(Lexer.Token.ANNOTATION, t.get("@Override"));
    assertEquals(Lexer.Token.KEYWORD, t.get("public"));
    assertEquals(Lexer.Token.KEYWORD, t.get("int"));
    assertEquals(Lexer.Token.NUMBER, t.get("42"));
    assertEquals(Lexer.Token.COMMENT, t.get("// hi \"s\""));
    assertNull(t.get("x"), "identifiers are plain");
    Map<String, Lexer.Token> s = tokens(new JavaLexer(), "String a = \"q\\\"x\"; char c = '\\'';", 0);
    assertEquals(Lexer.Token.STRING, s.get("\"q\\\"x\""));
    assertEquals(Lexer.Token.STRING, s.get("'\\''"));
    assertEquals(Lexer.Token.NUMBER, tokens(new JavaLexer(), "x = 1.5e-3f + 0xFF;", 0).get("1.5e-3f"));
  }

  @Test
  @DisplayName("EDT-3.2 block comments and text blocks span lines")
  void multiLine() throws Exception {
    JavaLexer j = new JavaLexer();
    int state = j.lex("int a; /* start", Lexer.NORMAL, Lexer.IGNORE);
    assertEquals(JavaLexer.BLOCK_COMMENT, state);
    Map<String, Lexer.Token> next = tokens(j, "still comment */ int b;", state);
    assertEquals(Lexer.Token.COMMENT, next.get("still comment */"));
    assertEquals(Lexer.Token.KEYWORD, next.get("int"));
    int tb = j.lex("String s = \"\"\"", Lexer.NORMAL, Lexer.IGNORE);
    assertEquals(JavaLexer.TEXT_BLOCK, tb);
    assertEquals(Lexer.Token.STRING, tokens(j, "  int inside \"\"\";", tb).get("  int inside \"\"\""));

    // The document cache gives each line its start state, and edits invalidate the lines after.
    PlainDocument doc = new PlainDocument();
    doc.insertString(0, "a\n/* x\ny */\nz", null);
    LineStates states = new LineStates(doc, j);
    assertEquals(Lexer.NORMAL, states.stateAt(1));
    assertEquals(JavaLexer.BLOCK_COMMENT, states.stateAt(2));
    assertEquals(Lexer.NORMAL, states.stateAt(3));
    doc.remove(2, 2); // remove "/*"
    assertEquals(Lexer.NORMAL, states.stateAt(2));
  }

  @Test
  @DisplayName("EDT-3.3 Bazel files are coloured as Starlark")
  void starlark() {
    for (String name : new String[] {"BUILD.bazel", "BUILD", "defs.bzl", "MODULE.bazel", "WORKSPACE"}) {
      assertEquals(Language.STARLARK, Language.of(Path.of(name), 10), name);
    }
    assertInstanceOf(StarlarkLexer.class, Language.STARLARK.lexer());
    Map<String, Lexer.Token> t =
        tokens(new StarlarkLexer(), "load(\"@rules_java//java:defs.bzl\", 'java_library')  # rules", 0);
    assertEquals(Lexer.Token.KEYWORD, t.get("load"));
    assertEquals(Lexer.Token.STRING, t.get("\"@rules_java//java:defs.bzl\""));
    assertEquals(Lexer.Token.STRING, t.get("'java_library'"));
    assertEquals(Lexer.Token.COMMENT, t.get("# rules"));
    assertEquals(Lexer.Token.KEYWORD, tokens(new StarlarkLexer(), "def f(x):", 0).get("def"));
    int state = new StarlarkLexer().lex("doc = \"\"\"start", 0, Lexer.IGNORE);
    assertEquals(StarlarkLexer.TRIPLE_DOUBLE, state);
    assertEquals(Lexer.NORMAL, new StarlarkLexer().lex("end\"\"\"", state, Lexer.IGNORE));
  }

  @Test
  @DisplayName("EDT-3.4 other and very large files are plain")
  void plain() {
    assertEquals(Language.PLAIN, Language.of(Path.of("notes.txt"), 10));
    assertNull(Language.PLAIN.lexer());
    assertEquals(Language.PLAIN, Language.of(Path.of("Huge.java"), TextFiles.LARGE_FILE_BYTES + 1));
    assertEquals(Language.JAVA, Language.of(Path.of("Small.java"), TextFiles.LARGE_FILE_BYTES));
  }

  @Test
  @DisplayName("completion triggers only in code, not in comments or strings")
  void codeAt() {
    assertTrue(JavaLexer.isCodeAt("  s.", Lexer.NORMAL, 4));
    assertFalse(JavaLexer.isCodeAt("  // e.g.", Lexer.NORMAL, 9));
    assertFalse(JavaLexer.isCodeAt("  x = \"a.", Lexer.NORMAL, 9));
    assertTrue(JavaLexer.isCodeAt("  x = \"a\".", Lexer.NORMAL, 10));
    assertFalse(JavaLexer.isCodeAt(" * see a.", JavaLexer.BLOCK_COMMENT, 9));
  }

  @Test
  @DisplayName("EDT-3.5 types, method names and constants are coloured by their shape")
  void names() {
    Map<String, Lexer.Token> t =
        tokens(new JavaLexer(), "List<String> items = Collections.emptyList(); int n = MAX_SIZE + count (x);", 0);
    assertEquals(Lexer.Token.TYPE, t.get("List"));
    assertEquals(Lexer.Token.TYPE, t.get("String"));
    assertEquals(Lexer.Token.TYPE, t.get("Collections"));
    assertEquals(Lexer.Token.METHOD, t.get("emptyList"));
    assertEquals(Lexer.Token.METHOD, t.get("count"), "a space before '(' still makes a call");
    assertEquals(Lexer.Token.CONSTANT, t.get("MAX_SIZE"));
    assertEquals(null, t.get("items"), "a plain variable stays plain");
    assertEquals(null, t.get("module"), "module is only a keyword in module-info.java");
    assertEquals(null, tokens(new JavaLexer(), "Object module = m;", 0).get("module"));
    assertEquals(Lexer.Token.METHOD, tokens(new StarlarkLexer(), "java_library(name = \"x\")", 0).get("java_library"));
  }
}
