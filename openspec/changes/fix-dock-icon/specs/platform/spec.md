## ADDED Requirements

### Requirement: PLT-3 App name and icon (addition)
The installed app SHALL show its own icon in the Dock from the moment it starts.

#### Scenario: PLT-3.3 The Dock shows the app icon from the first moment
- GIVEN the installed AgenticIDE.app
- WHEN it starts
- THEN its launcher hands the JVM the app's icon (`-Xdock:icon`) before any window exists, and the app does not replace the icon later
