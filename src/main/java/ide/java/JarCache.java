package ide.java;

import java.io.IOException;
import java.lang.module.ModuleFinder;
import java.lang.module.ModuleReference;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * The jars in Maven's or Gradle's local cache and the packages each holds, so imports can be matched to jars
 * without running the build tool (JIN-6.2, D19). The index is saved with each jar's size and time, so later scans
 * open only new or changed jars (JIN-6.8).
 */
final class JarCache {
  /** Maven's {@code ~/.m2/repository} or Gradle's {@code caches/modules-2/files-2.1}, and where the index is kept. */
  record Roots(Path maven, Path gradle, Path indexDir) {
    static Roots defaults() {
      Path home = Path.of(System.getProperty("user.home"));
      String gradleHome = System.getenv("GRADLE_USER_HOME");
      Path g = gradleHome == null || gradleHome.isBlank() ? home.resolve(".gradle") : Path.of(gradleHome);
      return new Roots(
          home.resolve(".m2/repository"),
          g.resolve("caches/modules-2/files-2.1"),
          LibrarySources.defaultRootPath().resolveSibling("jar-index"));
    }
  }

  /** A cached jar: its artifact ({@code group:artifact}), group, version and packages. */
  record Jar(Path path, String group, String artifact, String version, Set<String> packages) {}

  private static final Pattern IMPORT =
      Pattern.compile("(?m)^\\s*import\\s+(?:static\\s+)?([\\w.]+?)(?:\\s*\\.\\s*\\*)?\\s*;");
  private static final Pattern COMMENTS = Pattern.compile("(?s)/\\*.*?\\*/|//[^\\n]*");
  private static volatile Set<String> jdkPackages;

  private final Path root;
  private final boolean gradle;
  private final Path indexFile;
  /** Jars opened by the last {@link #load()} (the rest came from the index). */
  int opened;
  /** The POM beside each cached jar, by {@code group:artifact:version}, from the last {@link #load()}. */
  final Map<String, Path> poms = new HashMap<>();

  JarCache(Path root, boolean gradle, Path indexFile) {
    this.root = root;
    this.gradle = gradle;
    this.indexFile = indexFile;
  }

  static JarCache maven(Roots r) {
    return new JarCache(r.maven(), false, r.indexDir().resolve("maven.tsv"));
  }

  static JarCache gradle(Roots r) {
    return new JarCache(r.gradle(), true, r.indexDir().resolve("gradle.tsv"));
  }

  /** Every jar in the cache with its packages, from the saved index where the jar is unchanged. */
  List<Jar> load() {
    opened = 0;
    List<Jar> out = new ArrayList<>();
    if (!Files.isDirectory(root)) return out;
    Map<String, String[]> saved = readIndex();
    StringBuilder index = new StringBuilder();
    boolean changed = false;
    List<Path> jars = new ArrayList<>();
    List<Path> pomFiles = new ArrayList<>();
    poms.clear();
    try {
      Files.walkFileTree(root, new SimpleFileVisitor<>() {
        @Override
        public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
          String name = file.getFileName().toString();
          if (attrs.isRegularFile() && JavaProject.isClasspathJar(name)) jars.add(file);
          else if (name.endsWith(".pom")) pomFiles.add(file);
          return jars.size() >= JavaProject.MAX_JARS * 4 ? FileVisitResult.TERMINATE : FileVisitResult.CONTINUE;
        }

        @Override
        public FileVisitResult visitFileFailed(Path file, IOException exc) {
          return FileVisitResult.CONTINUE;
        }
      });
    } catch (IOException ignored) {
      // A partial cache is fine.
    }
    for (Path pom : pomFiles) {
      String[] c = coordinates(root.relativize(pom));
      if (c != null) poms.put(c[0] + ":" + c[1] + ":" + c[2], pom);
    }
    for (Path jar : jars) {
      String[] coords = coordinates(root.relativize(jar));
      if (coords == null) continue;
      long size;
      long time;
      try {
        size = Files.size(jar);
        time = Files.getLastModifiedTime(jar).toMillis();
      } catch (IOException e) {
        continue;
      }
      String key = jar.toString();
      String[] row = saved.get(key);
      String packages;
      if (row != null && row[1].equals(Long.toString(size)) && row[2].equals(Long.toString(time))) {
        packages = row[3];
      } else {
        packages = String.join(",", packagesIn(jar));
        opened++;
        changed = true;
      }
      index.append(key).append('\t').append(size).append('\t').append(time).append('\t').append(packages).append('\n');
      Set<String> set = packages.isEmpty() ? Set.of() : Set.of(packages.split(","));
      out.add(new Jar(jar, coords[0], coords[0] + ":" + coords[1], coords[2], set));
    }
    if (changed || saved.size() != out.size()) writeIndex(index.toString());
    return out;
  }

  /** {group, artifact, version} from a jar's or POM's place in the cache, or null if it doesn't fit the layout. */
  private String[] coordinates(Path rel) {
    int n = rel.getNameCount();
    if (gradle) {
      // group/artifact/version/<hash>/file.jar
      if (n != 5) return null;
      return new String[] {rel.getName(0).toString(), rel.getName(1).toString(), rel.getName(2).toString()};
    }
    // g1/g2/…/artifact/version/file.jar
    if (n < 4) return null;
    String artifact = rel.getName(n - 3).toString();
    String version = rel.getName(n - 2).toString();
    if (!rel.getFileName().toString().startsWith(artifact + "-" + version)) return null;
    return new String[] {rel.subpath(0, n - 3).toString().replace('/', '.'), artifact, version};
  }

  static Set<String> packagesIn(Path jar) {
    Set<String> pkgs = new TreeSet<>();
    try (ZipFile z = new ZipFile(jar.toFile())) {
      Enumeration<? extends ZipEntry> e = z.entries();
      while (e.hasMoreElements()) {
        String name = e.nextElement().getName();
        int slash = name.lastIndexOf('/');
        if (slash > 0 && name.endsWith(".class") && !name.startsWith("META-INF/")) {
          pkgs.add(name.substring(0, slash).replace('/', '.'));
        }
      }
    } catch (IOException | RuntimeException ignored) {
      // Not a readable jar: no packages.
    }
    return pkgs;
  }

  private Map<String, String[]> readIndex() {
    Map<String, String[]> m = new HashMap<>();
    try {
      for (String line : Files.readAllLines(indexFile, StandardCharsets.UTF_8)) {
        String[] row = line.split("\t", -1);
        if (row.length == 4) m.put(row[0], row);
      }
    } catch (IOException ignored) {
      // No index yet.
    }
    return m;
  }

  private void writeIndex(String text) {
    try {
      Files.createDirectories(indexFile.getParent());
      Path tmp = Files.createTempFile(indexFile.getParent(), "index", ".tmp");
      Files.writeString(tmp, text, StandardCharsets.UTF_8);
      Files.move(tmp, indexFile, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    } catch (IOException ignored) {
      // The index is only a speed-up.
    }
  }

  // ------------------------------------------------------------------ the guess

  /**
   * The jars for {@code packages}: per artifact holding one of them, its newest version; then, following each
   * chosen jar's POM, the jars it needs at run time (the version it names, else the newest cached). A jar without a
   * POM brings the jars of its own group and version instead, which its classes usually refer to (JIN-6.2).
   */
  static List<Path> pick(List<Jar> jars, Map<String, Path> poms, Set<String> packages) {
    Map<String, List<Jar>> byArtifact = new HashMap<>();
    for (Jar j : jars) byArtifact.computeIfAbsent(j.artifact(), k -> new ArrayList<>()).add(j);
    Map<String, Jar> chosen = new LinkedHashMap<>();
    for (Jar j : jars) {
      if (j.packages().stream().noneMatch(packages::contains)) continue;
      chosen.merge(j.artifact(), j, (a, b) -> compareVersions(a.version(), b.version()) >= 0 ? a : b);
    }
    List<Jar> work = new ArrayList<>(chosen.values());
    Set<String> companionGroups = new HashSet<>();
    for (int i = 0; i < work.size() && chosen.size() < JavaProject.MAX_JARS; i++) {
      Jar j = work.get(i);
      Path pom = poms.get(j.artifact() + ":" + j.version());
      if (pom == null) {
        companionGroups.add(j.group() + ":" + j.version());
        continue;
      }
      for (String[] dep : pomDependencies(read(pom), j.group(), j.version())) {
        String artifact = dep[0] + ":" + dep[1];
        List<Jar> candidates = byArtifact.get(artifact);
        if (chosen.containsKey(artifact) || candidates == null) continue;
        Jar best = null;
        for (Jar c : candidates) {
          if (c.version().equals(dep[2])) {
            best = c;
            break;
          }
          if (best == null || compareVersions(c.version(), best.version()) > 0) best = c;
        }
        chosen.put(artifact, best);
        work.add(best);
      }
    }
    for (Jar j : jars) {
      if (companionGroups.contains(j.group() + ":" + j.version())) chosen.putIfAbsent(j.artifact(), j);
    }
    Set<Path> out = new TreeSet<>();
    for (Jar j : chosen.values()) out.add(j.path());
    return new ArrayList<>(out);
  }

  private static final Pattern POM_SKIP = Pattern.compile(
      "(?s)<!--.*?-->|<dependencyManagement>.*?</dependencyManagement>|<build>.*?</build>|<profiles>.*?</profiles>"
          + "|<reporting>.*?</reporting>|<parent>.*?</parent>");
  private static final Pattern POM_DEPENDENCY = Pattern.compile("(?s)<dependency>(.*?)</dependency>");

  /**
   * {group, artifact, version or null} for each dependency a POM needs at run time: not test, provided, system or
   * optional ones. Versions it can't know (a parent's properties) are null.
   */
  static List<String[]> pomDependencies(String pom, String group, String version) {
    List<String[]> out = new ArrayList<>();
    Matcher m = POM_DEPENDENCY.matcher(POM_SKIP.matcher(pom).replaceAll(" "));
    while (m.find()) {
      String d = m.group(1);
      String scope = tag(d, "scope");
      if ("true".equals(tag(d, "optional")) || scope != null && !scope.equals("compile") && !scope.equals("runtime")) {
        continue;
      }
      String g = tag(d, "groupId");
      String a = tag(d, "artifactId");
      String v = tag(d, "version");
      if (g == null || a == null) continue;
      g = g.replace("${project.groupId}", group).replace("${pom.groupId}", group);
      if (v != null) v = v.replace("${project.version}", version).replace("${pom.version}", version);
      if (g.contains("${")) continue;
      out.add(new String[] {g, a, v == null || v.contains("${") || v.startsWith("[") ? null : v});
    }
    return out;
  }

  private static String tag(String xml, String name) {
    int i = xml.indexOf("<" + name + ">");
    if (i < 0) return null;
    int j = xml.indexOf("</" + name + ">", i);
    return j < 0 ? null : xml.substring(i + name.length() + 2, j).strip();
  }

  private static String read(Path f) {
    try {
      return Files.readString(f, StandardCharsets.ISO_8859_1);
    } catch (IOException e) {
      return "";
    }
  }

  /** Version order: numbers as numbers; a release above its pre-releases ({@code 7.0.0 > 7.0.0-RC1}). */
  static int compareVersions(String a, String b) {
    String[] x = a.split("[.\\-+_]");
    String[] y = b.split("[.\\-+_]");
    for (int i = 0; i < Math.max(x.length, y.length); i++) {
      if (i >= x.length) return isNumber(y[i]) ? -1 : 1; // 7.0 vs 7.0.1 → older; 7.0 vs 7.0-RC1 → newer
      if (i >= y.length) return isNumber(x[i]) ? 1 : -1;
      boolean nx = isNumber(x[i]);
      boolean ny = isNumber(y[i]);
      int c;
      if (nx && ny) c = Long.compare(Long.parseLong(x[i]), Long.parseLong(y[i]));
      else if (nx) c = 1; // 7.0.1 > 7.0.RC1
      else if (ny) c = -1;
      else c = x[i].compareToIgnoreCase(y[i]);
      if (c != 0) return c;
    }
    return 0;
  }

  private static boolean isNumber(String s) {
    return !s.isEmpty() && s.length() < 18 && s.chars().allMatch(Character::isDigit);
  }

  /** The packages a Java file imports (the leading lower-case names of each import). */
  static Set<String> importedPackages(String source) {
    Set<String> out = new HashSet<>();
    Matcher m = IMPORT.matcher(COMMENTS.matcher(source).replaceAll(" "));
    while (m.find()) {
      StringBuilder pkg = new StringBuilder();
      for (String part : m.group(1).split("\\.")) {
        if (part.isEmpty() || !Character.isLowerCase(part.charAt(0))) break;
        if (pkg.length() > 0) pkg.append('.');
        pkg.append(part);
      }
      if (pkg.indexOf(".") > 0) out.add(pkg.toString());
    }
    return out;
  }

  /** Packages the running JDK provides; never looked up in a cache (JIN-6.3). */
  static Set<String> jdkPackages() {
    Set<String> s = jdkPackages;
    if (s == null) {
      s = new HashSet<>();
      for (ModuleReference r : ModuleFinder.ofSystem().findAll()) s.addAll(r.descriptor().packages());
      jdkPackages = s;
    }
    return s;
  }
}
