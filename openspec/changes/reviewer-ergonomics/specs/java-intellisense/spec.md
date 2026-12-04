## MODIFIED Requirements

### Requirement: JIN-3 Go to definition
⌘-click or F12 on a name SHALL move to its declaration. Declarations in the JDK or in jars open read-only (D7).

#### Scenario: JIN-3.1 A local variable in the same file
- GIVEN `int total = 0; … total++`
- WHEN the user goes to the definition of `total` in `total++`
- THEN the caret moves to `total` in its declaration

#### Scenario: JIN-3.2 A project method in another file
- GIVEN `new Greeter().greet()` and `Greeter.java` in a source root
- WHEN the user goes to the definition of `greet`
- THEN `Greeter.java` opens at the name `greet` in its declaration

#### Scenario: JIN-3.3 A JDK symbol opens the JDK source
- GIVEN the JDK's `lib/src.zip` holds `java.base/java/lang/String.java`
- WHEN the user goes to the definition of `length` in `"x".length()`
- THEN that `String.java` opens read-only at the name `length` in its declaration

#### Scenario: JIN-3.4 A jar symbol opens its sources jar
- GIVEN `lib/util.jar` on the classpath and `lib/util-sources.jar` beside it
- WHEN the user goes to the definition of a method of a class in that jar
- THEN its source from `util-sources.jar` opens read-only at the method's name

#### Scenario: JIN-3.5 Without any source an outline opens
- GIVEN a jar class with no sources jar
- WHEN the user goes to the definition of one of its methods
- THEN a read-only outline opens: a comment saying it was generated from the compiled class, the type header and the member signatures, with the caret on the method's name

#### Scenario: JIN-3.6 Library files are read-only
- GIVEN an opened library source or outline
- WHEN the user types or saves
- THEN the text does not change, nothing is written, and the status bar says the file is read-only

## ADDED Requirements

### Requirement: JIN-5 Find usages
Find Usages (right-click, or ⌥F7) on a Java name SHALL list every place in the project that refers to the same symbol, resolved by javac (not by text), in a panel below the editor. Clicking a usage opens it. The search runs in the background (D9).

#### Scenario: JIN-5.1 A method's usages across project files
- GIVEN `Greeter.greet()` is called in `A.java` and twice in `B.java`
- WHEN the user finds usages of `greet`
- THEN the three calls are listed with file and line, and the declaration is not listed

#### Scenario: JIN-5.2 Another symbol with the same name is not listed
- GIVEN `Other.greet()` also exists and is called in `B.java`
- WHEN the user finds usages of `Greeter.greet`
- THEN the call of `Other.greet()` is not listed

#### Scenario: JIN-5.3 A local variable's usages stay in its file
- GIVEN a local `total` used twice and another file with its own `total`
- WHEN the user finds usages of the local `total`
- THEN only its two usages in the current file are listed

#### Scenario: JIN-5.4 Unsaved edits are searched
- GIVEN the current file has an unsaved new call of `greet()`
- WHEN the user finds usages of `greet`
- THEN that call is listed
