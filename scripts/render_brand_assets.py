#!/usr/bin/env python3
"""Render Trivia's launcher icon, TV banner and Play graphics from one geometry.

The product mark is generated rather than drawn: an eight-tooth gear outline in the
TinkerNorth style (a thick stroke around hollow trapezoid teeth) with a thinner inner
ring, both nord8, around Inter Bold's question mark in nord13, whose dot is replaced by
a north-pointing arrowhead, on nord0. The gear comes from a few radii and angles, so it
is exactly eight-fold symmetric; the question mark is the font's own outline. Every file
below is drawn from that one geometry, so the vector icon, the bitmaps and the store
graphics cannot drift apart. Change this script and run it again rather than editing an
output by hand.

Writes, relative to the repository root:
  app/src/main/res/drawable/ic_launcher_background.xml   adaptive icon background
  app/src/main/res/drawable/ic_launcher_foreground.xml   adaptive icon foreground, 108dp
  app/src/main/res/drawable/ic_launcher_monochrome.xml   themed icon layer, Android 13+
  app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml     the adaptive icon
  app/src/main/res/mipmap-*dpi/ic_launcher.png           Android 7 icons, 48 to 192 px
  app/src/main/res/drawable-*dpi/banner.png              TV launcher banner, 160x90dp
  play/metadata/android/en-US/images/icon/trivia-icon-512.png                  512x512
  play/metadata/android/en-US/images/featureGraphic/trivia-feature-graphic.png  1024x500
  play/metadata/android/en-US/images/tvBanner/trivia-tv-banner.png             1280x720

Usage:
  python3 scripts/render_brand_assets.py                 rewrite every file above
  python3 scripts/render_brand_assets.py --out DIR       write the same tree under DIR
  python3 scripts/render_brand_assets.py --preview DIR   also write previews of the adaptive
                                                         icon to DIR: the 108dp canvas at
                                                         432 px, the 72dp a round launcher
                                                         mask shows, and the monochrome layer

Needs Python 3.10 or newer with Pillow and fontTools (pip install pillow fonttools). The
question mark comes from Inter Bold and the banner text from Roboto Mono Bold, both read
from app/src/main/res/font/; --question-font and --text-font take another copy, such as
the full Inter release, whose question mark outline is the same. Colours are read from
app/src/main/res/values/colors_primitives.xml.

Nothing is random: shapes are filled by a scanline rasteriser sampling 8x8 points per
pixel, and the banner gradient is ordered-dithered. The same inputs give the same pixels,
and the same Pillow build writes byte-identical PNGs.
"""

import argparse
import math
import xml.etree.ElementTree as ET
from pathlib import Path

from fontTools.pens.basePen import BasePen
from fontTools.ttLib import TTFont
from PIL import Image

REPO_ROOT = Path(__file__).resolve().parent.parent
RES = Path("app/src/main/res")
PLAY_IMAGES = Path("play/metadata/android/en-US/images")
COLOURS_FILE = REPO_ROOT / RES / "values" / "colors_primitives.xml"
DEFAULT_QUESTION_FONT = REPO_ROOT / RES / "font" / "inter_bold.ttf"
DEFAULT_TEXT_FONT = REPO_ROOT / RES / "font" / "roboto_mono_bold.ttf"
NOTE = "Written by scripts/render_brand_assets.py: change the script and run it again."

# The mark, on the adaptive icon's 108-unit canvas (one unit is one dp there). Angles grow
# clockwise on screen, because y points down.
CANVAS = 108.0
CENTRE = CANVAS / 2
SAFE_RADIUS = 33.0  # the circle every launcher mask keeps
TEETH = 8
TIP_RADIUS = 30.0  # to the flat top of a tooth: 60dp tip to tip
ROOT_RADIUS = 25.4  # to the outer edge of the gear between two teeth
TOOTH_TOP = 10.2  # width of a tooth's flat top
TOOTH_LEAN = math.radians(13)  # each flank leans out from the tooth's axis by this much
GEAR_STROKE = 3.3  # the gear outline, parallel to every side of the gear
RING_GAP = 2.8  # between the gear outline and the inner ring
RING_STROKE = 2.5  # the inner ring: thinner than the gear, and no stroke is under 2.5dp
GLYPH_GAP = 1.6  # between the inner ring and the question mark
# The arrowhead replacing the question mark's dot keeps the dot's centre line and its gap
# under the hook, and is taller and narrower than the dot, like a compass needle.
ARROW_HEIGHT = 1.35  # times the dot's height
ARROW_BASE = 0.85  # times the dot's width

# Android 7 launcher icons (no adaptive icons there): a nord0 rounded square, the mark
# at 70% of its size.
LEGACY_ICONS = {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}
LEGACY_CORNER = 0.18
LEGACY_MARK = 0.70

# The TV banner, designed at xhdpi: 320x180 px is the 160x90dp the launcher asks for.
# Lint wants every density, so the same design is rendered at each scale.
BANNER_SIZE = (320, 180)
BANNER_SCALES = {"mdpi": 0.5, "hdpi": 0.75, "xhdpi": 1.0, "xxhdpi": 1.5}
BANNER_MARK = 112.0  # gear tip to tip
BANNER_GAP = 14.0  # between the mark and the text
BANNER_TITLE = ("Trivia", 40.0, "nord6")  # text, size in px, colour
BANNER_WORDMARK = ("TinkerNorth", 16.0, "nord8")  # the tinkernorth.com header wordmark
BANNER_LINE_GAP = 10.0  # between the title's ink and the wordmark's
BANNER_GLOW = (90.0, 0.25)  # radius, opacity at the centre: tinkernorth.com's social card
BANNER_MARGIN = 16.0  # nothing is drawn closer to an edge

PLAY_ICON = (512, 330.0)  # full-bleed square, gear tip to tip
TV_BANNER = ((1280, 720), 4.0)  # the banner at 4x
FEATURE_GRAPHIC = ((1024, 500), 500 / 180)  # the banner composition, scaled to the height

SUPERSAMPLE = 8  # samples per pixel along each axis
FLATNESS = 0.01  # largest gap between a curve and the lines drawing it (pixels, when filling)


# ---- Colours ----------------------------------------------------------------------------


def read_palette(path):
    """The colour primitives as RGB tuples, by resource name."""
    palette = {}
    for colour in ET.parse(path).getroot().iter("color"):
        value = colour.text.strip().lstrip("#")
        if len(value) == 8:
            assert value[:2].upper() == "FF", f"{colour.get('name')} is not opaque"
            value = value[2:]
        palette[colour.get("name")] = tuple(int(value[i : i + 2], 16) for i in (0, 2, 4))
    return palette


# ---- Paths ------------------------------------------------------------------------------
# A contour is a list of segments: ("M", p) starts it, then ("L", p) is a line to p,
# ("Q", c, p) a quadratic curve through control point c to p, and ("A", centre, radius,
# a0, a1) a circular arc from angle a0 to a1 (radians). Every contour is closed.


def arc_point(centre, radius, angle):
    return (centre[0] + radius * math.cos(angle), centre[1] + radius * math.sin(angle))


def circle(centre, radius):
    start = -math.pi / 2
    return [
        ("M", arc_point(centre, radius, start)),
        ("A", centre, radius, start, start + math.pi),
        ("A", centre, radius, start + math.pi, start + 2 * math.pi),
    ]


def place(contours, scale, dx, dy):
    """The contours scaled by `scale`, then moved by (dx, dy)."""

    def move(p):
        return (p[0] * scale + dx, p[1] * scale + dy)

    placed = []
    for contour in contours:
        segments = []
        for segment in contour:
            if segment[0] == "A":
                _, centre, radius, a0, a1 = segment
                segments.append(("A", move(centre), radius * scale, a0, a1))
            else:
                segments.append((segment[0], *map(move, segment[1:])))
        placed.append(segments)
    return placed


def flatten(contour, flatness=FLATNESS):
    """The contour as a polygon whose sides stay within `flatness` of the curves."""
    points = []
    current = None
    for segment in contour:
        kind = segment[0]
        if kind in ("M", "L"):
            current = segment[1]
            points.append(current)
        elif kind == "Q":
            (x0, y0), (cx, cy), (x1, y1) = current, segment[1], segment[2]
            bend = math.hypot(x0 - 2 * cx + x1, y0 - 2 * cy + y1)
            steps = max(1, math.ceil(math.sqrt(bend / (4 * flatness))))
            for i in range(1, steps + 1):
                t = i / steps
                u = 1 - t
                points.append(
                    (u * u * x0 + 2 * u * t * cx + t * t * x1, u * u * y0 + 2 * u * t * cy + t * t * y1)
                )
            current = segment[2]
        else:
            _, centre, radius, a0, a1 = segment
            step = math.sqrt(8 * flatness / radius)
            steps = max(1, math.ceil(abs(a1 - a0) / step))
            points.extend(arc_point(centre, radius, a0 + (a1 - a0) * i / steps) for i in range(1, steps + 1))
            current = points[-1]
    return points


def bounds(contours):
    """(left, top, right, bottom) of the contours' ink."""
    points = [p for contour in contours for p in flatten(contour)]
    xs = [p[0] for p in points]
    ys = [p[1] for p in points]
    return min(xs), min(ys), max(xs), max(ys)


# ---- The mark ---------------------------------------------------------------------------


def gear_edge(offset):
    """The gear's outer edge (offset 0) or the same edge moved inwards by `offset`.

    Each tooth is a trapezoid: a flat top TOOTH_TOP wide at TIP_RADIUS, and flanks leaning
    out by TOOTH_LEAN down to the root circle. Moving every side inwards by the same
    distance keeps the outline's width equal all the way round, with sharp corners.
    """
    lean_cos, lean_sin = math.cos(TOOTH_LEAN), math.sin(TOOTH_LEAN)
    # One tooth in its own frame: `a` along its axis (outwards), `b` across it. The right
    # flank, moved inwards, passes through (a0, b0) heading (-cos lean, sin lean).
    a0 = TIP_RADIUS - offset * lean_sin
    b0 = TOOTH_TOP / 2 - offset * lean_cos
    top_a = TIP_RADIUS - offset
    top_b = TOOTH_TOP / 2 - offset * (1 - lean_sin) / lean_cos
    root = ROOT_RADIUS - offset
    # Walk down the flank to the first point on the root circle (the nearer root of
    # |(a0, b0) + s * (-cos lean, sin lean)| = root).
    reach = a0 * lean_cos - b0 * lean_sin
    s = reach - math.sqrt(reach * reach - (a0 * a0 + b0 * b0 - root * root))
    root_a, root_b = a0 - s * lean_cos, b0 + s * lean_sin
    root_half_angle = math.atan2(root_b, root_a)

    contour = []
    for tooth in range(TEETH):
        axis = -math.pi / 2 + tooth * 2 * math.pi / TEETH  # the first tooth points north
        ux, uy = math.cos(axis), math.sin(axis)

        def at(a, b):
            return (CENTRE + a * ux - b * uy, CENTRE + a * uy + b * ux)

        corners = [at(root_a, -root_b), at(top_a, -top_b), at(top_a, top_b), at(root_a, root_b)]
        if tooth == 0:
            contour.append(("M", corners[0]))
        # Later teeth start where the previous root arc ended.
        contour.extend(("L", corner) for corner in corners[1:])
        next_axis = axis + 2 * math.pi / TEETH
        contour.append(("A", (CENTRE, CENTRE), root, axis + root_half_angle, next_axis - root_half_angle))
    return contour


class SegmentPen(BasePen):
    """Records a TrueType glyph as contours of M, L and Q segments, in font units."""

    def __init__(self, glyph_set):
        super().__init__(glyph_set)
        self.contours = []

    def _moveTo(self, pt):
        self.contours.append([("M", pt)])

    def _lineTo(self, pt):
        self.contours[-1].append(("L", pt))

    def _qCurveToOne(self, pt1, pt2):
        self.contours[-1].append(("Q", pt1, pt2))

    def _curveToOne(self, pt1, pt2, pt3):
        raise ValueError("expected a TrueType font (quadratic outlines only)")


def glyph_contours(font, char):
    """The character's outline in font units, y flipped to point down like the screen."""
    glyph_set = font.getGlyphSet()
    name = font.getBestCmap()[ord(char)]
    pen = SegmentPen(glyph_set)
    glyph_set[name].draw(pen)
    flipped = [[(s[0], *((x, -y) for x, y in s[1:])) for s in contour] for contour in pen.contours]
    return flipped, font["hmtx"][name][0]


def question_mark(font, radius):
    """Inter Bold's question mark, its dot swapped for a north arrowhead, fitted inside a
    circle of `radius` around the canvas centre."""
    contours, _ = glyph_contours(font, "?")
    assert len(contours) == 2, "expected a hook and a dot"
    # The dot is the contour that lies wholly under the other (y points down).
    hook, dot = sorted(contours, key=lambda contour: bounds([contour])[3])
    left, top, right, bottom = bounds([dot])
    middle = (left + right) / 2
    half_base = (right - left) * ARROW_BASE / 2
    base = top + (bottom - top) * ARROW_HEIGHT
    arrow = [("M", (middle, top)), ("L", (middle + half_base, base)), ("L", (middle - half_base, base))]
    shape = [hook, arrow]
    # Centre the ink on the canvas and scale it until its farthest point meets the circle.
    left, top, right, bottom = bounds(shape)
    cx, cy = (left + right) / 2, (top + bottom) / 2
    reach = max(math.hypot(x - cx, y - cy) for contour in shape for x, y in flatten(contour))
    scale = radius / reach
    return place(shape, scale, CENTRE - cx * scale, CENTRE - cy * scale)


class Mark:
    """The product mark on the 108-unit canvas: the frost parts (gear outline and inner
    ring, filled even-odd so each edge alternates ink and gap) and the question mark."""

    def __init__(self, question_font, palette):
        self.colours = (palette["nord8"], palette["nord13"])
        ring_outer = ROOT_RADIUS - GEAR_STROKE - RING_GAP
        ring_inner = ring_outer - RING_STROKE
        self.frost = [
            gear_edge(0),
            gear_edge(GEAR_STROKE),
            circle((CENTRE, CENTRE), ring_outer),
            circle((CENTRE, CENTRE), ring_inner),
        ]
        self.question = question_mark(question_font, ring_inner - GLYPH_GAP)
        reach = max(
            math.hypot(x - CENTRE, y - CENTRE)
            for contour in self.frost + self.question
            for x, y in flatten(contour)
        )
        assert reach <= SAFE_RADIUS, f"the mark reaches {reach:.2f}dp, past the safe zone"


def text_contours(font, text, size):
    """The text's outlines at `size` px, with the baseline's start at (0, 0)."""
    scale = size / font["head"].unitsPerEm
    contours = []
    advance = 0
    for char in text:
        glyph, width = glyph_contours(font, char)
        contours += place(glyph, scale, advance * scale, 0)
        advance += width
    return contours


# ---- Raster output ----------------------------------------------------------------------


def coverage(contours, size, rule):
    """An "L" mask of the contours on a canvas of `size` px: each pixel is the share of its
    SUPERSAMPLE x SUPERSAMPLE sample points inside, by the even-odd or the non-zero rule."""
    polygons = [flatten(contour) for contour in contours]
    width, height = size
    xs = [x for polygon in polygons for x, _ in polygon]
    ys = [y for polygon in polygons for _, y in polygon]
    left, top = max(0, math.floor(min(xs))), max(0, math.floor(min(ys)))
    right, bottom = min(width, math.ceil(max(xs))), min(height, math.ceil(max(ys)))
    mask = Image.new("L", size, 0)
    if right <= left or bottom <= top:
        return mask
    n = SUPERSAMPLE
    columns, rows = (right - left) * n, (bottom - top) * n
    edges = []
    for polygon in polygons:
        for (x0, y0), (x1, y1) in zip(polygon, polygon[1:] + polygon[:1]):
            x0, y0, x1, y1 = (x0 - left) * n, (y0 - top) * n, (x1 - left) * n, (y1 - top) * n
            if y0 == y1:
                continue
            winding = 1 if y1 > y0 else -1
            if y0 > y1:
                x0, y0, x1, y1 = x1, y1, x0, y0
            edges.append((y0, y1, x0, (x1 - x0) / (y1 - y0), winding))
    edges.sort()
    samples = bytearray(columns * rows)
    active = []
    waiting = 0
    for row in range(rows):
        y = row + 0.5
        while waiting < len(edges) and edges[waiting][0] <= y:
            active.append(edges[waiting])
            waiting += 1
        active = [edge for edge in active if edge[1] > y]
        crossings = sorted((x0 + (y - y0) * slope, winding) for y0, _, x0, slope, winding in active)
        inside = 0
        start = 0.0
        for x, winding in crossings:
            was_inside = inside != 0
            inside = inside + winding if rule == "nonzero" else inside ^ 1
            if was_inside == (inside != 0):
                continue
            if not was_inside:
                start = x
                continue
            first = max(0, math.ceil(start - 0.5))
            last = min(columns, math.ceil(x - 0.5))
            if last > first:
                samples[row * columns + first : row * columns + last] = b"\xff" * (last - first)
    block = Image.frombytes("L", (columns, rows), bytes(samples))
    mask.paste(block.resize((right - left, bottom - top), Image.Resampling.BOX), (left, top))
    return mask


def paint(image, contours, colour, rule="nonzero"):
    image.paste(colour, None, coverage(contours, image.size, rule))


def paint_mark(image, mark, gear_size, centre, colours=None):
    """Draws the mark with its gear `gear_size` px tip to tip, centred on `centre`, in its
    own colours or in `colours` (frost, question)."""
    scale = gear_size / (2 * TIP_RADIUS)
    dx, dy = centre[0] - CENTRE * scale, centre[1] - CENTRE * scale
    frost, question = colours or mark.colours
    paint(image, place(mark.frost, scale, dx, dy), frost, "evenodd")
    paint(image, place(mark.question, scale, dx, dy), question)


# 8x8 Bayer matrix: ordered-dither thresholds, so a gradient that moves less than one
# step per many pixels shows no bands, and the result is the same on every run.
BAYER = [
    [0, 32, 8, 40, 2, 34, 10, 42],
    [48, 16, 56, 24, 50, 18, 58, 26],
    [12, 44, 4, 36, 14, 46, 6, 38],
    [60, 28, 52, 20, 62, 30, 54, 22],
    [3, 35, 11, 43, 1, 33, 9, 41],
    [51, 19, 59, 27, 49, 17, 57, 25],
    [15, 47, 7, 39, 13, 45, 5, 37],
    [63, 31, 55, 23, 61, 29, 53, 21],
]


def glowing_gradient(size, palette, glow_centre, glow_radius, glow_alpha):
    """tinkernorth.com's social card background: nord0 at the top left to nord1 at the
    bottom right (along the box's diagonal), with a nord8 glow fading linearly from
    `glow_alpha` at `glow_centre` to nothing at `glow_radius`, dithered to 8 bits."""
    width, height = size
    start, end, glow = palette["nord0"], palette["nord1"], palette["nord8"]
    across = [(i + 0.5) / width / 2 for i in range(width)]
    out = bytearray(width * height * 3)
    index = 0
    for j in range(height):
        down = (j + 0.5) / height / 2
        dy2 = (j + 0.5 - glow_centre[1]) ** 2
        thresholds = [(t + 0.5) / 64 for t in BAYER[j % 8]]
        for i in range(width):
            t = across[i] + down
            colour = [s + (e - s) * t for s, e in zip(start, end)]
            distance = math.sqrt((i + 0.5 - glow_centre[0]) ** 2 + dy2)
            if distance < glow_radius:
                alpha = glow_alpha * (1 - distance / glow_radius)
                colour = [c + (g - c) * alpha for c, g in zip(colour, glow)]
            threshold = thresholds[i % 8]
            for c in colour:
                out[index] = min(255, int(c + threshold))
                index += 1
    return Image.frombytes("RGB", size, bytes(out))


def rounded_square(size, radius):
    corners = [
        ((size - radius, radius), -math.pi / 2),
        ((size - radius, size - radius), 0.0),
        ((radius, size - radius), math.pi / 2),
        ((radius, radius), math.pi),
    ]
    contour = [("M", (radius, 0.0))]
    for centre, angle in corners:
        contour.append(("L", arc_point(centre, radius, angle)))
        contour.append(("A", centre, radius, angle, angle + math.pi / 2))
    return contour


def legacy_icon(size, mark, palette):
    image = Image.new("RGB", (size, size), palette["nord0"])
    paint_mark(image, mark, size * LEGACY_MARK, (size / 2, size / 2))
    icon = image.convert("RGBA")
    icon.putalpha(coverage([rounded_square(size, size * LEGACY_CORNER)], icon.size, "nonzero"))
    return icon


def play_icon(mark, palette):
    size, gear = PLAY_ICON
    image = Image.new("RGB", (size, size), palette["nord0"])
    paint_mark(image, mark, gear, (size / 2, size / 2))
    # Play asks for a 32-bit PNG and masks the corners itself, so the square stays opaque.
    return image.convert("RGBA")


def banner(size, scale, mark, palette, text_font):
    """The banner design scaled by `scale` and centred on a canvas of `size` px: the mark,
    then the title over the wordmark, left-aligned, as one group."""
    width, height = size
    lines = []
    for text, text_size, colour in (BANNER_TITLE, BANNER_WORDMARK):
        contours = text_contours(text_font, text, text_size * scale)
        lines.append((contours, bounds(contours), palette[colour]))
    (_, title_box, _), (_, word_box, _) = lines
    text_width = max(box[2] - box[0] for _, box, _ in lines)
    mark_size = BANNER_MARK * scale
    left = (width - (mark_size + BANNER_GAP * scale + text_width)) / 2
    mark_centre = (left + mark_size / 2, height / 2)
    text_left = left + mark_size + BANNER_GAP * scale
    gap = BANNER_LINE_GAP * scale
    block = (title_box[3] - title_box[1]) + gap + (word_box[3] - word_box[1])
    tops = [(height - block) / 2]
    tops.append(tops[0] + (title_box[3] - title_box[1]) + gap)

    glow_radius, glow_alpha = BANNER_GLOW
    image = glowing_gradient(size, palette, mark_centre, glow_radius * scale, glow_alpha)
    paint_mark(image, mark, mark_size, mark_centre)
    ink = [(mark_centre[0] - mark_size / 2, mark_centre[1] - mark_size / 2,
            mark_centre[0] + mark_size / 2, mark_centre[1] + mark_size / 2)]
    for (contours, box, colour), top in zip(lines, tops):
        dx, dy = text_left - box[0], top - box[1]
        paint(image, place(contours, 1.0, dx, dy), colour)
        ink.append((box[0] + dx, box[1] + dy, box[2] + dx, box[3] + dy))
    margin = BANNER_MARGIN * scale
    for x0, y0, x1, y1 in ink:
        assert x0 >= margin and y0 >= margin and x1 <= width - margin and y1 <= height - margin, (
            f"{size}: ink at {x0:.1f},{y0:.1f},{x1:.1f},{y1:.1f} is inside the {margin:.0f} px margin"
        )
    return image


def previews(directory, mark, palette):
    """The adaptive icon as launchers see it, for checking a change by eye."""
    directory.mkdir(parents=True, exist_ok=True)
    scale = 4  # 432 px for the 108dp canvas: xxxhdpi
    side = round(CANVAS * scale)
    full = Image.new("RGB", (side, side), palette["nord0"])
    paint_mark(full, mark, 2 * TIP_RADIUS * scale, (side / 2, side / 2))
    save_png(full, directory / "adaptive_icon_432.png", "RGB")
    # Launchers show the central 72dp through their mask; a circle is the tightest common one.
    shown = round(72 * scale)
    inset = (side - shown) // 2
    round_icon = full.crop((inset, inset, inset + shown, inset + shown)).convert("RGBA")
    round_mask = coverage([circle((shown / 2, shown / 2), shown / 2)], round_icon.size, "nonzero")
    round_icon.putalpha(round_mask)
    save_png(round_icon, directory / "adaptive_icon_round_mask.png", "RGBA")
    mono = Image.new("RGB", (side, side), (255, 255, 255))
    paint_mark(mono, mark, 2 * TIP_RADIUS * scale, (side / 2, side / 2), ((0, 0, 0), (0, 0, 0)))
    save_png(mono, directory / "adaptive_icon_monochrome_432.png", "RGB")


def save_png(image, path, mode):
    """Writes the PNG without metadata and reads it back to check its size and mode."""
    assert image.mode == mode, f"{path}: {image.mode}, expected {mode}"
    path.parent.mkdir(parents=True, exist_ok=True)
    image.save(path, format="PNG", compress_level=9)
    with Image.open(path) as written:
        assert (written.mode, written.size) == (mode, image.size), f"{path}: {written.mode} {written.size}"


# ---- Vector output ----------------------------------------------------------------------


def number(value):
    text = f"{value:.3f}".rstrip("0").rstrip(".")
    return "0" if text in ("", "-0") else text


def path_data(contours):
    """The contours as VectorDrawable (SVG) path data."""

    def xy(p):
        return f"{number(p[0])},{number(p[1])}"

    parts = []
    for contour in contours:
        for segment in contour:
            kind = segment[0]
            if kind in ("M", "L"):
                parts.append(f"{kind}{xy(segment[1])}")
            elif kind == "Q":
                parts.append(f"Q{xy(segment[1])} {xy(segment[2])}")
            else:
                _, centre, radius, a0, a1 = segment
                large = int(abs(a1 - a0) > math.pi + 1e-9)
                sweep = int(a1 > a0)
                end = xy(arc_point(centre, radius, a1))
                parts.append(f"A{number(radius)},{number(radius)} 0 {large},{sweep} {end}")
        parts.append("Z")
    return "".join(parts)


def vector(comment, paths):
    body = "".join(
        "    <path\n"
        f'        android:fillColor="{colour}"\n'
        + ('        android:fillType="evenOdd"\n' if even_odd else "")
        + f'        android:pathData="{data}" />\n'
        for colour, even_odd, data in paths
    )
    return (
        '<?xml version="1.0" encoding="utf-8"?>\n'
        f"<!-- {NOTE}\n{comment} -->\n"
        '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
        '    android:width="108dp"\n'
        '    android:height="108dp"\n'
        '    android:viewportWidth="108"\n'
        '    android:viewportHeight="108">\n'
        f"{body}</vector>\n"
    )


def launcher_xml(mark):
    frost, question = path_data(mark.frost), path_data(mark.question)
    background = (
        '<?xml version="1.0" encoding="utf-8"?>\n'
        f"<!-- {NOTE}\n"
        "     The adaptive icon's background: the nord0 primitive rather than a semantic colour,\n"
        "     because the icon is artwork with its own palette (docs/design-system.md). -->\n"
        '<shape xmlns:android="http://schemas.android.com/apk/res/android">\n'
        '    <solid android:color="@color/nord0" />\n'
        "</shape>\n"
    )
    foreground = vector(
        "     The product mark on the adaptive icon's 108dp canvas: the gear outline and its inner\n"
        "     ring in nord8, and Inter Bold's question mark (SIL OFL 1.1) in nord13 with a north\n"
        "     arrowhead for its dot. The teeth span 60dp, inside the 66dp circle that every\n"
        "     launcher mask keeps. Theme.App.Starting shows this layer on the splash too.",
        [("@color/nord8", True, frost), ("@color/nord13", False, question)],
    )
    monochrome = vector(
        "     The themed icon layer (Android 13+): the same mark in opaque black. The system keeps\n"
        "     only its shape and paints it in the user's colours.",
        [("#FF000000", True, frost), ("#FF000000", False, question)],
    )
    adaptive = (
        '<?xml version="1.0" encoding="utf-8"?>\n'
        f"<!-- {NOTE} -->\n"
        '<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n'
        '    <background android:drawable="@drawable/ic_launcher_background" />\n'
        '    <foreground android:drawable="@drawable/ic_launcher_foreground" />\n'
        '    <monochrome android:drawable="@drawable/ic_launcher_monochrome" />\n'
        "</adaptive-icon>\n"
    )
    return {
        "drawable/ic_launcher_background.xml": background,
        "drawable/ic_launcher_foreground.xml": foreground,
        "drawable/ic_launcher_monochrome.xml": monochrome,
        "mipmap-anydpi-v26/ic_launcher.xml": adaptive,
    }


def main():
    parser = argparse.ArgumentParser(description="Render Trivia's launcher icon, TV banner and Play graphics.")
    parser.add_argument(
        "--out", type=Path, default=REPO_ROOT, help="root to write under (default: this repository)"
    )
    parser.add_argument("--preview", type=Path, metavar="DIR", help="also write adaptive icon previews to DIR")
    parser.add_argument(
        "--question-font", type=Path, default=DEFAULT_QUESTION_FONT, help="Inter Bold (TrueType)"
    )
    parser.add_argument("--text-font", type=Path, default=DEFAULT_TEXT_FONT, help="Roboto Mono Bold (TrueType)")
    args = parser.parse_args()

    palette = read_palette(COLOURS_FILE)
    mark = Mark(TTFont(args.question_font), palette)
    text_font = TTFont(args.text_font)
    res, images = args.out / RES, args.out / PLAY_IMAGES
    written = []
    for name, text in launcher_xml(mark).items():
        path = res / name
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(text, encoding="utf-8", newline="\n")
        written.append(path)

    def banner_at(size, scale):
        return banner(size, scale, mark, palette, text_font)

    pngs = []
    for density, size in LEGACY_ICONS.items():
        pngs.append((res / f"mipmap-{density}" / "ic_launcher.png", "RGBA", legacy_icon(size, mark, palette)))
    for density, scale in BANNER_SCALES.items():
        size = (round(BANNER_SIZE[0] * scale), round(BANNER_SIZE[1] * scale))
        pngs.append((res / f"drawable-{density}" / "banner.png", "RGB", banner_at(size, scale)))
    pngs.append((images / "icon" / "trivia-icon-512.png", "RGBA", play_icon(mark, palette)))
    pngs.append((images / "tvBanner" / "trivia-tv-banner.png", "RGB", banner_at(*TV_BANNER)))
    pngs.append((images / "featureGraphic" / "trivia-feature-graphic.png", "RGB", banner_at(*FEATURE_GRAPHIC)))
    for path, mode, image in pngs:
        save_png(image, path, mode)
        written.append(path)
    if args.preview:
        previews(args.preview, mark, palette)
    for path in written:
        print(path.relative_to(args.out))


if __name__ == "__main__":
    main()
