#!/usr/bin/env python3
# SPDX-License-Identifier: LGPL-3.0-or-later
# Copyright (C) 2026 Trivia contributors.
"""Render the original vector with librsvg and Pillow, keeping the two alpha planes identical."""

from io import BytesIO
from pathlib import Path
from subprocess import check_output

from PIL import Image


def render(source, target):
    large = check_output(["rsvg-convert", "--width", "1536", "--height", "1536", str(source)])
    with Image.open(BytesIO(large)) as raster:
        cutout = raster.convert("RGBa").resize((512, 512), Image.Resampling.LANCZOS).convert("RGBA")
    cutout.save(target / "orbit-cutout.webp", lossless=True, method=6, exact=True)
    silhouette = Image.new("RGBA", cutout.size, (0, 0, 0, 255))
    silhouette.putalpha(cutout.getchannel("A"))
    silhouette.save(target / "orbit-silhouette.png", optimize=True)
    return cutout, silhouette


if __name__ == "__main__":
    project = Path(__file__).resolve().parents[1]
    render(project / "api/artwork/orbit.svg", project / "api/sample/v1/media/space")
