@AGENTS.md

## Claude Code
- Don't spawn subagents unless asked; prefer targeted reads (grep, line ranges) over reading whole files, to keep token use low.
- Path-specific rules live in `.claude/rules/` and load only for matching files.
- OpenSpec workflow: `/openspec-propose`, `/openspec-apply-change`, `/openspec-archive-change` skills.
- Create a skill in `.claude/skills/` only when a workflow has repeated 3+ times.
