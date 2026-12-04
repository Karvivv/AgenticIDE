## ADDED Requirements

### Requirement: EDT-8 Back and Forward
Each window SHALL remember where every jump left from, and Back (⌘[, the mouse's back button) and Forward (⌘], the mouse's forward button) SHALL retrace those jumps like a browser.

#### Scenario: EDT-8.1 Back and Forward retrace jumps
- GIVEN the caret at `A.java` offset 10, then a go to definition into `B.java` offset 50, then go to line in `B.java` to offset 80
- WHEN the user goes Back, Back, then Forward
- THEN the caret goes to `B.java` 50, then `A.java` 10, then `B.java` 50 again

#### Scenario: EDT-8.2 A new jump clears Forward
- GIVEN the user went Back once
- WHEN they jump somewhere else
- THEN there is nothing to go Forward to

#### Scenario: EDT-8.3 Deleted files are skipped and the history is bounded
- GIVEN places in `Gone.java` (since deleted) and `A.java` in the history
- WHEN the user goes Back
- THEN `Gone.java` is skipped and the caret goes to `A.java`; no more than 100 places are kept
