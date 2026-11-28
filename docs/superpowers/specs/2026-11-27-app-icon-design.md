# Kumiyomi app icon and logo

## Intent

Replace the inherited Mihon icon and logo with a Kumiyomi identity. The name means "modular reading", and the
icon shows it: the kanji 組 (*kumi*, "assemble", originally "braided cord") made of puzzle tiles, with the last tile
still arriving, like a plugin that slots in.

## Decisions (from the user)

- The whole kanji 組, not only 糸. It reads "kumi" and so ties the icon to the app name.
- The kanji is drawn as thick geometric strokes (round caps and joins), not taken from a font. 糸 is reduced to a
  zigzag, a vertical stroke and two dots, and 且 to a box with two bars on a base line.
- Four tiles laid out 2×2, with jigsaw tabs and sockets on the outer edges too: four tiles of a larger puzzle, not a
  closed 2×2 puzzle.
- Black tile outlines. The white kanji is drawn over the outlines.
- The bottom-right tile is shifted and tilted, arriving into place.
- Colours: three blue tiles (`#3D5A98`) and an orange arriving tile (`#E9A23B`), white kanji, black (`#111111`)
  outlines.

## Approaches

1. **Generator script in the repo** (chosen). A stdlib-only Python script holds the geometry once and writes every
   asset. A tweak is one number and a rerun, and the assets can't drift apart.
2. Generated once, only the outputs committed. Cleaner repo, but every tweak means hand-editing six or seven files.

The user picked 1, expecting to tweak the logo after seeing it on a phone.

## Design

`.github/assets/brand/generate.py` writes:

| Output | Use |
|---|---|
| `app/src/main/res/drawable/ic_launcher_foreground.xml` | Adaptive icon foreground: the tiles and kanji, inside the 66 dp safe zone, the tilted tile included |
| `app/src/main/res/drawable/ic_launcher_background.xml` | White background |
| `app/src/main/res/drawable/ic_launcher_monochrome.xml` | Themed icon (Android 13+): line art, tile outlines and kanji strokes in one colour |
| `app/src/debug/res/drawable/ic_launcher_{foreground,background}.xml` | Same icon on a dark `#202125` background, so debug builds stand apart |
| `app/src/main/res/drawable/ic_kumiyomi.xml` | Colour logo, cropped to the tiles: shown by `LogoHeader` (More, About) and by the splash |
| `app/src/main/res/drawable/ic_mihon.xml` | One-colour line-art logo: the notification small icon |
| `.github/assets/brand/logo.svg` | Master SVG |
| `.github/assets/logo.png` | 512×512 PNG of the colour logo, transparent background |
| `fastlane/metadata/android/en-US/images/icon.png` | 512×512 store icon: white background, framed on the middle 72 of 108 dp as a launcher shows it |

Vector drawables express each tile's share of the kanji with a `<group>` holding a `<clip-path>` for the tile, so
the geometry maps one to one from the SVG.

## Calls made during design and implementation

- `ic_mihon` is also the notification small icon (library updates, backups, extension installs), which Android
  draws as a one-colour silhouette. So it becomes the line-art logo, and the colour logo is a new `ic_kumiyomi`.
  `ic_mihon_splash` is a layer-list that now points at `ic_kumiyomi`; it isn't generated.
- The themed icon is line art rather than filled tiles with the kanji cut out: vector drawable clips only intersect,
  so subtracting strokes would mean outlining them by hand.
- `LogoHeader` switches from a tinted `Icon` of `ic_mihon` to an untinted `Image` of `ic_kumiyomi`, so the logo keeps
  its colours.
- The light splash background changes from `@color/accent_blue` to white, since blue tiles on a blue background
  would vanish. The dark one stays `#202125`. The splash theme's system bar icons follow `@bool/lightStatusBar` and
  `@bool/lightNavigationBar`, so they stay visible on white.
- To fit the 66 dp safe circle, tilted tile included, the puzzle spans about 58% of the visible launcher icon.
- The feature graphic (`featureGraphic.png`) and screenshots are out of scope.

## Verification

- Render the SVG and check it at 48 px in circle and squircle masks.
- `./gradlew check`, so lint validates the vector drawables.
- Install on a device: launcher icon, themed icon, splash, More and About, notification icon.

## Left to the builder

Exact stroke weights, tab sizes and tilt, tuned so the icon stays readable at 48 px.
