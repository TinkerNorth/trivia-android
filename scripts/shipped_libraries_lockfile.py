#!/usr/bin/env python3
"""Write the libraries the app ships as a Gradle lockfile, for vulnerability scanners.

Usage: shipped_libraries_lockfile.py <output-file>

OSV-Scanner, Grype and Syft learn a Gradle build's exact dependencies from a
lockfile, and this build keeps none: the version catalog names the direct
dependencies only, not what they bring in. Each flavor's licences list,
app/src/<flavor>/assets/licenses/licenses.json, holds every library that
flavor's release build ships at its exact version, and checkLicenseManifests
fails CI while either list lags the dependencies, so the lockfile is written
from them. Each line has the form of Gradle's own lockfiles,
group:artifact:version=<flavor>ReleaseRuntimeClasspath, naming both flavors'
classpaths when both ship the library. Needs Python 3.10 or newer and nothing
else.
"""

import json
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
FLAVORS = ("github", "play")
USAGE = "usage: shipped_libraries_lockfile.py <output-file>"
# Comment lines carry no colon and no equals sign, so even a scanner that
# reads them as entries finds no coordinate in them.
HEADER = (
    "# The libraries Trivia ships, one per line, written from the licences",
    "# lists under app/src for vulnerability scanners",
)
COORDINATE_FIELDS = ("group", "artifact", "version")


def release_classpath_of(document):
    return f"{document['flavor']}ReleaseRuntimeClasspath"


def coordinate_of(library, path):
    missing = [field for field in COORDINATE_FIELDS if not library.get(field)]
    if missing:
        raise ValueError(f"{path}: a library without {', '.join(missing)}: {library}")
    return ":".join(library[field] for field in COORDINATE_FIELDS)


def shipped_libraries(paths):
    """Each library's coordinate, mapped to the release classpaths that ship it."""
    libraries = {}
    for path in paths:
        document = json.loads(path.read_text(encoding="utf-8"))
        if document["flavor"] != path.parents[2].name or not document["libraries"]:
            raise ValueError(f"{path}: expected a nonempty list for {path.parents[2].name}")
        classpath = release_classpath_of(document)
        for library in document["libraries"]:
            libraries.setdefault(coordinate_of(library, path), set()).add(classpath)
    return libraries


def lockfile_line(coordinate, classpaths):
    return f"{coordinate}={','.join(sorted(classpaths))}"


def main(argv):
    if len(argv) != 2:
        print(USAGE, file=sys.stderr)
        return 2
    paths = [ROOT / "app/src" / flavor / "assets/licenses/licenses.json" for flavor in FLAVORS]
    try:
        libraries = shipped_libraries(paths)
    except (OSError, KeyError, ValueError) as problem:
        print(f"::error::Cannot read the licences lists: {problem}", file=sys.stderr)
        return 1
    entries = [lockfile_line(coordinate, libraries[coordinate]) for coordinate in sorted(libraries)]
    output = Path(argv[1])
    output.parent.mkdir(parents=True, exist_ok=True)
    output.write_text("\n".join([*HEADER, *entries]) + "\n", encoding="utf-8")
    print(f"Wrote {len(entries)} libraries from {len(paths)} licences lists to {output}.")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
