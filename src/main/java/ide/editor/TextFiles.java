package ide.editor;

import static java.nio.charset.StandardCharsets.ISO_8859_1;
import static java.nio.charset.StandardCharsets.UTF_8;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.nio.file.attribute.PosixFileAttributeView;
import java.nio.file.attribute.PosixFilePermission;
import java.util.Set;

/** Reading and writing text files without changing what the user didn't touch (EDT-1, EDT-2.1). */
public final class TextFiles {
  /** Above this size there is no colouring and no analysis (EDT-3.4). */
  public static final long LARGE_FILE_BYTES = 5L * 1024 * 1024;

  private static final int BINARY_SNIFF_BYTES = 8192;

  private TextFiles() {}

  /** File text with '\n' line breaks, plus what is needed to write it back the same way. */
  public record Loaded(String text, String lineSeparator, Charset charset, boolean bom, FileTime modified, long size) {}

  public static final class BinaryFileException extends IOException {
    public BinaryFileException(Path p) {
      super(p.getFileName() + " is a binary file");
    }
  }

  public static Loaded load(Path path) throws IOException {
    byte[] bytes = Files.readAllBytes(path);
    FileTime modified = Files.getLastModifiedTime(path);
    if (isBinary(bytes)) throw new BinaryFileException(path);
    boolean bom = bytes.length >= 3 && (bytes[0] & 0xFF) == 0xEF && (bytes[1] & 0xFF) == 0xBB && (bytes[2] & 0xFF) == 0xBF;
    int offset = bom ? 3 : 0;
    String text;
    Charset charset;
    try {
      text =
          UTF_8
              .newDecoder()
              .onMalformedInput(CodingErrorAction.REPORT)
              .onUnmappableCharacter(CodingErrorAction.REPORT)
              .decode(ByteBuffer.wrap(bytes, offset, bytes.length - offset))
              .toString();
      charset = UTF_8;
    } catch (CharacterCodingException e) {
      text = new String(bytes, ISO_8859_1);
      charset = ISO_8859_1;
      bom = false;
    }
    String separator = detectSeparator(text);
    if (text.indexOf('\r') >= 0) text = text.replace("\r\n", "\n").replace('\r', '\n');
    return new Loaded(text, separator, charset, bom, modified, bytes.length);
  }

  static boolean isBinary(byte[] bytes) {
    int n = Math.min(bytes.length, BINARY_SNIFF_BYTES);
    for (int i = 0; i < n; i++) if (bytes[i] == 0) return true;
    return false;
  }

  static String detectSeparator(String text) {
    int cr = text.indexOf('\r');
    if (cr < 0) return "\n";
    return cr + 1 < text.length() && text.charAt(cr + 1) == '\n' ? "\r\n" : "\r";
  }

  /**
   * Writes atomically (temp file in the same folder, then move) with the original line separator and encoding.
   * Text that the original charset can't encode is written as UTF-8 instead of losing characters. A symlink is
   * written through, not replaced. Returns the new modification time.
   */
  public static FileTime save(Path path, String text, String lineSeparator, Charset charset, boolean bom)
      throws IOException {
    Path target = Files.exists(path) ? path.toRealPath() : path.toAbsolutePath();
    String out = "\n".equals(lineSeparator) ? text : text.replace("\n", lineSeparator);
    Charset cs = charset.newEncoder().canEncode(out) ? charset : UTF_8;
    byte[] body = out.getBytes(cs);
    byte[] bytes = body;
    if (bom && cs.equals(UTF_8)) {
      bytes = new byte[body.length + 3];
      bytes[0] = (byte) 0xEF;
      bytes[1] = (byte) 0xBB;
      bytes[2] = (byte) 0xBF;
      System.arraycopy(body, 0, bytes, 3, body.length);
    }
    Path dir = target.getParent();
    Files.createDirectories(dir);
    Path tmp = Files.createTempFile(dir, "." + target.getFileName() + ".", ".tmp");
    try {
      Files.write(tmp, bytes);
      copyPermissions(target, tmp);
      Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
    } finally {
      Files.deleteIfExists(tmp);
    }
    return Files.getLastModifiedTime(target);
  }

  private static void copyPermissions(Path from, Path to) {
    try {
      if (!Files.exists(from)) return;
      PosixFileAttributeView view = Files.getFileAttributeView(from, PosixFileAttributeView.class, LinkOption.NOFOLLOW_LINKS);
      if (view == null) return;
      Set<PosixFilePermission> perms = view.readAttributes().permissions();
      Files.setPosixFilePermissions(to, perms);
    } catch (IOException | UnsupportedOperationException ignored) {
      // Best effort.
    }
  }
}
