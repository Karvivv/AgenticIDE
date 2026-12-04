## ADDED Requirements

### Requirement: JIN-1 Java project model from disk
The IDE SHALL find a Java project's source roots and jars from files already on disk, without running any tool (D5).

#### Scenario: JIN-1.1 Source roots are found from package declarations
- GIVEN `a/src/main/java/com/x/A.java` (package `com.x`) and `b/B.java` (no package)
- WHEN the project is scanned
- THEN the source roots are `a/src/main/java` and `b`

#### Scenario: JIN-1.2 Jars in the workspace and Bazel's external folder are on the classpath
- GIVEN `lib/x.jar`, `lib/x-sources.jar`, `bazel-proj/external/m/y.jar` and `node_modules/z.jar`
- WHEN the project is scanned
- THEN the classpath is `lib/x.jar` and `bazel-proj/external/m/y.jar`

#### Scenario: JIN-1.3 Non-Java projects get no analysis
- GIVEN a workspace with no `.java` files
- WHEN it is scanned
- THEN there are no source roots, and Markdown, text and Starlark files are never analysed

### Requirement: JIN-2 Code completion
Typing `.` (after a short pause) or pressing ⌃Space SHALL show completions for the caret position. ↑/↓ choose, Enter/Tab insert, Esc closes, and typing filters the list.

#### Scenario: JIN-2.1 Members of a variable's type after a dot
- GIVEN `String s = ""; s.|`
- WHEN completion runs
- THEN `length()`, `substring(int)` and `isEmpty()` are offered

#### Scenario: JIN-2.2 The typed prefix filters
- GIVEN `s.sub|`
- WHEN completion runs
- THEN every item starts with `sub` (e.g. `substring`, `subSequence`) and `length` is not offered

#### Scenario: JIN-2.3 Static members after a type name
- GIVEN `Math.|`
- WHEN completion runs
- THEN `max`, `abs` and `PI` are offered and no instance methods (`hashCode`) are

#### Scenario: JIN-2.4 Names in scope without a dot
- GIVEN a method with parameter `count`, local `total`, field `name`, an import of `java.util.List`
- WHEN completion runs on `|` inside the method
- THEN `count`, `total`, `name`, `List`, `String` and the keyword `return` are offered, locals first

#### Scenario: JIN-2.5 Types from other project files complete
- GIVEN `Greeter.java` in a source root declaring `String greet()`
- WHEN completion runs on `new Greeter().|` in another file
- THEN `greet()` is offered

#### Scenario: JIN-2.6 Incomplete code still completes
- GIVEN `s.` with no closing `;` and the method's closing brace missing
- WHEN completion runs
- THEN `String` members are still offered

#### Scenario: JIN-2.7 Inaccessible members are not offered
- GIVEN class `Other` with `private int secret` and `public int open`
- WHEN completion runs on `other.|` from another class
- THEN `open` is offered and `secret` is not

### Requirement: JIN-3 Go to definition
⌘-click or F12 on a name SHALL move to its declaration.

#### Scenario: JIN-3.1 A local variable in the same file
- GIVEN `int total = 0; … total++`
- WHEN the user goes to the definition of `total` in `total++`
- THEN the caret moves to `total` in its declaration

#### Scenario: JIN-3.2 A project method in another file
- GIVEN `new Greeter().greet()` and `Greeter.java` in a source root
- WHEN the user goes to the definition of `greet`
- THEN `Greeter.java` opens at the name `greet` in its declaration

#### Scenario: JIN-3.3 A library symbol without source
- WHEN the user goes to the definition of `length` in `"x".length()`
- THEN nothing is opened and the status bar shows `java.lang.String.length()`

### Requirement: JIN-4 Problems
The IDE SHALL underline problems in the open Java file, show the message on hover, and list the count in the status bar. Analysis never blocks typing.

#### Scenario: JIN-4.1 Syntax and type errors are underlined
- GIVEN `int x = "a";` and a missing `;`
- WHEN the file is analysed
- THEN both are errors at their source ranges, with javac's message

#### Scenario: JIN-4.2 Unresolved names are hints, not errors
- GIVEN `import com.missing.Thing;` (no such jar on disk)
- WHEN the file is analysed
- THEN the problem has kind UNRESOLVED, not ERROR

#### Scenario: JIN-4.3 Only the latest analysis result is applied
- GIVEN two analysis requests for the same tab, the first slower than the second
- WHEN both finish
- THEN only the second result is delivered
