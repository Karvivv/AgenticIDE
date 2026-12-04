package ide.editor;

import java.util.ArrayList;
import java.util.List;
import javax.swing.event.DocumentEvent;
import javax.swing.event.UndoableEditEvent;
import javax.swing.event.UndoableEditListener;
import javax.swing.undo.UndoableEdit;

/**
 * Undo/redo with typing grouped into one step, and a save point so undoing back to the saved text makes the
 * buffer clean again (EDT-2.2, EDT-2.3).
 */
public final class History implements UndoableEditListener {
  private static final long GROUP_MILLIS = 800;
  private static final int LIMIT = 2000;

  private record Entry(UndoableEdit edit, long id, long time, int group, DocumentEvent.EventType type) {}

  private final List<Entry> entries = new ArrayList<>();
  private int position; // entries[0, position) are applied
  private long nextId = 1;
  private long baseId; // state id when no entry is applied
  private long savedId;
  private int groups;
  private boolean breakGroup = true;
  private Runnable onChange = () -> {};

  public void onChange(Runnable r) {
    onChange = r;
  }

  @Override
  public void undoableEditHappened(UndoableEditEvent e) {
    UndoableEdit edit = e.getEdit();
    for (int i = entries.size() - 1; i >= position; i--) entries.remove(i).edit().die();
    long now = System.currentTimeMillis();
    DocumentEvent.EventType type = edit instanceof DocumentEvent de ? de.getType() : null;
    int group;
    if (!breakGroup && position > 0) {
      Entry last = entries.get(position - 1);
      group = now - last.time() < GROUP_MILLIS && type == last.type() ? last.group() : ++groups;
    } else {
      group = ++groups;
    }
    breakGroup = false;
    entries.add(new Entry(edit, nextId++, now, group, type));
    position++;
    if (entries.size() > LIMIT) {
      Entry dropped = entries.remove(0);
      baseId = dropped.id();
      position--;
    }
    onChange.run();
  }

  /** The next edit starts a new undo step (e.g. after the caret jumps). */
  public void breakGroup() {
    breakGroup = true;
  }

  public boolean canUndo() {
    return position > 0;
  }

  public boolean canRedo() {
    return position < entries.size();
  }

  public void undo() {
    if (!canUndo()) return;
    int group = entries.get(position - 1).group();
    while (position > 0 && entries.get(position - 1).group() == group) {
      entries.get(--position).edit().undo();
    }
    breakGroup = true;
    onChange.run();
  }

  public void redo() {
    if (!canRedo()) return;
    int group = entries.get(position).group();
    while (position < entries.size() && entries.get(position).group() == group) {
      entries.get(position++).edit().redo();
    }
    breakGroup = true;
    onChange.run();
  }

  private long currentId() {
    return position == 0 ? baseId : entries.get(position - 1).id();
  }

  public void markSaved() {
    savedId = currentId();
    breakGroup = true;
    onChange.run();
  }

  public boolean isDirty() {
    return currentId() != savedId;
  }

  /** Forgets everything, e.g. after reloading from disk. */
  public void reset() {
    for (Entry e : entries) e.edit().die();
    entries.clear();
    position = 0;
    baseId = nextId++;
    savedId = baseId;
    breakGroup = true;
    onChange.run();
  }
}
