package ide.workspace;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Quick-open ranking (WSP-2.1): subsequence match, file-name matches far above path-only matches. */
public final class FuzzyMatcher {
  private FuzzyMatcher() {}

  public record Match(String path, int score) {}

  /** Score of {@code query} against a '/'-separated relative path, or -1 if it doesn't match. */
  public static int score(String query, String path) {
    if (query.isEmpty()) return 0;
    String q = query.toLowerCase();
    int slash = path.lastIndexOf('/');
    String name = path.substring(slash + 1);
    int nameScore = subsequence(q, name);
    if (nameScore >= 0) {
      int s = 1000 + nameScore;
      if (name.toLowerCase().startsWith(q)) s += 200;
      return s - path.length();
    }
    int pathScore = subsequence(q, path);
    return pathScore < 0 ? -1 : pathScore - path.length();
  }

  private static int subsequence(String q, String text) {
    int score = 0;
    int ti = 0;
    int prev = -2;
    for (int qi = 0; qi < q.length(); qi++) {
      char c = q.charAt(qi);
      int found = -1;
      for (; ti < text.length(); ti++) {
        if (Character.toLowerCase(text.charAt(ti)) == c) {
          found = ti;
          break;
        }
      }
      if (found < 0) return -1;
      score += 10;
      if (found == prev + 1) score += 15;
      if (found == 0 || isBoundary(text, found)) score += 20;
      prev = found;
      ti = found + 1;
    }
    return score;
  }

  private static boolean isBoundary(String text, int i) {
    char before = text.charAt(i - 1);
    char at = text.charAt(i);
    return before == '/' || before == '_' || before == '-' || before == '.' || before == ' '
        || (Character.isLowerCase(before) && Character.isUpperCase(at));
  }

  /** The best {@code limit} matches, best first. */
  public static List<Match> rank(String query, List<String> paths, int limit) {
    List<Match> out = new ArrayList<>();
    for (String p : paths) {
      int s = score(query, p);
      if (s >= 0 || query.isEmpty()) out.add(new Match(p, s));
    }
    out.sort(Comparator.comparingInt(Match::score).reversed().thenComparing(Match::path));
    return out.size() > limit ? new ArrayList<>(out.subList(0, limit)) : out;
  }
}
