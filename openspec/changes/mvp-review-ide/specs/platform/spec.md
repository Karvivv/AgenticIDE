## ADDED Requirements

### Requirement: PLT-1 Bazel build with traceable tests
`bazel build //...` SHALL build the app and `make test` SHALL run every test plus the scenario traceability check.

#### Scenario: PLT-1.1 One command builds and tests
- WHEN `make test` runs on a clean checkout with a JDK 21+
- THEN Bazel builds the app and runs all tests, and the command fails if any test fails

#### Scenario: PLT-1.2 Untested scenarios fail the check
- WHEN a scenario has no test whose name starts with its ID and no exemption
- THEN `scripts/check-traceability.sh` fails naming the scenario

### Requirement: PLT-2 macOS package for other users
`make dist` SHALL produce a jar and an install script that other Mac users can run to get a AgenticIDE app (D6).

#### Scenario: PLT-2.1 The installer creates a working app
- GIVEN a Mac with a JDK 21+
- WHEN the user runs `bash install.sh` next to `AgenticIDE.jar`
- THEN `~/Applications/AgenticIDE.app` exists with the jar, `Info.plist` and the PRF-1 launcher, and `~/.local/bin/agenticide` opens it
- AND without a JDK 21+ the installer stops with a message on how to install one
