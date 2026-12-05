## ADDED Requirements

### Requirement: WSP-6 Open in Browser
For an HTML file (`.html`, `.htm`, `.xhtml`), File ▸ Open in Browser (⌥⌘B) and the editor's and file tree's right-click menus SHALL open the file in the browser macOS uses for web pages (D16). AgenticIDE SHALL NOT render the page itself, save the file, or start a process of its own.

#### Scenario: WSP-6.1 Only HTML files offer Open in Browser
- GIVEN the files `index.html`, `Report.HTM`, `page.xhtml`, `README.md`, `Main.java` and `notes.html.txt`
- WHEN the user right-clicks each one
- THEN only `index.html`, `Report.HTM` and `page.xhtml` offer Open in Browser

#### Scenario: WSP-6.2 The browser gets the file's own address
- GIVEN the file `my site/résumé #1.html`, whose path has a space, an accent and a `#`
- WHEN the user chooses Open in Browser
- THEN the browser is given a `file:` address that is escaped and leads back to exactly that file

#### Scenario: WSP-6.3 Unsaved edits are not saved for the browser
- GIVEN `index.html` open with unsaved edits
- WHEN the user chooses Open in Browser
- THEN the file is not saved and the status bar says the browser shows the version last saved
