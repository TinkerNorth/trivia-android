#!/usr/bin/env python3
"""Draw and synthesise the sample server's own media under api/sample/v1/media/.

Everything this script writes is made from code, so it carries no third-party rights and
is dedicated to the public domain (CC0 1.0) with the rest of api/: six flat pictograms
for the movie night pack, a cover for each sample pack, the sample-space theme's starfield
background and star decoration, and the sample-chime audio loop. The sample's other media
(NASA portraits, Twemoji images, the Roboto Mono font) are copied files; api/README.md
lists their sources and licences.

Writes, relative to the repository root:
  api/sample/v1/media/movie-night/{fish,globe,rocket,crown,balloons,snowflake}.png  512x512
  api/sample/v1/media/movie-night/cover.png                                         960x540
  api/sample/v1/media/space/cover.png                                               960x540
  api/sample/v1/media/themes/sample-space/starfield.png                           1920x1080
  api/sample/v1/media/themes/sample-space/star.png                                  128x128
  api/sample/v1/media/audio/sample-chime.ogg                              10 second loop

Usage:
  python3 scripts/render_sample_media.py             rewrite every file above
  python3 scripts/render_sample_media.py --out DIR   write the same tree under DIR

Needs Python 3.10 or newer with Pillow, and ffmpeg built with libvorbis on the PATH.
Nothing is left to chance: the starfield draws from a fixed seed, shapes are drawn at four
times their size and scaled down, and the audio is one closed-form expression whose every
frequency fits a whole number of cycles into the loop, so the loop point is seamless.
"""

import argparse
import math
import random
import shutil
import subprocess
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter

REPO_ROOT = Path(__file__).resolve().parent.parent
MEDIA = Path("api/sample/v1/media")
SUPERSAMPLE = 4
STARFIELD_SEED = 20261017

# Nord, the palette of the default theme the movie night pack plays in.
NORD0, NORD1, NORD3, NORD4, NORD6 = "#2E3440", "#3B4252", "#4C566A", "#D8DEE9", "#ECEFF4"
FROST, BLUE = "#88C0D0", "#5E81AC"
RED, ORANGE, YELLOW, GREEN = "#BF616A", "#D08770", "#EBCB8B", "#A3BE8C"
# The sample-space theme (api/sample/v1/catalog.json).
SPACE_TOP, SPACE_BOTTOM, SPACE_GOLD = "#0B1026", "#1B1F4A", "#FFD166"


def rgb(hex_colour):
    return tuple(int(hex_colour[i : i + 2], 16) for i in (1, 3, 5))


class Canvas:
    """A transparent square drawn at SUPERSAMPLE times its size, in 512-unit coordinates."""

    def __init__(self, units=512):
        self.scale = SUPERSAMPLE * 512 / units
        self.size = round(units * self.scale)
        self.image = Image.new("RGBA", (self.size, self.size), (0, 0, 0, 0))

    def layer(self):
        return Image.new("RGBA", self.image.size, (0, 0, 0, 0))

    def s(self, *values):
        return [v * self.scale for v in values]

    def draw(self, image=None):
        return ImageDraw.Draw(image or self.image)

    def ellipse(self, cx, cy, rx, ry, fill, image=None):
        self.draw(image).ellipse(self.s(cx - rx, cy - ry, cx + rx, cy + ry), fill=fill)

    def polygon(self, points, fill, image=None):
        self.draw(image).polygon([tuple(self.s(x, y)) for x, y in points], fill=fill)

    def line(self, points, fill, width, image=None):
        """A polyline with round caps and joins."""
        draw = self.draw(image)
        scaled = [tuple(self.s(x, y)) for x, y in points]
        draw.line(scaled, fill=fill, width=round(width * self.scale), joint="curve")
        for x, y in (scaled[0], scaled[-1]):
            r = width * self.scale / 2
            draw.ellipse((x - r, y - r, x + r, y + r), fill=fill)

    def clipped(self, layer, mask_layer):
        """Paste layer onto the canvas only where mask_layer is opaque."""
        clip = Image.new("RGBA", self.image.size, (0, 0, 0, 0))
        clip.paste(layer, (0, 0), mask_layer.getchannel("A"))
        self.image.alpha_composite(clip)

    def finish(self, size):
        """Scale down with premultiplied alpha, so edges carry no dark fringe."""
        return self.image.convert("RGBa").resize((size, size), Image.LANCZOS).convert("RGBA")


def fish():
    """A clownfish facing left."""
    c = Canvas()
    body = c.layer()
    c.ellipse(240, 256, 165, 105, ORANGE, body)
    c.polygon([(380, 256), (480, 160), (462, 256), (480, 352)], ORANGE)
    c.polygon([(200, 170), (285, 100), (330, 175)], ORANGE)
    c.polygon([(215, 340), (265, 400), (290, 345)], ORANGE)
    c.image.alpha_composite(body)
    stripes = c.layer()
    for left, right in ((150, 190), (262, 302), (365, 395)):
        c.polygon([(left - 8, 120), (right + 8, 120), (right + 8, 392), (left - 8, 392)], NORD0, stripes)
        c.polygon([(left, 120), (right, 120), (right, 392), (left, 392)], NORD6, stripes)
    c.clipped(stripes, body)
    c.ellipse(120, 228, 26, 26, NORD6)
    c.ellipse(114, 228, 14, 14, NORD0)
    return c.finish(512)


def globe():
    """A globe with land, an equator and two meridians."""
    c = Canvas()
    sphere = c.layer()
    c.ellipse(256, 256, 200, 200, BLUE, sphere)
    c.image.alpha_composite(sphere)
    detail = c.layer()
    c.polygon([(120, 150), (200, 110), (250, 150), (235, 230), (175, 260), (130, 220)], GREEN, detail)
    c.polygon([(280, 230), (360, 200), (420, 260), (390, 360), (320, 400), (290, 320)], GREEN, detail)
    c.polygon([(140, 320), (200, 300), (215, 360), (170, 400)], GREEN, detail)
    draw = c.draw(detail)
    for bbox in ((176, 56, 336, 456), (96, 56, 416, 456)):
        draw.ellipse(c.s(*bbox), outline=FROST, width=round(7 * c.scale))
    draw.line(c.s(56, 256, 456, 256), fill=FROST, width=round(7 * c.scale))
    c.clipped(detail, sphere)
    ring = c.draw()
    ring.ellipse(c.s(56, 56, 456, 456), outline=NORD6, width=round(12 * c.scale))
    return c.finish(512)


def rocket():
    """A rocket climbing to the upper right."""
    c = Canvas()
    body = c.layer()
    c.ellipse(256, 190, 62, 140, NORD6, body)
    c.polygon([(194, 190), (318, 190), (308, 380), (204, 380)], NORD6, body)
    c.polygon([(200, 300), (140, 400), (204, 380)], RED)
    c.polygon([(312, 300), (372, 400), (308, 380)], RED)
    c.polygon([(222, 380), (290, 380), (282, 404), (230, 404)], NORD3)
    c.polygon([(228, 404), (256, 488), (284, 404)], YELLOW)
    c.polygon([(242, 404), (256, 450), (270, 404)], ORANGE)
    c.image.alpha_composite(body)
    nose = c.layer()
    c.polygon([(150, 40), (362, 40), (362, 128), (150, 128)], RED, nose)
    c.clipped(nose, body)
    c.ellipse(256, 220, 42, 42, BLUE)
    c.ellipse(256, 220, 28, 28, FROST)
    c.image = c.image.rotate(-40, resample=Image.BICUBIC, center=(c.size / 2, c.size / 2))
    return c.finish(512)


def crown():
    """A three-pointed crown with jewels."""
    c = Canvas()
    c.polygon([(116, 340), (116, 170), (186, 250), (256, 130), (326, 250), (396, 170), (396, 340)], YELLOW)
    c.draw().rounded_rectangle(c.s(104, 320, 408, 396), radius=18 * c.scale, fill=YELLOW)
    for x, y, r in ((116, 158, 24), (256, 116, 26), (396, 158, 24)):
        c.ellipse(x, y, r, r, YELLOW)
    for x, r, colour in ((186, 17, RED), (256, 20, FROST), (326, 17, GREEN)):
        c.ellipse(x, 358, r, r, colour)
    return c.finish(512)


def balloons():
    """Three balloons on strings, the way a house might fly."""
    c = Canvas()
    for x in (190, 322, 258):
        c.line([(x, 300 if x != 258 else 360), (256, 478)], NORD4, 5)
    for cx, cy, colour in ((190, 190, RED), (322, 172, YELLOW), (258, 252, FROST)):
        c.ellipse(cx, cy, 82, 98, colour)
        c.polygon([(cx - 12, cy + 110), (cx, cy + 94), (cx + 12, cy + 110)], colour)
        c.ellipse(cx - 32, cy - 42, 14, 24, NORD6)
    return c.finish(512)


def snowflake():
    """A six-armed snowflake."""
    c = Canvas()
    for arm in range(6):
        angle = math.radians(90 + 60 * arm)
        dx, dy = math.cos(angle), -math.sin(angle)
        c.line([(256, 256), (256 + 196 * dx, 256 + 196 * dy)], FROST, 26)
        for distance, length in ((92, 62), (150, 44)):
            bx, by = 256 + distance * dx, 256 + distance * dy
            for side in (-1, 1):
                branch = angle + side * math.radians(45)
                c.line([(bx, by), (bx + length * math.cos(branch), by - length * math.sin(branch))], FROST, 20)
    c.ellipse(256, 256, 40, 40, NORD6)
    return c.finish(512)


PICTOGRAMS = {
    "fish": fish,
    "globe": globe,
    "rocket": rocket,
    "crown": crown,
    "balloons": balloons,
    "snowflake": snowflake,
}


def star():
    """The sample-space theme's decoration: a five-pointed star."""
    c = Canvas(units=128)
    points = []
    for k in range(10):
        radius = 60 if k % 2 == 0 else 25
        angle = math.radians(-90 + 36 * k)
        points.append((64 + radius * math.cos(angle), 67 + radius * math.sin(angle)))
    c.polygon(points, SPACE_GOLD)
    c.polygon([(64 + 0.45 * (x - 64), 67 + 0.45 * (y - 67)) for x, y in points], "#FFE29A")
    return c.finish(128)


def gradient(width, height, start, end):
    """A top-left to bottom-right gradient, ordered-dithered so it does not band on a TV."""
    a, b = rgb(start), rgb(end)
    bayer = ((0, 8, 2, 10), (12, 4, 14, 6), (3, 11, 1, 9), (15, 7, 13, 5))
    span = width + height - 2
    levels = [[a[ch] + (b[ch] - a[ch]) * s / span for s in range(span + 1)] for ch in range(3)]
    rows = []
    for y in range(height):
        thresholds = [(bayer[y & 3][x & 3] + 0.5) / 16 for x in range(4)]
        row = bytearray(width * 3)
        for ch in range(3):
            line = levels[ch]
            row[ch::3] = bytes(min(255, int(line[x + y] + thresholds[x & 3])) for x in range(width))
        rows.append(bytes(row))
    return Image.frombytes("RGB", (width, height), b"".join(rows))


def starfield():
    """1920x1080: a deep blue gradient, two faint nebulae and stars from a fixed seed."""
    width, height = 1920, 1080
    sky = gradient(width, height, SPACE_TOP, SPACE_BOTTOM).convert("RGBA")
    nebula = Image.new("RGBA", (width, height), (0, 0, 0, 0))
    draw = ImageDraw.Draw(nebula)
    draw.ellipse((1080, 120, 1820, 620), fill=(108, 74, 182, 52))
    draw.ellipse((160, 560, 900, 1000), fill=(30, 111, 140, 44))
    sky.alpha_composite(nebula.filter(ImageFilter.GaussianBlur(160)))
    rng = random.Random(STARFIELD_SEED)
    tints = ((255, 255, 255), (255, 244, 214), (214, 228, 255))
    dots = Image.new("RGBA", (width * 2, height * 2), (0, 0, 0, 0))
    draw = ImageDraw.Draw(dots)
    glows = Image.new("RGBA", (width, height), (0, 0, 0, 0))
    glow_draw = ImageDraw.Draw(glows)
    for index in range(1100):
        x, y = rng.uniform(0, width), rng.uniform(0, height)
        bright = index < 24
        radius = rng.uniform(2.2, 3.0) if bright else rng.uniform(0.6, 1.5)
        alpha = 255 if bright else rng.randint(110, 235)
        tint = tints[rng.randrange(len(tints))]
        draw.ellipse((2 * (x - radius), 2 * (y - radius), 2 * (x + radius), 2 * (y + radius)), fill=tint + (alpha,))
        if bright:
            glow_draw.ellipse((x - 9, y - 9, x + 9, y + 9), fill=tint + (70,))
    sky.alpha_composite(glows.filter(ImageFilter.GaussianBlur(6)))
    sky.alpha_composite(dots.convert("RGBa").resize((width, height), Image.LANCZOS).convert("RGBA"))
    return sky.convert("RGB")


def scaled(image, size):
    return image.convert("RGBa").resize((size, size), Image.LANCZOS).convert("RGBA")


def movie_night_cover(pictograms):
    """960x540: the six pictograms in a wave over the default theme's background."""
    cover = gradient(960, 540, NORD0, NORD1).convert("RGBA")
    glow = Image.new("RGBA", cover.size, (0, 0, 0, 0))
    ImageDraw.Draw(glow).ellipse((180, 70, 780, 470), fill=rgb(FROST) + (60,))
    cover.alpha_composite(glow.filter(ImageFilter.GaussianBlur(110)))
    for index, name in enumerate(("fish", "globe", "rocket", "crown", "balloons", "snowflake")):
        x, y = 95 + index * 154, 270 + (-46 if index % 2 == 0 else 46)
        cover.alpha_composite(scaled(pictograms[name], 168), (round(x - 84), round(y - 84)))
    return cover.convert("RGB")


def space_cover(sky, rocket_image, star_image):
    """960x540: the starfield, the rocket and two stars."""
    cover = sky.resize((960, 540), Image.LANCZOS).convert("RGBA")
    cover.alpha_composite(scaled(rocket_image, 320), (520, 110))
    cover.alpha_composite(scaled(star_image, 72), (190, 120))
    cover.alpha_composite(scaled(star_image, 44), (330, 360))
    return cover.convert("RGB")


LOOP_SECONDS = 10
BEAT_SECONDS = 0.625
# A pentatonic chime in C, two bars of eight. Frequencies are rounded to 0.1 Hz so that
# each one completes a whole number of cycles in the 10 second loop.
NOTES = {"C5": 523.3, "D5": 587.3, "E5": 659.3, "G5": 784.0, "A5": 880.0, "C6": 1046.5}
MELODY = ("C5", "E5", "G5", "A5", "G5", "E5", "D5", "G5", "C5", "E5", "G5", "C6", "A5", "G5", "E5", "D5")
# Partials of a soft bell: (frequency ratio, level, decay time constant in seconds).
PARTIALS = ((1.0, 1.0, 0.9), (2.0, 0.25, 0.45), (2.76, 0.12, 0.3))


def chime_expression():
    """The loop as one ffmpeg aevalsrc expression of t.

    Every note's envelope runs on mod(t - onset, loop), so a tail that would ring past the
    end of the loop rings at its start instead, and the loop point is seamless."""
    terms = []
    for index, note in enumerate(MELODY):
        onset = index * BEAT_SECONDS
        since = f"mod(t-{onset:.3f}+{LOOP_SECONDS},{LOOP_SECONDS})"
        for ratio, level, decay in PARTIALS:
            frequency = round(NOTES[note] * ratio, 1)
            terms.append(f"{level}*sin(2*PI*{frequency}*t)*(1-exp(-{since}/0.004))*exp(-{since}/{decay})")
    pad = "(sin(2*PI*130.8*t)+0.7*sin(2*PI*196*t))*(1+0.3*sin(2*PI*0.2*t))"
    return f"0.16*({'+'.join(terms)})+0.05*{pad}"


def render_chime(path):
    """sample-chime.ogg: the loop, mono, 48 kHz, Ogg Vorbis, with bit-exact headers."""
    path.parent.mkdir(parents=True, exist_ok=True)
    source = f"aevalsrc=exprs='{chime_expression()}':s=48000:d={LOOP_SECONDS}"
    command = [
        "ffmpeg", "-hide_banner", "-loglevel", "error", "-y", "-f", "lavfi", "-i", source,
        "-map_metadata", "-1", "-fflags", "+bitexact", "-flags:a", "+bitexact",
        "-c:a", "libvorbis", "-q:a", "4", "-ac", "1", str(path),
    ]
    subprocess.run(command, check=True)


def save_png(image, path):
    path.parent.mkdir(parents=True, exist_ok=True)
    image.save(path, optimize=True)


def main():
    parser = argparse.ArgumentParser(description="Draw and synthesise the sample server's own media.")
    parser.add_argument("--out", type=Path, default=REPO_ROOT, metavar="DIR", help="write under DIR instead of the repository")
    args = parser.parse_args()
    if shutil.which("ffmpeg") is None:
        parser.error("ffmpeg is not on the PATH")
    root = args.out / MEDIA
    pictograms = {name: draw() for name, draw in PICTOGRAMS.items()}
    for name, image in pictograms.items():
        save_png(image, root / "movie-night" / f"{name}.png")
    sky = starfield()
    star_image = star()
    save_png(sky, root / "themes" / "sample-space" / "starfield.png")
    save_png(star_image, root / "themes" / "sample-space" / "star.png")
    save_png(movie_night_cover(pictograms), root / "movie-night" / "cover.png")
    save_png(space_cover(sky, pictograms["rocket"], star_image), root / "space" / "cover.png")
    render_chime(root / "audio" / "sample-chime.ogg")
    print(f"Wrote the sample media under {root}")


if __name__ == "__main__":
    main()
