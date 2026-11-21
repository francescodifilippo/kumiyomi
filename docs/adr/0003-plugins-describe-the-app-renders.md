# Plugins describe, the app renders

A reader plugin never draws. It returns data: regions as polygons in source-image pixels, with labels, content and reading order. The app maps the regions through its own split, rotate, crop and zoom transforms and draws markers and context panels. The app also owns gestures, guided navigation, TalkBack exposure and text-to-speech. This puts every coordinate transform in one place, keeps the look and accessibility consistent across plugins, and works in every viewer. It also keeps the API usable across a process boundary, in case ADR 0002 is ever revisited.

## Considered Options

- **Plugins draw into a View or Compose slot inside the page.** Full UI freedom, but every plugin would have to reimplement zoom, scroll and accessibility, and their bugs would land inside the reader.
- **Plugins own text-to-speech.** Rejected because reading text aloud is infrastructure that every text-producing plugin needs, not a format feature.

## Consequences

- Overlays are unsupported on the opt-in WebGPU renderer until it exposes an image-to-screen transform.
