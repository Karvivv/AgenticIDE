package ide.editor;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Whether macOS is in Dark mode (EDT-7.2), read once at launch from the user's global preferences file. Nothing
 * is run (no {@code defaults} process, D5): in Dark mode macOS stores the key {@code AppleInterfaceStyle}
 * (value "Dark"); in Light mode the key is absent.
 */
public final class Appearance {
  private static final byte[] KEY = "AppleInterfaceStyle".getBytes(StandardCharsets.US_ASCII);

  private Appearance() {}

  public static boolean systemIsDark() {
    Path prefs = Path.of(System.getProperty("user.home"), "Library", "Preferences", ".GlobalPreferences.plist");
    try {
      return Files.size(prefs) < 4_000_000 && isDark(Files.readAllBytes(prefs));
    } catch (IOException | RuntimeException e) {
      return false;
    }
  }

  /**
   * True when the plist holds the exact key {@code AppleInterfaceStyle}. Binary plists store a 19-character
   * ASCII string as 0x5F 0x10 0x13 followed by its bytes, which tells it apart from longer keys such as
   * {@code AppleInterfaceStyleSwitchesAutomatically}. XML plists are handled too.
   */
  static boolean isDark(byte[] plist) {
    if (startsWith(plist, 0, "bplist".getBytes(StandardCharsets.US_ASCII))) {
      for (int i = 3; i + KEY.length <= plist.length; i++) {
        if (plist[i - 3] == 0x5F && plist[i - 2] == 0x10 && plist[i - 1] == KEY.length && startsWith(plist, i, KEY)) {
          return true;
        }
      }
      return false;
    }
    return new String(plist, StandardCharsets.UTF_8).contains("<key>AppleInterfaceStyle</key>");
  }

  private static boolean startsWith(byte[] data, int at, byte[] prefix) {
    if (at + prefix.length > data.length) return false;
    for (int k = 0; k < prefix.length; k++) if (data[at + k] != prefix[k]) return false;
    return true;
  }
}
