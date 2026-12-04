## ADDED Requirements

### Requirement: PRF-1 Resource budget (addition)
Windows share one process; a window that is not used SHALL give back its Java analysis memory (D12).

#### Scenario: PRF-1.5 An idle window releases its Java analysis
- GIVEN a window whose Java analysis is loaded and that has not been used for 10 minutes
- WHEN the idle check runs
- THEN its analyser is released; the next completion, definition or problems request rebuilds it and gives the same result
