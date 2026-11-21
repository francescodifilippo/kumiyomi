# Plugins exchange data through ACBF documents, not calls

Reader plugins never call each other. A plugin that produces text writes it into an ACBF document. The OCR plugin creates the document. The translation plugin adds a `text-layer` in a new language to an existing document, recording the engine in `program-used` and the translator as an `author` with `activity="Translator"`. The reading plugin picks the document up the next time it loads. Plugins stay independent and testable alone, the data stays in a standard format that ACBF-inator Desktop and other viewers can open, and the plugin API needs no plugin-to-plugin contract. The app itself stays format-agnostic: it stores and serves named chapter documents without parsing them.

## Considered Options

- **A plugin-to-plugin call API.** Faster hand-offs, but it couples plugin versions to each other and adds a second contract to version.
- **A separate document per language.** ACBF already models several language layers in one document, so splitting them would scatter one book across files.
