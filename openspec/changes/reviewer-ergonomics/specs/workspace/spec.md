## ADDED Requirements

### Requirement: WSP-4 File tree context menu
Right-clicking a file or folder in the tree SHALL offer Copy Path, Copy Relative Path and Reveal in Finder (D9). Nothing in it changes files.

#### Scenario: WSP-4.1 Copy the relative path of a tree node
- GIVEN the folder `src/main` in the tree
- WHEN the user chooses Copy Relative Path on it
- THEN the clipboard holds `src/main`
