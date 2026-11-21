# Kumiyomi

Kumiyomi is a fork of Mihon, a manga reader. It adds a reader plugin API so that reading features (structured text, accessibility, translation) can be built outside the app core.

## Language

### Pages and regions

**Source image**:
A page image exactly as the source provides it, before the reader splits, rotates, crops or scales it. Plugin coordinates refer to it.
_Avoid_: Original page, raw page

**Page identity**:
The stable identity of a source image within a chapter: its position, plus a resource name when the source provides one and, when needed, a content fingerprint. A resource name is only a hint, because sources and downloads can rename files.
_Avoid_: Page number, page index

**Region**:
An area of a source image, described by a reader plugin, with an accessible label and content (such as a dialogue line or a dictionary entry).
_Avoid_: Balloon, bubble, text area, hotspot

**Marker**:
The discreet indicator the reader draws on a region.
_Avoid_: Pin, badge, overlay box

**Context panel**:
The translucent panel the reader opens from a marker, showing the content of that one region only.
_Avoid_: Popup, tooltip, dialog

**Frame**:
A comic panel: an area of a source image with a position in the guided navigation sequence.
_Avoid_: Panel, vignette, cell

**Guided navigation**:
Moving the view from one frame to the next, with the reader performing the zoom and pan.
_Avoid_: Smart Panels, panel view

### Text

**Language layer**:
The text of a document's regions in one language. No language layer is privileged over the others.
_Avoid_: Original, translation layer

**Transcription source**:
How a language layer's text was produced: direct entry, OCR or translation, with a free-text note on the tool or person.
_Avoid_: Origin, provenance

### Documents

**Chapter document**:
A named file that a reader plugin stores for one chapter in Kumiyomi's own storage, such as an ACBF document. The app stores and serves it without reading its format.
_Avoid_: Cache file, attachment

**Sidecar**:
A document the user places next to a chapter's own files, such as an ACBF file beside a downloaded chapter.
_Avoid_: Companion file, external file

### Add-ons

**Reader plugin**:
An independently developed add-on that provides a reading feature inside the reader through the reader plugin API.
_Avoid_: Extension, reader extension, module

**Fukidashi**:
The reader plugin that reads ACBF documents, shows their regions as markers and context panels, and sends their text to speech.
_Avoid_: ACBF-inator, ACBF plugin

**Capability**:
A reader function that a reader plugin declares it uses, such as page geometry or speech. The app grants only declared capabilities.
_Avoid_: Permission, feature

**Source extension**:
An add-on that provides a content source (catalogue, chapters, pages). This is the Mihon concept that "extension" means everywhere in the codebase.
_Avoid_: Plugin, source plugin
