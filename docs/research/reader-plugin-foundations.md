# Reader plugin foundations: research notes

Input for the reader plugin API design interview. The first plugin is an ACBF reader plugin: ACBF text layers drawn as
translucent indicators anchored to the page image, a text panel on tap, TTS and TalkBack. These notes report facts
and trade-offs. They make no design decisions.

- Repo baseline: `a608ed2dd` (2026-11-20, "Update androidx.lifecycle to v2.11.1 (#4315)"). Repo paths are relative
  to the repo root.
- Upstream proposal: [mihonapp/mihon#4295](https://github.com/mihonapp/mihon/issues/4295), "Modular Reader Plugin
  API for ACBF Support, Accessibility and Native Translation", opened 2026-11-13 and closed 2026-11-14.
- External code was read at these revisions:
  - ACBF spec repo: `e033e00` (2025-01-03)
  - ACBF Viewer (GTK): `a77484a` (2025-01-03)
  - ACBF Viewer for Android: `1be5e70` (2024-12-26)
  - mihonapp SSIV fork: `72a0537` (the version pinned in `gradle/libs.versions.toml:73`)
  - PhotoView: tag `2.3.0`
  - webgpuviewer: tag `58` (commit `fa6f759`)
- "Derived" means worked out from the cited code but not run on a device. "Unverified" means no primary source
  confirmed the claim.

## Summary

1. **ACBF coordinates are absolute integer pixels in the page image file.** Each `text-area`/`frame`/`jump` has a
   `points` attribute: a polygon of `x,y` pairs separated by spaces. The spec never states the origin. The reference
   viewer draws those points straight onto the full-resolution PIL image, so the origin is top-left with y down.
   No unit other than pixels exists, and nothing records the image size the points were measured against.
2. **Reading order is document order.** No order attribute exists. The wiki says text-areas "should be placed in
   ACBF file in specific order so that text-to-speech software can possibly read this properly". The XSD makes
   `text-area` an `xs:sequence` inside `text-layer`.
3. **Languages are keyed by ISO 639-1 `lang`, but in practice `lang` is not unique.** The official sample declares
   `en`/`show=False`, `en`/`show=True` and `sk`/`show=True` in `<languages>`. Its body has one `en` and one `sk`
   layer per page. `show=False` means "the art already carries the lettering; reveal on demand". That is the
   behaviour the ACBF reader plugin wants.
4. **Pages map to images by `href`, not by archive order.** The cover lives in `book-info/coverpage`, outside
   `body`. Mihon's archive loader drops entry names. It keeps only the images, sorts them by natural name order and
   numbers them from 0. Any ACBF-to-page mapping needs the entry names, and the current `ReaderPage` does not
   carry them.
5. **Packaging:** the reference viewers accept a standalone `.acbf` (images embedded in base64 or referenced by
   path/URL/`zip:` URI) or an `.acbf` at the **root** of a ZIP/CBZ (also RAR/7z through patool or unrar). Mihon's
   local source would treat neither a standalone `.acbf` nor an `.acbf` beside a CBZ as a chapter. An `.acbf`
   inside a CBZ or a chapter folder can be read with the same calls Mihon already uses for `ComicInfo.xml`.
6. **The spec is stable and barely maintained.** v1.1 was released 2017-08-17. The GitHub repos were revived in
   November 2024, and the last commit to the spec repo is 2025-01-03. Spec documents are CC BY-SA 3.0. The XSD,
   viewers and editor are GPL-3.0. No licensed, maintained Kotlin/Java ACBF parser was found.
7. **Extensions run in-process with full app privileges.** The class loader's parent is the app class loader, and
   R8 runs with `-dontobfuscate`. `source-api` is therefore a compile-time and R8-keep contract, not a runtime
   sandbox. The trust gate is a store signing key or a per-package+version+cert user grant. The app warns that
   extensions can "read any stored login credentials or execute arbitrary code".
8. **Three rendering paths.** The pager uses SSIV for still images and PhotoView for animated ones. The webtoon
   viewer uses a custom strip `View`, with zoom applied as `scaleX`/`scaleY`/`x`/`y` on the whole RecyclerView. The
   opt-in WebGPU renderer draws all modes on one GPU surface, so pages are not Android Views. Only the first two have
   a per-page `View` where an overlay could attach.
9. **The displayed image is often not the file image.** The pager may split wide pages (into JPEG halves) or
   rotate them 90°, and SSIV may crop borders. SSIV's `sourceToViewCoord()` works in *cropped* coordinates, and
   SSIV keeps the crop offset private. The webtoon viewer may split-and-stack wide pages. Its crop-borders flag
   reaches Coil, but no code that reads it was found.
10. **The reader exposes no accessibility semantics for pages.** Both view-based viewers set
    `FOCUS_BLOCK_DESCENDANTS`, pages have no content descriptions, and the repo has no TTS code.

---

## 1. ACBF

### 1.1 Sources

| Source | What it is | URL |
| --- | --- | --- |
| Spec v1.1 (ODT) | Normative prose, CC BY-SA 3.0 | https://github.com/ACBF-Advanced-Comic-Book-Format/ACBF/blob/e033e004e2897fe20ad09cbd649a8ba1d6b38d09/Docs/ACBF%20-%20File%20Format%20Specifications-1.1.odt |
| XSD 1.1 / 1.0 | Schemas | https://github.com/ACBF-Advanced-Comic-Book-Format/ACBF/blob/e033e004e2897fe20ad09cbd649a8ba1d6b38d09/XML%20Schema/acbf-1.1.xsd |
| Creation How-To (ODT) | Author guide | https://github.com/ACBF-Advanced-Comic-Book-Format/ACBF/blob/e033e004e2897fe20ad09cbd649a8ba1d6b38d09/Docs/ACBF%20Creation%20-%20How%20To.odt |
| Wiki | Spec mirror with a few extra sentences | https://github.com/ACBF-Advanced-Comic-Book-Format/ACBF/wiki/Body-Section-Definition |
| Sample book | "Craphound" CBZ with an embedded `.acbf` | https://github.com/ACBF-Advanced-Comic-Book-Format/ACBF/blob/e033e004e2897fe20ad09cbd649a8ba1d6b38d09/Sample%20Comic%20Book/Doctorow%2C%20Cory%20-%20Craphound-1.1.cbz |
| ACBF Viewer (GTK, Python) | Reference reader | https://github.com/ACBF-Advanced-Comic-Book-Format/ACBF-Viewer |
| ACBF Viewer for Android (Kivy, Python) | Reference reader | https://github.com/ACBF-Advanced-Comic-Book-Format/ACBF-Viewer-for-Android |

The ODT files have no line anchors. Spec citations name the section, and the docs were read with
`pandoc -t plain`.

### 1.2 Document shape

- Root `<ACBF>` in its own namespace. v1.1 uses `http://www.acbf.info/xml/acbf/1.1` ([acbf-1.1.xsd#L2-L3](https://github.com/ACBF-Advanced-Comic-Book-Format/ACBF/blob/e033e004e2897fe20ad09cbd649a8ba1d6b38d09/XML%20Schema/acbf-1.1.xsd#L2-L3)).
  v1.0 uses `http://www.fictionbook-lib.org/xml/acbf/1.0` ([acbf-1.0.xsd#L2-L3](https://github.com/ACBF-Advanced-Comic-Book-Format/ACBF/blob/e033e004e2897fe20ad09cbd649a8ba1d6b38d09/XML%20Schema/acbf-1.0.xsd#L2-L3)).
  The GTK viewer still writes the 1.0 namespace when it builds a dummy document for plain CBZs
  ([fileprepare.py#L109](https://github.com/ACBF-Advanced-Comic-Book-Format/ACBF-Viewer/blob/a77484ab45cba6da29efa974b180cdf95a79b48e/src/fileprepare.py#L109)).
  A parser must accept both namespaces.
- Sections: optional `<style>` (CSS), `<meta-data>` (`book-info`, `publish-info`, `document-info`), `<body>`, optional
  `<references>`, and `<data>` holding base64 `<binary>` elements (spec, "High Level Document Structure").
- 1.1 adds these names over 1.0: `content-rating`, `jump`, `style`, `transition`, `transparent`, `volume` (diff of
  the two XSDs).
- `<body>` holds `<page>` in an `xs:sequence`, so page order is document order. Inside `<page>`, the children
  (`title`, `image`, `text-layer`, `frame`, `jump`) form an `xs:choice maxOccurs="unbounded"`, so their order is free
  ([acbf-1.1.xsd#L221-L265](https://github.com/ACBF-Advanced-Comic-Book-Format/ACBF/blob/e033e004e2897fe20ad09cbd649a8ba1d6b38d09/XML%20Schema/acbf-1.1.xsd#L221-L265)).
- **The cover is not a body page.** `book-info/coverpage` holds an `<image>` and may hold `text-layer`/`frame`/`jump`
  ([acbf-1.1.xsd#L82-L94](https://github.com/ACBF-Advanced-Comic-Book-Format/ACBF/blob/e033e004e2897fe20ad09cbd649a8ba1d6b38d09/XML%20Schema/acbf-1.1.xsd#L82-L94)).
  The GTK viewer counts the cover as page 1 and body page *n* as page *n+1*. It returns no texts for the cover even
  though the schema allows them
  ([acbfdocument.py#L285-L296, #L318-L327](https://github.com/ACBF-Advanced-Comic-Book-Format/ACBF-Viewer/blob/a77484ab45cba6da29efa974b180cdf95a79b48e/src/acbfdocument.py#L285-L327)).
  Per the spec, `jump/@page` numbers body pages from 1 (spec, "Jump").

### 1.3 `text-layer`, `text-area`, `points`

- `text-layer` (inside a page or the cover): `lang` (ISO 639-1) and an optional `bgcolor` that acts as the default
  for its text-areas (spec, "Text-layer"). The XSD makes `lang` **required** in the body
  ([#L476-L511](https://github.com/ACBF-Advanced-Comic-Book-Format/ACBF/blob/e033e004e2897fe20ad09cbd649a8ba1d6b38d09/XML%20Schema/acbf-1.1.xsd#L476-L511)),
  while the spec prose says it "can have" one.
- `text-area` (one or more per layer, `xs:sequence`), same XSD lines:
  - `points` (required, `xs:string`): "a space delimited list of points ... Each point is defined by a pair of x,y
    values that represent coordinates of the background image (in pixels)" (spec, "Text-area").
  - `bgcolor` (`#RRGGBB`, inherited from the layer), `type` (enum, §1.6), `inverted` and `transparent` (booleans,
    default false), and `text-rotation` (integer 0–360).
  - Content: one or more `<p>` of mixed type with inline `strong`, `emphasis`, `code`, `strikethrough`, `sub`, `sup`,
    `a href`, `inverted` and `commentary`. The last three are deprecated in favour of attributes. `<p>` may carry
    `lang` ([pType #L414-L432](https://github.com/ACBF-Advanced-Comic-Book-Format/ACBF/blob/e033e004e2897fe20ad09cbd649a8ba1d6b38d09/XML%20Schema/acbf-1.1.xsd#L414-L432)).
  - `a href="#id"` points into `<references>`, and the viewer resolves those as footnotes
    ([acbfdocument.py#L363-L382](https://github.com/ACBF-Advanced-Comic-Book-Format/ACBF-Viewer/blob/a77484ab45cba6da29efa974b180cdf95a79b48e/src/acbfdocument.py#L363-L382)).
- **Units and origin:**
  - The spec says "in pixels" of "the background image" and never names the origin.
  - The reference viewer parses each pair with `int()`
    ([acbfdocument.py#L360-L362](https://github.com/ACBF-Advanced-Comic-Book-Format/ACBF-Viewer/blob/a77484ab45cba6da29efa974b180cdf95a79b48e/src/acbfdocument.py#L360-L362)).
    It draws them with `ImageDraw.Draw(self.PILBackgroundImage)` on the image at file resolution, before any resize
    ([comicpage.py#L243-L247](https://github.com/ACBF-Advanced-Comic-Book-Format/ACBF-Viewer/blob/a77484ab45cba6da29efa974b180cdf95a79b48e/src/comicpage.py#L243-L247),
    with the resize at [#L1383](https://github.com/ACBF-Advanced-Comic-Book-Format/ACBF-Viewer/blob/a77484ab45cba6da29efa974b180cdf95a79b48e/src/comicpage.py#L1383)).
  - PIL coordinates start at the top-left with y down, so in practice the coordinates are absolute integer pixels of
    the decoded file image. The How-To builds them from Inkscape SVG paths, which use the same convention.
  - In the sample, `page2.jpg` is 1000×1537 and its points stay within that range.
  - **No relative or percentage form exists, and the document does not record the image size**, so a re-encoded or
    resized image silently breaks the mapping.
- Polygons can have any number of vertices. The sample uses 8–21-point outlines for rounded boxes and balloons.

### 1.4 `lang`, multiple languages, `book-info/languages`

- `book-info/languages` lists `<text-layer lang show/>`. The spec calls `lang` the "unique identificator of that
  text-layer", which "matches related `<text-layer>` elements from `<body>`". `show` defaults to True (spec,
  "Languages"/"Text-layer"). The XSD makes `show` **required**
  ([textLayerType #L449-L458](https://github.com/ACBF-Advanced-Comic-Book-Format/ACBF/blob/e033e004e2897fe20ad09cbd649a8ba1d6b38d09/XML%20Schema/acbf-1.1.xsd#L449-L458)).
- Meaning of `show="False"`: "text-layer is not drawn over the background image but particular `<text-area>` may be
  shown to the user when requested ... clicking on particular text-area pop ups the dialog window with the text
  message" (spec, "Text-layer"). That is the ACBF reader plugin interaction.
- **The uniqueness claim does not hold in practice:**
  - The sample `<languages>` has `en/False`, `en/True` and `sk/True`. The How-To explains the pattern: the first
    `en` is "background layer only" because the art already contains the English lettering.
  - Each body page has exactly one `en` and one `sk` `text-layer`. Tally of the sample: 23 pages, 546 text-areas,
    151 frames.
  - Both viewers handle this by building a list of `(lang, show)` tuples from `<languages>` and indexing by position
    ([acbfdocument.py#L172-L177](https://github.com/ACBF-Advanced-Comic-Book-Format/ACBF-Viewer/blob/a77484ab45cba6da29efa974b180cdf95a79b48e/src/acbfdocument.py#L172-L177)).
  - They pick body layers by `lang` equality and draw only when the chosen entry's `show` is TRUE
    ([comicpage.py#L105-L106](https://github.com/ACBF-Advanced-Comic-Book-Format/ACBF-Viewer/blob/a77484ab45cba6da29efa974b180cdf95a79b48e/src/comicpage.py#L105-L106)).
    The Android viewer labels `show=False` entries `lang#` in its picker
    ([main.py#L372-L400](https://github.com/ACBF-Advanced-Comic-Book-Format/ACBF-Viewer-for-Android/blob/1be5e700e793dd864828bbc48927bf28d2f43970/main.py#L372-L400)).
- Other language-tagged metadata: `book-title`, `annotation`, `keywords`, `title` (page TOC title, defaulting to
  `en`), `author/@lang` (translator target) and `sequence/@lang` (spec, "Book-info"/"Title").

### 1.5 Reading order

- Implicit document order. The spec's README lists "reading order of text areas" as a feature but defines no
  attribute for it.
- The wiki adds: "Text-areas should be placed in ACBF file in specific order so that text-to-speech software can
  possibly read this properly" ([wiki, Body Section Definition](https://github.com/ACBF-Advanced-Comic-Book-Format/ACBF/wiki/Body-Section-Definition)).
- Frames: "displayed in the order how they appear in the document. Frames can overlap each other" (spec, "Frame").
- The reference viewer builds text-areas in document order
  ([acbfdocument.py#L333](https://github.com/ACBF-Advanced-Comic-Book-Format/ACBF-Viewer/blob/a77484ab45cba6da29efa974b180cdf95a79b48e/src/acbfdocument.py#L333)).
  The wiki history says ACBF Editor 1.11 added "numbering of frames/text areas and buttons to allow rearranging
  them" ([ACBF-History](https://github.com/ACBF-Advanced-Comic-Book-Format/ACBF/wiki/ACBF-History)).
- No link exists between a text-area and a frame. Grouping balloons by panel needs a geometric test (point in
  polygon), and the spec does not define one.

### 1.6 `frame`, `bgcolor`, `jump`, `type`

- `frame`: `points` (same semantics as text-area) and an optional `bgcolor` used when zoomed to the frame
  ([frameType #L512-L518](https://github.com/ACBF-Advanced-Comic-Book-Format/ACBF/blob/e033e004e2897fe20ad09cbd649a8ba1d6b38d09/XML%20Schema/acbf-1.1.xsd#L512-L518)).
- `bgcolor` inheritance:
  - `body` (default `#000000`) → `page` → `frame`, for the background (spec, "Body Section Definition").
  - `text-layer` → `text-area`, for balloon fill (spec, "Text-layer"/"Text-area").
  - The pattern is `#RRGGBB` only ([#L526-L530](https://github.com/ACBF-Advanced-Comic-Book-Format/ACBF/blob/e033e004e2897fe20ad09cbd649a8ba1d6b38d09/XML%20Schema/acbf-1.1.xsd#L526-L530)).
  - The viewer falls back to `#ffffff` when no layer bgcolor is set
    ([acbfdocument.py#L328-L331](https://github.com/ACBF-Advanced-Comic-Book-Format/ACBF-Viewer/blob/a77484ab45cba6da29efa974b180cdf95a79b48e/src/acbfdocument.py#L328-L331)).
- `jump`: `page` (integer, body page number) and `points`, a clickable area (spec, "Jump").
- `text-area/@type` enum: `speech` (default, centred), `commentary` (left-aligned), `formal` (justified), `letter`
  (handwriting font), `code` (monospace), `heading`, `audio` (from a device), `thought`, `sign` (centred). See spec
  "Text-area" and [textAreaType #L460-L475](https://github.com/ACBF-Advanced-Comic-Book-Format/ACBF/blob/e033e004e2897fe20ad09cbd649a8ba1d6b38d09/XML%20Schema/acbf-1.1.xsd#L460-L475).
  The sample uses 215 untyped (speech), 245 `commentary`, 62 `code`, 20 `formal`, 2 `heading` and 2 `sign`.
- Page `transition`: `fade`, `blend`, `scroll_right`, `scroll_down` or `none` (XSD #L532-L542).

### 1.7 How a page references its image

- `<image href>` is required on every page ([imageType #L408-L413](https://github.com/ACBF-Advanced-Comic-Book-Format/ACBF/blob/e033e004e2897fe20ad09cbd649a8ba1d6b38d09/XML%20Schema/acbf-1.1.xsd#L408-L413)).
  The spec, "Image", lists four forms:
  - `#id`: a `<binary id content-type>` holding base64 data ([XSD #L292-L312](https://github.com/ACBF-Advanced-Comic-Book-Format/ACBF/blob/e033e004e2897fe20ad09cbd649a8ba1d6b38d09/XML%20Schema/acbf-1.1.xsd#L292-L312)).
  - A file path: `file:///…`, an absolute path, or a relative name such as `page1.jpg`.
  - `zip:path/to/file.zip!/path/in/archive.jpg`.
  - An `http://` URL.
- The viewer's `ImageURI` parser handles `zip:`, `#` and `http://`, and treats everything else as relative to the
  `.acbf` directory ([acbfdocument.py#L515-L541, #L258-L283](https://github.com/ACBF-Advanced-Comic-Book-Format/ACBF-Viewer/blob/a77484ab45cba6da29efa974b180cdf95a79b48e/src/acbfdocument.py#L258-L283)).
- Inside a CBZ the sample uses bare names (`<image href="page2.jpg"/>`, cover `cover.jpg`). The archive also carries
  `Fonts/*.otf|ttf` that the embedded `<style>` CSS refers to.
- `<binary>` may also hold fonts (spec, "Binary": `application/font-sfnt`).

### 1.8 Packaging and what the viewers actually support

- Spec, "Embedding ACBF files ...": three forms.
  - A single `.acbf` with base64 binaries.
  - An `.acbf` plus external files.
  - An `.acbf` inside `.zip`/`.cbz` (or "CBZ/CBR/CB7/CBT"). For archives, "image names must be alphabeticaly sorted
    inside the archive" so that plain CBZ readers still work.
  - "ACBF specifications do not directly define any container."
- GTK viewer, `FilePrepare` ([fileprepare.py#L42-L106](https://github.com/ACBF-Advanced-Comic-Book-Format/ACBF-Viewer/blob/a77484ab45cba6da29efa974b180cdf95a79b48e/src/fileprepare.py#L42-L106)):
  - A ZIP is extracted, and any other archive goes through `patoolib`.
  - A filename ending in `ACBF` is opened directly.
  - After extraction it looks for `*.acbf` **only in the top-level directory** (`os.listdir`, #L101-L105). If none is
    found, it synthesises a dummy ACBF from the sorted images. The first image becomes the cover. It also reads
    ACV `comic.xml` and ComicRack `ComicInfo.xml` (#L107-L232).
- Android viewer ([fileprepare.py#L67-L72, #L146-L196](https://github.com/ACBF-Advanced-Comic-Book-Format/ACBF-Viewer-for-Android/blob/1be5e700e793dd864828bbc48927bf28d2f43970/acbf/fileprepare.py#L67-L196)):
  - Accepts ZIP, a standalone ACBF, and CBR (through `unrar` or patool).
  - Extracts any zip entry whose name ends in `ACBF` and then also checks only the temp root for `*.acbf`.
- "Alongside a CBZ": neither viewer looks for `book.acbf` next to `book.cbz`. A standalone `.acbf` can still point
  into a sibling archive with `zip:book.cbz!/page1.jpg` hrefs, resolved relative to the `.acbf` directory
  ([acbfdocument.py#L265-L268](https://github.com/ACBF-Advanced-Comic-Book-Format/ACBF-Viewer/blob/a77484ab45cba6da29efa974b180cdf95a79b48e/src/acbfdocument.py#L265-L268)).

### 1.9 Version, maintenance, licences, existing parsers

- **Version:**
  - Spec 1.1, with the document history entry "0.3, 17-Aug-2017: Version 1.1 specs are released" (spec ODT).
  - 1.0 was released 2012-04-02 ([ACBF-History](https://github.com/ACBF-Advanced-Comic-Book-Format/ACBF/wiki/ACBF-History)).
  - No later version exists in the repo.
- **Activity:**
  - The project lived on Launchpad from 2011 and was "revived on Github" on 2024-11-06 (wiki history).
  - Git history: the spec repo runs from 2024-11-01 to 2025-01-03 (last commit `e033e00`, "some reorg"). GTK Viewer
    last commit 2025-01-03. Android viewer last commit 2024-12-26. Editor last commit 2025-01-27, read through
    `gh api`.
  - The spec repo has 0 open issues and 12 stars, read through `gh api repos/...` on 2026-11-20.
  - The last wiki history entry is ACBF Viewer v3.0. The wiki labels it "2024 January 3rd" under the 2025 heading,
    which looks like a typo for 2025.
- **Licences:**
  - Spec ODTs and How-To: "Creative Commons Attribution-ShareAlike 3.0 Unported" (licence section of each ODT).
  - Spec repo `LICENSE`, covering the XSD and samples: GPL-3.0.
  - ACBF Viewer, ACBF Viewer for Android and ACBF Editor: GPL-3.0 (each repo's `LICENSE` and the GitHub API).
  - Sample comic "Craphound": Creative Commons, per the wiki history. The `<license>` element was not checked.
- **Parsers found** (GitHub repo search plus a web search; not exhaustive):
  - No published Kotlin or Java ACBF library.
  - [remggo/prism-panels-android](https://github.com/remggo/prism-panels-android): a Kotlin Android reader with an
    ACBF parser (`parser/ComicParser.kt`). The GitHub API reports **no licence**, so the code is not reusable as is.
  - [thusson13/acbf](https://github.com/thusson13/acbf): an Android/Java project from 2014 with no licence. Its
    content was not checked.
  - Python: [Grafcube/libacbf](https://github.com/Grafcube/libacbf) (BSD-3-Clause, last push 2023) and
    [mizaki/acbfxml](https://github.com/mizaki/acbfxml) (MIT, ComicTagger plugin).
  - The wiki history says Krita's Comics Project Management Tools export ACBF. Not verified independently.
- Mihon already parses `ComicInfo.xml` with xmlutil (`nl.adaptivity.xmlutil.serialization.XML`):
  `source-local/src/main/kotlin/tachiyomi/source/local/LocalSource.kt:259-262`, with the bindings in
  `app/src/main/java/mihon/app/di/AppBindings.kt:17-19`.

### 1.10 Spec vs XSD discrepancies relevant to a parser

| Item | Spec prose | XSD 1.1 |
| --- | --- | --- |
| `languages/text-layer/@show` | optional, default True | `use="required"` (#L456) |
| body `text-layer/@lang` | "Can have" | `use="required"` (#L509) |
| `languages/text-layer/@lang` uniqueness | "unique identificator" | not enforced; the sample repeats `en` |
| `transparent` | listed | present (#L497) |
| page `image` | "occurs only once" | `minOccurs=1 maxOccurs=1` (#L238), but the coverpage allows `maxOccurs=unbounded` (#L88) |

---

## 2. How Mihon loads source extensions

### 2.1 Discovery and selection

- Shared extensions are installed APKs found with `PackageManager.getInstalledPackages(PACKAGE_FLAGS)`
  (`app/src/main/java/eu/kanade/tachiyomi/extension/util/ExtensionLoader.kt:126-135`). This needs
  `QUERY_ALL_PACKAGES` (`app/src/main/AndroidManifest.xml:24-27`).
- Private extensions are `<filesDir>/exts/<pkg>.ext` files read with `getPackageArchiveInfo`. They are forced
  read-only, "since Android 14+ requires them to be read-only" (`app/src/main/java/eu/kanade/tachiyomi/extension/util/ExtensionLoader.kt:62-64, 137-154`). Android 14 docs:
  "all dynamically-loaded files must be marked as read-only. Otherwise, the system throws an exception"
  ([behavior-changes-14, Safer dynamic code loading](https://developer.android.com/about/versions/14/behavior-changes-14)).
- When both exist, the higher `versionCode` wins and shared wins ties (`app/src/main/java/eu/kanade/tachiyomi/extension/util/ExtensionLoader.kt:157-165, 459-473`).
- All extensions load concurrently, and one bad APK only marks itself `NotLoaded`
  (`app/src/main/java/eu/kanade/tachiyomi/extension/util/ExtensionLoader.kt:170-186, 252-287`).
- Live updates come from `ExtensionInstallReceiver`, which listens for `PACKAGE_ADDED/REPLACED/REMOVED` plus the
  app's own `ACTION_EXTENSION_*` broadcasts for private installs
  (`app/src/main/java/eu/kanade/tachiyomi/extension/util/ExtensionInstallReceiver.kt:50-57, 129-147`).

### 2.2 Manifest contract

| Key | Kind | Use |
| --- | --- | --- |
| `tachiyomi.extension` | `<uses-feature>` name in `reqFeatures` | Marks the APK as an extension (`app/src/main/java/eu/kanade/tachiyomi/extension/util/ExtensionLoader.kt:45, 480-482`) |
| `tachiyomi.extension.class` | meta-data | `;`-separated class names, with a leading `.` meaning relative to the package. Each must be a `Source` or a `SourceFactory` (`:46, 398-428`) |
| `tachiyomi.extension.factory` | meta-data | Stored as `pkgFactory` (`:47, 446`) |
| `tachiyomi.extension.nsfw` | meta-data int | Legacy content flag (`:48, 326`) |
| `tachiyomix.name` | meta-data | Display name. The fallback is the app label minus "Tachiyomi: " (`:50, 310-312`) |
| `tachiyomix.extensionLib` | meta-data float | Lib version. The fallback is `versionName` up to its last `.` (`:51, 356-361`) |
| `tachiyomix.contentWarning` | meta-data int | 0/1/2 → SAFE/MIXED/NSFW (`:52, 317-328`) |

- Lib version gate: `SUPPORTED_LIB_VERSIONS = listOf(1.4, 1.6)`. Anything else → `UnsupportedLibVersion`
  (`app/src/main/java/eu/kanade/tachiyomi/extension/util/ExtensionLoader.kt:54, 362-367`).
- A missing `applicationInfo`, `metaData` or `versionName` gives `Malformed` (`:346-354`).

### 2.3 Class loading

- `DelegateLastClassLoaderCompat(appInfo.sourceDir, null, context.classLoader)` (`app/src/main/java/eu/kanade/tachiyomi/extension/util/ExtensionLoader.kt:391-396`). On
  Android 17+ (`CINNAMON_BUN`) it uses the platform `DelegateLastClassLoader`. Below that it uses a backport
  `PathClassLoader` with the same lookup order (`app/src/main/java/mihon/data/dalvik/DelegateLastClassLoaderCompat.kt:11-23, 29-57`).
- Platform docs: "The boot classpath is always searched first. Then, the list of dex files ... Finally, this
  classloader will delegate to the specified parent" (API 27+,
  [DelegateLastClassLoader](https://developer.android.com/reference/dalvik/system/DelegateLastClassLoader)). The
  app's `minSdk` is 26 (`gradle/mihon.versions.toml:3`).
- Effect: the extension's own copies of classes win over the app's, except for boot classes. Anything the extension
  lacks resolves against the **whole app class loader**.
- Instantiation calls the no-arg constructor through `Class.forName(..., false, classLoader)` (`:416`).

### 2.4 Signatures and trust

- Signatures are SHA-256 of the signing certificates. API 28+ uses `signingCertificateHistory`, or
  `apkContentsSigners` when there are several signers (`app/src/main/java/eu/kanade/tachiyomi/extension/util/ExtensionLoader.kt:490-504`).
- An unsigned APK → `Unsigned` (`:369-371`).
- `TrustExtension.isTrusted` (`app/src/main/java/eu/kanade/domain/extension/interactor/TrustExtension.kt:22-26`)
  passes when either:
  - any certificate matches the `signingKey` of a configured `ExtensionStore` (store model:
    `domain/src/main/java/mihon/domain/extension/model/ExtensionStore.kt`), or
  - `"$pkg:$versionCode:${fingerprints.last()}"` is in `SourcePreferences.trustedExtensions`
    (`app/src/main/java/eu/kanade/domain/source/service/SourcePreferences.kt:72-75`).
- A user grant covers one package, one version code and one certificate. `trust()` drops older grants for that
  package (`app/src/main/java/eu/kanade/domain/extension/interactor/TrustExtension.kt:28-35`), so every update of a sideloaded extension needs a new grant.
- UI flow: `NotLoaded.Reason.Untrusted` → `ExtensionsScreen` trust action
  (`app/src/main/java/eu/kanade/presentation/browse/ExtensionsScreen.kt:270`) → `ExtensionManager.trust`
  (`app/src/main/java/eu/kanade/tachiyomi/extension/ExtensionManager.kt:321-327`). Changes to trust or stores
  trigger a reload (`app/src/main/java/eu/kanade/domain/extension/interactor/TrustExtension.kt:46-58`).
- Warning shown to the user: "Malicious extensions can read any stored login credentials or execute arbitrary code.
  By trusting this extension, you accept these risks." (`i18n/src/commonMain/moko-resources/base/strings.xml:360`).
- Private install refuses a downgrade or a change of signing key (`app/src/main/java/eu/kanade/tachiyomi/extension/util/ExtensionLoader.kt:70-81`).

### 2.5 The `source-api` boundary

- The module exports `Source`, `CatalogueSource`, `ConfigurableSource`, `SourceFactory`, `UnmeteredSource`,
  `HttpSource`/`ParsedHttpSource`/`ResolvableSource` and the models (`Page`, `SChapter`, `SManga`, `Filter`, …), as
  listed in `source-api/src/main/kotlin/eu/kanade/tachiyomi/source/**`. Its API is `suspend` with deprecated Rx
  shims (`source-api/src/main/kotlin/eu/kanade/tachiyomi/source/Source.kt:14-106`).
- R8 keep rules name what extensions may implement or call. These include `AppInfo`, `NetworkHelper`,
  `JavaScriptEngine` and the OkHttp helpers (`source-api/consumer-proguard.pro:1-32`). The app also keeps
  `androidx.preference`, `kotlin`, `kotlinx.coroutines/serialization`, `okhttp3`, `okio`, `jsoup`, `rx`, quickjs,
  `injekt` and zstd (`app/proguard-rules.pro:7-19`).
- **`-dontobfuscate` is set** (`app/proguard-rules.pro:1`). Every surviving app class keeps its real name and can be
  reached by reflection or a direct link.
- Service access goes through Injekt, bridged to Metro and limited to `Application`, `Context`, `Json`, `ProtoBuf`,
  `XML`, `NetworkHelper` and `JavaScriptEngine`
  (`app/src/main/java/mihon/app/di/injekt/MetroInjektRegistrar.kt:25-35`, installed at
  `app/src/main/java/eu/kanade/tachiyomi/App.kt:132`). `HttpSource` takes `network` with `injectLazy()`
  (`source-api/src/main/kotlin/eu/kanade/tachiyomi/source/online/HttpSource.kt:33`).
- Conclusion from the code: the boundary is a compile-time API plus an R8 keep list. At runtime an extension shares
  the process, UID, permissions, files, databases and the full app class loader.

### 2.6 Reusing the mechanism for reader plugins (facts, no decision)

- Each piece of the pipeline is keyed on its own constant, so a parallel loader is mechanically straightforward:
  - feature string (`isPackageAnExtension`)
  - meta-data keys
  - `SUPPORTED_LIB_VERSIONS`
  - entry-type check (`is Source` / `is SourceFactory`)
  - private dir name (`exts`)
  - trust preference key
- A new `uses-feature` name with new meta-data keys and a new lib-version list would keep reader plugins out of the
  source list. The current `isPackageAnExtension` matches only `tachiyomi.extension`.
- Things that would need separate decisions because the code does not cover them:
  - ExtensionStore indexes and repos model only sources.
  - `Extension.Loaded` holds `sources`.
  - `ExtensionManager` registers into the `SourceManager`.
- An API module like `source-api` would need its own consumer keep rules. The plugin side would compile against it
  `compileOnly`, which is how the extension convention works. The extension build itself is outside this repo, so
  this is **unverified here**.
- The plugin would run inside `ReaderActivity`'s process with access to Views and Compose. That is the property
  in-process overlays need (§3).

### 2.7 Security implications of in-process plugins

These follow from the code above:

- **Same identity:** the plugin runs as the app's UID with all manifest permissions (`app/src/main/AndroidManifest.xml:6-34`:
  `INTERNET`, `QUERY_ALL_PACKAGES`, `REQUEST_INSTALL_PACKAGES`, `REQUEST_DELETE_PACKAGES`,
  `UPDATE_PACKAGES_WITHOUT_USER_ACTION`, and more). It can read app storage, preferences and tracker or source
  credentials. The app's own trust dialog states this.
- **No API enforcement:** delegate-last loading plus the app class loader as parent plus `-dontobfuscate` means a
  plugin can link against internals. Internals change without notice, so upgrades can break plugins and plugins can
  change app state.
- **Stability:** an uncaught exception or ANR in plugin code on the UI thread (overlay drawing, gesture handlers)
  takes down the reader. Today only *loading* is wrapped (`loadExtensionCatching`); runtime calls into `Source` are
  not isolated.
- **Reader content exposure:** the plugin sees page bytes and chapter metadata. For the ACBF reader plugin that is the intended
  use, but trust is granted per APK, not per capability.
- Android's own guidance: "avoid dynamically loading code whenever possible, as doing so greatly increases the risk
  that an app can be compromised by code injection or code tampering"
  ([behavior-changes-14](https://developer.android.com/about/versions/14/behavior-changes-14)).

### 2.8 Alternatives compared

| | In-process APK (extension model) | Bound service in a separate plugin APK/process (AIDL) | In-repo module compiled into the app |
| --- | --- | --- | --- |
| Isolation | None (§2.7) | Separate UID/process; the plugin has only its own permissions | None, but code is reviewed and versioned with the app |
| UI overlay | Direct Views/Compose inside page holders | Cannot hand Views across processes. Options: (a) the plugin returns data (polygons, text) and the app draws; (b) remote rendering through `SurfaceControlViewHost`, API 30+, above `minSdk` 26 ([docs](https://developer.android.com/reference/android/view/SurfaceControlViewHost)). Per the docs, `SurfaceView#setChildSurfacePackage` "ensure[s] the accessibility hierarchies are linked" | Direct |
| Data transfer | Shared memory | Binder: "The Binder transaction buffer has a limited fixed size, currently 1MB, which is shared by all transactions in progress for the process" ([TransactionTooLargeException](https://developer.android.com/reference/android/os/TransactionTooLargeException)). Page images cannot be sent as bitmaps; an fd/`ParcelFileDescriptor` or URI grant would be needed (that route is unverified here) | Shared memory |
| Threading | App threads | "Calls from a remote process are dispatched from a thread pool ... an implementation of an AIDL interface must be completely thread-safe". Sync calls on the main thread risk ANR ([AIDL guide](https://developer.android.com/develop/background-work/services/aidl)) | App threads |
| Versioning | Lib-version list plus a binary-compatible Kotlin API | "Any changes that you make to your AIDL interface after your first release must remain backward compatible" (AIDL guide) | Ships with the app; no external contract |
| Failure mode | Crash takes down the app | `DeadObjectException` on a broken connection; the host survives (AIDL guide) | Crash takes down the app |
| Discovery | Already built (`ExtensionLoader`) | `queryIntentServices` plus `bindService`; the app already holds `QUERY_ALL_PACKAGES` | None needed |
| Third-party plugins | Yes | Yes | No (fork only) |
| Cost | Low: reuse loader and trust | High: AIDL/Parcelable API, lifecycle, fd passing, app-side rendering of plugin data | Lowest |

---

## 3. Reader viewers

### 3.1 Which viewer runs

- `ReadingMode.toViewer` (`app/src/main/java/eu/kanade/tachiyomi/ui/reader/setting/ReadingMode.kt:79-98`):
  - When `basePreferences.highQualityRenderer` is on (key `pref_high_quality_renderer_key`, default **false**;
    `app/src/main/java/eu/kanade/domain/base/BasePreferences.kt:40`), every mode uses `WebGpuViewer` or
    `WebGpuViewerContinuous`.
  - Otherwise: `L2R`/`R2L`/`VerticalPagerViewer` or `WebtoonViewer` (`isContinuous` false for "long strip with
    gaps").
- `Viewer` interface (`app/src/main/java/eu/kanade/tachiyomi/ui/reader/viewer/Viewer.kt:16-48`): `Content(modifier)`
  (Composable), `destroy`, `setChapters`, `moveToPage`, `moveForward` and `moveBackward`. It exposes **no page
  geometry, no zoom state and no events**.
- `ReaderActivity` is Compose-hosted. `ReaderViewer()` renders `viewer?.Content(...)` inside a `Box`, followed by
  `ReaderContentOverlay` (brightness/colour) and the page indicator
  (`app/src/main/java/eu/kanade/tachiyomi/ui/reader/ReaderActivity.kt:234-255, 456-478`).

### 3.2 Pager

- `PagerViewer` wraps a `DirectionalViewPager` subclass in `AndroidView`
  (`app/src/main/java/eu/kanade/tachiyomi/ui/reader/viewer/pager/PagerViewer.kt:174-187`), with `offscreenPageLimit = 1` (`:114`).
- Each page is a `PagerPageHolder`, which extends `ReaderPageImageView`, a `FrameLayout`
  (`app/src/main/java/eu/kanade/tachiyomi/ui/reader/viewer/pager/PagerPageHolder.kt:28-32`, `app/src/main/java/eu/kanade/tachiyomi/ui/reader/viewer/ReaderPageImageView.kt:56`).
- Load path:
  1. `page.stream()` bytes go into a `Buffer`.
  2. `processPagedImage` may split or rotate the image (§3.5).
  3. Animated detection.
  4. `setImage(source, isAnimated, Config(...cropBorders...))` (`app/src/main/java/eu/kanade/tachiyomi/ui/reader/viewer/pager/PagerPageHolder.kt:140-183`).
- Still images: `SubsamplingScaleImageView` (mihonapp fork), `MATCH_PARENT` at (0,0) of the holder.
  - Settings: `PAN_LIMIT_INSIDE` and `setCropBorders(config.cropBorders)` (`app/src/main/java/eu/kanade/tachiyomi/ui/reader/viewer/ReaderPageImageView.kt:265-288, 303-338`).
  - Zoom limits are set on `onReady`: `maxScale = scale * 5`, double tap ×2 (`:290-301`).
  - The listener sees `onScaleChanged` (forwarded) and `onCenterChanged` ("Not used") (`:273-283`).
- Animated images: `PhotoView` (Coil drawable) (`app/src/main/java/eu/kanade/tachiyomi/ui/reader/viewer/ReaderPageImageView.kt:386-455`).
- Taps are detected at the `Pager` level (`app/src/main/java/eu/kanade/tachiyomi/ui/reader/viewer/pager/Pager.kt:33-45, 60-66`) and turned into a fraction of the
  pager size for `activity.onViewerTap` (`app/src/main/java/eu/kanade/tachiyomi/ui/reader/viewer/pager/PagerViewer.kt:118-128`). SSIV also carries a click listener that calls
  `onViewClicked` (`app/src/main/java/eu/kanade/tachiyomi/ui/reader/viewer/ReaderPageImageView.kt:284`).

### 3.3 Webtoon

- `WebtoonFrame` (a `FrameLayout`) holds a `WebtoonRecyclerView` (`app/src/main/java/eu/kanade/tachiyomi/ui/reader/viewer/webtoon/WebtoonViewer.kt:51-56, 171-173`).
- Pages are `ReaderPageImageView(isWebtoon = true)`, created in `app/src/main/java/eu/kanade/tachiyomi/ui/reader/viewer/webtoon/WebtoonAdapter.kt:71-72` and bound by
  `WebtoonPageHolder`. Layout params are `MATCH_PARENT` × `WRAP_CONTENT`, with `marginStart`/`marginEnd =
  sidePaddingPixels` and `bottomMargin = 15dp` when not continuous (`app/src/main/java/eu/kanade/tachiyomi/ui/reader/viewer/webtoon/WebtoonPageHolder.kt:95-104`).
- **Still images do not use SSIV here.** `setImage` takes `prepareStripImageView` for webtoon
  (`app/src/main/java/eu/kanade/tachiyomi/ui/reader/viewer/ReaderPageImageView.kt:184-196, 340-384`). The image is decoded by Coil's custom `ImageDecoder.decodeStrips()`
  into horizontal `Bitmap` strips, possibly downsampled (`app/src/main/java/eu/kanade/tachiyomi/data/coil/ImageDecoder.kt:106-163`).
- `WebtoonStripImageView` measures `height = width * imageHeight / imageWidth` and draws strips scaled by
  `width / imageWidth` (`app/src/main/java/eu/kanade/tachiyomi/ui/reader/viewer/webtoon/WebtoonStripImageView.kt:86-107`). It ignores touch (`:109`). It frees and
  re-decodes strips when detached if they exceed 64 MB (`:61-77`).
- Animated images use a plain `AppCompatImageView` with `adjustViewBounds` (`app/src/main/java/eu/kanade/tachiyomi/ui/reader/viewer/ReaderPageImageView.kt:386-395`).
- **Zoom is a transform on the whole RecyclerView** (`viewer/webtoon/WebtoonRecyclerView.kt`):
  - `scaleX = scaleY = currentScale` (`:193-197`).
  - Translation through `x`/`y`, clamped by `getPositionX/Y` (`:109-123`).
  - Range 0.5–3, or 1–3 with zoom-out disabled (`:371-373`).
  - Below 1×, the recycler's `layoutParams.height` grows to `originalHeight / scale` (`:199-225`).
  - The pivot is never set, so the View default (centre) applies. The pivot was read from code, not docs; see
    [View#setPivotX](https://developer.android.com/reference/android/view/View#setPivotX(float)).
  - `WebtoonFrame` feeds `ScaleGestureDetector` and fling events to the recycler
    (`app/src/main/java/eu/kanade/tachiyomi/ui/reader/viewer/webtoon/WebtoonFrame.kt:17-110`).
- **No callback fires on webtoon zoom.** `currentScale` is private. Only `scaleX`/`x`/`y` can be read off the View.
  `WebtoonPageHolder` hooks `frame.onScaleChanged`, but strip views never call it (only SSIV/PhotoView do).
- Scroll events: `recycler.addOnScrollListener { onScrolled → tracker.onScrolledBy(...) }`
  (`app/src/main/java/eu/kanade/tachiyomi/ui/reader/viewer/webtoon/WebtoonViewer.kt:110-121`).

### 3.4 WebGPU renderer (opt-in)

- `WebGpuViewer.Content` calls `ImageViewer(state = viewerState)` from `ca.mpreg:webgpuviewer`
  (`app/src/main/java/eu/kanade/tachiyomi/ui/reader/viewer/webgpu/WebGpuViewer.kt:1054-1056`; version 58 in `gradle/libs.versions.toml:78,198`). The library is MIT,
  [mpreg-ca/webgpuviewer](https://github.com/mpreg-ca/webgpuviewer).
- Pages are GPU textures. `ImagePage` has `scale`, `x`, `y` in normalised viewer units
  ([ImagePage.kt#L1490-L1499](https://github.com/mpreg-ca/webgpuviewer/blob/fa6f7590bc23e04d1e2f739031c26eafc0c6c801/library/src/main/java/ca/mpreg/webgpuviewer/viewer/ImagePage.kt#L1490-L1499)).
- Border trim runs inside the library (`Image(... trimColors ...)`, `it.crop`; `app/src/main/java/eu/kanade/tachiyomi/ui/reader/viewer/webgpu/WebGpuViewer.kt:1472-1505`). It is
  skipped in dual-page mode. Dual-page/spread logic lives in `app/src/main/java/eu/kanade/tachiyomi/ui/reader/viewer/webgpu/WebGpuViewer.kt:661-760`.
- The library can host Compose content *as* a page (`ComposePageHost`,
  [ComposePageHost.kt](https://github.com/mpreg-ca/webgpuviewer/blob/fa6f7590bc23e04d1e2f739031c26eafc0c6c801/library/src/main/java/ca/mpreg/webgpuviewer/viewer/ComposePageHost.kt)).
  **Whether it can host an overlay *over* an image page, and the exact image→screen transform, are unverified.**
  The library sources were not read that far.
- Taps arrive as `onTap(offset)` → `activity.onViewerTap` (`app/src/main/java/eu/kanade/tachiyomi/ui/reader/viewer/webgpu/WebGpuViewer.kt:815-817`).

### 3.5 Transforms between the file image and what is displayed

| Transform | Where | Effect on ACBF coordinates (file pixels W×H) |
| --- | --- | --- |
| Dual-page split (pager) | `DualPageSettings.processPagedImage` → `ImageUtil.splitInHalf` (`app/src/main/java/eu/kanade/tachiyomi/ui/reader/viewer/PageImageProcessing.kt:12-38, 69-89`; `core/common/src/main/kotlin/tachiyomi/core/common/util/system/ImageUtil.kt:116-135`) | Only when `dualPageSplit` is on and `W > H` (`core/common/src/main/kotlin/tachiyomi/core/common/util/system/ImageUtil.kt:108-111`). The output is **two pages**: the original `ReaderPage` plus an `InsertPage` (same `index`; `app/src/main/java/eu/kanade/tachiyomi/ui/reader/model/InsertPage.kt:3`). LEFT half `[0, W/2)`: x unchanged. RIGHT half `[W − W/2, W)`: `x' = x − (W − W/2)`. Which half each page gets depends on L2R/R2L and `dualPageInvert` (`app/src/main/java/eu/kanade/tachiyomi/ui/reader/viewer/PageImageProcessing.kt:69-89`). Areas crossing the gutter are cut. Re-encoded as JPEG q100 (`core/common/src/main/kotlin/tachiyomi/core/common/util/system/ImageUtil.kt:132`) |
| Rotate-to-fit (pager and webtoon) | `rotateDualPage` → `ImageUtil.rotateImage` (`app/src/main/java/eu/kanade/tachiyomi/ui/reader/viewer/PageImageProcessing.kt:59-67`; `core/common/src/main/kotlin/tachiyomi/core/common/util/system/ImageUtil.kt:137-150`) | Only for wide images when `dualPageRotateToFit` is on. `Matrix.postRotate(±90)` plus `createBitmap`. Derived: +90 gives `(x', y') = (H − y, x)`; −90 gives `(y, W − x)`. Untested |
| Split-and-stack (webtoon) | `processStripImage` → `ImageUtil.splitAndMerge` (`app/src/main/java/eu/kanade/tachiyomi/ui/reader/viewer/PageImageProcessing.kt:43-56`; `core/common/src/main/kotlin/tachiyomi/core/common/util/system/ImageUtil.kt:155-181`) | Wide images become one `W/2 × 2H` image, upper half first. The upper half is RIGHT unless inverted. A point in the upper source half maps to `(x − offU, y)`, and one in the lower half to `(x − offL, y + H)` |
| Crop borders (pager, SSIV) | `setCropBorders` → SSIV `Decoder` | SSIV detects a content rect `(cropLeft, cropTop, cropWidth, cropHeight)` and reports `cropWidth×cropHeight` as the source size ([Decoder.kt#L24-L87](https://github.com/mihonapp/subsampling-scale-image-view/blob/72a0537151a5514b2c15b8b6ee7308d684291c42/library/src/main/java/com/davemorrissey/labs/subscaleview/decoder/Decoder.kt#L24-L87)). The fields are **private**, and the `Decoder` is created inside SSIV's init task (`SubsamplingScaleImageView.java#L2773`). Needed: `s = file − (cropLeft, cropTop)`. Skipped for HDR images |
| Crop borders (webtoon) | `.cropBorders(config.cropBorders)` on the Coil request (`app/src/main/java/eu/kanade/tachiyomi/ui/reader/viewer/ReaderPageImageView.kt:379`) | The `Options.cropBorders` getter exists (`app/src/main/java/eu/kanade/tachiyomi/data/coil/Utils.kt:32`), but **no reader was found** in `ImageDecoder.decodeStrips` (grep across `app/`). Webtoon strips appear uncropped. Verify on device |
| Downsampling (webtoon strips, animated) | `ImageDecoder.decodeStrips` | Aspect ratio is kept up to integer rounding. Normalising by the displayed size cancels it |
| EXIF orientation | SSIV | SSIV source coordinates are "rotated and cropped source image pixels" ([SSIV.java#L57](https://github.com/mihonapp/subsampling-scale-image-view/blob/72a0537151a5514b2c15b8b6ee7308d684291c42/library/src/main/java/com/davemorrissey/labs/subscaleview/SubsamplingScaleImageView.java#L57)). Whether Mihon's decoder applies EXIF orientation is unverified. The reference viewer uses raw PIL pixels |

### 3.6 Mapping image pixels to screen, per mode

- **Pager, still image (SSIV):**
  - `view = sourceToViewCoord(sx, sy)`, which is `sx * scale + vTranslate.x` (and the same for y)
    ([SSIV.java#L1788-L1793, #L1824-L1855](https://github.com/mihonapp/subsampling-scale-image-view/blob/72a0537151a5514b2c15b8b6ee7308d684291c42/library/src/main/java/com/davemorrissey/labs/subscaleview/SubsamplingScaleImageView.java#L1788-L1855)).
  - It returns `null` until ready. `getScale()`, `getCenter()`, `getSWidth()/getSHeight()` and the inverse
    `viewToSourceCoord` are public (#L1740-L1780, #L2267-L2365).
  - `(sx, sy)` is the file point after the §3.5 transforms, minus the crop offset.
  - The result is in SSIV-view coordinates, which equal holder coordinates. While the user swipes, the holder itself
    moves inside the ViewPager.
  - Change notification: `OnStateChangedListener.onScaleChanged/onCenterChanged` (#L2728-L2746). `ReaderPageImageView`
    forwards only scale (`app/src/main/java/eu/kanade/tachiyomi/ui/reader/viewer/ReaderPageImageView.kt:273-283`). Animated pans (`animateCenter`) also report through
    `onCenterChanged` with an origin code.
- **Pager, animated (PhotoView):**
  - `getDisplayRect()` gives the drawable's on-view `RectF`
    ([PhotoView.java#L153](https://github.com/Baseflow/PhotoView/blob/2.3.0/photoview/src/main/java/com/github/chrisbanes/photoview/PhotoView.java#L153)).
    Then `vx = rect.left + (x / W) * rect.width()`, and the same for y.
  - Changes: `setOnMatrixChangeListener` (#L209). The reader currently uses only `setOnScaleChangeListener`
    (`app/src/main/java/eu/kanade/tachiyomi/ui/reader/viewer/ReaderPageImageView.kt:417-419`). No split, crop or rotate is applied to animated images: `processPagedImage`
    runs before animated detection, but `ImageUtil.isWideImage` decodes bounds only. Whether splitting an animated
    file keeps animation is unverified.
- **Webtoon:**
  - Holder-local: `vx = marginStart + (x / W') * stripView.width` and `vy = (y / H') * stripView.height`. `W'×H'` are
    the dimensions after `processStripImage`, and `stripView.height = width * H'/W'`.
  - Screen: the holder's `top` inside the recycler (scroll), then the recycler's View transform (scale about its
    centre, then `x`/`y` translation), then the frame and window offsets.
  - If the overlay is a **child of the page `FrameLayout`**, Android applies all of that when drawing and when
    hit-testing touches. Only the holder-local formula is needed.
  - An overlay outside the recycler, such as a Compose layer above the viewer, must recompute on every scroll,
    scale and translate. No zoom callback exists, so it would have to poll or add a hook.
- **WebGPU:** unverified (§3.4).

### 3.7 Where an overlay could attach, and the events available

| Need | Pager | Webtoon | WebGPU |
| --- | --- | --- | --- |
| Per-page container | `PagerPageHolder` (`FrameLayout`, one per item, created in `app/src/main/java/eu/kanade/tachiyomi/ui/reader/viewer/pager/PagerViewerAdapter.kt:60`) | `ReaderPageImageView` frame bound in `WebtoonPageHolder.bind` (`app/src/main/java/eu/kanade/tachiyomi/ui/reader/viewer/webtoon/WebtoonPageHolder.kt:87-93`); recycled | none (GPU surface) |
| Image ready | `onImageLoaded()` (`app/src/main/java/eu/kanade/tachiyomi/ui/reader/viewer/ReaderPageImageView.kt:105-108`; SSIV `onReady`, `:311-320`) | `onImageLoaded` after strips decode (`:364-371`) | internal |
| Page change | `PagerPageTracker.onPageChange` → `activity.onPageSelected(page)` and `holder.onPageSelected(forward)` (`app/src/main/java/eu/kanade/tachiyomi/ui/reader/viewer/pager/PagerPageTracker.kt:66-90, 115-121`; `app/src/main/java/eu/kanade/tachiyomi/ui/reader/viewer/pager/PagerViewer.kt:92-107`) | `WebtoonPageTracker` → `activity.onPageSelected` (`app/src/main/java/eu/kanade/tachiyomi/ui/reader/viewer/webtoon/WebtoonPageTracker.kt:86`) | `onPageChange` (`app/src/main/java/eu/kanade/tachiyomi/ui/reader/viewer/webgpu/WebGpuViewer.kt:1826-1840`) |
| Zoom | SSIV `onScaleChanged` / `onCenterChanged`; PhotoView matrix listener | none (View transform only) | unverified |
| Scroll | ViewPager `onPageScrollStateChanged` only (`app/src/main/java/eu/kanade/tachiyomi/ui/reader/viewer/pager/PagerViewer.kt:104-106`); `onPageScrolled` not overridden | `OnScrollListener.onScrolled` (`app/src/main/java/eu/kanade/tachiyomi/ui/reader/viewer/webtoon/WebtoonViewer.kt:110-121`) | unverified |
| Recycle | `onDetachedFromWindow` (`app/src/main/java/eu/kanade/tachiyomi/ui/reader/viewer/pager/PagerPageHolder.kt:65-70`) | `WebtoonPageHolder.recycle()` (`:109-117`) | — |
| Tap | taps go to the `Pager` gesture detector before children (`app/src/main/java/eu/kanade/tachiyomi/ui/reader/viewer/pager/Pager.kt:60-66`). Child consumption is untested | `WebtoonFrame` and `WebtoonRecyclerView` detectors (`app/src/main/java/eu/kanade/tachiyomi/ui/reader/viewer/webtoon/WebtoonFrame.kt:22-27, 51-71`; `app/src/main/java/eu/kanade/tachiyomi/ui/reader/viewer/webtoon/WebtoonRecyclerView.kt:243-262`). `WebtoonStripImageView` returns false for touches | `onTap(offset)` |

- No existing extension point inserts views into holders, so any overlay needs changes in `ReaderPageImageView`, the
  holders or the viewers.
- Settings changes rebuild pages: pager `refreshAdapter()` (`app/src/main/java/eu/kanade/tachiyomi/ui/reader/viewer/pager/PagerViewer.kt:140-158, 287-292`); webtoon
  `refreshAdapter()` (`app/src/main/java/eu/kanade/tachiyomi/ui/reader/viewer/webtoon/WebtoonViewer.kt:148-169, 266-273`).

### 3.8 What ReaderActivity and ReaderViewModel expose

- `ReaderViewModel.state: StateFlow<State>` (`app/src/main/java/eu/kanade/tachiyomi/ui/reader/ReaderViewModel.kt:144, 1089-1105`) exposes:
  - `manga`, `source`, `viewerChapters` (prev, curr, next `ReaderChapter`)
  - `currentPage` (**1-based**, set as `pageIndex + 1`, `:646-647`), `totalPages`, `menuVisible`, `dialog`
  - one-shot `Event`s, including `PageChanged` (`:1114-1123`)
- Also exposed: `mangaId` (`:149`), the private `chapterId` (`:172`) and `getSource()` (HttpSource only, `:776`).
- `ReaderChapter.chapter: tachiyomi.domain.chapter.model.Chapter`, which holds `id`, `url`, `name`, and so on.
  `ReaderChapter` also has `pages` and `pageLoader` (`app/src/main/java/eu/kanade/tachiyomi/ui/reader/model/ReaderChapter.kt:8-28`).
- `ReaderPage` (`app/src/main/java/eu/kanade/tachiyomi/ui/reader/model/ReaderPage.kt:6-18`) extends `source-api` `Page` (`index`, `url`, `imageUrl`,
  `statusFlow`). It adds `stream: (() -> InputStream)?` and `chapter`. **The archive entry name or file path is not
  kept.**
- `InsertPage` shares `index` with its parent (`app/src/main/java/eu/kanade/tachiyomi/ui/reader/model/InsertPage.kt:3`).
- The activity calls back with `onPageSelected(page)`, `onPageLongTap(page)` and `onViewerTap(pos)`
  (`app/src/main/java/eu/kanade/tachiyomi/ui/reader/ReaderActivity.kt:533-540, 756-766`).

### 3.9 Local CBZ chapters and sidecar reachability

- Chapter discovery happens in `LocalSource.getChapterList`. Each child of the manga folder that is a directory, a
  supported archive (`zip`, `cbz`, `rar`, `cbr`, `7z`, `cb7`, `tar`, `cbt`;
  `source-local/src/main/kotlin/tachiyomi/source/local/io/Archive.kt:8`) or an `.epub` becomes a chapter. The
  chapter URL is `"<mangaDir>/<fileName>"` (`source-local/src/main/kotlin/tachiyomi/source/local/LocalSource.kt:291-298`).
  - **A standalone `.acbf` is not a chapter.**
  - **An `.acbf` beside `book.cbz` is ignored**, though it can be listed with `getFilesInMangaDirectory`
    (`source-local/src/main/kotlin/tachiyomi/source/local/io/LocalSourceFileSystem.kt:29-31`).
- Loading: `ChapterLoader` → `LocalSource.getFormat(SChapter)` (public, `source-local/src/main/kotlin/tachiyomi/source/local/LocalSource.kt:347-360`). Each format has
  its own loader:
  - `Format.Archive` → `ArchivePageLoader(file.archiveReader(context))`
  - `Directory` → `DirectoryPageLoader`
  - `Epub` → `EpubPageLoader`
  
  (`app/src/main/java/eu/kanade/tachiyomi/ui/reader/loader/ChapterLoader.kt:95-110`). Downloaded chapters stored as CBZ also go through
  `ArchivePageLoader` (`app/src/main/java/eu/kanade/tachiyomi/ui/reader/loader/DownloadPageLoader.kt:40-52`).
- `ArchivePageLoader.getPages` keeps entries where `ImageUtil.isImage(name)` holds (by extension, or sniffing the
  content). It sorts them case-insensitively in natural order and numbers them. Only a stream closure over
  `entry.name` survives (`app/src/main/java/eu/kanade/tachiyomi/ui/reader/loader/ArchivePageLoader.kt:15-26`). An `.acbf` entry is skipped as a non-image.
  - Archive structure is flattened: names include folders, and sorting is by full path.
  - For the sample CBZ this order (`cover.jpg`, `page1…page23`) happens to match the viewer's numbering (cover =
    page 1). That is a naming coincidence, not something the spec guarantees.
- `ArchiveReader` (libarchive over an mmapped fd) offers `useEntries {}` and `getInputStream(entryName)`. The second
  re-scans from the start for an exact name match
  (`core/archive/src/main/kotlin/mihon/core/archive/ArchiveReader.kt:10-38`).
- Precedent: `LocalSource.getComicInfoForChapter` already reads a sidecar by name. For directories it uses
  `UniFile.findFile`; for archives it opens `archiveReader(...)` and calls `getInputStream(COMIC_INFO_FILE)`
  (`source-local/src/main/kotlin/tachiyomi/source/local/LocalSource.kt:231-239`). An `.acbf` entry could be reached the same way. Its name is not fixed, so finding it
  means scanning `useEntries` for `*.acbf`, which is what the viewers do at the archive root.
- `ArchivePageLoader.reader` is private, so code that holds only a `ReaderPage` cannot reach it. Today reaching the
  archive means calling `LocalSource.getFormat(chapter)` and opening a second reader, or changing the loader.

### 3.10 Existing accessibility in the reader

- Both view-based viewers block focus into pages:
  - `pager.isFocusable = false` and `descendantFocusability = FOCUS_BLOCK_DESCENDANTS` (`app/src/main/java/eu/kanade/tachiyomi/ui/reader/viewer/pager/PagerViewer.kt:112-113`)
  - `recycler.isFocusable = false` (`app/src/main/java/eu/kanade/tachiyomi/ui/reader/viewer/webtoon/WebtoonViewer.kt:106`) and `frame.descendantFocusability =
    FOCUS_BLOCK_DESCENDANTS` (`:172`)
  - The Compose root `Box` is `.focusable()` for key handling (`app/src/main/java/eu/kanade/tachiyomi/ui/reader/ReaderActivity.kt:225`).
- No `contentDescription`/semantics on page images. The only content descriptions are on chrome: the bottom bar
  (`app/src/main/java/eu/kanade/presentation/reader/appbars/ReaderBottomBar.kt:41-62`), the chapter navigator and the transition page.
- No `TextToSpeech` anywhere in the repo (grep for `TextToSpeech`/`android.speech.tts`).
- For virtual items inside a custom View there is `ExploreByTouchHelper`: "a utility class for implementing
  accessibility support in custom Views that represent a collection of View-like logical items". In
  `getVisibleVirtualViews`, "the ordering of items ... specifies order of accessibility focus traversal"
  ([docs](https://developer.android.com/reference/androidx/customview/widget/ExploreByTouchHelper)). That ordering
  is how ACBF document order would reach TalkBack. Compose overlays would use semantics instead.

---

## Open questions for design

1. A generic reader plugin API, or ACBF in the fork core first (CLAUDE.local.md lists this as the first question)?
   Which of the three hosting models in §2.8, or a mix (for example in-process with a narrow API, plus a
   capability-scoped trust prompt)?
2. If plugins are separate APKs: reuse `ExtensionLoader` with a new feature/meta-data/lib-version set, or a separate
   loader? Share the ExtensionStore signing-key trust, or keep a separate trust list?
3. Should plugins draw (Views/Compose inside the page holder) or only *describe* overlays (polygons + text + style)
   for the app to render? The second option works across all three renderers and across IPC. The first gives
   plugins full UI freedom.
4. WebGPU renderer: support it from day one (this needs an image→screen transform or overlay hook from
   `webgpuviewer`), or declare overlays unsupported there?
5. Coordinate contract: should the app give plugins positions in file-image pixels (the app owns the
   split/rotate/crop/sample maths), or hand them the transformed image and a matrix? Who handles text-areas that
   cross a split gutter?
6. Pager crop borders: patch the SSIV fork to expose the crop rect, recompute the crop on the app side, or turn crop
   off while an overlay is active?
7. Page identity: add the archive entry name or path to `ReaderPage`, or give plugins a chapter-level "open
   resource by name" API? How do ACBF `href`s map to pages when names do not sort into body order or the cover is
   missing?
8. Sidecar scope: inside the CBZ/folder only (as the reference viewers do), or also `book.acbf` next to `book.cbz`
   and standalone `.acbf`? Standalone `.acbf` would need `LocalSource` chapter discovery changes and base64 image
   decoding.
9. Language model: how to present `<languages>` entries with repeated `lang` and `show` flags. Default layer choice
   (device locale, manga language, last used)? Per-manga memory?
10. Interaction: overlays switch tap handling from "tap anywhere = navigate/menu" to "tap a region = open panel".
    How do these coexist with `Pager`/`WebtoonRecyclerView` gesture detectors and navigation tap zones?
11. Accessibility scope: TalkBack focus order per page (from document order), auto-advance TTS across pages and
    chapters, and whether to unblock `FOCUS_BLOCK_DESCENDANTS` for pages that have overlays.
12. Parser: write one from the XSD with xmlutil (already a dependency), or adapt an existing implementation? The
    licences in §1.9 are GPL-3.0 (viewers), none (prism-panels) or Python (libacbf, BSD-3). Mihon's own licence
    terms for adapted code were not checked here.
13. Online sources: The ACBF reader plugin as described is local-only. Should the API also cover overlays produced by
    plugins (for example translation from OCR), where no sidecar exists?
