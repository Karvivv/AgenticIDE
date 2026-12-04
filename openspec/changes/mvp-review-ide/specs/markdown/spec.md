## ADDED Requirements

### Requirement: MDV-1 Markdown preview
Markdown files (`.md`, `.markdown`) SHALL open with a rendered preview beside the source, in any project (D1). ⌘⇧V cycles Split → Preview → Source. Rendering never loads remote content or runs embedded HTML.

#### Scenario: MDV-1.1 Markdown opens split with the preview
- WHEN `README.md` is opened
- THEN the tab shows the source and the preview side by side
- AND a `.java` file shows the source only

#### Scenario: MDV-1.2 Common Markdown and GFM are rendered
- WHEN a document with headings (ATX and setext), paragraphs, **bold**, *italic*, ~~strike~~, `code`, fenced code, nested lists, task lists, blockquotes, a table with alignment, links and a horizontal rule is rendered
- THEN each becomes its HTML element (`h1…h6`, `p`, `b`, `i`, `strike`, `code`, `pre`, `ul/ol/li`, `☐/☑`, `blockquote`, `table` with `align`, `a`, `hr`)

#### Scenario: MDV-1.3 Raw HTML is shown as text
- WHEN the source contains `<script>alert(1)</script>` or `<img src=x>`
- THEN the preview shows it literally (escaped)

#### Scenario: MDV-1.4 Remote images are not downloaded
- WHEN the source contains `![logo](https://example.com/a.png)` and `![local](img/b.png)`
- THEN the remote image becomes a link labelled "logo", and the local image is shown from the file next to the document

#### Scenario: MDV-1.5 The preview follows edits
- GIVEN a Markdown tab in split mode
- WHEN the user edits the source
- THEN the preview shows the change after a short pause (≤ 300 ms), keeping its scroll position

#### Scenario: MDV-1.6 Links open files in the IDE or the browser
- WHEN the user clicks `[spec](docs/spec.md#intro)` in the preview
- THEN `docs/spec.md`, relative to the document, opens in the IDE
- AND `https://…` links open in the default browser, and `#anchor` links scroll the preview
