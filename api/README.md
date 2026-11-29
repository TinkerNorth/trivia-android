# Trivia content API

This folder is the machine-readable side of the contract between the Trivia
app and any server that offers it trivia packs. The contract itself, in
prose, is [`docs/api.md`](../docs/api.md): start there to write a server or
a pack.

| Path | What it is |
|---|---|
| `schema/` | JSON Schemas (draft 2020-12) for the catalog, packs, questions, portraits, themes and audio tracks; `common.schema.json` holds the definitions they share. |
| `openapi.yaml` | The endpoints as OpenAPI 3.1. It refers to `schema/` and copies nothing from it. |
| `fixtures/` | Small documents, one concern each, with the outcome the app must produce for every one of them. |
| `sample/v1/` | A complete sample server: a catalog, two packs, a custom theme with a font, a background and a decoration, a music loop, and every question type, round and portrait mode. |

## Hosting the sample

A Trivia server is a folder of static files, so any static host will do:
an S3 bucket behind a CDN, GitHub Pages, nginx. Publish the `v1` folder from
`sample/` so that `https://your.host/v1/catalog.json` answers, and enter
`https://your.host` as the server address in the app. Every URL in the
sample is relative, so it works from any address and any folder:
`https://your.host/trivia/v1/catalog.json` works just as well, with
`https://your.host/trivia` as the address.

### On your own machine

```sh
python3 scripts/serve_sample_api.py
```

This serves `api/sample` at `http://127.0.0.1:8787` until you press Ctrl+C,
the way a careful static host would: the right `Content-Type` for every file,
a strong `ETag` (the file's SHA-256) with `304 Not Modified` for a matching
`If-None-Match`, single byte ranges, no directory listings, and one log line
per request. `--port` and `--host` change where it listens, and `--root`
serves another folder that holds a `v1/` tree. It needs Python 3.10 or newer
and nothing else.

To reach it from a debug build of the app on a phone, a TV or an emulator,
forward the port over adb, then set the server address to
`http://127.0.0.1:8787` in Settings:

```sh
adb reverse tcp:8787 tcp:8787
```

Debug builds accept `http` for `localhost` and `127.0.0.1` only. Release
builds read `https` servers only.

Then pick Start new trivia on the main menu: the pack list shows the
sample's two packs.

Debug builds can also set the server and start a pack without going
through the menus, which suits automating a check:

```sh
adb shell am start -n com.tinkernorth.trivia/.debug.DebugLaunchActivity \
    --es server http://127.0.0.1:8787 --es pack sample-movie-night
```

`server` sets the server address, as Settings does, and `pack` is the `id`
of the catalog entry to prepare; the player opens on its preparation. Leave
out `pack` to open the player on the trivia in progress instead, or add
`--ez menu true` to open the main menu, which sets the server for a run
through the menus with the remote. If the app is already running, add
`--activity-clear-task`: Android otherwise brings the running app to the
front and the launcher never sees the new request. The launcher exists in
debug builds only.

## Checking a server

`scripts/check_trivia_server.py` reads a server the way the app does and
prints what the app would make of it. It derives the catalog URL from the
address the same way, follows the same redirect and size rules, applies
every rule of `docs/api.md`, chooses each pack's theme and music, and
downloads the start of every picture, font and audio track to check its
format, size and, for images, pixel size and transparency. It needs Python
3.10 or newer and nothing else.

```sh
python3 scripts/check_trivia_server.py https://your.host
python3 scripts/check_trivia_server.py http://127.0.0.1:8787
```

For the sample server, the report reads:

```text
Catalog OK: 2 packs, 1 theme, 1 audio track (3,175 bytes)

Pack sample-movie-night: Sample: movie night
  Ready. 1 question needs a newer version of Trivia and 1 picture could not be downloaded.
  document   http://127.0.0.1:8787/v1/packs/sample-movie-night.json (4,972 bytes, 11 questions)
  skipped    /questions/11 castle-picture: UnknownType
  image      /questions/1/image http://127.0.0.1:8787/v1/media/movie-night/missing-castle.png: HTTP 404
  theme      tinkernorth (built in); music sneaky-snitch (built in)
  download   8 files, 0.2 MB with the pack

Pack sample-space-explorers: Sample: space explorers
  Ready.
  ...
PASS: 2 of 2 packs ready, 2 notes.
```

Both notes are deliberate: the movie night pack holds a question of a type
the app does not know yet and a picture that does not exist, to show how
the app copes.

The checker exits with 0 when the catalog and every pack load, and with 1
when one does not. `--strict` also fails when anything is skipped, repaired
or missing, which suits a server you are about to use for a movie night.
`--no-media` checks the documents only, and `--app-version` sets the version
that `minAppVersion` is compared with (default `1.0.0`).

## Fixtures

`fixtures/valid/` holds documents that are valid against the schemas, and
`fixtures/invalid/` documents that are not. `fixtures/expected.json` records
what the app must make of each one, and of each sample document:

| Field | Meaning |
|---|---|
| `appVersion` | The app version `minAppVersion` is compared with: `1.0.0`. |
| `allowCleartext` | `false`: the outcomes are those of a release build. |
| `baseUrls` | The final URL each kind of document is read from, unless an entry has its own `baseUrl`. |
| `fixtures`, `sample` | One entry per file, with `file` (relative to `fixtures/` or `sample/`), `kind` (`catalog`, `pack`, `theme` or `audio`), `schemaValid` and `client`. Theme and audio fixtures are single objects, as they appear in a catalog's lists. |

The `client` block holds the outcome:

| Field | Meaning |
|---|---|
| `outcome` | `Ok`, or `Rejected` with a `RejectReason` in `reason`. |
| `packs`, `themes`, `audio` | For a catalog: the entries kept, disabled ones included. |
| `disabled` | For a catalog: the ids of entries shown disabled because of `minAppVersion`. |
| `questions` | For a pack: the questions kept. |
| `skipped` | The items skipped, each with `at` (a JSON Pointer), `id` (when the item has a string `id`) and `reason` (a `SkipReason`). |
| `defaulted` | JSON Pointers of optional fields that were present but invalid, so they take their default. |
| `clamped` | Numbers clamped into their range. |
| `truncated` | Text shortened to its limit, and lists cut to their limit. |
| `portraits` | For every mystery star kept: `Prepared`, `Derived`, `OnDevice` or `Placeholder`, as the portrait's fields decide before anything downloads. |
| `resolvedUrls` | Some of the document's URL fields, with the absolute URL each one resolves to. |

A list that is absent is empty, and lists match whatever their order.
`resolvedUrls` names only the fields worth checking, not every URL field.

Three checks keep the fixtures, the schemas and the code in step:

- `ApiSchemaFixturesTest` in the app's unit tests validates every file
  against `schema/` and asserts `schemaValid`.
- The app's parser tests assert every `client` block.
- `python3 scripts/check_trivia_server.py --fixtures` replays every file
  through the checker's own copy of the rules. `scripts/ci_local.sh` runs it.

A document that is valid against the schemas is never rejected by the app.
The checker also validates calendar dates and the letters and positions of
a mixed-up title. Use its strict mode to catch repairs before publishing.
To add a case, add a file to `valid/` or `invalid/` with one concern, give
it an entry in `expected.json`, and run the three checks.

### The longest text on a screen

`valid/pack-longest-text.json` holds every kind of question with every
piece of its text at the longest length the contract allows (it borrows
the sample's pictures), and `valid/catalog-longest-text.json` lists it.
To see on a device that no slide cuts any of it off, serve the whole `api/`
folder, forward the port, and open the pack from a debug build:

```sh
python3 -m http.server 8787 --bind 127.0.0.1 --directory api
adb reverse tcp:8787 tcp:8787
adb shell am start -n com.tinkernorth.trivia/.debug.DebugLaunchActivity \
    --es server http://127.0.0.1:8787/fixtures/valid/catalog-longest-text.json \
    --es pack longest-text
```

The server address may name a catalog file, so the fixture's catalog works
without a `v1/` folder around it.

## Sample media

| Files | Source | Licence |
|---|---|---|
| Pictograms, covers, the starfield, the star and `sample-chime.ogg` | Drawn and synthesised for the sample by `scripts/render_sample_media.py` | CC0 1.0 |
| `media/space/orbit-silhouette.png` and `orbit-cutout.webp` | Orbit, the original fictional projector in the space pack. [Vector source](artwork/orbit.svg) | CC0 1.0 |
| `media/space/neil-armstrong-*.png` | NASA portrait of Neil Armstrong, [Wikimedia Commons](https://commons.wikimedia.org/wiki/File:Neil_Armstrong_pose.jpg), cut out | Public domain (NASA) |
| `media/space/mae-jemison-cutout.webp` | NASA portrait of Mae Jemison, [Wikimedia Commons](https://commons.wikimedia.org/wiki/File:Mae_Carol_Jemison.jpg), cut out | Public domain (NASA) |
| `media/space/sally-ride-original.jpg` | NASA portrait of Sally Ride, [Wikimedia Commons](https://commons.wikimedia.org/wiki/File:Sally_Ride_(1984).jpg), cropped | Public domain (NASA) |
| `media/movie-night/emoji/*.png` | [Twemoji](https://github.com/jdecked/twemoji) 15.1 by Twitter, Inc and other contributors, rendered as 512 pixel PNG images | [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/) |
| `media/fonts/space-display.ttf` | [Roboto Mono](https://github.com/googlefonts/RobotoMono) Bold 3.001 by The Roboto Mono Project Authors, subset to Latin | SIL Open Font License 1.1, in `media/fonts/OFL.txt` |

To rebuild Orbit's matching 512-pixel silhouette and cutout, run
`python3 scripts/render_orbit.py` from the repository root with Pillow and
`rsvg-convert` installed. The art fits the circular frame of both slides.

NASA material is not protected by copyright in the United States; NASA asks
that its insignia not be used to imply endorsement. Each pack's `credits`
carry the attributions the licences ask for.

## Licence

The contract, meaning `docs/api.md` and the documents in this folder (the
schemas, the OpenAPI description, the fixtures and the sample documents),
and the media made for the sample are dedicated to the public domain under
[CC0 1.0](https://creativecommons.org/publicdomain/zero/1.0/). Reuse them to
build servers, tools and packs, with or without changes, without asking.
The third-party media above keep their own licences. Everything else in the
repository, the scripts included, is under the LGPL-3.0-or-later of
[`LICENSE`](../LICENSE).
