# Reviewer notes for Trivia (Google Play review)

## What Trivia does

Trivia turns a TV into a movie-night trivia slideshow. The host picks a
pack of questions from a trivia server; Trivia downloads everything the
pack uses and then plays it like a video: each question for 30 seconds,
then its answer for 30 seconds, with a countdown bar draining across the
slide and music looping underneath. It is made for Android TV and Google
TV and their remotes, and it runs on phones and tablets too.

## No login required

Trivia has no accounts and no sign-in, so there are no credentials to
provide. Every feature works without paying.

## Network access

Trivia needs network access to its default trivia server,
`https://trivia.tinkernorth.com`, which serves the packs. Nothing else
has to be set up. When the server cannot be reached, the pack list says
so and offers *Retry*, *Use the default server* and *Open settings*.

## Fastest test path, with a TV remote

1. Open Trivia from the TV's home screen.
2. On the main menu, *Start new trivia* has the focus. Press Select (the
   centre of the D-pad).
3. Pick a pack, for example *Sample: movie night*, which has one question
   of every kind.
4. "Getting the show ready…" shows while Trivia downloads the pack's
   pictures, fonts and music. A ready card follows with the number of
   questions and the running time; *Start* has the focus. Press Select.
5. The slides advance on their own: the question, then its answer.
6. During the show:
   - Select, Play/Pause, Up, Down, Menu or Info pauses and opens the pause
     menu: *Resume* (focused), *Previous*, *Next*, *Start over* and
     *Leave*.
   - Right and Left, and the remote's next, previous, fast-forward and
     rewind keys, move to the next or the previous slide and keep
     playing.
   - Play or Play/Pause on the pause menu resumes.
   - Back or Stop asks "Leave trivia?" with *Pause for later* (focused),
     *Stay* and *Stop*.
7. Press Home in the middle of a trivia: it pauses. Open Trivia again and
   the main menu offers *Resume*, paused where it stopped.
8. Back on the main menu returns to the TV's home screen.

On a phone or a tablet a tap on the slide pauses it and opens the same
pause menu. The app turns with the device, and the slides fit the screen.

## Settings

*Settings* on the main menu has four sections: SERVER (*Change server*,
*Use the default server*, *Check connection*), SLIDESHOW (music level,
seconds per slide, what happens when the trivia ends, slide theme),
DIAGNOSTICS (*Share crash reports*) and ABOUT (*Support Trivia*, *Privacy
policy*, *Source code*, *Open source licences*). On a TV, a link opens as
a QR code to scan with a phone.

## Tips (Google Play build)

*Support* on the main menu, or *Support Trivia* in Settings, opens the
tip screen: one-time tips and a monthly supporter plan through Google
Play's billing system (products in [`BILLING.md`](BILLING.md)). Nothing is
unlocked by a tip: every feature works without one, and the only effect
of a monthly plan is that the support reminder stops appearing. That
reminder, a row on the main menu ("Trivia is free and open source." with
*Not now* and *Support*), never takes the first focus, never shows during
a trivia, and stays away for a day after *Not now*. The Google Play build
names no other way to pay.

## Permissions

The only permission Android asks the user for is `ACCESS_LOCAL_NETWORK`,
on Android 17 and newer, and only when the server in Settings is on the
local network. The default server needs no prompt. Details in
[`PERMISSIONS_JUSTIFICATION.md`](PERMISSIONS_JUSTIFICATION.md).

## Content

Everything a slide shows comes from the trivia server. The default
server is TinkerNorth's, with trivia about family films. The host can
enter another server in Settings, and that server's packs are then the
host's choice ([`CONTENT_RATING.md`](CONTENT_RATING.md)).

## Privacy summary

Detailed in `PRIVACY.md`
(https://github.com/TinkerNorth/trivia-android/blob/main/PRIVACY.md).
Short version:

- No ads, no accounts, no advertising ID. Firebase Analytics is not in
  the build.
- Requests to the trivia server carry nothing about the user.
- Firebase Crashlytics sends crash reports and session records, on by
  default and off with *Share crash reports* in Settings.
- Tips go through Google Play's billing system, and payment details never
  reach the app.
- The hosted privacy policy is `https://trivia.tinkernorth.com/privacy/`.

## Recommended test devices

- **An Android TV or Google TV device with its remote**, Android 7.0 or
  newer: the main target. An Android TV emulator at 1080p works too.
- **A phone or a tablet**, Android 7.0 or newer.
- **A device with Google Play** for the tip screen. Without Google Play
  billing, the tip screen says billing is not available and shows no
  prices; the rest of the app is unaffected.
