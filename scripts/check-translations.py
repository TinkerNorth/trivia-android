#!/usr/bin/env python3
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

REPO_ROOT = Path(__file__).resolve().parent.parent
# The languages the app offers, the list Android 13+'s per-app language picker shows. English is
# the default values/ folder; every other language mirrors each English strings file of each source
# set, file for file.
LOCALES_CONFIG = REPO_ROOT / "app/src/main/res/xml/locales_config.xml"
SOURCE_LANGUAGE = "en"
ANDROID_NS = "{http://schemas.android.com/apk/res/android}"
# The English strings files of every source set (main and the flavors).
SOURCES_GLOB = "app/src/*/res/values/strings*.xml"
# Every string file of every source set (main and the flavors), in every values folder.
STRINGS_GLOB = "app/src/*/res/values*/strings*.xml"
# The Play listing's texts and release notes, in every listing language, the parked ones included.
LISTING_GLOB = "play/metadata/**/*.txt"
ENTRY_TAGS = ("string", "plurals", "string-array")
# An em dash, or an en dash with whitespace on both sides, as the character itself or as an
# Android \u escape. User-facing copy uses a comma, a colon or a full stop instead.
FORBIDDEN_DASH = re.compile(r"—|\\u2014|\s(?:–|\\u2013)\s", re.IGNORECASE)
# A format placeholder such as %1$s or %2$d; a translation keeps every one of them.
PLACEHOLDER = re.compile(r"%(?:\d+\$)?[-#+0,(]*\d*(?:\.\d+)?[a-zA-Z]")


def parse(path: Path):
    try:
        return ET.parse(path).getroot()
    except (FileNotFoundError, ET.ParseError) as e:
        print(f"  ✗ {path.relative_to(REPO_ROOT)}: {e}", file=sys.stderr)
        return None


def text_of(elem) -> str:
    return "".join(elem.itertext())


def translatable_entries(path: Path) -> dict:
    """Name -> element of every string, plural and array a translation has to carry."""
    root = parse(path)
    if root is None:
        return {}
    return {
        elem.attrib["name"]: elem
        for elem in root
        if elem.tag in ENTRY_TAGS
        and "name" in elem.attrib
        and elem.attrib.get("translatable", "true") != "false"
    }


def placeholders(elem) -> list[set[str]]:
    """The placeholders of a string, or of each item of a plural."""
    if elem.tag == "string":
        return [set(PLACEHOLDER.findall(text_of(elem)))]
    return [set(PLACEHOLDER.findall(text_of(item))) for item in elem.findall("item")]


def placeholder_problem(source, translation) -> str | None:
    if source.tag != translation.tag:
        return f"is a <{translation.tag}>, the English is a <{source.tag}>"
    if source.tag == "string-array":
        return None
    expected = set().union(*placeholders(source))
    found = placeholders(translation)
    if source.tag == "string":
        if found[0] != expected:
            return f"has {sorted(found[0])}, the English has {sorted(expected)}"
        return None
    # A quantity may leave its number out ("une question"), but none may add one, and all of them
    # together still carry every placeholder of the English.
    extra = set().union(*found) - expected if found else set()
    if extra:
        return f"has {sorted(extra)}, which the English does not"
    if not found or set().union(*found) != expected:
        return f"carries {sorted(set().union(*found))} across its quantities, the English {sorted(expected)}"
    return None


def shipped_locales() -> list[str]:
    root = parse(LOCALES_CONFIG)
    if root is None:
        return []
    return [elem.attrib[f"{ANDROID_NS}name"] for elem in root.iter("locale")]


def values_folder(tag: str) -> str:
    """The resource folder of a language tag: pt-BR is values-pt-rBR, sr-Latn is values-b+sr+Latn."""
    parts = tag.split("-")
    if len(parts) == 1:
        return f"values-{tag}"
    if len(parts) == 2 and (len(parts[1]) == 2 or parts[1].isdigit()):
        return f"values-{parts[0]}-r{parts[1].upper()}"
    return "values-b+" + "+".join(parts)


def check_translations() -> int:
    locales = [tag for tag in shipped_locales() if tag != SOURCE_LANGUAGE]
    sources = [
        (path, entries)
        for path in sorted(REPO_ROOT.glob(SOURCES_GLOB))
        if (entries := translatable_entries(path))
    ]
    if not sources:
        print(f"✗ no translatable strings parsed from {SOURCES_GLOB}", file=sys.stderr)
        return 2

    problems = []
    for source_path, source_entries in sources:
        for tag in locales:
            path = source_path.parent.parent / values_folder(tag) / source_path.name
            where = path.relative_to(REPO_ROOT)
            if not path.exists():
                problems.append(f"{where}: missing, so {tag} lacks all {len(source_entries)} of its strings")
                continue
            entries = translatable_entries(path)
            for name in sorted(source_entries.keys() - entries.keys()):
                problems.append(f"{where}: {name} is not translated")
            for name in sorted(entries.keys() - source_entries.keys()):
                problems.append(f"{where}: {name} is not a translatable string of {source_path.name}")
            for name in sorted(source_entries.keys() & entries.keys()):
                problem = placeholder_problem(source_entries[name], entries[name])
                if problem:
                    problems.append(f"{where}: {name} {problem}")

    offered = {values_folder(tag) for tag in locales}
    for path in sorted(REPO_ROOT.glob("app/src/*/res/values-*/strings*.xml")):
        folder = path.parent.name
        if folder not in offered:
            problems.append(f"{path.relative_to(REPO_ROOT)}: {folder} is not a language locales_config.xml offers")

    if not problems:
        return 0

    print("⚠  Missing or broken translations:")
    for problem in problems:
        print(f"    {problem}")
    print()
    print(
        "  Translate every string and plural of each English strings file into the "
        "same file of each language locales_config.xml lists, keeping its "
        "placeholders, or mark the string `translatable=\"false\"` in values/ if "
        "it's a brand constant or URL."
    )
    return 1


def user_facing_texts(path: Path):
    root = parse(path)
    if root is None:
        return
    for elem in root:
        name = elem.attrib.get("name", "?")
        if elem.tag == "string":
            yield name, text_of(elem)
        elif elem.tag in ("plurals", "string-array"):
            for item in elem.findall("item"):
                yield name, text_of(item)


def listing_texts(path: Path):
    for number, line in enumerate(path.read_text(encoding="utf-8").splitlines(), 1):
        yield f"line {number}", line


def check_dashes() -> int:
    strings = [
        f"{path.relative_to(REPO_ROOT)}: {name}"
        for path in sorted(REPO_ROOT.glob(STRINGS_GLOB))
        for name, text in user_facing_texts(path)
        if FORBIDDEN_DASH.search(text)
    ]
    listing = [
        f"{path.relative_to(REPO_ROOT)}: {where}"
        for path in sorted(REPO_ROOT.glob(LISTING_GLOB))
        for where, text in listing_texts(path)
        if FORBIDDEN_DASH.search(text)
    ]
    offenders = strings + listing
    if not offenders:
        return 0

    print("⚠  Em dashes or spaced en dashes in user-facing strings or the Play listing:")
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
