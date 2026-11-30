# Changelog

What's new in each version of Trivia, in plain language. Newest first.

The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and each version's section is also the release notes of its GitHub
release.

---

## [Unreleased]

- Choose a pack and the time the movie starts. Trivia begins immediately,
  draws question-and-answer pairs as you play, and ends at movie time.
- Play the included pack on a first launch without a connection. The
  picker identifies saved packs, packs that need internet access and
  the server that supplied the list. Optional media can load during play.

## [1.0.0]

The first release of Trivia: a movie-night trivia slideshow for Android
TV, which also runs on phones and tablets.

### Added

- **A trivia night that plays like a video.** Pick a pack and Trivia shows
  each question for 30 seconds, then its answer for 30 seconds, with a
  countdown bar draining across the slide and music looping underneath.
  The screen stays on while it plays.
- **Made for the TV and its remote.** Trivia starts from the TV's home
  screen on Android TV and Google TV, and every screen works with the
  D-pad alone. On a phone or a tablet the slides fit the screen, and a tap
  pauses them.
- **Readable on smaller screens.** The pack picker title wraps on narrow screens.
  In portrait, pack descriptions, audience and question counts have the full
  width of each card. Turn a phone sideways and you can scroll
  the pause card to read its music credit.
- **Nine kinds of round.** Movie trivia, odd one out, where in the world
  and who said it (all multiple choice), true or false, finish the line,
  mixed-up titles, emoji movies, and the mystery star: a silhouette to
  guess, then the photo to reveal it.
- **Everything is ready before the show starts.** While it prepares a
  pack, Trivia downloads its pictures, fonts and music, so nothing loads
  in the middle of the show, and its ready card says if anything could not
  be used.
- **Mystery stars cut out on the device.** When a pack brings only an
  ordinary photo of a star, Trivia cuts the person out of it itself, with
  on-device image segmentation.
- **Pause, skip and pick up later.** Pause, resume, go to the next or the
  previous slide, or start over, with the remote, its media keys or a tap.
  Leave the trivia and it waits on the main menu, paused where you left
  it, even after the app has closed.
- **Your slideshow, your way.** Settings choose the music level, the
  seconds per slide, whether the trivia shows an end screen or starts over
  when it ends, and a dark or a light slide theme. Packs can bring their
  own theme and music too.
- **Bring your own server.** Trivia loads its packs from
  `trivia.tinkernorth.com`, or from any server you enter in Settings, and
  a folder of static files is all a server needs. The sample server and
  the server checker in the repository show how.
- **QR codes on the TV.** Most TVs have no browser, so a link on a TV
  shows as a QR code to scan with your phone.
- **Updates for the GitHub build.** The APK from GitHub tells you when a
  newer release is out, on the main menu and in Settings. It asks GitHub
  at most once an hour, only while the app is on screen, and you can turn
  that off.
- **Leave a tip if you like.** Through Google Play in the Google Play
  build, or through GitHub Sponsors, Ko-fi or Buy Me a Coffee in the
  GitHub build. A tip unlocks nothing: Trivia is the same for everyone.
- **Free and open source (LGPL-3.0-or-later).** The app’s licence is available
  offline in Settings. No ads or gameplay tracking. You can
  turn off crash reports and session-start diagnostics in Settings.

[Unreleased]: https://github.com/TinkerNorth/trivia-android/compare/1.0.0...main
[1.0.0]: https://github.com/TinkerNorth/trivia-android/releases/tag/1.0.0
