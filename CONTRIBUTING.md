# Contributing to AgenticIDE

Thanks for helping. AgenticIDE stays small on purpose: it is for **reviewing** code (viewing, editing,
Java intellisense, Markdown preview), and it must stay fast and light. Please read
[`docs/product/mvp-scope.md`](docs/product/mvp-scope.md) before proposing a feature. Anything that runs,
builds or debugs the opened project is out of scope.

## How changes are made
Work is spec-driven, with [OpenSpec](https://github.com/Fission-AI/OpenSpec):

1. Open an issue describing the problem or idea.
2. For a feature, add a change under `openspec/changes/<change-id>/` (`proposal.md`, `design.md`,
   `tasks.md` and spec deltas). Requirements and scenarios carry stable IDs, e.g.
   `### Requirement: EDT-2 Edit and save` and `#### Scenario: EDT-2.1 …` in GIVEN/WHEN/THEN.
3. Implement in small commits (imperative subject of 72 characters or fewer; the body says why).
4. Every scenario needs a test whose display name starts with its ID, e.g.
   `@DisplayName("EDT-2.1 save keeps CRLF line endings")`. Every bug fix needs a regression test.
   `make test` checks both.

## Before you open a pull request
```bash
make test          # all tests + scenario traceability
make test-install  # if you touched packaging
make bench         # if you touched startup, painting or analysis
```

- No new runtime dependencies without discussion first (see `docs/architecture/decisions/`).
- Never block the UI thread. File walks and Java analysis run in the background.
- Tests run headless, so keep logic in UI-free classes.

`AGENTS.md` has the same rules in a form AI coding agents can follow.
