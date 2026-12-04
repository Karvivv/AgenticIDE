## ADDED Requirements

### Requirement: WSP-5 Multiple windows
The IDE SHALL open each project in its own window when asked, remember which windows were open, and never show one project in two windows (D12).

#### Scenario: WSP-5.1 Opening a folder while a project is open asks where
- GIVEN a window with project A
- WHEN the user opens folder B (Open Folder, Open Recent or Finder)
- THEN they are asked "This Window / New Window" unless they chose "Don't ask again", in which case the remembered choice is used
- AND with no project open the folder opens in the current window without asking

#### Scenario: WSP-5.2 A folder that is already open is brought forward
- GIVEN project B is open in another window
- WHEN the user opens folder B again
- THEN that window comes to the front and nothing new opens

#### Scenario: WSP-5.3 Every window open at quit comes back
- GIVEN windows with projects A and B were open when the app quit, B last used
- WHEN the app starts without a path
- THEN windows for A and B open (folders that no longer exist are skipped), B in front, each with its tabs; with a path, only that path opens
