package ide.editor;

/** Line-at-a-time lexer for colouring; the state carries multi-line constructs to the next line (EDT-3.2). */
public interface Lexer {
  int NORMAL = 0;

  enum Token {
    PLAIN,
    KEYWORD,
    STRING,
    NUMBER,
    COMMENT,
    ANNOTATION,
    /** A capitalised name: a class, interface, enum or record (EDT-3.5). */
    TYPE,
    /** A name followed by '(': a method call or declaration (EDT-3.5). */
    METHOD,
    /** An ALL_CAPS name (EDT-3.5). */
    CONSTANT
  }

  interface Sink {
    void token(int start, int end, Token type);
  }

  Sink IGNORE = (s, e, t) -> {};

  /** Lexes one line (without its newline) starting in {@code state}; reports non-plain tokens; returns end state. */
  int lex(CharSequence line, int state, Sink sink);
}
