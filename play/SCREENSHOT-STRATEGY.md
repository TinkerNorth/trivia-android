# Screenshot strategy

How the store screenshots under `metadata/android/<locale>/images/` are
made, what they show and how to make them again, so the set stays
reproducible across app changes, emulator images and new listing
languages.

> Status: no screenshots are committed yet. `scripts/check_play_metadata.py`
> fails until every listing locale holds 1 to 8 TV screenshots and 2 to 8
> phone screenshots, so no listing can ship without them. The capture
> harness, `TriviaScreenshots`, is still to be written; this file is its
> specification. Once the set exists, every tagged release uploads the
> committed PNGs with its bundle (`release.yml`, job `publish-play`), so
> refresh them whenever the screens they show change.

## Rules

- **TV first.** The TV set is what the TV review and Google Play on a TV
  show, and it comes first in every decision below.
- **1920x1080 on a real TV image.** TV captures come from an Android TV
  system image with the 1080p profile. At its xhdpi density the app lays
  out at 960x540 dp, the size of the slides' artboard. A phone image
  resized with `wm size` never switches to the TV interface mode, so it
  would show neither the TV layouts nor the TV focus treatment.
- **The Google Play build.** Captures run the `play` flavor, the build
  Google Play distributes, which has no update notices.
- **The support reminder put off.** Before each launch the harness writes
  the current time to `donate_pill_dismissed_at` in `user_preferences`,
  as a host's *Not now* would, so the reminder row never appears. The
  listing shows no tip screen either.
- **Sample content only.** Every pack shown comes from the sample server
  in `api/sample/v1/` (*Sample: movie night* and *Sample: space
  explorers*), whose media are free to show: NASA photos in the public
  domain, art dedicated to the public domain, and Twemoji under CC BY 4.0
  as credited in `THIRD_PARTY.md`. No film stills, posters or anything
  else the project has no rights to.
- **Local sample server.** The capture script serves `api/sample` on
  `127.0.0.1:18787` and forwards the emulator's loopback port with
  `adb reverse`. It removes its reverse rule and stops its server when
  it exits. Settings shows the default server.
- **Repeatable slides.** The harness prepares each pack through the app's
  debug launcher, opens the requested slide, and waits for its pictures.
  The countdown view reads a fixed time one third of the way through the
  slide. Device animations are off.
- **Dark.** `scripts/check_capture_clean.py` refuses a capture with more
  than 10 percent near-white pixels, which is how a system dialog over
  the app shows up. Keep the slides on the TinkerNorth dark theme, or
  measure the limit again before shooting the light theme.
- **No alpha.** Play takes screenshots as 24-bit PNG without alpha, and
  `check_play_metadata.py` refuses an alpha channel. The crop step leaves
  a capture that is already the right size untouched, so the harness
  writes opaque PNGs itself (mark the bitmap opaque before compressing
  it).

## Output layout

```
play/metadata/android/<locale>/images/
  tvScreenshots/       1920x1080, 1 to 8
  phoneScreenshots/    1080x1920 for menus, 1920x1080 for slides, 2 to 8
```

Files are named `NN_snake_name.png`, and their sorted order is the order
Play shows. Tablet screenshots are optional and not captured.

## Screen catalogue

TV, 1920x1080:

| # | File | Screen | State | What it sells |
|---|---|---|---|---|
| 1 | `01_main_menu.png` | Main menu | *Sample: movie night* paused at question 5 | The trivia waits where it stopped; *Resume* has the focus |
| 2 | `02_pack_list.png` | Pack list | Both sample packs | Covers, audience lines and question counts, picked with the remote |
| 3 | `03_question.png` | Player | `nemo-fish`, the question | A multiple-choice slide with the countdown bar part drained |
| 4 | `04_answer.png` | Player | `nemo-fish`, the answer | The right option lit, the others dimmed, the fun fact |
| 5 | `05_mystery_star.png` | Player | `star-armstrong`, the question | A silhouette and its clues, in the space pack's own theme |
| 6 | `06_mystery_star_reveal.png` | Player | `star-armstrong`, the answer | The cut-out photo and the name |
| 7 | `07_mixed_up_title.png` | Player | `moana-title`, the question | The letter tiles of a mixed-up title |
| 8 | `08_settings.png` | Settings | Default server | Server, music, seconds per slide and slide theme |

Phone, from the same states:

| # | File | Orientation |
|---|---|---|
| 1 | `01_main_menu.png` | Portrait, 1080x1920 |
| 2 | `02_pack_list.png` | Portrait, 1080x1920 |
| 3 | `03_question.png` | Landscape, 1920x1080 |
| 4 | `04_mystery_star_reveal.png` | Landscape, 1920x1080 |

The mystery star shots use Neil Armstrong because his question brings
its own silhouette and cut-out, so the reveal is the same on every
emulator; a cut-out made on the device could differ from one run, or one
processor, to the next.

## How a capture runs

The `Store Screenshots` workflow (`store-screenshots.yml`) runs on demand,
for every listing locale unless told otherwise, with one leg per form
factor and locale:

- **TV:** API 36 `android-tv` x86_64 with the `tv_1080p` profile and no
  size overrides. API 36 is the first level with an x86_64 TV image, and
  the app ships no 32-bit x86 code.
- **Phone:** API 35 `google_apis` with the `pixel_6` profile, forced to
  1080x1920 at 420 dpi.

Each leg builds `assemblePlayDebug` and `assemblePlayDebugAndroidTest`
and runs `scripts/ci_capture_screenshots.sh`, which turns on night mode,
confirms immersive mode, hides system error dialogs, installs both APKs
and then, per locale, sets the app's language with
`cmd locale set-app-locales`, runs the harness through `am instrument`
with `-e testLocale <locale>`, fails the leg on any crash of the app's
processes or any system error dialog, and pulls the captures. Then
`scripts/crop_play_screenshots.py` centre-crops them to Play's sizes and
`scripts/check_capture_clean.py` refuses a foreign dialog.

The artifacts are laid out like `play/metadata`. Download them with
`gh run download <run id> -p 'screenshots-*'`, look at every PNG, and
commit the set that is right.

To capture locally, boot an Android TV emulator at 1080p (on Apple
silicon, the arm64 Android TV image), build the two Play debug APKs, and
run the same script with `CAPTURE_LOCALES=en-US`. Use a disposable
emulator with 2 GB of RAM. For a phone, also set `CAPTURE_SIZE=1080x1920`
and `CAPTURE_DENSITY=420`. Set `CAPTURE_DIR` to keep each form factor's
results in a separate directory.

## The harness

`com.tinkernorth.trivia.screenshots.TriviaScreenshots`, in
`app/src/androidTestPlay`, runs under the plain AndroidJUnit runner:

- one test per shot, named so that they run in catalogue order
  (`shot01_main_menu`, `shot02_pack_list` and so on);
- checks the app language and form factor against `testLocale` and
  `captureForm` before writing each set;
- writes `files/screengrab/<locale>/NN_name.png` inside the app's files
  folder, from `UiAutomation.takeScreenshot()`;
- puts off the reminder in `user_preferences`, sets the server for the
  shot, and seeds a paused session for the main menu;
- locks the phone orientation for each shot and freezes the countdown
  view as described under "Rules".

Anything that waits for the app to go idle, as Espresso does, hangs
while the support reminder's heart beats with animations on. Putting the
reminder off first, and keeping animations off, avoids that.

## Icon, feature graphic and TV banner

`scripts/render_brand_assets.py` draws them, with the launcher icon and
the in-app TV banner, so they are regenerated rather than edited:

| File | Size | Notes |
|---|---|---|
| `images/icon/trivia-icon-512.png` | 512x512 | Alpha allowed |
| `images/featureGraphic/trivia-feature-graphic.png` | 1024x500 | No alpha |
| `images/tvBanner/trivia-tv-banner.png` | 1280x720 | No alpha; required for TV |

Their only words are the names "Trivia" and "TinkerNorth", which stay as
they are in every language, so every locale can use the same files. Each
locale still needs its own copy: `check_play_metadata.py` requires a TV
banner in every listing locale.

## Known caveats

- CI captures TV screenshots on an x86_64 image, and local runs on Apple
  silicon use the arm64 one. Compare the two sets once before mixing
  them in one listing.
- A phone capture of a menu shows the emulator's status bar and its
  clock. The player is immersive, so slide shots have none.
