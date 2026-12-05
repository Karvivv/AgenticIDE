## ADDED Requirements

### Requirement: REV-1.4 Comment box under the code
The Comment for Agent box SHALL open as a card inside the editor, right under the selected lines, without a title bar (D17).

#### Scenario: REV-1.4 The comment box opens under the selected lines, above them near the bottom, always in view
- GIVEN lines selected near the top, near the bottom, or taller than the visible editor
- WHEN the user opens Comment for Agent
- THEN the card sits just below the lines, just above them when there is no room below, and otherwise inside the visible editor

### Requirement: REV-2.7 Say where Claude Code is listening
When no Claude Code session listens for the project but one listens for another folder, the comment box SHALL name that folder (D17).

#### Scenario: REV-2.7 With no session for this project, it names the folder Claude Code is listening in
- GIVEN live sessions in `secondbrain` (older) and `notes` (newer) and an exited one, none for the project
- WHEN the comment box looks for a session
- THEN it names `notes`; once the project has its own session, that one is used
