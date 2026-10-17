#!/usr/bin/env python3
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

REPO_ROOT = Path(__file__).resolve().parent.parent
SOURCE = REPO_ROOT / "app/src/main/res/values/strings.xml"
LOCALES_GLOB = "app/src/main/res/values-*/strings.xml"
# Every string file of every source set (main and the flavors), in every values folder.
STRINGS_GLOB = "app/src/*/res/values*/strings*.xml"
# An em dash, or an en dash with whitespace on both sides, as the character itself or as an
# Android \u escape. User-facing copy uses a comma, a colon or a full stop instead.
FORBIDDEN_DASH = re.compile(r"—|\\u2014|\s(?:–|\\u2013)\s", re.IGNORECASE)


def translatable_names(path: Path) -> set[str]:
    try:
        tree = ET.parse(path)
    except (FileNotFoundError, ET.ParseError) as e:
        print(f"  ✗ {path}: {e}", file=sys.stderr)
        return set()
    return {
        elem.attrib["name"]
        for elem in tree.getroot().findall("string")
        if "name" in elem.attrib and elem.attrib.get("translatable", "true") != "false"
    }


def check_translations() -> int:
    if not SOURCE.exists():
        print(f"✗ source strings.xml not found: {SOURCE}", file=sys.stderr)
        return 2

    source_names = translatable_names(SOURCE)
    if not source_names:
        print(f"✗ no translatable strings parsed from {SOURCE}", file=sys.stderr)
        return 2

    any_missing = False
    for locale_path in sorted(REPO_ROOT.glob(LOCALES_GLOB)):
        locale_names = translatable_names(locale_path)
        missing = source_names - locale_names
        if missing:
            any_missing = True
            locale = locale_path.parent.name
            print(f"⚠  Missing translations in {locale}:")
            for name in sorted(missing):
                print(f"    {name}")

    if any_missing:
        print()
        print(
            "  Add translations to the locale files above, or mark the "
            "string `translatable=\"false\"` in values/strings.xml if it's "
            "a brand constant or URL."
        )
        return 1

    return 0


def user_facing_texts(path: Path):
    try:
        tree = ET.parse(path)
    except (FileNotFoundError, ET.ParseError) as e:
        print(f"  ✗ {path}: {e}", file=sys.stderr)
        return
    for elem in tree.getroot():
        name = elem.attrib.get("name", "?")
        if elem.tag == "string":
            yield name, "".join(elem.itertext())
        elif elem.tag in ("plurals", "string-array"):
            for item in elem.findall("item"):
                yield name, "".join(item.itertext())


def check_dashes() -> int:
    offenders = [
        f"{path.relative_to(REPO_ROOT)}: {name}"
        for path in sorted(REPO_ROOT.glob(STRINGS_GLOB))
        for name, text in user_facing_texts(path)
        if FORBIDDEN_DASH.search(text)
    ]
    if not offenders:
        return 0

    print("⚠  Em dashes or spaced en dashes in user-facing strings:")
    for offender in offenders:
        print(f"    {offender}")
    print()
    print(
        "  Rewrite them with a comma, a colon or a full stop; an en dash "
        "is fine only unspaced, in a range such as 10–20."
    )
    return 1


def main() -> int:
    translations = check_translations()
    dashes = check_dashes()
    return max(translations, dashes)


if __name__ == "__main__":
    sys.exit(main())
