## ADDED Requirements

### Requirement: WSP-1 Open a folder
The IDE SHALL open a folder given on the command line or via File → Open, and SHALL show it as a file tree that reads each folder only when it is expanded.

#### Scenario: WSP-1.1 Folders are listed before files, by name
- GIVEN a folder with files `b.txt`, `A.java` and folders `src`, `docs`
- WHEN the tree lists it
- THEN the order is `docs`, `src`, `A.java`, `b.txt` (case-insensitive, folders first)

#### Scenario: WSP-1.2 VCS metadata and Bazel output links are hidden
- GIVEN a folder containing `.git`, `.DS_Store`, `bazel-out` and `README.md`
- WHEN the tree lists it
- THEN only `README.md` is shown

#### Scenario: WSP-1.3 A folder is read only when expanded
- GIVEN a tree for a workspace with nested folders
- WHEN only the root is shown
- THEN no sub-folder has been listed from disk

#### Scenario: WSP-1.4 Launching with a file opens its folder and the file
- WHEN the IDE is launched with a path to a file
- THEN the workspace is the file's parent folder and the file opens in a tab
- AND launched with a folder, the workspace is that folder; launched with nothing, the last opened folder (or a folder picker when there is none, since a Finder launch has no useful current directory)

### Requirement: WSP-2 Quick open
⌘P SHALL open a dialog that finds files in the workspace by fuzzy name.

#### Scenario: WSP-2.1 File-name matches rank above path matches
- GIVEN files `src/main/Editor.java` and `editor/docs/notes.md`
- WHEN the user types `edit`
- THEN `Editor.java` is listed first

#### Scenario: WSP-2.2 Generated and dependency folders are not indexed
- GIVEN files under `node_modules`, `build`, `target` and `src`
- WHEN the quick-open index is built
- THEN only the files under `src` are in it

### Requirement: WSP-3 Tree follows the disk
When the window regains focus, the IDE SHALL re-read the folders that are expanded, so files added or removed by other tools (e.g. AI agents) appear.

#### Scenario: WSP-3.1 New and deleted files appear after refresh
- GIVEN an expanded folder whose children were listed
- WHEN a file is created and another deleted on disk, and the folder is refreshed
- THEN the new file is listed and the deleted file is gone, and expansion of other children is kept
