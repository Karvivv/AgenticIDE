# Change: inline-comment-card

Status: Implemented, awaiting founder review. Founder, 2026-12-05, after Send to Claude worked: "This feels very old pop up style?", then chose "Inline under the code".
Covers: `REV-1.4`, `REV-2.7` (changes how `REV-1`/`REV-2` look, not what they send)

## Why
Comment for Agent opened a separate window with a title bar and a boxed field, which looked dated next to the editor. Review tools put the comment box next to the code it is about.

## What changes
- The comment box is a card **right under the selected lines** (above them near the bottom of the editor), with a soft shadow and rounded corners, and no title bar. It follows the editor as it scrolls.
- Placeholder "Tell Claude what to change in lines 49–50…". **⌘↩** sends (or copies when no Claude Code session listens), **Esc** closes. **Send ⌘↩** is the primary button and **Copy** is a quiet one; without a session, Copy becomes the primary.
- When no session listens for this project but one runs elsewhere, the card says so: "Claude Code is in secondbrain, not this project · Connect…".
- The ⌘↩ tooltip that covered the text is gone.

## Out of scope
Pushing the code below the card down (it floats over the next lines); several open comments at once.
