package ide.editor;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import javax.swing.text.BadLocationException;
import javax.swing.text.PlainDocument;

/** One open file: its document, undo history, dirty state and what it knows about the file on disk. */
public final class EditorBuffer {
  private final Path path;
  private final PlainDocument document = new PlainDocument();
  private final History history = new History();
  private final Language language;
  private String lineSeparator;
  private Charset charset;
  private boolean bom;
  private FileTime knownModified;
  private boolean deleted;
  private boolean readOnly;

  public EditorBuffer(Path path, TextFiles.Loaded loaded) {
    this.path = path.toAbsolutePath().normalize();
    this.language = Language.of(this.path, loaded.size());
    document.putProperty(PlainDocument.tabSizeAttribute, 4);
    setContent(loaded);
    document.addUndoableEditListener(history);
    history.reset();
  }

  public static EditorBuffer open(Path path) throws IOException {
    return new EditorBuffer(path, TextFiles.load(path));
  }

  private void setContent(TextFiles.Loaded loaded) {
    try {
      if (document.getLength() > 0) document.remove(0, document.getLength());
      document.insertString(0, loaded.text(), null);
    } catch (BadLocationException e) {
      throw new IllegalStateException(e);
    }
    lineSeparator = loaded.lineSeparator();
    charset = loaded.charset();
    bom = loaded.bom();
    knownModified = loaded.modified();
    deleted = false;
  }

  public Path path() {
    return path;
  }

  public PlainDocument document() {
    return document;
  }

  public History history() {
    return history;
  }

  public Language language() {
    return language;
  }

  public String lineSeparator() {
    return lineSeparator;
  }

  public Charset charset() {
    return charset;
  }

  /** Library sources and outlines (JIN-3.6): not editable, never saved. */
  public boolean isReadOnly() {
    return readOnly;
  }

  public void setReadOnly(boolean readOnly) {
    this.readOnly = readOnly;
  }

  public boolean isDirty() {
    return history.isDirty() || deleted;
  }

  public boolean isDeleted() {
    return deleted;
  }

  public String text() {
    try {
      return document.getText(0, document.getLength());
    } catch (BadLocationException e) {
      throw new IllegalStateException(e);
    }
  }

  /** EDT-2.1, EDT-5.3: also recreates a file that was deleted on disk. */
  public void save() throws IOException {
    if (readOnly) throw new ReadOnlyException(path);
    knownModified = TextFiles.save(path, text(), lineSeparator, charset, bom);
    deleted = false;
    history.markSaved();
  }

  /** Saving a read-only buffer (JIN-3.6). */
  public static final class ReadOnlyException extends IOException {
    private static final long serialVersionUID = 1L;

    ReadOnlyException(Path path) {
      super(path.getFileName() + " is read-only (library source)");
    }
  }

  /** Replaces the text with the file on disk and forgets the undo history. */
  public void reload() throws IOException {
    TextFiles.Loaded loaded = TextFiles.load(path);
    document.removeUndoableEditListener(history);
    try {
      setContent(loaded);
    } finally {
      document.addUndoableEditListener(history);
    }
    history.reset();
  }

  /** Keep the user's edits after an external change; don't ask again for this version of the file. */
  public void keepMine() {
    try {
      knownModified = Files.getLastModifiedTime(path);
    } catch (IOException ignored) {
      // Deleted meanwhile; the next check marks it.
    }
  }

  /** EDT-5: compares with the disk and reloads a clean buffer itself. Returns what happened or must be asked. */
  public ExternalChange checkDisk() {
    FileTime onDisk;
    try {
      onDisk = Files.getLastModifiedTime(path);
    } catch (NoSuchFileException e) {
      onDisk = null;
    } catch (IOException e) {
      return ExternalChange.NONE;
    }
    ExternalChange decision = ExternalChange.decide(history.isDirty(), knownModified, onDisk, deleted);
    switch (decision) {
      case RELOAD -> {
        try {
          reload();
        } catch (IOException e) {
          return ExternalChange.NONE;
        }
      }
      case DELETED -> deleted = true;
      case ASK, NONE -> {}
    }
    return decision;
  }
}
