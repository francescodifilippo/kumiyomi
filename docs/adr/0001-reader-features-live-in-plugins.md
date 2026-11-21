# Reader features live in plugins, not in the core

Kumiyomi adds a generic reader plugin API to the reader. Features such as ACBF text layers, text-to-speech and translation are built as reader plugins against that API. They are not built into the app core, even though the fork could carry them directly. The core owns only the extension points: lifecycle, page context, overlays and accessibility plumbing. This keeps the fork's diff against upstream Mihon small and format-agnostic. It also lets third parties ship reader features without forking again, which is why mihonapp/mihon#4295 proposed it.

## Considered Options

- **ACBF directly in the fork core.** Faster to a first demo, but it ties the fork to one niche format and gives other reader features no path.
