# Change: review-comments

Status: Implemented, awaiting founder review. Founder, 2026-12-05: "if I dont like the code while viewing the diff" … "Go ahead and implement option1 and option3 both", then "Comments first, diff next".
Covers: `REV-1`, `REV-2`

## Why
Reviewing an agent's code ends in feedback for the agent. Today that means Copy Reference, switching to the terminal, and retyping what is wrong. The reviewer should be able to say it where they see it.

## What changes
- **Comment for Agent…** (⇧⌘M, Edit menu and right-click): select lines (or just put the caret on one), write what is wrong, then:
  - **Copy**: the clipboard gets the reference (`src/Parser.java:42-44`), the quoted lines and the comment, ready to paste into Claude Code or any agent (option 1).
  - **Send to Claude**: the same comment goes straight into a running Claude Code session for this project, through a Claude Code *channel* (option 3, research preview). Claude acts on it like a message from you; if it is busy, it gets the comment on its next turn.
- **Help ▸ Connect Claude Code…** explains the one-time setup, with copy buttons: register the channel (`claude mcp add … agenticide --channel`) and start Claude Code with the development-channel flag.
- `agenticide --channel` is the small bridge Claude Code starts. It talks to Claude Code over stdin/stdout and to AgenticIDE over a local socket only you can open.

## Out of scope (next changes)
The git diff view (comments will work in it as they do in the editor); replies from Claude shown in AgenticIDE; Claude's permission prompts relayed to AgenticIDE; other agents' channels.
