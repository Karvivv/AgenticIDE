// Prints AgenticIDE's saved settings (Java preferences node ide/app), sorted, one per line. bench.sh and
// test-install.sh compare it before and after so test runs can't change the user's settings (PRF-1.6).
// Run with: java scripts/prefs-snapshot.java
public class PrefsSnapshot {
  public static void main(String[] args) throws Exception {
    var node = java.util.prefs.Preferences.userRoot().node("ide/app");
    String[] keys = node.keys();
    java.util.Arrays.sort(keys);
    for (String k : keys) System.out.println(k + "=" + node.get(k, "").replace("\n", "\\n"));
  }
}
