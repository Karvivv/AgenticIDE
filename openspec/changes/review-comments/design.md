# Design: review-comments

## One comment format
`ReviewComment` (UI-free, `ide.review`) builds one text for both Copy and Send:

```
Review comment on src/Parser.java:42-44

    42  try { parse(); }
    43  catch (Exception e) {}
    44  return 0;

Don't swallow this exception; log it and rethrow.
```
The quoted lines keep the comment meaningful after the agent edits the file and line numbers move. At most 20 lines are quoted ("… 15 more lines"), so a large selection doesn't flood the prompt. A caret without a selection comments on its line. A selection that ends at the start of a line doesn't include that line, as in Copy Reference (EDT-6.2).

## Sending: a Claude Code channel
Claude Code channels (research preview) let an MCP server that Claude Code starts push events into the running session. AgenticIDE cannot be that server, because Claude Code starts its servers itself, over stdio. So the bridge is a separate entry point in the same jar:

```
Claude Code ──stdio (MCP JSON-RPC)──> agenticide --channel (ide.review.ChannelBridge)
                                            ▲  Unix socket, owner-only
AgenticIDE (Comment for Agent ▸ Send) ──────┘
```

- **Bridge, stdio side:** newline-delimited JSON-RPC. It answers `initialize` with `capabilities.experimental["claude/channel"] = {}` and `instructions` telling Claude what the events are. It doesn't offer revision `2026-07-28`, which the channels docs say doesn't register; it echoes an older requested revision, or `2025-06-18`. It answers `ping`, returns -32601 for other requests, and ignores other notifications. A comment becomes `notifications/claude/channel` with `content` = the comment text and `meta` = `{file, lines}` (identifier keys, as the docs require). It is one-way: no tools, no permission relay.
- **Bridge, AgenticIDE side:** a Unix domain socket `~/Library/Caches/AgenticIDE/channels/<pid>.sock` plus `<pid>.json` (`pid`, `cwd` = Claude Code's folder, `socket`, `started`). The folder is owner-only (0700) and so is the socket, so only your user can send. One JSON line in (`{"content":…,"meta":{…}}`), one line back (`ok` or `error: …`). Until Claude Code has finished the MCP handshake it answers `error`, because Claude Code drops events silently before that. When stdin closes (Claude Code exits) it removes its files.
- **AgenticIDE side (`ClaudeSessions`):** lists registrations whose process is alive and whose folder is the project, inside it, or contains it; the closest folder wins, then the newest session. Stale registrations (dead process) are deleted. The look-up and the send run on a virtual thread, with a 2 s timeout on the reply.
- **Footprint:** AgenticIDE itself gains a few KB. The bridge is a small JVM per Claude Code session (Serial GC, 32 MB heap cap, C1 only), about 30–40 MB resident, started and stopped by Claude Code.

## Rules (D17)
AgenticIDE still runs nothing and makes no network calls. Claude Code starts the bridge, which you register yourself, and AgenticIDE only connects to a local owner-only socket. No JSON library: `ide.review.Json` is a small reader and writer (no new dependency).

## Setup the user does once
```
claude mcp add --scope user agenticide -- ~/.local/bin/agenticide --channel
claude --dangerously-load-development-channels server:agenticide     # in the project folder
```
The development flag is needed while custom channels are a research preview. Claude Code asks to confirm the server and the development channel the first time. It needs a claude.ai login or a Console API key, and Team/Enterprise owners must enable channels.

## Shortcut
⇧⌘M ("message"): free in every menu; ⌘M stays Minimize.
