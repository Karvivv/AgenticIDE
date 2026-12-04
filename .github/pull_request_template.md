## What and why

<!-- What does this change, and why is it needed? Link the issue if there is one. -->

## Spec

<!-- The OpenSpec change (openspec/changes/<change-id>/) and the requirement/scenario IDs it covers, e.g. EDT-8.1. -->

## Checklist

- [ ] `make test` passes (tests and scenario traceability)
- [ ] New behaviour has a scenario and a test named by its ID; a bug fix has a regression test that fails without it
- [ ] `make test-install` passes, if packaging or the installer changed
- [ ] `make bench` is within budget, if startup, painting or analysis changed
- [ ] No new runtime dependency (or it was discussed first, see `docs/architecture/decisions/`)
- [ ] Docs and decisions (`docs/open-questions.md`) are updated where behaviour changed
