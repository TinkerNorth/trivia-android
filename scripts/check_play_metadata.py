#!/usr/bin/env python3
"""Lint play/metadata against Play Console limits before anything ships.

Errors (exit 1): text over Play's length caps; a locale without its TV
banner, its TV screenshots (Trivia is listed for Android TV, and Play
needs at least one) or its phone screenshots (phones can install it too);
screenshot counts outside the allowed range; PNG dimensions outside the
range for the form factor; wrongly sized feature graphics, icons or TV
banners; a screenshot, feature graphic or TV banner with an alpha channel
(Play takes those as JPEG or 24-bit PNG only); and, when
EXPECTED_VERSION_CODE is set (the release workflow passes the code derived
from the tag), a locale missing changelogs/<code>.txt so a release can
never ship without its per-locale release notes.
Tablet screenshots are optional and checked only when a locale has them.
Warnings (exit 0): assets Play treats as optional-but-recommended that are
missing from a locale (its feature graphic or the 512x512 icon).

Zero dependencies: PNG dimensions and transparency come straight from the
file's chunks.
"""

import os
import struct
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent / "play" / "metadata" / "android"
EXPECTED_CODE = os.environ.get("EXPECTED_VERSION_CODE", "").strip()

TEXT_LIMITS = {
    "title.txt": 30,
    "short_description.txt": 80,
    "full_description.txt": 4000,
}
CHANGELOG_LIMIT = 500

# Directory: (shortest allowed side, longest allowed side, fewest, most screenshots).
REQUIRED_SCREENSHOT_DIRS = {
    "tvScreenshots": (320, 3840, 1, 8),
    "phoneScreenshots": (320, 3840, 2, 8),
}
OPTIONAL_SCREENSHOT_DIRS = {
    "sevenInchScreenshots": (320, 3840, 2, 8),
    "tenInchScreenshots": (1080, 7680, 2, 8),
}
FEATURE_GRAPHIC_SIZE = (1024, 500)
ICON_SIZE = (512, 512)
TV_BANNER_SIZE = (1280, 720)

PNG_SIGNATURE = b"\x89PNG\r\n\x1a\n"
# Greyscale with alpha and RGB with alpha; the other colour types carry
# transparency only through a tRNS chunk.
ALPHA_COLOUR_TYPES = (4, 6)

errors = []
warnings = []


def chunk_types(data):
    """The chunk types of a PNG up to its first image data, where tRNS must already be."""
    types = []
    offset = len(PNG_SIGNATURE)
    while offset + 8 <= len(data):
        length = struct.unpack(">I", data[offset:offset + 4])[0]
        kind = data[offset + 4:offset + 8]
        types.append(kind)
        if kind in (b"IDAT", b"IEND"):
            break
        offset += 12 + length
    return types


def png_info(path):
    """(width, height, has_alpha), or None when the file is not a PNG."""
    data = path.read_bytes()
    if len(data) < 26 or data[:8] != PNG_SIGNATURE or data[12:16] != b"IHDR":
        return None
    width, height, _depth, colour_type = struct.unpack(">IIBB", data[16:26])
    has_alpha = colour_type in ALPHA_COLOUR_TYPES or b"tRNS" in chunk_types(data)
    return width, height, has_alpha


def check_texts(locale_dir):
    locale = locale_dir.name
    for name, limit in TEXT_LIMITS.items():
        path = locale_dir / name
        if not path.exists():
            errors.append(f"{locale}: missing {name}")
            continue
        length = len(path.read_text(encoding="utf-8").rstrip("\n"))
        if length > limit:
            errors.append(f"{locale}/{name}: {length} chars exceeds Play's {limit}")
    for changelog in sorted((locale_dir / "changelogs").glob("*.txt")):
        length = len(changelog.read_text(encoding="utf-8").rstrip("\n"))
        if length > CHANGELOG_LIMIT:
            errors.append(
                f"{locale}/changelogs/{changelog.name}: {length} chars exceeds Play's {CHANGELOG_LIMIT}"
            )
    if EXPECTED_CODE and not (locale_dir / "changelogs" / f"{EXPECTED_CODE}.txt").exists():
        errors.append(
            f"{locale}: missing changelogs/{EXPECTED_CODE}.txt, write the release notes before tagging"
        )


def check_screenshot_dir(locale, images, dirname, limits, required):
    side_min, side_max, low, high = limits
    shots = sorted((images / dirname).glob("*.png"))
    if not shots:
        if required:
            errors.append(f"{locale}/images/{dirname}: no screenshots committed")
        return
    if not low <= len(shots) <= high:
        errors.append(f"{locale}/images/{dirname}: {len(shots)} screenshots, Play allows {low} to {high}")
    for shot in shots:
        info = png_info(shot)
        if info is None:
            errors.append(f"{locale}: {shot.name} in {dirname} is not a valid PNG")
            continue
        w, h, has_alpha = info
        ratio_ok = (w * 9 == h * 16) or (w * 16 == h * 9)
        if dirname == "tvScreenshots" and (w, h) != (1920, 1080):
            errors.append(f"{locale}/images/{dirname}/{shot.name}: expected 1920x1080, got {w}x{h}")
        elif not ratio_ok:
            errors.append(f"{locale}/images/{dirname}/{shot.name}: {w}x{h} is not 16:9 or 9:16")
        if not (side_min <= w <= side_max and side_min <= h <= side_max):
            errors.append(f"{locale}/images/{dirname}/{shot.name}: {w}x{h} outside {side_min}..{side_max} per side")
        if has_alpha:
            errors.append(f"{locale}/images/{dirname}/{shot.name}: has an alpha channel, Play takes 24-bit PNG")


def check_graphic_dir(locale, images, dirname, size, alpha_allowed, missing):
    graphics = sorted((images / dirname).glob("*.png"))
    if not graphics:
        missing(f"{locale}: no {dirname} committed")
    for graphic in graphics:
        info = png_info(graphic)
        found = info[:2] if info else None
        if found != size:
            errors.append(f"{locale}/images/{dirname}/{graphic.name}: must be {size[0]}x{size[1]}, got {found}")
        if info and info[2] and not alpha_allowed:
            errors.append(f"{locale}/images/{dirname}/{graphic.name}: has an alpha channel, Play takes 24-bit PNG")


def check_locale(locale_dir):
    locale = locale_dir.name
    check_texts(locale_dir)
    images = locale_dir / "images"
    for dirname, limits in REQUIRED_SCREENSHOT_DIRS.items():
        check_screenshot_dir(locale, images, dirname, limits, required=True)
    for dirname, limits in OPTIONAL_SCREENSHOT_DIRS.items():
        check_screenshot_dir(locale, images, dirname, limits, required=False)
    check_graphic_dir(locale, images, "featureGraphic", FEATURE_GRAPHIC_SIZE, False, warnings.append)
    check_graphic_dir(locale, images, "icon", ICON_SIZE, True, warnings.append)
    check_graphic_dir(locale, images, "tvBanner", TV_BANNER_SIZE, False, errors.append)


def main():
    if not ROOT.is_dir():
        print(f"::error::{ROOT} not found")
        return 1
    locales = sorted(d for d in ROOT.iterdir() if d.is_dir())
    for locale_dir in locales:
        check_locale(locale_dir)
    for message in warnings:
        print(f"::warning::{message}")
    for message in errors:
        print(f"::error::{message}")
    print(f"Checked {len(locales)} locales: {len(errors)} errors, {len(warnings)} warnings.")
    return 1 if errors else 0


if __name__ == "__main__":
    sys.exit(main())
