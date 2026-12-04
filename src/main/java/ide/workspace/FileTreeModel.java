package ide.workspace;

import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import javax.swing.JTree;
import javax.swing.event.EventListenerList;
import javax.swing.event.TreeModelEvent;
import javax.swing.event.TreeModelListener;
import javax.swing.tree.TreeModel;
import javax.swing.tree.TreePath;

/** Swing adapter over {@link FileNode}; folders load when the tree asks for their children. */
public final class FileTreeModel implements TreeModel {
  private final FileNode root;
  private final EventListenerList listeners = new EventListenerList();

  public FileTreeModel(FileNode root) {
    this.root = root;
  }

  @Override
  public FileNode getRoot() {
    return root;
  }

  @Override
  public Object getChild(Object parent, int index) {
    return ((FileNode) parent).children().get(index);
  }

  @Override
  public int getChildCount(Object parent) {
    return ((FileNode) parent).children().size();
  }

  @Override
  public boolean isLeaf(Object node) {
    return !((FileNode) node).isDirectory();
  }

  @Override
  public void valueForPathChanged(TreePath path, Object newValue) {}

  @Override
  public int getIndexOfChild(Object parent, Object child) {
    return ((FileNode) parent).children().indexOf(child);
  }

  @Override
  public void addTreeModelListener(TreeModelListener l) {
    listeners.add(TreeModelListener.class, l);
  }

  @Override
  public void removeTreeModelListener(TreeModelListener l) {
    listeners.remove(TreeModelListener.class, l);
  }

  public static TreePath pathOf(FileNode node) {
    List<FileNode> chain = new ArrayList<>();
    for (FileNode n = node; n != null; n = n.parent()) chain.add(0, n);
    return new TreePath(chain.toArray());
  }

  /** Re-reads every loaded folder (WSP-3) and keeps what was expanded. Runs on the EDT; folders read are few. */
  public void refreshLoaded(JTree tree) {
    List<FileNode> changed = new ArrayList<>();
    root.forEachLoadedFolder(
        n -> {
          if (n.refresh()) changed.add(n);
        });
    for (FileNode n : changed) {
      TreePath path = pathOf(n);
      boolean wasExpanded = tree.isExpanded(path);
      List<TreePath> expanded = new ArrayList<>();
      Enumeration<TreePath> e = tree.getExpandedDescendants(path);
      if (e != null) while (e.hasMoreElements()) expanded.add(e.nextElement());
      TreeModelEvent ev = new TreeModelEvent(this, path);
      for (TreeModelListener l : listeners.getListeners(TreeModelListener.class)) l.treeStructureChanged(ev);
      if (wasExpanded) tree.expandPath(path);
      for (TreePath p : expanded) tree.expandPath(p);
    }
  }
}
