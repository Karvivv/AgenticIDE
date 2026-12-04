## ADDED Requirements

### Requirement: PRF-1 Resource budget
The IDE SHALL meet the budget in `docs/architecture/overview.md` on the reference Mac (M1, 8 GB).

#### Scenario: PRF-1.1 The launcher keeps the JVM small
- WHEN the IDE is started by its launcher
- THEN the JVM runs with `-XX:+UseSerialGC`, `-Xmx512m`, idle heap shrinking and an auto-created CDS archive

#### Scenario: PRF-1.2 The window appears within 1 second (warm)
- WHEN `make bench` launches the IDE on this repository
- THEN the time from process start to window visible is ≤ 1 s

#### Scenario: PRF-1.3 A 5 MB file loads in under 500 ms
- WHEN a 5 MB text file is read and put into an editor document
- THEN it takes less than 500 ms

#### Scenario: PRF-1.4 Memory stays under 350 MB
- WHEN `make bench` opens this repository and analyses a Java file
- THEN resident memory is ≤ 350 MB
