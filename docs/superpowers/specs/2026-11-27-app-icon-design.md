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
| `app/src/main/res/drawable/ic_launcher_monochrome.xml` | Themed icon (Android 13+): tiles filled, kanji and outlines cut out |
| `app/src/debug/res/drawable/ic_launcher_{foreground,background}.xml` | Same icon on a dark `#202125` background, so debug builds stand apart |
| `app/src/main/res/drawable/ic_mihon_splash.xml` | Splash icon: the foreground without background |
| `app/src/main/res/drawable/ic_mihon.xml` | In-app logo shown by `LogoHeader` (More, About) |
| `.github/assets/brand/logo.svg` | Master SVG |
| `.github/assets/logo.png`, `fastlane/metadata/android/en-US/images/icon.png` | 512×512 PNGs, rendered from the SVG with a headless Chromium passed to the script |

Vector drawables express each tile's share of the kanji with a `<group>` holding a `<clip-path>` for the tile, so
the geometry maps one to one from the SVG.

## My calls (check these)

- Resource names `ic_mihon` and `ic_mihon_splash` stay, which keeps upstream merges conflict-free. Only their
  content changes.
- `LogoHeader` switches from a tinted `Icon` to an untinted `Image`, so the logo keeps its colours.
- The light splash background changes from `@color/accent_blue` to white, since blue tiles on a blue background
  would vanish. The dark one stays `#202125`.
- The feature graphic (`featureGraphic.png`) and screenshots are out of scope.

## Verification

- Render the SVG and check it at 48 px in circle and squircle masks.
- `./gradlew check`, so lint validates the vector drawables.
- Install on a device: launcher icon, themed icon, splash, More and About.

## Left to the builder

Exact stroke weights, tab sizes and tilt, tuned so the icon stays readable at 48 px.
