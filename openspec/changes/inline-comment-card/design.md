# Design: inline-comment-card

- **Where it lives:** `ReviewCommentCard`, a non-opaque `JPanel` in the window's `JLayeredPane` (popup layer), so no extra native window is needed. It paints its own rounded card and shadow from the active palette (white in Light; the editor background lifted 6% in Dark), with an accent border while focused.
- **Placement:** `CardPlacement.place(lines, view, size)` is pure geometry, tested headless (REV-1.4):
  - just below the selected lines, indented from the text start;
  - just above them when there is no room below;
  - otherwise clamped inside the visible editor.
  It re-runs when the viewport scrolls or resizes. The card closes when its tab stops showing, and a new comment replaces an open one.
- **Session line:** as before (`ClaudeSessions.forProject`). When that finds none, `ClaudeSessions.otherProject` names the newest live session elsewhere (REV-2.7).
- **Buttons:** FlatLaf `FlatLaf.style` gives the primary button the accent colour; the secondary one is `borderless`.
