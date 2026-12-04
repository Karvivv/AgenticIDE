## ADDED Requirements

### Requirement: PLT-3 App name and icon
The app SHALL be called AgenticIDE (D10) and SHALL have its own icon, drawn in code so no image file is shipped and the plain-text installer can build it too.

#### Scenario: PLT-3.1 The icon is drawn at every size macOS needs
- WHEN the icon set is written
- THEN it holds the ten PNGs from 16×16 to 512×512@2x, each square, transparent at the corners and opaque in the middle

#### Scenario: PLT-3.2 The installed app is named AgenticIDE and shows its icon
- WHEN the installer (or the plain-text source installer) runs
- THEN `AgenticIDE.app` is created with `CFBundleName` AgenticIDE, `AgenticIDE.icns` in its resources and `CFBundleIconFile` naming it
