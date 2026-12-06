# AGENTS.md

AgenticIDE (D10): a desktop IDE for **reviewing** code, not running it. It shows a project, lets you read and edit files, gives Java intellisense, and previews Markdown, nothing else (`mvp.txt`). The overriding criteria: **superfast and few resources**. Java 21+, Swing, Bazel.

**Status:** MVP change `mvp-review-ide` and the follow-ups `reviewer-ergonomics` (library sources, find usages, right-click menus, theme, name and icon) and `recent-and-session` (native folder picker, recent folders, session restore) , `multi-window`, `flatlaf-look`, `fix-dock-icon`, `navigation-history`, `open-in-browser` (HTML pages in the Mac's browser) `review-comments` (copy or send review comments to Claude Code), `inline-comment-card` and `build-tool-classpath` (library jars for Maven, Gradle and Bazel projects without running them) are implemented and awaiting founder review (`openspec/changes/`).

## Where things live (one source of truth each)
| Need | Read |
|---|---|
| What to build, feature IDs | `docs/product/mvp-scope.md` |
| Founder decisions (D1…); open questions | `docs/open-questions.md` |
| Architecture, performance budget | `docs/architecture/overview.md`, `docs/architecture/decisions/` |
| Approved behaviour (requirements + scenarios) | `openspec/specs/<capability>/spec.md` |
| In-flight work | `openspec/changes/<change-id>/` |
| Process and definition of done | `docs/process/development-workflow.md` |

Read only the files relevant to the task. Do not copy requirements between these files; link instead.

## How to work
1. Read the relevant spec and docs before changing anything.
2. Non-trivial work goes through an OpenSpec change: proposal → founder answers questions → design/spec deltas → tasks → **founder approval** → implement → tests green → archive.
3. **Never invent product rules.** If a requirement is unclear or conflicts with a decision, stop and ask. Add the question to `docs/open-questions.md` if it isn't answered in-session.
4. Keep changes small: one task per commit where practical.
5. Finish with a report: what changed, what was tested (with results), what is unresolved.

## Founder approval required before
- Scope or UX changes; features not in `mvp-scope.md` (anything that runs, builds or debugs code is out, D5)
- New runtime dependencies (the app has exactly one, FlatLaf, ADR-0002), new external services or costs
- Changing how the app is distributed (D6)
- Force-pushes, rewriting git history, deleting user files

## Commands
```bash
make run      # build and open the IDE on this repo (or: make run DIR=/path/to/project)
make test     # all tests (bazel test //...) + scenario traceability
make dist     # dist/AgenticIDE.jar + dist/install.sh for macOS users
make bench    # startup time and memory against the budget in docs/architecture/overview.md
```

## Architecture rules
- **Runtime dependencies: one.** The JDK (Swing, `javax.tools`/`com.sun.source` for Java analysis) plus FlatLaf for the look, pinned by SHA-256 (ADR-0002). Nothing else without founder approval. Tests use JUnit (test-only). See ADR-0001, ADR-0002.
- **Packages:** `ide.app` (window, actions), `ide.workspace` (folders, tree, quick open), `ide.editor` (buffers, views, lexers), `ide.markdown` (renderer, preview), `ide.java` (project model, analyzer), `ide.review` (review comments, the Claude Code channel bridge). UI-free logic sits in plain classes so it can be unit-tested headless.
- **Never block the UI thread.** File walks and Java analysis run on background threads; results apply on the EDT only if still current.
- **Never run the opened project.** No build tools, no processes, no network; the classpath comes only from files already on disk (D5).
- Performance budget (`docs/architecture/overview.md`) is a requirement: check `make bench` when touching startup, painting or analysis.

## Testing
- **Every new feature and every bug fix ships with automated tests in the same change.** A feature: a spec scenario and a test named by its ID. A bug fix: a regression test that fails without the fix.
- Each OpenSpec scenario has a test whose display name starts with its ID, e.g. `@DisplayName("EDT-2.1 save keeps CRLF line endings")`. `make test` enforces this (`scripts/check-traceability.sh`).
- Tests run headless (`java.awt.headless=true`): put logic in UI-free classes.
- Don't claim something works without running the relevant tests; report failures with output.

## Git
- Trunk-based on `main`; short-lived branch per OpenSpec change, named after the change ID.
- Commit messages: imperative subject ≤ 72 chars, body explains why.
- Do not commit or push unless asked.
