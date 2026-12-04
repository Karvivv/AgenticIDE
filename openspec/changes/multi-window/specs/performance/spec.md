## ADDED Requirements

### Requirement: PRF-1 Resource budget (additions)
Windows share one process; a window that is not used SHALL give back its Java analysis memory (D12). Measuring the app SHALL NOT change the user's own settings.

#### Scenario: PRF-1.5 An idle window releases its Java analysis
- GIVEN a window whose Java analysis is loaded and that has not been used for 10 minutes
- WHEN the idle check runs
- THEN its analyser is released; the next completion, definition or problems request rebuilds it and gives the same result

#### Scenario: PRF-1.6 Benchmarks and install tests don't change the user's settings
- GIVEN the user's saved AgenticIDE settings (last folder, open windows, recent folders, sessions)
- WHEN `make bench` or `make test-install` runs
- THEN the settings are exactly the same afterwards (found 2026-12-05: bench runs had set the last folder to `src/main/java/ide/java`)
