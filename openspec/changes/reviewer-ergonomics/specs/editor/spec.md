## ADDED Requirements

### Requirement: EDT-6 Editor context menu
Right-clicking in the editor SHALL offer Cut, Copy, Paste, Copy Path, Copy Relative Path, Copy Reference, Go to Definition and Find Usages (Java), Select in Tree and Reveal in Finder (D9). Copied paths are meant to be pasted into tools such as Claude Code.

#### Scenario: EDT-6.1 Copy Reference of the caret line
- GIVEN `src/A.java` in the workspace with the caret on line 42
- WHEN the user chooses Copy Reference
- THEN the clipboard holds `src/A.java:42`

#### Scenario: EDT-6.2 Copy Reference of a multi-line selection
- GIVEN a selection from line 10 to line 14 (ending at column 0 of line 15)
- WHEN the user chooses Copy Reference
- THEN the clipboard holds `src/A.java:10-14`

#### Scenario: EDT-6.3 Copy Path and Copy Relative Path
- GIVEN a file inside the workspace and one outside it
- WHEN the user copies their paths
- THEN Copy Path gives the absolute path; Copy Relative Path gives the workspace-relative path, or the absolute path for the file outside

### Requirement: EDT-3 Syntax colouring (addition)
Names SHALL be coloured by their shape as well as keywords, strings, numbers, comments and annotations (D8, founder: "not colourful").

#### Scenario: EDT-3.5 Types, method names and constants are coloured
- GIVEN `List<String> items = Collections.emptyList(); int n = MAX_SIZE;`
- WHEN the line is coloured
- THEN `List`, `String` and `Collections` are types, `emptyList` a method, `MAX_SIZE` a constant, and `items` stays plain
- AND `module`, `requires` and the other module-info words are plain outside `module-info.java`

### Requirement: EDT-7 Modern theme following macOS
The editor, gutter, sidebar, tabs, status bar, panels and popups SHALL use a vivid light or a vivid dark palette, chosen by the macOS appearance at launch (D8). The UI uses the macOS system font (SF), code uses SF Mono with extra line spacing, and the current line is highlighted. Window chrome, menus and dialogs stay native. Text stays readable.

#### Scenario: EDT-7.1 Text colours are readable
- GIVEN the theme palettes
- WHEN the contrast of each text colour on its background is measured, in both palettes
- THEN code and UI text reach at least 4.5:1; comments, line numbers and selected text at least 3:1 (selected comments 2:1)

#### Scenario: EDT-7.2 The theme follows the macOS appearance at launch
- GIVEN macOS is in Dark mode (the global preferences hold `AppleInterfaceStyle`)
- WHEN AgenticIDE starts
- THEN it uses the dark palette; without that key it uses the light one; `-Dide.theme=light|dark` overrides
- AND no process is started to find out (D5)

#### Scenario: EDT-7.3 Code lines are spaced
- GIVEN the code font
- WHEN lines are laid out
- THEN each line is 6 px taller than the font's height with the text centred, and the gutter's numbers line up
