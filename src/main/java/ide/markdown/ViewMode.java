package ide.markdown;

import ide.editor.Language;

/** What a tab shows (MDV-1.1): Markdown starts split; ⌘⇧V cycles Split → Preview → Source. */
public enum ViewMode {
  SOURCE,
  SPLIT,
  PREVIEW;

  public static ViewMode defaultFor(Language language) {
    return language == Language.MARKDOWN ? SPLIT : SOURCE;
  }

  public ViewMode next() {
    return switch (this) {
      case SPLIT -> PREVIEW;
      case PREVIEW -> SOURCE;
      case SOURCE -> SPLIT;
    };
  }
}
