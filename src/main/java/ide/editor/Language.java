package ide.editor;

import java.nio.file.Path;
import java.util.Locale;

/** How a file is shown: which lexer, whether it gets a Markdown preview or Java intellisense. */
public enum Language {
  JAVA("Java"),
  STARLARK("Starlark"),
  MARKDOWN("Markdown"),
  PLAIN("Text");

  private final String label;

  Language(String label) {
    this.label = label;
  }

  public String label() {
    return label;
  }

  /** EDT-3.3, EDT-3.4, MDV-1.1. Files over {@link TextFiles#LARGE_FILE_BYTES} are plain, whatever their name. */
  public static Language of(Path path, long size) {
    if (size > TextFiles.LARGE_FILE_BYTES) return PLAIN;
    Path fileName = path.getFileName();
    if (fileName == null) return PLAIN;
    String name = fileName.toString();
    String lower = name.toLowerCase(Locale.ROOT);
    if (lower.endsWith(".java")) return JAVA;
    if (lower.endsWith(".md") || lower.endsWith(".markdown")) return MARKDOWN;
    if (lower.endsWith(".bzl") || lower.endsWith(".bazel") || lower.endsWith(".star")
        || name.equals("BUILD") || name.equals("WORKSPACE") || name.equals("BUCK")) {
      return STARLARK;
    }
    return PLAIN;
  }

  /** The lexer for colouring, or null for plain text. */
  public Lexer lexer() {
    return switch (this) {
      case JAVA -> new JavaLexer();
      case STARLARK -> new StarlarkLexer();
      case MARKDOWN, PLAIN -> null;
    };
  }
}
