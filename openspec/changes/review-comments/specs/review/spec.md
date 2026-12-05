## ADDED Requirements

### Requirement: REV-1 Comment for Agent
With lines selected (or the caret on a line), Comment for Agent… (⇧⌘M, Edit menu, right-click) SHALL let the user write a comment and copy it as one text holding the `path:line` reference, the quoted lines and the comment (D17).

#### Scenario: REV-1.1 The comment carries reference, code and text
- GIVEN lines 42–44 of `src/Parser.java` selected and the comment "Don't swallow this exception"
- WHEN the user chooses Copy
- THEN the clipboard holds "Review comment on src/Parser.java:42-44", the three lines with their numbers, and the comment

#### Scenario: REV-1.2 Long selections are quoted in part
- GIVEN 35 lines selected
- WHEN the comment is built
- THEN the first 20 lines are quoted, followed by "… 15 more lines", and the reference still names all 35

#### Scenario: REV-1.3 A caret comments on its own line
- GIVEN no selection and the caret on line 7, or a selection that ends at the start of line 10
- WHEN the comment is built
- THEN it refers to line 7 alone, or stops at line 9

### Requirement: REV-2 Send to Claude Code
Send to Claude SHALL deliver the same comment into a running Claude Code session for the project through a Claude Code channel served by `agenticide --channel`, reachable only by the user. AgenticIDE SHALL NOT start Claude Code or the bridge itself (D17).

#### Scenario: REV-2.1 The bridge declares itself a Claude Code channel
- GIVEN Claude Code starts `agenticide --channel`
- WHEN it sends `initialize` (and later `ping` and an unknown request)
- THEN the reply declares `experimental["claude/channel"]` with instructions, agrees a protocol revision other than 2026-07-28, answers the ping, and rejects the unknown request with -32601

#### Scenario: REV-2.2 A sent comment reaches the session
- GIVEN a bridge that finished the handshake for the project folder
- WHEN the user sends a comment on `src/Parser.java:42-44`
- THEN the bridge writes `notifications/claude/channel` whose content is the comment text and whose meta holds `file` and `lines`, and AgenticIDE reports it sent

#### Scenario: REV-2.3 Only this project's live sessions are used
- GIVEN registrations for the project folder (older), a subfolder of it (newer), another project, and a process that has exited
- WHEN AgenticIDE looks for a session for the project
- THEN it offers the project folder's and the subfolder's sessions, the project folder's first, ignores the other project, and deletes the exited one's files

#### Scenario: REV-2.4 Without a session, Copy still works
- GIVEN no Claude Code session with the channel for the project, or a bridge whose handshake has not happened yet
- WHEN the user writes a comment
- THEN Send is unavailable or reports that Claude Code is not connected, and Copy still works

#### Scenario: REV-2.5 Only the user can reach the bridge
- GIVEN a running bridge
- WHEN its files are inspected
- THEN the channels folder and the socket allow only the owner

#### Scenario: REV-2.6 The bridge cleans up when Claude Code exits
- GIVEN a running bridge
- WHEN its standard input closes
- THEN it removes its socket and registration and exits
