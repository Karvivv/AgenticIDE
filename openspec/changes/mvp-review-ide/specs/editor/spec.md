## ADDED Requirements

### Requirement: EDT-1 Open and view a file
Selecting a file SHALL open it in a tab. Text is decoded as UTF-8 and falls back to ISO-8859-1. Binary files are not opened as text.

#### Scenario: EDT-1.1 A text file opens with its line separator remembered
- GIVEN a UTF-8 file with CRLF line endings
- WHEN it is opened
- THEN the editor shows its text and the buffer records CRLF as its line separator

#### Scenario: EDT-1.2 Binary files are refused
- GIVEN a file whose first 8 KB contain a NUL byte
- WHEN the user opens it
- THEN it is reported as binary and no text tab is opened

#### Scenario: EDT-1.3 Invalid UTF-8 falls back to ISO-8859-1 without loss
- GIVEN a file with bytes that are not valid UTF-8
- WHEN it is opened and saved unchanged
- THEN the bytes on disk are identical to the original

#### Scenario: EDT-1.4 Opening an open file focuses its tab
- GIVEN `A.java` is open in a tab
- WHEN the user opens `A.java` again
- THEN the existing tab is selected and no second tab is created

### Requirement: EDT-2 Edit and save
The user SHALL be able to edit, undo/redo and save (⌘S). Unsaved tabs are marked, and closing one asks first.

#### Scenario: EDT-2.1 Save keeps line endings and encoding
- GIVEN a file with CRLF line endings
- WHEN the user edits and saves it
- THEN the file on disk has the edit and still uses CRLF, written atomically (temp file + move)

#### Scenario: EDT-2.2 Edits mark the buffer dirty until saved or undone
- WHEN the user types in a buffer
- THEN it is dirty
- AND after save, or after undoing back to the saved text, it is clean

#### Scenario: EDT-2.3 Undo and redo
- GIVEN the user typed "abc" then deleted "c"
- WHEN they undo twice and redo once
- THEN the text is "abc"

### Requirement: EDT-3 Syntax colouring
Java files and Bazel/Starlark files (`BUILD`, `BUILD.bazel`, `*.bzl`, `MODULE.bazel`, `WORKSPACE`) SHALL be coloured: keywords, strings, comments, numbers, annotations. Other files are plain text.

#### Scenario: EDT-3.1 Java tokens are classified
- WHEN the line `@Override public int x = 42; // hi "s"` is lexed
- THEN `@Override` is an annotation, `public`/`int` are keywords, `42` a number and `// hi "s"` a comment

#### Scenario: EDT-3.2 Block comments and text blocks span lines
- GIVEN a line ending inside `/* …` or inside a `"""` text block
- WHEN the next line is lexed
- THEN it starts inside the comment (or text block) until `*/` (or `"""`)

#### Scenario: EDT-3.3 Bazel files are coloured as Starlark
- WHEN `BUILD.bazel`, `defs.bzl` or `MODULE.bazel` is opened
- THEN the Starlark lexer is used, and `load`, `def`, strings and `#` comments are classified

#### Scenario: EDT-3.4 Other and very large files are plain
- WHEN a `.txt` file, or any file over 5 MB, is opened
- THEN no lexer is used

### Requirement: EDT-4 Find and go to line
⌘F SHALL find text in the current file (case-insensitive by default, wrapping around); ⌘L SHALL move to a line number.

#### Scenario: EDT-4.1 Find wraps around and ignores case
- GIVEN the text "Foo bar foo" and the caret after the second "foo"
- WHEN the user finds "FOO" forward
- THEN the first "Foo" is selected

#### Scenario: EDT-4.2 Go to line clamps to the document
- GIVEN a 3-line document
- WHEN the user goes to line 2, and then to line 99
- THEN the caret is at the start of line 2, and then at the start of line 3

### Requirement: EDT-5 Files changed outside the IDE
When the window regains focus or a tab is selected, the IDE SHALL check open files for changes on disk.

#### Scenario: EDT-5.1 An unmodified tab reloads silently
- GIVEN a clean tab whose file changed on disk
- WHEN the check runs
- THEN the tab reloads with the new text

#### Scenario: EDT-5.2 A tab with unsaved edits asks first
- GIVEN a dirty tab whose file changed on disk
- WHEN the check runs
- THEN the user is asked whether to reload or keep their edits

#### Scenario: EDT-5.3 A deleted file keeps its text
- GIVEN an open file deleted on disk
- WHEN the check runs
- THEN the tab keeps its text and is marked deleted; saving recreates the file
