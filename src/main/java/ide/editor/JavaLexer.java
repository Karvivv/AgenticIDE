package ide.editor;

import java.util.Set;

/** Java colouring (EDT-3.1, EDT-3.2). States: normal, inside a block comment, inside a text block. */
public final class JavaLexer implements Lexer {
  static final int BLOCK_COMMENT = 1;
  static final int TEXT_BLOCK = 2;

  static final Set<String> KEYWORDS =
      Set.of(
          "abstract", "assert", "boolean", "break", "byte", "case", "catch", "char", "class", "const", "continue",
          "default", "do", "double", "else", "enum", "extends", "final", "finally", "float", "for", "goto",
          "if", "implements", "import", "instanceof", "int", "interface", "long", "native", "new",
          "non-sealed", "package", "permits", "private", "protected", "public", "record",
          "return", "sealed", "short", "static", "strictfp", "super", "switch", "synchronized", "this",
          "throw", "throws", "transient", "try", "var", "void", "volatile", "when",
          "while", "yield", "true", "false", "null");
  // "module", "requires", "exports", "opens", "to", "with", "uses", "provides", "transitive" and "open" are
  // keywords only in module-info.java; elsewhere they are ordinary names (e.g. a variable called "module").

  @Override
  public int lex(CharSequence s, int state, Sink out) {
    int n = s.length();
    int i = 0;
    if (state == BLOCK_COMMENT) {
      int end = indexOf(s, "*/", 0);
      if (end < 0) {
        out.token(0, n, Token.COMMENT);
        return BLOCK_COMMENT;
      }
      out.token(0, end + 2, Token.COMMENT);
      i = end + 2;
    } else if (state == TEXT_BLOCK) {
      int end = textBlockEnd(s, 0);
      if (end < 0) {
        out.token(0, n, Token.STRING);
        return TEXT_BLOCK;
      }
      out.token(0, end, Token.STRING);
      i = end;
    }
    while (i < n) {
      char c = s.charAt(i);
      char next = i + 1 < n ? s.charAt(i + 1) : '\0';
      if (c == '/' && next == '/') {
        out.token(i, n, Token.COMMENT);
        return NORMAL;
      }
      if (c == '/' && next == '*') {
        int end = indexOf(s, "*/", i + 2);
        if (end < 0) {
          out.token(i, n, Token.COMMENT);
          return BLOCK_COMMENT;
        }
        out.token(i, end + 2, Token.COMMENT);
        i = end + 2;
      } else if (c == '"') {
        if (next == '"' && i + 2 < n && s.charAt(i + 2) == '"') {
          int end = textBlockEnd(s, i + 3);
          if (end < 0) {
            out.token(i, n, Token.STRING);
            return TEXT_BLOCK;
          }
          out.token(i, end, Token.STRING);
          i = end;
        } else {
          int end = quoteEnd(s, i + 1, '"');
          out.token(i, end, Token.STRING);
          i = end;
        }
      } else if (c == '\'') {
        int end = quoteEnd(s, i + 1, '\'');
        out.token(i, end, Token.STRING);
        i = end;
      } else if (c == '@' && Character.isJavaIdentifierStart(next)) {
        int j = i + 1;
        while (j < n && (Character.isJavaIdentifierPart(s.charAt(j)) || s.charAt(j) == '.')) j++;
        out.token(i, j, KEYWORDS.contains(s.subSequence(i + 1, j).toString()) ? Token.KEYWORD : Token.ANNOTATION);
        i = j;
      } else if (Character.isJavaIdentifierStart(c)) {
        int j = i + 1;
        while (j < n && Character.isJavaIdentifierPart(s.charAt(j))) j++;
        if (j < n && s.charAt(j) == '-' && "non".contentEquals(s.subSequence(i, j))
            && j + 7 <= n && "-sealed".contentEquals(s.subSequence(j, j + 7))) {
          j += 7;
        }
        String word = s.subSequence(i, j).toString();
        Token t = KEYWORDS.contains(word) ? Token.KEYWORD : identifier(word, s, j);
        if (t != Token.PLAIN) out.token(i, j, t);
        i = j;
      } else if (Character.isDigit(c) || (c == '.' && Character.isDigit(next))) {
        int j = i + 1;
        while (j < n) {
          char d = s.charAt(j);
          if (Character.isLetterOrDigit(d) || d == '_' || d == '.') {
            j++;
          } else if ((d == '+' || d == '-') && isExponent(s.charAt(j - 1)) && !isHex(s, i)) {
            j++;
          } else {
            break;
          }
        }
        out.token(i, j, Token.NUMBER);
        i = j;
      } else {
        i++;
      }
    }
    return NORMAL;
  }

  /**
   * Colour for a name by its shape (EDT-3.5): ALL_CAPS is a constant, Capitalised a type, and a name before '('
   * a method. A guess from the text only, so it costs nothing; javac is not involved.
   */
  static Token identifier(String word, CharSequence line, int end) {
    boolean upper = Character.isUpperCase(word.charAt(0));
    if (upper && word.length() > 1 && isAllCaps(word)) return Token.CONSTANT;
    if (upper) return Token.TYPE;
    int k = end;
    while (k < line.length() && line.charAt(k) == ' ') k++;
    if (k < line.length() && line.charAt(k) == '(') return Token.METHOD;
    return Token.PLAIN;
  }

  private static boolean isAllCaps(String word) {
    boolean letter = false;
    for (int i = 0; i < word.length(); i++) {
      char c = word.charAt(i);
      if (Character.isLowerCase(c)) return false;
      if (Character.isLetter(c)) letter = true;
    }
    return letter;
  }

  private static boolean isExponent(char c) {
    return c == 'e' || c == 'E' || c == 'p' || c == 'P';
  }

  private static boolean isHex(CharSequence s, int start) {
    return start + 1 < s.length() && s.charAt(start) == '0' && (s.charAt(start + 1) == 'x' || s.charAt(start + 1) == 'X');
  }

  static int indexOf(CharSequence s, String what, int from) {
    outer:
    for (int i = from; i <= s.length() - what.length(); i++) {
      for (int k = 0; k < what.length(); k++) if (s.charAt(i + k) != what.charAt(k)) continue outer;
      return i;
    }
    return -1;
  }

  /** End (exclusive) of a quoted literal starting after its opening quote; the line end if unterminated. */
  static int quoteEnd(CharSequence s, int from, char quote) {
    for (int i = from; i < s.length(); i++) {
      char c = s.charAt(i);
      if (c == '\\') {
        i++;
      } else if (c == quote) {
        return i + 1;
      }
    }
    return s.length();
  }

  /** End (exclusive) of the closing triple quote, or -1 if the text block continues past this line. */
  static int textBlockEnd(CharSequence s, int from) {
    for (int i = from; i < s.length(); i++) {
      char c = s.charAt(i);
      if (c == '\\') {
        i++;
      } else if (c == '"' && i + 2 < s.length() && s.charAt(i + 1) == '"' && s.charAt(i + 2) == '"') {
        return i + 3;
      }
    }
    return -1;
  }

  /** True when column {@code col} of a line is code (not inside a comment or string); used to gate completion. */
  public static boolean isCodeAt(CharSequence line, int state, int col) {
    if (col == 0 && state != NORMAL) return false;
    boolean[] code = {true};
    new JavaLexer()
        .lex(
            line,
            state,
            (s, e, t) -> {
              if (t != Token.COMMENT && t != Token.STRING) return;
              if (s < col && col < e) code[0] = false;
              else if (s < col && col == e && !closed(line, s, e, t)) code[0] = false;
            });
    return code[0];
  }

  private static boolean closed(CharSequence line, int s, int e, Token t) {
    if (e - s < 2) return false;
    char last = line.charAt(e - 1);
    if (t == Token.COMMENT) {
      return last == '/' && line.charAt(e - 2) == '*' && !(line.charAt(s) == '/' && line.charAt(s + 1) == '/');
    }
    return last == '"' || last == '\'';
  }
}
