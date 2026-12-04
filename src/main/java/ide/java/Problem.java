package ide.java;

/** A problem in the analysed file; offsets are into the editor text (JIN-4). */
public record Problem(int start, int end, Kind kind, String message) {
  public enum Kind {
    ERROR,
    WARNING,
    /** A name javac can't find; the classpath on disk may be incomplete (JIN-4.2, D5). */
    UNRESOLVED
  }
}
