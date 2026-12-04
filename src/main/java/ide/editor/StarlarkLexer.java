package ide.editor;

import java.util.Set;

/** Bazel/Starlark colouring (EDT-3.3): '#' comments, strings incl. triple-quoted across lines, keywords. */
public final class StarlarkLexer implements Lexer {
  static final int TRIPLE_DOUBLE = 1;
  static final int TRIPLE_SINGLE = 2;

  static final Set<String> KEYWORDS =
      Set.of(
          "and", "break", "continue", "def", "elif", "else", "for", "if", "in", "lambda", "load", "not", "or",
          "pass", "return", "while", "None", "True", "False");

  @Override
  public int lex(CharSequence s, int state, Sink out) {
    int n = s.length();
    int i = 0;
    if (state == TRIPLE_DOUBLE || state == TRIPLE_SINGLE) {
      char q = state == TRIPLE_DOUBLE ? '"' : '\'';
      int end = tripleEnd(s, 0, q);
      if (end < 0) {
        out.token(0, n, Token.STRING);
        return state;
      }
      out.token(0, end, Token.STRING);
      i = end;
    }
    while (i < n) {
      char c = s.charAt(i);
      if (c == '#') {
        out.token(i, n, Token.COMMENT);
        return NORMAL;
      }
      if (c == '"' || c == '\'') {
        if (i + 2 < n && s.charAt(i + 1) == c && s.charAt(i + 2) == c) {
          int end = tripleEnd(s, i + 3, c);
          if (end < 0) {
            out.token(i, n, Token.STRING);
            return c == '"' ? TRIPLE_DOUBLE : TRIPLE_SINGLE;
          }
          out.token(i, end, Token.STRING);
          i = end;
        } else {
          int end = JavaLexer.quoteEnd(s, i + 1, c);
          out.token(i, end, Token.STRING);
          i = end;
        }
      } else if (Character.isLetter(c) || c == '_') {
        int j = i + 1;
        while (j < n && (Character.isLetterOrDigit(s.charAt(j)) || s.charAt(j) == '_')) j++;
        String word = s.subSequence(i, j).toString();
        Token t = KEYWORDS.contains(word) ? Token.KEYWORD : JavaLexer.identifier(word, s, j);
        if (t != Token.PLAIN) out.token(i, j, t);
        i = j;
      } else if (Character.isDigit(c)) {
        int j = i + 1;
        while (j < n && (Character.isLetterOrDigit(s.charAt(j)) || s.charAt(j) == '.')) j++;
        out.token(i, j, Token.NUMBER);
        i = j;
      } else {
        i++;
      }
    }
    return NORMAL;
  }

  private static int tripleEnd(CharSequence s, int from, char q) {
    for (int i = from; i + 2 < s.length(); i++) {
      char c = s.charAt(i);
      if (c == '\\') {
        i++;
      } else if (c == q && s.charAt(i + 1) == q && s.charAt(i + 2) == q) {
        return i + 3;
      }
    }
    return -1;
  }
}
