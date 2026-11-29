#!/usr/bin/env python3
"""Verify the offline notices in both assembled release APKs against their sources."""

from pathlib import Path
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[1]
NOTICES = {
    "assets/licenses/trivia/LGPL-3.0.txt": ROOT / "LICENSE",
    "assets/licenses/trivia/GPL-3.0.txt": ROOT / "COPYING.GPL3",
    "assets/licenses/nord/Nord-MIT.txt": ROOT / "app/src/main/assets/licenses/nord/Nord-MIT.txt",
}


def main():
    for flavor in ("github", "play"):
        folder = ROOT / "app/build/outputs/apk" / flavor / "release"
        apks = sorted(folder.glob("*.apk"))
        if not apks:
            raise SystemExit(f"No {flavor} release APK in {folder}")
        for apk in apks:
            with ZipFile(apk) as archive:
                for entry, origin in NOTICES.items():
                    if entry not in archive.namelist() or archive.read(entry) != origin.read_bytes():
                        raise SystemExit(f"{apk.name}: {entry} differs from {origin.relative_to(ROOT)}")
            print(f"{apk.name}: verified {len(NOTICES)} bundled licence texts.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
