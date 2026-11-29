# Trivia Android

[![Android CI](https://github.com/TinkerNorth/trivia-android/actions/workflows/android-ci.yml/badge.svg)](https://github.com/TinkerNorth/trivia-android/actions/workflows/android-ci.yml)
[![Security](https://github.com/TinkerNorth/trivia-android/actions/workflows/security.yml/badge.svg)](https://github.com/TinkerNorth/trivia-android/actions/workflows/security.yml)
[![CodeQL](https://github.com/TinkerNorth/trivia-android/actions/workflows/codeql.yml/badge.svg)](https://github.com/TinkerNorth/trivia-android/actions/workflows/codeql.yml)

Turns a TV into a movie-night trivia slideshow. Pick a pack of questions
and Trivia plays it like a video: each question for 30 seconds, then its
answer for 30 seconds, with a countdown bar draining across the slide and
music looping underneath, and no one needed at the remote. It is made for
Android TV and Google TV and their remotes, and runs on phones and
tablets too. Packs come from a trivia server: TinkerNorth's, at
`https://trivia.tinkernorth.com`, unless you point the app at your own,
which can be nothing more than a folder of static files.

## Screenshots

![The two sample trivia packs on Android TV](play/metadata/android/en-US/images/tvScreenshots/02_pack_list.png)

![A movie trivia question with four possible answers](play/metadata/android/en-US/images/tvScreenshots/03_question.png)

![Orbit, a waving film projector, revealed in the mystery star round](play/metadata/android/en-US/images/tvScreenshots/06_mystery_star_reveal.png)

## Features

- Plays a pack like a video: a question slide, then an answer slide, 30
  seconds each unless the pack or the host says otherwise, with a draining
  countdown bar and looping music; the screen stays on while it plays
- TV first: a Leanback launcher entry and banner, every screen driven by
  the D-pad alone, margins inside a TV's overscan, and a QR code to scan
  with a phone wherever a link would need a browser
- Runs on phones and tablets too, in either orientation: the slides fit
  the screen, and a tap pauses them
- Nine kinds of round: movie trivia, odd one out, where in the world and
  who said it (multiple choice), true or false, finish the line, mixed-up
  titles, emoji movies, and the mystery star, a silhouette to guess and a
  photo to reveal
- Prepares a pack before it plays: every picture, font and music track is
  downloaded and checked first, so nothing loads mid-show, and the ready
  card says what was skipped or could not be used
- Mystery stars from a silhouette and a cut-out, from a cut-out alone, or
  cut out of an ordinary photo on the device, with on-device image
  segmentation (LiteRT and the MediaPipe selfie segmentation model)
- Pause, resume, next, previous and start over from the remote, its media
  keys or a tap; a trivia left for later waits on the main menu, paused
  where it stood, even after the app was closed
- Settings for the music level, the seconds per slide, what happens when
  the trivia ends, and the slide theme (TinkerNorth dark or light, or the
  pack's own theme and fonts)
- Two builds from one codebase: the GitHub build, an APK that tells you
  when a newer release is out, and the Google Play build, updated by
  Google Play; each takes tips its own way, and a tip unlocks nothing
- No ads or gameplay tracking. Optional crash and session diagnostics

## How it works

```
trivia server ──► prepare ──► play
 catalog.json      download every file the pack uses,
 packs, media      check it, cut out the mystery stars
                   ──► a session folder on the device ──► the slideshow
```

1. **The server.** A trivia server is a folder of static files: a catalog
   at `/v1/catalog.json` that lists the packs, the packs themselves, and
   the pictures, fonts and music they use. There are no logins, no
   cookies and no server code. The app reads TinkerNorth's server,
   `https://trivia.tinkernorth.com`, until the host enters another in
   Settings.
2. **Prepare.** Picking a pack downloads it, and every file it uses, into
   a folder of its own on the device. The app trusts nothing a server
   sends: it checks every document and file against the limits of the
   content API, skips a question it cannot read, puts a placeholder where
   a picture is missing, and says on the ready card what it left out. Only
   a pack it cannot read at all, or a device without room for it, stops
   the show.
3. **Play.** The slideshow runs from that folder, without the network,
   on the device's monotonic clock, so a slide never stretches or skips.
   It survives a turned phone, the TV switching display modes and the app
   being closed: the trivia comes back paused where it stood.

The content API is [`docs/api.md`](docs/api.md), and
[`docs/contract.md`](docs/contract.md) maps it onto the code. The rest of
the internals are in [`docs/architecture.md`](docs/architecture.md), and
the design tokens and TV layout rules in
[`docs/design-system.md`](docs/design-system.md).

### Host your own server

Any static host will do: an S3 bucket behind a CDN, GitHub Pages, nginx.
[`api/README.md`](api/README.md) explains how to publish the sample
server in `api/sample/`, which holds two packs with every kind of round,
and how to serve it on your own machine with
`scripts/serve_sample_api.py`. `scripts/check_trivia_server.py` reads a
server the way the app does and reports what the app would make of every
pack, picture, font and track:

```sh
python3 scripts/check_trivia_server.py https://your.host
```

The contract documents, schemas, fixtures and original sample material
are dedicated to the public domain under CC0 1.0. Third-party pictures
and fonts retain their own terms. See the [sample media credits](api/README.md#sample-media)
when reusing files.

## Install

- **From Google Play**, once Trivia is listed there: Google Play installs
  and updates it on Google TV, Android TV, phones and tablets, and tips go
  through Google Play.
- **From GitHub Releases**: download
  [`trivia.apk`](https://github.com/TinkerNorth/trivia-android/releases/latest/download/trivia.apk)
  from the latest release. On a phone, open it and allow your browser to
  install unknown apps when Android asks. On a TV, sideload it: copy the
  APK to the TV with a file manager app (from a USB stick, a network
  share or a download), open it there, and allow that file manager to
  *Install unknown apps* when Android asks; or install it from a computer
  with `adb install trivia.apk`. This build tells you on the main menu
  when a newer release is out, and on a TV its *Download* button shows the
  release page as a QR code to scan with your phone.

Every release file is signed and comes with provenance; the recipe that
verifies a download is in
[`SECURITY.md`](SECURITY.md#verifying-a-release-artifact-consumer-recipe).

## Requirements

To run Trivia:

- Android 7.0 (API 24) or newer, on a TV, a phone or a tablet with an ARM
  (32 or 64-bit) or x86-64 processor
- A network connection to a trivia server

To build it:

- An Android Studio release that supports the Android Gradle Plugin
  version pinned in `gradle/libs.versions.toml` (AGP 9.4)
- Android SDK 37
- Any JDK 17 or newer to start Gradle, which provisions the JDK 21 it
  builds with (`gradle/gradle-daemon-jvm.properties`)
- Python 3.10 or newer for the scripts

## Build and run

```bash
git clone https://github.com/TinkerNorth/trivia-android.git
cd trivia-android
./gradlew assembleGithubDebug
```

Open the project in Android Studio and run the `app` configuration on an
Android TV device or emulator, or on a phone. The two
distribution flavors, `github` (the default) and `play`, share every
screen and differ only in how they take tips and who delivers updates.

| Task | Command |
|------|---------|
| GitHub build, debug APK | `./gradlew assembleGithubDebug` |
| Google Play build, debug APK | `./gradlew assemblePlayDebug` |
| Google Play release bundle (AAB) | `./gradlew bundlePlayRelease` |
| GitHub release APK | `./gradlew assembleGithubRelease` |
| Unit tests | `./gradlew testGithubDebugUnitTest testPlayDebugUnitTest` |
| Kotlin style and lint | `./gradlew ktlintCheck detekt lintGithubDebug lintPlayDebug` |
| Instrumented tests (device attached) | `./gradlew connectedGithubDebugAndroidTest` |
| Licence lists after a dependency change | `./gradlew :app:generateLicenseManifests` |
| Every CI gate, locally | `scripts/ci_local.sh` (`--no-instrumented` skips the device tests) |

Release builds are minified with R8 and come out unsigned unless the
`TRIVIA_KEYSTORE_FILE`, `TRIVIA_KEYSTORE_PASSWORD`, `TRIVIA_KEY_ALIAS` and
`TRIVIA_KEY_PASSWORD` environment variables name a keystore. The version
comes from the nearest `X.Y.Z` git tag (version code
`X * 10000 + Y * 100 + Z`), and `TRIVIA_VERSION_CODE` and
`TRIVIA_VERSION_NAME` override it;
a tree without a release tag builds as `0.0.0`. Builds include the Firebase
SDK. Without `app/google-services.json`, it stays unconfigured and sends
no crash reports or session diagnostics.

To play the sample packs in a debug build, serve them from your computer
and forward the port (more in [`api/README.md`](api/README.md)):

```sh
python3 scripts/serve_sample_api.py
adb reverse tcp:8787 tcp:8787
adb shell am start -n com.tinkernorth.trivia/.debug.DebugLaunchActivity \
    --es server http://127.0.0.1:8787 --es pack sample-movie-night
```

## Project layout

```
app/
  src/main/
    java/com/tinkernorth/trivia/   Kotlin (UI, sources, coordinators, pure core)
    res/                           Layouts, drawables, fonts, themes, strings
    assets/                        The segmentation model, bundled licence texts
  src/github/  src/play/           Each distribution flavor's own code and resources
  src/debug/                       The debug launcher and network config
  src/test/                        JVM unit tests (testGithub/, testPlay/ per flavor)
  src/androidTest/                 Instrumented tests: integration and focus walks
                                   (androidTestPlay/ for the Google Play build's own)
api/                               The content API: schemas, OpenAPI, fixtures,
                                   the sample server
docs/
  api.md                           The content API, for server and pack authors
  architecture.md                  Packages, roles, the session, threading, storage
  contract.md                      The content API mapped onto the code
  design-system.md                 Tokens, styles, TV focus and layout rules
packaging/update-policy.json       The oldest version the GitHub build may keep
                                   running without being told to update
play/                              Google Play listing, Play Console notes, tip products
scripts/                           Local CI, sample server, server checker, brand assets
gradle/libs.versions.toml          Version catalog
.github/workflows/                 CI, security and release pipelines
```

## Contributing

See [`CONTRIBUTING.md`](CONTRIBUTING.md) and the
[`CODE_OF_CONDUCT.md`](CODE_OF_CONDUCT.md). CI runs build and style
(`android-ci.yml`: the gates of `scripts/ci_local.sh`, then the
instrumented tests on an emulator) and security gates (`security.yml`,
`codeql.yml`: OSV-Scanner, dependency review, gitleaks, action-pin lint,
and CodeQL for `java-kotlin`) on every pull request; release artifacts get
a Grype scan in `release.yml`.

## Privacy and security

Trivia fetches packs and media from your chosen server and the hosts it
names. Firebase receives crash reports and session starts with an
installation ID until you turn off *Share crash reports* in Settings.
The GitHub build can check for updates. The Play build uses Google Play
for tips. Trivia has no ads, accounts or gameplay tracking. See
[`PRIVACY.md`](PRIVACY.md).

Vulnerability disclosure: [`SECURITY.md`](SECURITY.md). Every release is
cosign-signed with SHA256SUMS, SBOMs (SPDX and CycloneDX) and SLSA L3
provenance; the verification recipe is in `SECURITY.md`.

## Known gaps

- On-device portrait cut-outs run on the 32-bit (`armeabi-v7a`) build of
  LiteRT, but that path is untested until a real 32-bit device runs it.
  Cut-outs have been checked on `arm64-v8a` (an Android TV emulator and a
  phone emulator with 16 KB pages); the `x86_64` build ships but has not
  run them. Any failure of the native runtime, like a cut-out that misses
  the quality gate, leaves that mystery star on the placeholder portrait.
- Slide text does not follow the system font size. A slide is a fixed
  960 by 540 dp artboard scaled to the screen as a whole, like a video, so
  a larger setting would only push the longest texts out of their boxes;
  the menus and the overlays over a slide follow the setting.

## Releases

Notable changes are in [`CHANGELOG.md`](CHANGELOG.md), and each version's
section is its GitHub release's notes. A release is a bare `X.Y.Z` tag on
`main`, which `release.yml` builds, signs and publishes
([`CONTRIBUTING.md`](CONTRIBUTING.md#releasing)); the GitHub build's
update check reads the newest release's `latest.json`.

## Licence

LGPL-3.0-or-later. See [`LICENSE`](LICENSE) and
[`COPYING.GPL3`](COPYING.GPL3). You can read both texts offline in
Settings → Open source licences → Trivia. The content API (`docs/api.md` and
the original documents and media in `api/`) is dedicated to the public
domain under CC0 1.0. Third-party sample assets remain subject to the
terms in the [sample media credits](api/README.md#sample-media).
See [`THIRD_PARTY.md`](THIRD_PARTY.md) for the app's other notices.
