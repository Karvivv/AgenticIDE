package ide.java;

import com.sun.source.tree.ClassTree;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.ErroneousTree;
import com.sun.source.tree.IdentifierTree;
import com.sun.source.tree.ImportTree;
import com.sun.source.tree.MemberReferenceTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.JavacTask;
import com.sun.source.util.SourcePositions;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreePathScanner;
import com.sun.source.util.Trees;
import java.io.Closeable;
import java.io.IOException;
import java.io.Writer;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.PackageElement;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.VariableElement;
import javax.lang.model.type.ArrayType;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.ExecutableType;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.type.TypeVariable;
import javax.lang.model.util.Elements;
import javax.lang.model.util.Types;
import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.SimpleJavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.StandardLocation;
import javax.tools.ToolProvider;

/**
 * Java intellisense on the JDK's own compiler (D3, design: Analysis). Not thread-safe: use from the analysis
 * thread only. Each call analyses the editor's in-memory text; other files come from the source path on demand.
 */
public final class JavaAnalyzer implements Closeable {
  static final String PLACEHOLDER = "__ideCompletion__";
  private static final int MAX_ITEMS = 200;
  private static final List<String> OPTIONS =
      List.of(
          "-proc:none", "-implicit:none", "-Xlint:none", "-Xprefer:source", "-g:none",
          "-XDshould-stop.at=FLOW", "-XDshould-stop.ifError=FLOW", "-XDshould-stop.ifNoError=FLOW",
          "-Xmaxerrs", "500", "-Xmaxwarns", "100");
  private static final List<String> KEYWORDS =
      List.of(
          "abstract", "assert", "boolean", "break", "byte", "case", "catch", "char", "class", "continue", "default",
          "do", "double", "else", "enum", "extends", "final", "finally", "float", "for", "if", "implements", "import",
          "instanceof", "int", "interface", "long", "new", "null", "package", "private", "protected", "public",
          "record", "return", "short", "static", "super", "switch", "synchronized", "this", "throw", "throws", "true",
          "false", "try", "var", "void", "volatile", "while", "yield");
  private static final Pattern PACKAGE_PREFIX = Pattern.compile("\\b(?:[a-z_$][\\w$]*\\.)+(?=[A-Za-z_$])");

  private final JavaCompiler javac;
  private final StandardJavaFileManager files;
  private final LibrarySources library;
  private final List<Path> sourceRoots;

  public JavaAnalyzer(JavaProject project) {
    this(project, LibrarySources.defaults());
  }

  public JavaAnalyzer(JavaProject project, LibrarySources library) {
    this.library = library;
    this.sourceRoots = project.sourceRoots();
    javac = ToolProvider.getSystemJavaCompiler();
    if (javac == null) throw new IllegalStateException("Java intellisense needs a JDK (jdk.compiler), not a JRE");
    files = javac.getStandardFileManager(null, Locale.getDefault(), StandardCharsets.UTF_8);
    try {
      files.setLocationFromPaths(StandardLocation.SOURCE_PATH, project.sourceRoots());
      files.setLocationFromPaths(StandardLocation.CLASS_PATH, project.classpath());
    } catch (IOException e) {
      throw new IllegalStateException(e);
    }
  }

  public static boolean available() {
    return ToolProvider.getSystemJavaCompiler() != null;
  }

  @Override
  public void close() throws IOException {
    files.close();
  }

  // ---------------------------------------------------------------- analysis

  private static final class Source extends SimpleJavaFileObject {
    private final String text;

    Source(URI uri, String text) {
      super(uri, Kind.SOURCE);
      this.text = text;
    }

    @Override
    public CharSequence getCharContent(boolean ignoreEncodingErrors) {
      return text;
    }
  }

  private record Analysis(
      JavacTask task, CompilationUnitTree unit, Trees trees, Elements elements, Types types,
      List<Diagnostic<? extends JavaFileObject>> diagnostics) {}

  private Analysis analyze(Path file, String text) {
    DiagnosticCollector<JavaFileObject> collector = new DiagnosticCollector<>();
    Source source = new Source(file.toAbsolutePath().toUri(), text);
    JavacTask task =
        (JavacTask) javac.getTask(Writer.nullWriter(), files, collector, OPTIONS, null, List.of(source));
    CompilationUnitTree unit;
    try {
      unit = task.parse().iterator().next();
    } catch (IOException e) {
      throw new IllegalStateException(e);
    }
    try {
      task.analyze();
    } catch (Throwable t) {
      // javac can trip over badly broken code; keep whatever was attributed.
    }
    return new Analysis(task, unit, Trees.instance(task), task.getElements(), task.getTypes(), collector.getDiagnostics());
  }

  // ---------------------------------------------------------------- problems (JIN-4)

  public List<Problem> problems(Path file, String text) {
    Analysis a = analyze(file, text);
    URI uri = file.toAbsolutePath().toUri();
    List<Problem> out = new ArrayList<>();
    for (Diagnostic<? extends JavaFileObject> d : a.diagnostics()) {
      if (d.getSource() == null || !d.getSource().toUri().equals(uri)) continue;
      Problem.Kind kind;
      switch (d.getKind()) {
        case ERROR -> kind = isUnresolved(d.getCode()) ? Problem.Kind.UNRESOLVED : Problem.Kind.ERROR;
        case WARNING, MANDATORY_WARNING -> kind = Problem.Kind.WARNING;
        default -> {
          continue;
        }
      }
      int start = (int) (d.getStartPosition() >= 0 ? d.getStartPosition() : d.getPosition());
      int end = (int) d.getEndPosition();
      if (start < 0) start = 0;
      if (start >= text.length()) start = Math.max(0, text.length() - 1);
      if (end <= start) end = Math.min(text.length(), start + 1);
      out.add(new Problem(start, end, kind, d.getMessage(Locale.getDefault())));
    }
    return out;
  }

  static boolean isUnresolved(String code) {
    return code != null
        && (code.startsWith("compiler.err.cant.resolve") || code.equals("compiler.err.doesnt.exist")
            || code.startsWith("compiler.err.cant.access"));
  }

  // ---------------------------------------------------------------- completion (JIN-2)

  public Completion.Result complete(Path file, String text, int offset) {
    offset = Math.max(0, Math.min(offset, text.length()));
    int start = offset;
    while (start > 0 && Character.isJavaIdentifierPart(text.charAt(start - 1))) start--;
    String prefix = text.substring(start, offset);
    String rest = text.substring(offset);
    String patched = text.substring(0, start) + PLACEHOLDER + closer(rest) + rest;
    Analysis a = analyze(file, patched);
    TreePath path = findPlaceholder(a.unit());
    if (path == null) return new Completion.Result(start, List.of());
    Map<String, Completion> items = new LinkedHashMap<>();
    try {
      if (path.getLeaf() instanceof MemberSelectTree select) {
        members(a, path, select, items);
      } else if (path.getLeaf() instanceof IdentifierTree) {
        scope(a, path, items);
      }
    } catch (RuntimeException e) {
      // Incomplete attribution: offer what was collected.
    }
    return new Completion.Result(start, rank(items.values(), prefix));
  }

  /**
   * What to append after the placeholder so the line parses as a statement. "x.ph;" is "not a statement" and
   * javac drops it into an erroneous tree, but "x.ph();" is a valid call whose receiver still gets attributed.
   */
  static String closer(String rest) {
    if (!rest.isEmpty() && Character.isJavaIdentifierPart(rest.charAt(0))) return "";
    for (int i = 0; i < rest.length(); i++) {
      char c = rest.charAt(i);
      if (Character.isWhitespace(c)) continue;
      return ")],;.([=+-*/&|?:<>!%^".indexOf(c) < 0 ? "();" : "";
    }
    return "();";
  }

  private static TreePath findPlaceholder(CompilationUnitTree unit) {
    return new TreePathScanner<TreePath, Void>() {
      @Override
      public TreePath visitIdentifier(IdentifierTree node, Void v) {
        return node.getName().toString().startsWith(PLACEHOLDER) ? getCurrentPath() : null;
      }

      @Override
      public TreePath visitMemberSelect(MemberSelectTree node, Void v) {
        if (node.getIdentifier().toString().startsWith(PLACEHOLDER)) return getCurrentPath();
        return super.visitMemberSelect(node, v);
      }

      @Override
      public TreePath visitErroneous(ErroneousTree node, Void v) {
        return scan(node.getErrorTrees(), v);
      }

      @Override
      public TreePath reduce(TreePath a, TreePath b) {
        return a != null ? a : b;
      }
    }.scan(unit, null);
  }

  private void members(Analysis a, TreePath path, MemberSelectTree select, Map<String, Completion> out) {
    TreePath exprPath = new TreePath(path, select.getExpression());
    Element target = a.trees().getElement(exprPath);
    com.sun.source.tree.Scope scope = a.trees().getScope(path);
    if (target instanceof PackageElement pkg) {
      for (Element e : pkg.getEnclosedElements()) {
        if (e instanceof TypeElement t && a.trees().isAccessible(scope, t)) add(out, type(t));
      }
      return;
    }
    boolean staticContext = target instanceof TypeElement;
    TypeMirror type = a.trees().getTypeMirror(exprPath);
    if (type == null) return;
    if (type instanceof TypeVariable tv) type = tv.getUpperBound();
    if (type instanceof ArrayType) {
      add(out, new Completion("length", "length", "length", "int", Completion.Kind.FIELD, 0));
      type = a.elements().getTypeElement("java.lang.Object").asType();
    }
    if (type.getKind() != TypeKind.DECLARED) return;
    DeclaredType declared = (DeclaredType) type;
    TypeElement owner = (TypeElement) declared.asElement();
    for (Element m : a.elements().getAllMembers(owner)) {
      ElementKind k = m.getKind();
      if (k == ElementKind.CONSTRUCTOR || k == ElementKind.STATIC_INIT || k == ElementKind.INSTANCE_INIT) continue;
      boolean isStatic = m.getModifiers().contains(Modifier.STATIC);
      boolean isType = m instanceof TypeElement;
      if (staticContext && !isStatic && !isType) continue;
      if (!staticContext && isType) continue;
      if (!isAccessible(a, scope, m, declared)) continue;
      add(out, member(a, m, declared));
    }
    if (staticContext) add(out, new Completion("class", "class", "class", "Class", Completion.Kind.KEYWORD, 0));
  }

  private static boolean isAccessible(Analysis a, com.sun.source.tree.Scope scope, Element m, DeclaredType site) {
    try {
      return m instanceof TypeElement t ? a.trees().isAccessible(scope, t) : a.trees().isAccessible(scope, m, site);
    } catch (RuntimeException e) {
      return m.getModifiers().contains(Modifier.PUBLIC);
    }
  }

  private void scope(Analysis a, TreePath path, Map<String, Completion> out) {
    com.sun.source.tree.Scope scope = a.trees().getScope(path);
    boolean staticMethod =
        scope.getEnclosingMethod() != null && scope.getEnclosingMethod().getModifiers().contains(Modifier.STATIC);
    for (com.sun.source.tree.Scope s = scope; s != null; s = s.getEnclosingScope()) {
      for (Element e : s.getLocalElements()) {
        if (e.getSimpleName().toString().startsWith(PLACEHOLDER)) continue;
        if (e instanceof VariableElement v && isLocal(v)) add(out, local(v));
      }
    }
    boolean innermost = true;
    for (TypeElement c = scope.getEnclosingClass(); c != null; c = enclosingType(c)) {
      DeclaredType site = (DeclaredType) c.asType();
      for (Element m : a.elements().getAllMembers(c)) {
        ElementKind k = m.getKind();
        if (k == ElementKind.CONSTRUCTOR || k == ElementKind.STATIC_INIT || k == ElementKind.INSTANCE_INIT) continue;
        if (innermost && staticMethod && !m.getModifiers().contains(Modifier.STATIC) && !(m instanceof TypeElement)) continue;
        if (!isAccessible(a, scope, m, site)) continue;
        add(out, m instanceof TypeElement t ? type(t) : member(a, m, site));
      }
      innermost = false;
    }
    for (ImportTree imp : a.unit().getImports()) {
      String q = imp.getQualifiedIdentifier().toString();
      boolean star = q.endsWith(".*");
      String name = star ? q.substring(0, q.length() - 2) : q;
      if (imp.isStatic()) {
        String owner = star ? name : name.substring(0, Math.max(0, name.lastIndexOf('.')));
        String member = star ? null : name.substring(name.lastIndexOf('.') + 1);
        TypeElement t = a.elements().getTypeElement(owner);
        if (t == null) continue;
        for (Element m : a.elements().getAllMembers(t)) {
          if (!m.getModifiers().contains(Modifier.STATIC)) continue;
          if (member != null && !m.getSimpleName().contentEquals(member)) continue;
          add(out, member(a, m, (DeclaredType) t.asType()));
        }
      } else if (star) {
        PackageElement p = a.elements().getPackageElement(name);
        if (p != null) addTypes(a, scope, p, out);
      } else {
        TypeElement t = a.elements().getTypeElement(name);
        if (t != null) add(out, type(t));
      }
    }
    PackageElement own =
        a.unit().getPackageName() == null
            ? null
            : a.elements().getPackageElement(a.unit().getPackageName().toString());
    if (own != null) addTypes(a, scope, own, out);
    PackageElement lang = a.elements().getPackageElement("java.lang");
    if (lang != null) addTypes(a, scope, lang, out);
    for (String k : KEYWORDS) add(out, new Completion(k, k, k, "", Completion.Kind.KEYWORD, 0));
  }

  private static boolean isLocal(VariableElement v) {
    return switch (v.getKind()) {
      case LOCAL_VARIABLE, PARAMETER, EXCEPTION_PARAMETER, RESOURCE_VARIABLE, BINDING_VARIABLE -> true;
      default -> false;
    };
  }

  private static TypeElement enclosingType(Element e) {
    for (Element p = e.getEnclosingElement(); p != null; p = p.getEnclosingElement()) {
      if (p instanceof TypeElement t) return t;
    }
    return null;
  }

  private void addTypes(Analysis a, com.sun.source.tree.Scope scope, PackageElement p, Map<String, Completion> out) {
    for (Element e : p.getEnclosedElements()) {
      if (e instanceof TypeElement t && isAccessibleType(a, scope, t)) add(out, type(t));
    }
  }

  private static boolean isAccessibleType(Analysis a, com.sun.source.tree.Scope scope, TypeElement t) {
    try {
      return a.trees().isAccessible(scope, t);
    } catch (RuntimeException e) {
      return t.getModifiers().contains(Modifier.PUBLIC);
    }
  }

  private static void add(Map<String, Completion> out, Completion c) {
    if (c != null && !c.name().startsWith(PLACEHOLDER)) out.putIfAbsent(c.kind() + ":" + c.label(), c);
  }

  private static Completion local(VariableElement v) {
    String n = v.getSimpleName().toString();
    return new Completion(n, n, n, simple(v.asType().toString()), Completion.Kind.LOCAL, 0);
  }

  private static Completion type(TypeElement t) {
    String n = t.getSimpleName().toString();
    if (n.isEmpty()) return null;
    String pkg = t.getQualifiedName().toString();
    pkg = pkg.length() > n.length() ? pkg.substring(0, pkg.length() - n.length() - 1) : "";
    return new Completion(n, n, n, pkg, Completion.Kind.TYPE, 0);
  }

  private static Completion member(Analysis a, Element m, DeclaredType site) {
    String n = m.getSimpleName().toString();
    if (m instanceof ExecutableElement method) {
      TypeMirror t;
      try {
        t = a.types().asMemberOf(site, method);
      } catch (RuntimeException e) {
        t = method.asType();
      }
      List<String> params = new ArrayList<>();
      String ret;
      if (t instanceof ExecutableType et) {
        for (TypeMirror p : et.getParameterTypes()) params.add(simple(p.toString()));
        ret = simple(et.getReturnType().toString());
      } else {
        for (VariableElement p : method.getParameters()) params.add(simple(p.asType().toString()));
        ret = simple(method.getReturnType().toString());
      }
      if (method.isVarArgs() && !params.isEmpty()) {
        String last = params.remove(params.size() - 1);
        params.add(last.endsWith("[]") ? last.substring(0, last.length() - 2) + "..." : last);
      }
      String label = n + "(" + String.join(", ", params) + ")";
      return new Completion(label, n, n + "()", ret, Completion.Kind.METHOD, params.isEmpty() ? 0 : 1);
    }
    if (m instanceof TypeElement t) return type(t);
    TypeMirror t;
    try {
      t = a.types().asMemberOf(site, m);
    } catch (RuntimeException e) {
      t = m.asType();
    }
    return new Completion(n, n, n, simple(t.toString()), Completion.Kind.FIELD, 0);
  }

  /** "java.util.List<java.lang.String>" → "List<String>". */
  static String simple(String type) {
    return PACKAGE_PREFIX.matcher(type).replaceAll("");
  }

  private static List<Completion> rank(Iterable<Completion> all, String prefix) {
    List<Completion> out = new ArrayList<>();
    for (Completion c : all) {
      if (prefix.isEmpty() || c.name().regionMatches(true, 0, prefix, 0, prefix.length())) out.add(c);
    }
    out.sort(
        Comparator.comparingInt((Completion c) -> prefix.isEmpty() || c.name().startsWith(prefix) ? 0 : 1)
            .thenComparingInt(c -> kindOrder(c.kind()))
            .thenComparing(Completion::name, String.CASE_INSENSITIVE_ORDER)
            .thenComparing(Completion::label));
    return out.size() > MAX_ITEMS ? List.copyOf(out.subList(0, MAX_ITEMS)) : out;
  }

  private static int kindOrder(Completion.Kind k) {
    return switch (k) {
      case LOCAL -> 0;
      case FIELD, METHOD -> 1;
      case TYPE, PACKAGE -> 2;
      case KEYWORD -> 3;
    };
  }

  // ---------------------------------------------------------------- definition (JIN-3)

  public Definition definition(Path file, String text, int offset) {
    int s = Math.max(0, Math.min(offset, text.length()));
    int e = s;
    while (s > 0 && Character.isJavaIdentifierPart(text.charAt(s - 1))) s--;
    while (e < text.length() && Character.isJavaIdentifierPart(text.charAt(e))) e++;
    if (s == e) return new Definition.None();
    String word = text.substring(s, e);
    Analysis a = analyze(file, text);
    TreePath at = pathAt(a, s, e, word);
    if (at == null) return new Definition.None();
    Element el;
    try {
      el = a.trees().getElement(at);
    } catch (RuntimeException ex) {
      el = null;
    }
    if (el == null) return new Definition.None();
    TreePath decl = null;
    try {
      decl = a.trees().getPath(el);
    } catch (RuntimeException ignored) {
      // Not from source.
    }
    if (decl != null) {
      CompilationUnitTree unit = decl.getCompilationUnit();
      URI uri = unit.getSourceFile().toUri();
      String declText;
      try {
        declText = unit == a.unit() ? text : unit.getSourceFile().getCharContent(true).toString();
      } catch (IOException ex) {
        return new Definition.External(qualifiedName(el));
      }
      Path target = unit == a.unit() ? file.toAbsolutePath() : Path.of(uri);
      return new Definition.Source(target, nameOffset(a.trees().getSourcePositions(), unit, decl.getLeaf(), el, declText));
    }
    Definition fromFile = findInSourceFile(a, el);
    return fromFile != null ? fromFile : library(a, el);
  }

  /** The smallest identifier-like tree covering [s, e) whose name is {@code word}. */
  private static TreePath pathAt(Analysis a, int s, int e, String word) {
    SourcePositions pos = a.trees().getSourcePositions();
    CompilationUnitTree unit = a.unit();
    TreePath[] best = {null};
    long[] bestSpan = {Long.MAX_VALUE};
    new TreePathScanner<Void, Void>() {
      @Override
      public Void scan(Tree tree, Void v) {
        if (tree == null) return null;
        long ts = pos.getStartPosition(unit, tree);
        long te = pos.getEndPosition(unit, tree);
        if (ts >= 0 && te >= 0 && (ts > s || te < e)) return null; // doesn't cover the word: skip subtree
        return super.scan(tree, v);
      }

      private void consider(Tree node, boolean matches) {
        if (!matches) return;
        long ts = pos.getStartPosition(unit, node);
        long te = pos.getEndPosition(unit, node);
        if (ts < 0 || te < 0) return;
        if (te - ts < bestSpan[0]) {
          bestSpan[0] = te - ts;
          best[0] = getCurrentPath();
        }
      }

      @Override
      public Void visitIdentifier(IdentifierTree node, Void v) {
        consider(node, node.getName().contentEquals(word));
        return super.visitIdentifier(node, v);
      }

      @Override
      public Void visitMemberSelect(MemberSelectTree node, Void v) {
        consider(node, node.getIdentifier().contentEquals(word) && pos.getEndPosition(unit, node) == e);
        return super.visitMemberSelect(node, v);
      }

      @Override
      public Void visitMemberReference(MemberReferenceTree node, Void v) {
        consider(node, node.getName().contentEquals(word));
        return super.visitMemberReference(node, v);
      }

      @Override
      public Void visitVariable(VariableTree node, Void v) {
        consider(node, node.getName().contentEquals(word));
        return super.visitVariable(node, v);
      }

      @Override
      public Void visitMethod(MethodTree node, Void v) {
        consider(node, node.getName().contentEquals(word));
        return super.visitMethod(node, v);
      }

      @Override
      public Void visitClass(ClassTree node, Void v) {
        consider(node, node.getSimpleName().contentEquals(word));
        return super.visitClass(node, v);
      }
    }.scan(unit, null);
    return best[0];
  }

  /** Offset of the declared name inside a declaration tree. */
  private static int nameOffset(SourcePositions pos, CompilationUnitTree unit, Tree decl, Element el, String text) {
    int start = (int) pos.getStartPosition(unit, decl);
    int end = (int) pos.getEndPosition(unit, decl);
    if (start < 0) return 0;
    if (end < start || end > text.length()) end = text.length();
    String name = el.getKind() == ElementKind.CONSTRUCTOR ? el.getEnclosingElement().getSimpleName().toString()
        : el.getSimpleName().toString();
    int from = start;
    Tree after = null;
    if (decl instanceof MethodTree m) after = m.getReturnType() != null ? m.getReturnType() : m.getModifiers();
    else if (decl instanceof VariableTree v) after = v.getType() != null ? v.getType() : v.getModifiers();
    else if (decl instanceof ClassTree c) after = c.getModifiers();
    if (after != null) {
      long ae = pos.getEndPosition(unit, after);
      if (ae > from && ae <= end) from = (int) ae;
    }
    Matcher m = Pattern.compile("(?<![\\w$])" + Pattern.quote(name) + "(?![\\w$])").matcher(text);
    m.region(from, end);
    return m.find() ? m.start() : start;
  }

  // ---------------------------------------------------------------- usages (JIN-5)

  private static final int USAGE_BATCH = 150;
  private static final long MAX_SCAN_BYTES = 2_000_000;

  /** Every project usage of the symbol at {@code offset}, resolved by javac; the declaration is not listed. */
  public Usages usages(Path file, String text, int offset) {
    int s = Math.max(0, Math.min(offset, text.length()));
    int e = s;
    while (s > 0 && Character.isJavaIdentifierPart(text.charAt(s - 1))) s--;
    while (e < text.length() && Character.isJavaIdentifierPart(text.charAt(e))) e++;
    if (s == e) return Usages.NONE;
    String word = text.substring(s, e);
    Analysis a = analyze(file, text);
    TreePath at = pathAt(a, s, e, word);
    if (at == null) return Usages.NONE;
    Element el;
    try {
      el = a.trees().getElement(at);
    } catch (RuntimeException ex) {
      el = null;
    }
    if (el == null) return Usages.NONE;
    String name = el.getKind() == ElementKind.CONSTRUCTOR
        ? el.getEnclosingElement().getSimpleName().toString() : el.getSimpleName().toString();
    Path self = file.toAbsolutePath().normalize();
    List<Usages.Usage> out = new ArrayList<>();
    String key = usageKey(el, a.types());
    Element target = el;
    if (key == null) {
      // Locals, parameters and the like: identity, and only in this file (JIN-5.3).
      collect(a.trees(), a.unit(), self, text, name, x -> x == target, out);
      return new Usages(name, out);
    }
    collect(a.trees(), a.unit(), self, text, name, x -> key.equals(usageKey(x, a.types())), out);
    Pattern wordRe = Pattern.compile("(?<![\\w$])" + Pattern.quote(name) + "(?![\\w$])");
    List<Path> candidates = new ArrayList<>();
    for (Path root : sourceRoots) {
      try (java.util.stream.Stream<Path> walk = java.nio.file.Files.walk(root)) {
        walk.filter(p -> p.toString().endsWith(".java") && java.nio.file.Files.isRegularFile(p))
            .map(p -> p.toAbsolutePath().normalize())
            .filter(p -> !p.equals(self))
            .forEach(candidates::add);
      } catch (IOException | java.io.UncheckedIOException ignored) {
        // Unreadable root: search the others.
      }
    }
    List<Path> matching = new ArrayList<>();
    for (Path p : new java.util.LinkedHashSet<>(candidates)) {
      try {
        if (java.nio.file.Files.size(p) > MAX_SCAN_BYTES) continue;
        if (wordRe.matcher(java.nio.file.Files.readString(p, StandardCharsets.UTF_8)).find()) matching.add(p);
      } catch (IOException | RuntimeException ignored) {
        // Unreadable or not UTF-8: skip.
      }
    }
    for (int i = 0; i < matching.size(); i += USAGE_BATCH) {
      List<Path> batch = matching.subList(i, Math.min(matching.size(), i + USAGE_BATCH));
      JavacTask task = (JavacTask) javac.getTask(Writer.nullWriter(), files, d -> {}, OPTIONS, null,
          files.getJavaFileObjectsFromPaths(batch));
      Iterable<? extends CompilationUnitTree> units;
      try {
        units = task.parse();
        task.analyze();
      } catch (Throwable t) {
        continue;
      }
      Trees trees = Trees.instance(task);
      Types types = task.getTypes();
      for (CompilationUnitTree unit : units) {
        try {
          String unitText = unit.getSourceFile().getCharContent(true).toString();
          collect(trees, unit, Path.of(unit.getSourceFile().toUri()), unitText, name,
              x -> key.equals(usageKey(x, types)), out);
        } catch (IOException | RuntimeException ignored) {
          // One broken file doesn't stop the search.
        }
      }
    }
    out.sort(Comparator.comparing((Usages.Usage u) -> u.file().toString()).thenComparingInt(Usages.Usage::offset));
    return new Usages(qualifiedName(el), out);
  }

  /** A key that is equal for the same symbol across javac tasks; null for symbols local to one file. */
  static String usageKey(Element el, Types types) {
    if (el == null) return null;
    return switch (el.getKind()) {
      case CLASS, INTERFACE, ENUM, RECORD, ANNOTATION_TYPE -> "T:" + ((TypeElement) el).getQualifiedName();
      case METHOD, CONSTRUCTOR -> {
        ExecutableElement m = (ExecutableElement) el;
        List<String> params = new ArrayList<>();
        for (VariableElement p : m.getParameters()) params.add(types.erasure(p.asType()).toString());
        yield "M:" + owner(el) + "#" + m.getSimpleName() + "(" + String.join(",", params) + ")";
      }
      case FIELD, ENUM_CONSTANT -> "F:" + owner(el) + "#" + el.getSimpleName();
      default -> null;
    };
  }

  private static String owner(Element el) {
    return el.getEnclosingElement() instanceof TypeElement t ? t.getQualifiedName().toString() : "";
  }

  /** Adds each reference to {@code name} in {@code unit} whose element passes {@code same}. */
  private static void collect(Trees trees, CompilationUnitTree unit, Path file, String text, String name,
      java.util.function.Predicate<Element> same, List<Usages.Usage> out) {
    SourcePositions pos = trees.getSourcePositions();
    new TreePathScanner<Void, Void>() {
      private void check(Tree node, long nameEnd) {
        int start = (int) (nameEnd - name.length());
        if (nameEnd < 0 || start < 0 || nameEnd > text.length() || !text.startsWith(name, start)) return;
        Element x;
        try {
          x = trees.getElement(getCurrentPath());
        } catch (RuntimeException e) {
          return;
        }
        if (x != null && same.test(x)) out.add(usage(file, text, start));
      }

      @Override
      public Void visitIdentifier(IdentifierTree node, Void v) {
        if (node.getName().contentEquals(name)) check(node, pos.getEndPosition(unit, node));
        return super.visitIdentifier(node, v);
      }

      @Override
      public Void visitMemberSelect(MemberSelectTree node, Void v) {
        if (node.getIdentifier().contentEquals(name)) check(node, pos.getEndPosition(unit, node));
        return super.visitMemberSelect(node, v);
      }

      @Override
      public Void visitMemberReference(MemberReferenceTree node, Void v) {
        if (node.getName().contentEquals(name)) check(node, pos.getEndPosition(unit, node));
        return super.visitMemberReference(node, v);
      }

      @Override
      public Void visitNewClass(com.sun.source.tree.NewClassTree node, Void v) {
        Tree id = node.getIdentifier();
        if (id instanceof com.sun.source.tree.ParameterizedTypeTree pt) id = pt.getType();
        long idEnd = pos.getEndPosition(unit, id);
        if (idEnd > 0) check(node, idEnd);
        return super.visitNewClass(node, v);
      }
    }.scan(unit, null);
  }

  private static Usages.Usage usage(Path file, String text, int offset) {
    int line = 1;
    int lineStart = 0;
    for (int i = 0; i < offset; i++) {
      if (text.charAt(i) == '\n') {
        line++;
        lineStart = i + 1;
      }
    }
    int lineEnd = text.indexOf('\n', offset);
    String lineText = text.substring(lineStart, lineEnd < 0 ? text.length() : lineEnd).strip();
    if (lineText.length() > 200) lineText = lineText.substring(0, 200) + "…";
    return new Usages.Usage(file, offset, line, lineText);
  }

  /** Fallback when javac kept no tree: the element's source file on disk, or a library file (D7). */
  private Definition findInSourceFile(Analysis a, Element el) {
    TypeElement top = outermost(el);
    if (top == null) return null;
    JavaFileObject fo;
    try {
      fo = a.elements().getFileObjectOf(top) instanceof JavaFileObject j ? j : null;
    } catch (RuntimeException e) {
      return null;
    }
    if (fo == null || fo.getKind() != JavaFileObject.Kind.SOURCE || !"file".equals(fo.toUri().getScheme())) return null;
    try {
      String text = fo.getCharContent(true).toString();
      return new Definition.Source(Path.of(fo.toUri()), Math.max(0, declarationOffset(text, fo.toUri(), el, a.types())));
    } catch (IOException | RuntimeException e) {
      return null;
    }
  }

  /** JIN-3.3..3.5: JDK source from src.zip, a sources jar, or a generated outline, opened read-only. */
  private Definition library(Analysis a, Element el) {
    TypeElement top = outermost(el);
    if (top == null) return new Definition.External(qualifiedName(el));
    LibrarySources.Opened o;
    try {
      o = library.open(el, top, a.elements());
    } catch (RuntimeException e) {
      o = null;
    }
    if (o == null) return new Definition.External(qualifiedName(el));
    int offset = o.outline() ? o.offset() : declarationOffset(o.text(), o.file().toUri(), el, a.types());
    return new Definition.Source(o.file(), Math.max(0, offset));
  }

  private static TypeElement outermost(Element el) {
    TypeElement top = null;
    for (Element p = el; p != null; p = p.getEnclosingElement()) if (p instanceof TypeElement t) top = t;
    return top;
  }

  /**
   * Parses {@code text} (no attribution) and finds the declaration of {@code el} by kind, name, enclosing type
   * and parameters; -1 when not found.
   */
  private int declarationOffset(String text, URI uri, Element el, Types types) {
    JavacTask task = (JavacTask) javac.getTask(Writer.nullWriter(), files, d -> {}, OPTIONS, null, List.of(new Source(uri, text)));
    CompilationUnitTree unit;
    try {
      unit = task.parse().iterator().next();
    } catch (IOException | RuntimeException e) {
      return -1;
    }
    SourcePositions pos = Trees.instance(task).getSourcePositions();
    String name = el.getSimpleName().toString();
    String owner = el.getEnclosingElement() == null ? "" : el.getEnclosingElement().getSimpleName().toString();
    List<String> wanted = new ArrayList<>();
    if (el instanceof ExecutableElement ex) {
      for (VariableElement p : ex.getParameters()) wanted.add(rawSimple(types.erasure(p.asType()).toString()));
    }
    int[] found = {-1, -1}; // exact match, same parameter count
    new TreePathScanner<Void, Void>() {
      private boolean inOwner() {
        for (TreePath p = getCurrentPath().getParentPath(); p != null; p = p.getParentPath()) {
          if (p.getLeaf() instanceof ClassTree c) return c.getSimpleName().contentEquals(owner);
        }
        return false;
      }

      @Override
      public Void visitClass(ClassTree node, Void v) {
        if (found[0] < 0 && el instanceof TypeElement && node.getSimpleName().contentEquals(name)) {
          found[0] = nameOffset(pos, unit, node, el, text);
        }
        return super.visitClass(node, v);
      }

      @Override
      public Void visitMethod(MethodTree node, Void v) {
        boolean method = el.getKind() == ElementKind.METHOD || el.getKind() == ElementKind.CONSTRUCTOR;
        boolean nameOk = el.getKind() == ElementKind.CONSTRUCTOR
            ? node.getName().contentEquals("<init>") : node.getName().contentEquals(name);
        if (found[0] < 0 && method && nameOk && node.getParameters().size() == wanted.size() && inOwner()) {
          List<String> have = new ArrayList<>();
          for (VariableTree p : node.getParameters()) have.add(rawSimple(p.getType().toString()));
          int at = nameOffset(pos, unit, node, el, text);
          if (have.equals(wanted)) found[0] = at;
          else if (found[1] < 0) found[1] = at;
        }
        return super.visitMethod(node, v);
      }

      @Override
      public Void visitVariable(VariableTree node, Void v) {
        if (found[0] < 0 && el instanceof VariableElement && node.getName().contentEquals(name) && inOwner()) {
          found[0] = nameOffset(pos, unit, node, el, text);
        }
        return super.visitVariable(node, v);
      }
    }.scan(unit, null);
    return found[0] >= 0 ? found[0] : found[1];
  }

  /** "java.util.List<T>" → "List", "String..." → "String[]": comparable across source text and erased types. */
  private static String rawSimple(String type) {
    String t = type.replace("...", "[]").replaceAll("<.*>", "").replaceAll("\\s+", "");
    int dims = t.indexOf('[');
    String base = dims < 0 ? t : t.substring(0, dims);
    base = base.substring(base.lastIndexOf('.') + 1);
    return dims < 0 ? base : base + t.substring(dims);
  }

  static String qualifiedName(Element el) {
    if (el instanceof TypeElement t) return t.getQualifiedName().toString();
    if (el instanceof PackageElement p) return p.getQualifiedName().toString();
    Element owner = el.getEnclosingElement();
    String prefix = owner instanceof TypeElement t ? t.getQualifiedName() + "." : "";
    if (el instanceof ExecutableElement m) {
      List<String> params = new ArrayList<>();
      for (VariableElement p : m.getParameters()) params.add(simple(p.asType().toString()));
      String name = m.getKind() == ElementKind.CONSTRUCTOR ? owner.getSimpleName().toString() : m.getSimpleName().toString();
      return prefix + name + "(" + String.join(", ", params) + ")";
    }
    return prefix + el.getSimpleName();
  }

  /** Unused-name guard for tests: the placeholder must never leak into results. */
  static boolean leaks(List<Completion> items) {
    Set<String> names = new HashSet<>();
    for (Completion c : items) names.add(c.name());
    return names.stream().anyMatch(n -> n.startsWith(PLACEHOLDER));
  }
}
