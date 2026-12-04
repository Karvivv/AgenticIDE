## ADDED Requirements

### Requirement: WSP-1 Open a folder (additions)
Opening a project SHALL use the native macOS folder picker, remember recently opened folders, and bring back the folder's last session (D11).

#### Scenario: WSP-1.5 Recently opened folders
- GIVEN folders A, B and C were opened in that order, then A again
- WHEN the recent list is shown
- THEN it lists A, C, B (newest first, no duplicates), at most 10, and leaves out folders that no longer exist

#### Scenario: WSP-1.6 The last session comes back
- GIVEN a folder was closed with tabs `A.java` (caret 120), `README.md` (selected, caret 0) and `Gone.java`
- WHEN the folder opens again, and `Gone.java` was deleted meanwhile
- THEN `A.java` and `README.md` reopen in that order with their carets, `README.md` is selected, and `Gone.java` is skipped

#### Scenario: WSP-1.7 Launching without a path reopens the last folder
- GIVEN the last opened folder still exists
- WHEN the app starts from Finder, Spotlight, the Dock or `agenticide` with no argument
- THEN that folder opens; `agenticide .` opens the current folder instead
