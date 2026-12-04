package ide.editor;

import static java.nio.charset.StandardCharsets.ISO_8859_1;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicInteger;
import javax.swing.text.BadLocationException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class EditorTest {
  @TempDir Path dir;

  @Test
  @DisplayName("EDT-1.1 a text file opens with its line separator remembered")
  void opensCrlf() throws IOException {
    Path f = Files.writeString(dir.resolve("a.txt"), "one\r\ntwo\r\n");
    EditorBuffer b = EditorBuffer.open(f);
    assertEquals("one\ntwo\n", b.text());
    assertEquals("\r\n", b.lineSeparator());
    assertEquals(UTF_8, b.charset());
  }

  @Test
  @DisplayName("EDT-1.2 binary files are refused")
  void binary() throws IOException {
    Path f = Files.write(dir.resolve("x.bin"), new byte[] {'P', 'K', 3, 4, 0, 0, 1});
    assertThrows(TextFiles.BinaryFileException.class, () -> EditorBuffer.open(f));
  }

  @Test
  @DisplayName("EDT-1.3 invalid UTF-8 falls back to ISO-8859-1 without loss")
  void latin1RoundTrip() throws IOException {
    byte[] original = {'c', 'a', 'f', (byte) 0xE9, '\n', (byte) 0xFF, 'x'};
    Path f = Files.write(dir.resolve("l.txt"), original);
    EditorBuffer b = EditorBuffer.open(f);
    assertEquals(ISO_8859_1, b.charset());
    b.save();
    assertArrayEquals(original, Files.readAllBytes(f));
  }

  @Test
  @DisplayName("EDT-1.4 opening an open file focuses its tab")
  void reuseTab() {
    OpenFiles<String> open = new OpenFiles<>();
    AtomicInteger created = new AtomicInteger();
    OpenFiles.Opened<String> first = open.openOrFocus(dir.resolve("A.java"), p -> "tab" + created.incrementAndGet());
    OpenFiles.Opened<String> again = open.openOrFocus(dir.resolve("./x/../A.java"), p -> "tab" + created.incrementAndGet());
    assertTrue(first.created());
    assertFalse(again.created());
    assertSame(first.tab(), again.tab());
    assertEquals(1, open.size());
  }

  @Test
  @DisplayName("EDT-2.1 save keeps CRLF line endings, written atomically")
  void saveCrlf() throws Exception {
    Path f = Files.writeString(dir.resolve("w.txt"), "a\r\nb\r\n");
    EditorBuffer b = EditorBuffer.open(f);
    b.document().insertString(2, "edit\n", null);
    b.save();
    assertEquals("a\r\nedit\r\nb\r\n", Files.readString(f));
    try (var s = Files.list(dir)) {
      assertEquals(1, s.count(), "no temp file left behind");
    }
  }

  @Test
  @DisplayName("EDT-2.2 edits mark the buffer dirty until saved or undone")
  void dirty() throws Exception {
    EditorBuffer b = EditorBuffer.open(Files.writeString(dir.resolve("d.txt"), "hello"));
    assertFalse(b.isDirty());
    b.document().insertString(5, "!", null);
    assertTrue(b.isDirty());
    b.history().undo();
    assertFalse(b.isDirty(), "undo back to the saved text is clean");
    b.history().redo();
    assertTrue(b.isDirty());
    b.save();
    assertFalse(b.isDirty());
  }

  @Test
  @DisplayName("EDT-2.3 undo and redo")
  void undoRedo() throws Exception {
    EditorBuffer b = EditorBuffer.open(Files.writeString(dir.resolve("u.txt"), ""));
    b.document().insertString(0, "a", null);
    b.document().insertString(1, "b", null);
    b.document().insertString(2, "c", null);
    b.document().remove(2, 1);
    b.history().undo();
    b.history().undo();
    assertEquals("", b.text(), "typing is one undo step");
    b.history().redo();
    assertEquals("abc", b.text());
  }

  @Test
  @DisplayName("EDT-5.1 an unmodified tab reloads silently")
  void reloadClean() throws IOException {
    Path f = Files.writeString(dir.resolve("r.txt"), "old");
    EditorBuffer b = EditorBuffer.open(f);
    Files.writeString(f, "new from agent");
    Files.setLastModifiedTime(f, FileTime.from(Instant.now().plusSeconds(5)));
    assertEquals(ExternalChange.RELOAD, b.checkDisk());
    assertEquals("new from agent", b.text());
    assertFalse(b.isDirty());
    assertEquals(ExternalChange.NONE, b.checkDisk());
  }

  @Test
  @DisplayName("EDT-5.2 a tab with unsaved edits asks first")
  void askWhenDirty() throws Exception {
    Path f = Files.writeString(dir.resolve("a.txt"), "old");
    EditorBuffer b = EditorBuffer.open(f);
    b.document().insertString(0, "mine ", null);
    Files.writeString(f, "theirs");
    Files.setLastModifiedTime(f, FileTime.from(Instant.now().plusSeconds(5)));
    assertEquals(ExternalChange.ASK, b.checkDisk());
    assertEquals("mine old", b.text(), "nothing changes until the user decides");
    b.keepMine();
    assertEquals(ExternalChange.NONE, b.checkDisk(), "not asked twice for the same version");
  }

  @Test
  @DisplayName("EDT-5.3 a deleted file keeps its text; saving recreates it")
  void deleted() throws IOException {
    Path f = Files.writeString(dir.resolve("del.txt"), "keep me");
    EditorBuffer b = EditorBuffer.open(f);
    Files.delete(f);
    assertEquals(ExternalChange.DELETED, b.checkDisk());
    assertTrue(b.isDeleted());
    assertEquals("keep me", b.text());
    assertEquals(ExternalChange.NONE, b.checkDisk());
    b.save();
    assertEquals("keep me", Files.readString(f));
    assertFalse(b.isDeleted());
  }

  @Test
  @DisplayName("EDT-4.1 find wraps around and ignores case")
  void find() {
    String text = "Foo bar foo";
    assertEquals(0, Finder.find(text, "FOO", 11, true, false));
    assertEquals(8, Finder.find(text, "foo", 1, true, false));
    assertEquals(8, Finder.find(text, "foo", 1, true, true), "match case skips Foo");
    assertEquals(8, Finder.find(text, "foo", -1, false, false), "backward wraps to the end");
    assertEquals(-1, Finder.find(text, "zzz", 0, true, false));
  }

  @Test
  @DisplayName("EDT-4.2 go to line clamps to the document")
  void goToLine() throws BadLocationException {
    javax.swing.text.PlainDocument doc = new javax.swing.text.PlainDocument();
    doc.insertString(0, "a\nb\nc", null);
    assertEquals(2, Finder.lineStart(doc, 2));
    assertEquals(4, Finder.lineStart(doc, 99));
    assertEquals(0, Finder.lineStart(doc, 0));
  }

  @Test
  @DisplayName("PRF-1.3 a 5 MB file loads in under 500 ms")
  void largeFile() throws IOException {
    StringBuilder sb = new StringBuilder();
    String line = "    public static final String VALUE_" + "x".repeat(40) + " = \"some text\"; // comment\n";
    while (sb.length() < 5 * 1024 * 1024) sb.append(line);
    Path f = Files.writeString(dir.resolve("big.java"), sb);
    EditorBuffer.open(Files.writeString(dir.resolve("warm.txt"), "warm up"));
    long t0 = System.nanoTime();
    EditorBuffer b = EditorBuffer.open(f);
    long ms = (System.nanoTime() - t0) / 1_000_000;
    assertTrue(ms < 500, "took " + ms + " ms");
    assertEquals(Language.PLAIN, b.language(), "over 5 MB: plain, no colouring");
  }

  @Test
  @DisplayName("accepting a completion replaces the rest of the name and keeps an existing '('")
  void completionReplacesName() {
    CompletionPopup.Item submit = new CompletionPopup.Item("submit(Object)", "submit", "submit()", "void", "m", 1);
    String text = "queue.close();";
    CompletionPopup.Replacement r = CompletionPopup.replacement(text, 6, 6, submit);
    assertEquals(11, r.end(), "replaces 'close'");
    assertEquals("submit", r.text(), "keeps the existing ( )");
    CompletionPopup.Replacement fresh = CompletionPopup.replacement("queue.", 6, 6, submit);
    assertEquals("submit()", fresh.text());
    assertEquals(7, fresh.caret(), "caret inside the parentheses");
  }
}
