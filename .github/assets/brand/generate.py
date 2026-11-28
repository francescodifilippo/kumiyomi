"""Generates the Kumiyomi icon and logo: the kanji 組 on four puzzle tiles, the last one still arriving.

Run from anywhere: `python3 .github/assets/brand/generate.py [--chromium PATH]`. Without --chromium the PNGs are
skipped. Every asset comes from the geometry below, so a tweak is one number and a rerun.
"""
import argparse
import math
import pathlib
import subprocess
import sys
import tempfile

S = 240  # tile area, in drawing units
C = S / 2
# Full-icon viewport, in drawing units: small enough a scale that the tile corners and the tilted tile stay
# inside the adaptive icon's 66 dp safe circle of 108 dp.
VIEW = 620

BLUE, ORANGE, WHITE, INK = "#3D5A98", "#E9A23B", "#FFFFFF", "#111111"
LAUNCHER_BACKGROUND, DEBUG_BACKGROUND = "#FFFFFF", "#202125"
OUTLINE = 6
KANJI_WEIGHT = 24
KANJI_SCALE = 0.84
TAB_NECK, TAB_OUT, TAB_RADIUS = 12, 3, 17

# The arriving tile: shifted, then tilted around its own centre.
ARRIVE_DX, ARRIVE_DY, ARRIVE_DEG, ARRIVE_PIVOT = 16, 14, 9, 180

# 組 as strokes: 糸 reduced to a zigzag, a vertical and two dots; 且 as a box with two bars on a base line.
KANJI = ("M66,30 L40,74 L82,74 M82,74 L34,128 L100,120 M66,124 L66,212 M44,158 L32,190 M88,158 L100,188 "
         "M146,46 L146,192 M146,46 L204,46 L204,192 M146,98 L204,98 M146,146 L204,146 M126,196 L220,196")


def num(value):
    return f"{value:.2f}".rstrip("0").rstrip(".")


def edge(axis, fixed, a, b, direction, circles):
    """Edge from a to b along one axis, with a jigsaw tab in the middle bulging toward direction (+1 or -1)."""
    m = (a + b) / 2
    s = 1 if b > a else -1
    v = (direction, 0) if axis == "v" else (0, direction)
    t = (0, s) if axis == "v" else (s, 0)
    sweep = 1 if t[0] * v[1] - t[1] * v[0] < 0 else 0

    def point(along, outward):
        if axis == "v":
            return fixed + v[0] * outward, along
        return along, fixed + v[1] * outward

    reach = TAB_OUT + math.sqrt(TAB_RADIUS ** 2 - TAB_NECK ** 2)
    circles.append((*point(m, reach), TAB_RADIUS))
    p0, p1 = point(m - s * TAB_NECK, 0), point(m - s * TAB_NECK, TAB_OUT)
    p2, p3 = point(m + s * TAB_NECK, TAB_OUT), point(m + s * TAB_NECK, 0)
    end = (fixed, b) if axis == "v" else (b, fixed)
    pts = lambda p: f"{num(p[0])},{num(p[1])}"
    return (f"L{pts(p0)} L{pts(p1)} A{TAB_RADIUS},{TAB_RADIUS} 0 1 {sweep} {pts(p2)} L{pts(p3)} L{pts(end)}")


def tile(start, edges):
    circles = []
    path = f"M{num(start[0])},{num(start[1])} " + " ".join(edge(*e, circles) for e in edges) + " Z"
    return path, circles


# Tabs and sockets on every edge, outer ones included: four tiles of a larger puzzle.
TILES = {
    "tl": tile((0, 0), [("h", 0, 0, C, -1), ("v", C, 0, C, +1), ("h", C, C, 0, +1), ("v", 0, C, 0, +1)]),
    "tr": tile((C, 0), [("h", 0, C, S, +1), ("v", S, 0, C, +1), ("h", C, S, C, -1), ("v", C, C, 0, +1)]),
    "bl": tile((0, C), [("h", C, 0, C, +1), ("v", C, C, S, -1), ("h", S, C, 0, -1), ("v", 0, S, C, -1)]),
    "br": tile((C, C), [("h", C, C, S, -1), ("v", S, C, S, -1), ("h", S, S, C, +1), ("v", C, S, C, -1)]),
}
CORNERS = {"tl": (0, 0), "tr": (S, 0), "bl": (0, S), "br": (S, S)}


def arrive(x, y):
    a = math.radians(ARRIVE_DEG)
    dx, dy = x - ARRIVE_PIVOT, y - ARRIVE_PIVOT
    return (ARRIVE_PIVOT + dx * math.cos(a) - dy * math.sin(a) + ARRIVE_DX,
            ARRIVE_PIVOT + dx * math.sin(a) + dy * math.cos(a) + ARRIVE_DY)


def extremes():
    """Circles (x, y, r) that together bound every tile, outlines included, in drawing units."""
    out = []
    for name, (_, circles) in TILES.items():
        moved = arrive if name == "br" else (lambda x, y: (x, y))
        out.append((*moved(*CORNERS[name]), OUTLINE / 2))
        out += [(*moved(x, y), r + OUTLINE / 2) for x, y, r in circles]
    return out


def bounds():
    e = extremes()
    return (min(x - r for x, y, r in e), min(y - r for x, y, r in e),
            max(x + r for x, y, r in e), max(y + r for x, y, r in e))


def centre():
    x0, y0, x1, y1 = bounds()
    return (x0 + x1) / 2, (y0 + y1) / 2


def max_radius_dp():
    cx, cy = centre()
    units = max(math.hypot(x - cx, y - cy) + r for x, y, r in extremes())
    return units * 108 / VIEW


# Each variant is a list of layers: (tile name, fill, outline colour, kanji colour).
FULL = [("tl", BLUE, INK, WHITE), ("tr", BLUE, INK, WHITE), ("bl", BLUE, INK, WHITE), ("br", ORANGE, INK, WHITE)]
LINE_ART = [(name, None, WHITE, WHITE) for name in ["tl", "tr", "bl", "br"]]


def layers(variant):
    return {"foreground": FULL, "logo": FULL, "store": FULL, "monochrome": LINE_ART}.get(variant, [])


def kanji_bounds():
    """Bounds of the scaled kanji strokes, round caps included."""
    coords = [float(n) for n in KANJI.replace("M", " ").replace("L", " ").replace(",", " ").split()]
    xs = [C + (x - C) * KANJI_SCALE for x in coords[0::2]]
    ys = [C + (y - C) * KANJI_SCALE for y in coords[1::2]]
    half = KANJI_WEIGHT * KANJI_SCALE / 2
    return min(xs) - half, min(ys) - half, max(xs) + half, max(ys) + half


def background(variant):
    return {"background": LAUNCHER_BACKGROUND, "store": LAUNCHER_BACKGROUND, "debug_background": DEBUG_BACKGROUND}.get(
        variant,
    )


def frame(variant):
    """Viewport origin and size in drawing units."""
    if variant in ("logo", "notification"):
        # The notification icon is the kanji alone: status bar icons are tiny and drawn as one-colour silhouettes.
        x0, y0, x1, y1 = kanji_bounds() if variant == "notification" else bounds()
        size = max(x1 - x0, y1 - y0)
        return (x0 + x1 - size) / 2, (y0 + y1 - size) / 2, size
    cx, cy = centre()
    # Store listings mask the icon themselves, so show what a launcher shows: the middle 72 of 108 dp.
    size = VIEW * 72 / 108 if variant == "store" else VIEW
    return cx - size / 2, cy - size / 2, size


def render(variant, fmt):
    return (render_svg if fmt == "svg" else render_vector)(variant)


def render_svg(variant):
    x0, y0, size = frame(variant)
    defs, body = [], []
    if background(variant):
        body.append(f'<rect x="{num(x0)}" y="{num(y0)}" width="{num(size)}" height="{num(size)}" '
                    f'fill="{background(variant)}"/>')
    kanji = (f'<path d="{KANJI}" transform="translate({num(C)} {num(C)}) scale({KANJI_SCALE}) '
             f'translate({num(-C)} {num(-C)})" fill="none" stroke="{{colour}}" stroke-width="{KANJI_WEIGHT}" '
             f'stroke-linecap="round" stroke-linejoin="round"/>')
    tiles, kanjis = [], []
    for name, fill, line, ink in layers(variant):
        path = TILES[name][0]
        defs.append(f'<clipPath id="{name}"><path d="{path}"/></clipPath>')
        shape = (f'<path d="{path}" fill="{fill or "none"}" stroke="{line}" stroke-width="{OUTLINE}" '
                 f'stroke-linejoin="round"/>')
        part = f'<g clip-path="url(#{name})">{kanji.format(colour=ink)}</g>'
        if name == "br":
            body_br = (f'<g transform="translate({ARRIVE_DX} {ARRIVE_DY}) rotate({ARRIVE_DEG} {ARRIVE_PIVOT} '
                       f'{ARRIVE_PIVOT})">{shape}{part}</g>')
        else:
            tiles.append(shape)
            kanjis.append(part)
    if layers(variant):
        body += tiles + kanjis + [body_br]
    if variant == "notification":
        body.append(kanji.format(colour=WHITE))
    return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="{num(x0)} {num(y0)} {num(size)} {num(size)}">'
            f'<defs>{"".join(defs)}</defs>{"".join(body)}</svg>\n')


def argb(colour):
    return "#FF" + colour[1:]


def render_vector(variant):
    x0, y0, size = frame(variant)
    dp = 108 if variant not in ("logo", "notification") else 24
    lines = ['<?xml version="1.0" encoding="utf-8"?>',
             '<!-- Generated by .github/assets/brand/generate.py. Edit the script, not this file. -->',
             '<vector xmlns:android="http://schemas.android.com/apk/res/android"',
             f'    android:width="{dp}dp"', f'    android:height="{dp}dp"',
             f'    android:viewportWidth="{num(size)}"', f'    android:viewportHeight="{num(size)}">',
             f'    <group android:translateX="{num(-x0)}" android:translateY="{num(-y0)}">']
    if background(variant):
        lines.append(f'        <path android:fillColor="{argb(background(variant))}" '
                     f'android:pathData="M{num(x0)},{num(y0)} h{num(size)} v{num(size)} h{num(-size)} Z"/>')

    def shape(fill, line, indent):
        fill_attr = f' android:fillColor="{argb(fill)}"' if fill else ""
        return (f'{indent}<path{fill_attr} android:strokeColor="{argb(line)}" android:strokeWidth="{OUTLINE}" '
                f'android:strokeLineJoin="round" android:pathData="{{path}}"/>')

    def kanji(name, ink, indent):
        return [f'{indent}<group>',
                f'{indent}    <clip-path android:pathData="{TILES[name][0]}"/>',
                f'{indent}    <group android:pivotX="{num(C)}" android:pivotY="{num(C)}" '
                f'android:scaleX="{KANJI_SCALE}" android:scaleY="{KANJI_SCALE}">',
                f'{indent}        <path android:strokeColor="{argb(ink)}" android:strokeWidth="{KANJI_WEIGHT}" '
                f'android:strokeLineCap="round" android:strokeLineJoin="round" android:pathData="{KANJI}"/>',
                f'{indent}    </group>',
                f'{indent}</group>']

    fixed = [layer for layer in layers(variant) if layer[0] != "br"]
    for name, fill, line, _ in fixed:
        lines.append(shape(fill, line, "        ").format(path=TILES[name][0]))
    for name, _, _, ink in fixed:
        lines += kanji(name, ink, "        ")
    for name, fill, line, ink in layers(variant):
        if name == "br":
            lines.append(f'        <group android:translateX="{ARRIVE_DX}" android:translateY="{ARRIVE_DY}" '
                         f'android:rotation="{ARRIVE_DEG}" android:pivotX="{ARRIVE_PIVOT}" '
                         f'android:pivotY="{ARRIVE_PIVOT}">')
            lines.append(shape(fill, line, "            ").format(path=TILES[name][0]))
            lines += kanji(name, ink, "            ")
            lines.append('        </group>')
    if variant == "notification":
        lines += [line for line in kanji("tl", WHITE, "        ") if "clip-path" not in line]
    lines += ['    </group>', '</vector>', '']
    return "\n".join(lines)


VECTORS = {
    "app/src/main/res/drawable/ic_launcher_foreground.xml": "foreground",
    "app/src/main/res/drawable/ic_launcher_background.xml": "background",
    "app/src/main/res/drawable/ic_launcher_monochrome.xml": "monochrome",
    "app/src/debug/res/drawable/ic_launcher_foreground.xml": "foreground",
    "app/src/debug/res/drawable/ic_launcher_background.xml": "debug_background",
    "app/src/main/res/drawable/ic_kumiyomi.xml": "logo",
    "app/src/main/res/drawable/ic_mihon.xml": "notification",
}


def render_png(chromium, svg, out, size):
    with tempfile.TemporaryDirectory() as tmp:
        page = pathlib.Path(tmp, "page.html")
        page.write_text(f'<html><body style="margin:0"><style>svg{{width:{size}px;height:{size}px}}</style>'
                        f'{svg}</body></html>')
        subprocess.run([chromium, "--no-sandbox", "--disable-gpu", "--hide-scrollbars",
                        "--default-background-color=00000000", f"--window-size={size},{size}",
                        f"--screenshot={out}", page.as_uri()], check=True, capture_output=True)


def main(argv):
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--repo", type=pathlib.Path, default=pathlib.Path(__file__).resolve().parents[3])
    parser.add_argument("--chromium", help="headless Chromium used to render the PNGs")
    args = parser.parse_args(argv)
    for path, variant in VECTORS.items():
        (args.repo / path).write_text(render(variant, "vector"))
    (args.repo / ".github/assets/brand/logo.svg").write_text(render("logo", "svg"))
    if args.chromium:
        render_png(args.chromium, render("logo", "svg"), args.repo / ".github/assets/logo.png", 512)
        render_png(args.chromium, render("store", "svg"), args.repo / "fastlane/metadata/android/en-US/images/icon.png",
                   512)
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
