package ide.java;

import java.nio.file.Path;

/** Where go-to-definition leads (JIN-3). */
public sealed interface Definition {
  /** A declaration in a source file on disk (or the analysed file itself). */
  record Source(Path file, int offset) implements Definition {}

  /** A library symbol without source: only its name is known (JIN-3.3). */
  record External(String qualifiedName) implements Definition {}

  record None() implements Definition {}
}
