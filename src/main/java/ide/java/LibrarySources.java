package ide.java;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.ModuleElement;
import javax.lang.model.element.PackageElement;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.TypeParameterElement;
import javax.lang.model.element.VariableElement;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.util.Elements;
import javax.tools.JavaFileObject;

/**
 * Read-only source for library types (JIN-3.3..3.5, D7): the JDK's {@code lib/src.zip}, a sources jar beside a
 * jar, or else an outline generated from the compiled class. The text is cached as a real file so tabs, Copy Path
 * and Copy Reference work as for project files; only types the user navigates to are written.
 */
public final class LibrarySources {
  /**
   * A library file on disk; {@code outline} when it holds generated signatures rather than real source, and then
   * {@code offset} is where the target's name is (for real source the caller parses it).
   */
  public record Opened(Path file, String text, boolean outline, int offset) {}

  private static final Path DEFAULT_ROOT = defaultRoot();

  private final Path root;
  private final Path jdkSrcZip;

  public LibrarySources(Path root, Path jdkSrcZip) {
    this.root = root.toAbsolutePath().normalize();
    this.jdkSrcZip = jdkSrcZip;
  }

  public static LibrarySources defaults() {
    return new LibrarySources(DEFAULT_ROOT, Path.of(System.getProperty("java.home"), "lib", "src.zip"));
  }

  /** Where library files are cached; tabs for files under it are read-only (JIN-3.6). */
  public static Path defaultRootPath() {
    return DEFAULT_ROOT;
  }

  private static Path defaultRoot() {
    Path home = Path.of(System.getProperty("user.home"));
    boolean mac = System.getProperty("os.name", "").toLowerCase().contains("mac");
    Path base = mac ? home.resolve("Library/Caches/AgenticIDE") : home.resolve(".cache/agenticide");
    return base.resolve("library-sources").toAbsolutePath().normalize();
  }

  public Path root() {
    return root;
  }

  public static boolean isLibraryFile(Path root, Path file) {
    return file.toAbsolutePath().normalize().startsWith(root);
  }

  /**
   * The file for {@code target}'s outermost type {@code top} (from a class file), writing it to the cache if
   * needed. Null when nothing can be produced.
   */
  public Opened open(Element target, TypeElement top, Elements elements) {
    JavaFileObject fo;
    try {
      fo = elements.getFileObjectOf(top) instanceof JavaFileObject j ? j : null;
    } catch (RuntimeException e) {
      fo = null;
    }
    String pkg = elements.getPackageOf(top).getQualifiedName().toString();
    String rel = (pkg.isEmpty() ? "" : pkg.replace('.', '/') + "/") + top.getSimpleName() + ".java";
    URI uri = fo == null ? null : fo.toUri();
    String origin;
    String text = null;
    if (uri != null && "jrt".equals(uri.getScheme())) {
      ModuleElement module = elements.getModuleOf(top);
      String mod = module == null || module.isUnnamed() ? firstSegment(uri.getPath()) : module.getQualifiedName().toString();
      origin = "jdk-" + Runtime.version().feature() + "-" + Runtime.version();
      text = readEntry(jdkSrcZip, mod + "/" + rel);
      if (text == null) text = readEntry(jdkSrcZip, rel); // JDK 8-style src.zip without module folders
      if (text != null) rel = mod + "/" + rel;
    } else if (uri != null && "jar".equals(uri.getScheme())) {
      Path jar = jarOf(uri);
      origin = jar == null ? "classes" : jar.getFileName() + "-" + Integer.toHexString(stamp(jar));
      if (jar != null) {
        for (Path sources : sourceJarsFor(jar)) {
          text = readEntry(sources, rel);
          if (text != null) break;
        }
      }
    } else {
      origin = "classes";
    }
    if (text != null) return write(root.resolve(origin).resolve(rel), text, false, -1);
    Outline o = outline(top, elements);
    return write(root.resolve("outline-" + origin).resolve(rel), o.text, true, o.offsetOf(target));
  }

  private static String firstSegment(String path) {
    String p = path.startsWith("/") ? path.substring(1) : path;
    int slash = p.indexOf('/');
    return slash < 0 ? p : p.substring(0, slash);
  }

  private Opened write(Path file, String text, boolean outline, int offset) {
    try {
      if (!Files.isRegularFile(file) || !Files.readString(file, StandardCharsets.UTF_8).equals(text)) {
        Files.createDirectories(file.getParent());
        if (Files.exists(file)) file.toFile().setWritable(true);
        Files.writeString(file, text, StandardCharsets.UTF_8);
        file.toFile().setWritable(false);
      }
      return new Opened(file, text, outline, offset);
    } catch (IOException | RuntimeException e) {
      return null;
    }
  }

  private static String readEntry(Path zip, String entry) {
    if (zip == null || !Files.isRegularFile(zip)) return null;
    try (ZipFile z = new ZipFile(zip.toFile())) {
      ZipEntry e = z.getEntry(entry);
      if (e == null) return null;
      try (InputStream in = z.getInputStream(e)) {
        return new String(in.readAllBytes(), StandardCharsets.UTF_8);
      }
    } catch (IOException e) {
      return null;
    }
  }

  static Path jarOf(URI uri) {
    String s = uri.toString();
    int bang = s.indexOf("!/");
    if (!s.startsWith("jar:") || bang < 0) return null;
    try {
      return Path.of(URI.create(s.substring(4, bang)));
    } catch (RuntimeException e) {
      return null;
    }
  }

  private static int stamp(Path jar) {
    try {
      return (jar.toAbsolutePath() + ":" + Files.getLastModifiedTime(jar).toMillis()).hashCode();
    } catch (IOException e) {
      return jar.toAbsolutePath().toString().hashCode();
    }
  }

  /** {@code x-sources.jar} / {@code x-src.jar} beside {@code x.jar}, or in a sibling folder (Gradle cache layout). */
  static List<Path> sourceJarsFor(Path jar) {
    String name = jar.getFileName().toString();
    String base = name.endsWith(".jar") ? name.substring(0, name.length() - 4) : name;
    List<String> names = List.of(base + "-sources.jar", base + "-src.jar");
    List<Path> out = new ArrayList<>();
    Path dir = jar.getParent();
    if (dir == null) return out;
    for (String n : names) if (Files.isRegularFile(dir.resolve(n))) out.add(dir.resolve(n));
    Path up = dir.getParent();
    if (out.isEmpty() && up != null) {
      try (DirectoryStream<Path> siblings = Files.newDirectoryStream(up, Files::isDirectory)) {
        int seen = 0;
        for (Path sib : siblings) {
          if (++seen > 50) break; // a Gradle version folder holds a few hash folders; don't walk big folders
          for (String n : names) if (Files.isRegularFile(sib.resolve(n))) out.add(sib.resolve(n));
        }
      } catch (IOException ignored) {
        // No siblings: no sources.
      }
    }
    return out;
  }

  // ---------------------------------------------------------------- outline (JIN-3.5)

  /** Java-like text for a compiled type, with the offset of each declared name. */
  static final class Outline {
    final StringBuilder sb = new StringBuilder();
    final java.util.IdentityHashMap<Element, Integer> names = new java.util.IdentityHashMap<>();
    String text;

    int offsetOf(Element el) {
      Integer at = names.get(el);
      if (at != null) return at;
      for (Element p = el; p != null; p = p.getEnclosingElement()) {
        at = names.get(p);
        if (at != null) return at;
      }
      return 0;
    }
  }

  static Outline outline(TypeElement top, Elements elements) {
    Outline o = new Outline();
    PackageElement pkg = elements.getPackageOf(top);
    o.sb.append("// Outline of ").append(top.getQualifiedName())
        .append(", generated from the compiled class (no source on disk). Read-only.\n\n");
    if (!pkg.isUnnamed()) o.sb.append("package ").append(pkg.getQualifiedName()).append(";\n\n");
    type(o, top, "");
    o.text = o.sb.toString();
    return o;
  }

  private static void type(Outline o, TypeElement t, String indent) {
    StringBuilder sb = o.sb;
    sb.append(indent).append(modifiers(t));
    sb.append(switch (t.getKind()) {
      case INTERFACE -> "interface ";
      case ENUM -> "enum ";
      case ANNOTATION_TYPE -> "@interface ";
      case RECORD -> "record ";
      default -> "class ";
    });
    o.names.put(t, sb.length());
    sb.append(t.getSimpleName()).append(typeParams(t.getTypeParameters()));
    TypeMirror sup = t.getSuperclass();
    if (t.getKind() == ElementKind.CLASS && sup.getKind() != TypeKind.NONE && !sup.toString().equals("java.lang.Object")) {
      sb.append(" extends ").append(JavaAnalyzer.simple(sup.toString()));
    }
    if (!t.getInterfaces().isEmpty()) {
      sb.append(t.getKind() == ElementKind.INTERFACE ? " extends " : " implements ");
      List<String> names = new ArrayList<>();
      for (TypeMirror i : t.getInterfaces()) names.add(JavaAnalyzer.simple(i.toString()));
      sb.append(String.join(", ", names));
    }
    sb.append(" {\n");
    String in = indent + "  ";
    for (Element m : t.getEnclosedElements()) {
      if (m.getModifiers().contains(Modifier.PRIVATE)) continue;
      switch (m.getKind()) {
        case ENUM_CONSTANT -> {
          sb.append(in);
          o.names.put(m, sb.length());
          sb.append(m.getSimpleName()).append(",\n");
        }
        case FIELD -> {
          VariableElement v = (VariableElement) m;
          sb.append(in).append(modifiers(v)).append(JavaAnalyzer.simple(v.asType().toString())).append(' ');
          o.names.put(m, sb.length());
          sb.append(v.getSimpleName());
          if (v.getConstantValue() != null) sb.append(" = ").append(constant(v.getConstantValue()));
          sb.append(";\n");
        }
        case CONSTRUCTOR, METHOD -> {
          ExecutableElement x = (ExecutableElement) m;
          sb.append(in).append(modifiers(x));
          if (!x.getTypeParameters().isEmpty()) sb.append(typeParams(x.getTypeParameters())).append(' ');
          if (x.getKind() == ElementKind.METHOD) sb.append(JavaAnalyzer.simple(x.getReturnType().toString())).append(' ');
          o.names.put(m, sb.length());
          sb.append(x.getKind() == ElementKind.CONSTRUCTOR ? t.getSimpleName() : x.getSimpleName()).append('(');
          List<String> params = new ArrayList<>();
          List<? extends VariableElement> ps = x.getParameters();
          for (int i = 0; i < ps.size(); i++) {
            String type = JavaAnalyzer.simple(ps.get(i).asType().toString());
            if (x.isVarArgs() && i == ps.size() - 1 && type.endsWith("[]")) type = type.substring(0, type.length() - 2) + "...";
            params.add(type + " " + ps.get(i).getSimpleName());
          }
          sb.append(String.join(", ", params)).append(')');
          if (!x.getThrownTypes().isEmpty()) {
            List<String> thrown = new ArrayList<>();
            for (TypeMirror th : x.getThrownTypes()) thrown.add(JavaAnalyzer.simple(th.toString()));
            sb.append(" throws ").append(String.join(", ", thrown));
          }
          sb.append(";\n");
        }
        case CLASS, INTERFACE, ENUM, RECORD, ANNOTATION_TYPE -> {
          sb.append('\n');
          type(o, (TypeElement) m, in);
        }
        default -> {}
      }
    }
    sb.append(indent).append("}\n");
  }

  private static String modifiers(Element e) {
    StringBuilder s = new StringBuilder();
    for (Modifier m : e.getModifiers()) {
      if (e.getEnclosingElement() instanceof TypeElement owner && owner.getKind() == ElementKind.INTERFACE
          && (m == Modifier.PUBLIC || m == Modifier.ABSTRACT)) {
        continue;
      }
      s.append(m).append(' ');
    }
    return s.toString();
  }

  private static String typeParams(List<? extends TypeParameterElement> tps) {
    if (tps.isEmpty()) return "";
    List<String> names = new ArrayList<>();
    for (TypeParameterElement tp : tps) {
      String bounds = "";
      List<String> bs = new ArrayList<>();
      for (TypeMirror b : tp.getBounds()) if (!b.toString().equals("java.lang.Object")) bs.add(JavaAnalyzer.simple(b.toString()));
      if (!bs.isEmpty()) bounds = " extends " + String.join(" & ", bs);
      names.add(tp.getSimpleName() + bounds);
    }
    return "<" + String.join(", ", names) + ">";
  }

  private static String constant(Object v) {
    if (v instanceof String s) return '"' + s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + '"';
    if (v instanceof Character c) return "'" + c + "'";
    if (v instanceof Long l) return l + "L";
    if (v instanceof Float f) return f + "f";
    return String.valueOf(v);
  }
}
