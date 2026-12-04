# Spec-Driven Development Workflow

Same process as the founder's other projects (reference: `~/sportshub/docs/process/development-workflow.md`).

## Sources of truth
| Knowledge | Lives in |
|---|---|
| Behaviour (requirements + scenarios) | `openspec/specs/<capability>/spec.md` |
| In-flight changes | `openspec/changes/<change-id>/` (proposal, design, tasks, spec deltas) |
| Scope, decisions | `docs/product/mvp-scope.md`, `docs/open-questions.md` |
| Architecture | `docs/architecture/` (overview, ADRs) |

## Requirement and scenario IDs
```markdown
### Requirement: EDT-2 Edit and save
#### Scenario: EDT-2.1 Save keeps line endings and encoding
- GIVEN a file with CRLF line endings
- WHEN the user edits and saves it
- THEN the file on disk still uses CRLF
```
Tests carry the ID in their display name: `@DisplayName("EDT-2.1 save keeps CRLF line endings")`. `scripts/check-traceability.sh` (run by `make test`) fails if a scenario has no test, unless `openspec/traceability-exemptions.txt` names the script or check that verifies it.

## Change lifecycle
1. Read the relevant specs/docs → 2. proposal (why, what, out of scope, approvals) → 3. founder answers open questions → 4. design + spec deltas → 5. tasks (small, citing scenario IDs) → 6. **founder approval** → 7. implement, one task per commit → 8. `make test` green → 9. update `docs/` → 10. archive (`/openspec-archive-change`) merges deltas into `openspec/specs/`.

## Definition of done
- [ ] Scenario tests named by ID; logic in UI-free classes and tested headless.
- [ ] Edge cases: empty file, huge file, binary file, missing folder, incomplete code.
- [ ] Nothing slow on the EDT; the performance budget still holds (`make bench` when touching startup, painting or analysis).
- [ ] No new runtime dependency without founder approval (ADR-0001; FlatLaf is the one approved, ADR-0002).
- [ ] Spec, docs and `tasks.md` updated in the same commit as the code.
