# Architecture

A map of the codebase aimed at people working in it. The content contract
the app reads is [`api.md`](api.md); the design-system tokens are in
[`design-system.md`](design-system.md).

The structure is Dish's, TinkerNorth's other Android app: the same base
classes, the same role names and the same per-Activity navigation. This
page names the roles Trivia adds, one sentence each, and the few places
where it departs from Dish.

## Top-level packages

```
com.tinkernorth.trivia/
  TriviaApplication     Hilt entry point: process-wide defaults, StrictMode
                        on debug builds, the startup sweep of session folders,
                        the crash reporting controller
  architecture/         base classes (abstracts/)
  composer/             composers and controllers over the sources
  core/                 pure code: models, content parsing, the HTTP client,
                        the slideshow machine, portrait and session rules
  di/                   Hilt modules
  source/               stateful wrappers and boundaries: stores, the catalog,
                        sessions, music, decoded images
  ui/                   Activities, adapters, custom views
```

`core/` imports nothing from `source/` or `ui/`, so everything in it runs
in a plain JVM test. Shared constants live in `core/`, never in `ui/`.

## Base classes and patterns

- `AbstractStateSource<S>` owns one piece of state and exposes it read-only
  as a `StateFlow<S>`. A `*Store` is one backed by `SharedPreferences`.
- `AbstractComposer<S>` derives one `StateFlow<S>` from upstream flows and
  nothing else.
- `AbstractController<S>` turns each value of one upstream flow into a side
  effect while its lifecycle owner is started.
- A coordinator orchestrates sources, stores and gateways. It may read
  flows and call commands, but it never becomes the source of truth for
  state another class already owns.
- A gateway (or client) is the boundary to something outside the process,
  behind a narrow Kotlin surface. It holds no domain state, so a test
  swaps in a fake.
- A reducer is a pure `(state, event) -> (next, effects)` function. Its
  caller runs the effects; `SlideshowMachine.kt` is the one in the app.
- A mapper is a pure function from domain state to a UI shape, with no
  Android view types.

## Roles Trivia adds

### Content

- `DocumentGateway` fetches a server's JSON documents, the catalog and the
  packs, with the one automatic retry the contract promises; media go
  straight through `TriviaHttpClient`, because a missing file only
  degrades a slide.
- `CatalogCache` is not a role but a helper of `HttpCatalogGateway`: the
  last catalog each server sent, kept so the pack list has something to
  show when the server cannot be reached.

### Sessions

A session is one pack prepared for offline playback: its own folder of
files, and one snapshot in the `session_store` preferences file that says
where the show stands. Neither leaves the device: the folder is under the
no-backup files folder, and the preferences file is excluded from cloud
backup and device transfer.

- `SessionFilesGateway` is the boundary to the session folders: it writes
  each file whole or not at all, names media by the SHA-256 of their URL,
  and sweeps away every folder no session needs.
- `SessionStore` keeps that snapshot, one session at a time; a snapshot
  it cannot read counts as no session.
- `SessionCoordinator` runs the session for the whole process, on the
  app's coroutine scope, so turning the screen or a TV switching display
  modes never stops or doubles the clock. It owns the slideshow machine's
  state, runs its effects (the slide on screen, the snapshot, the music,
  one delayed tick per slide end on the monotonic clock, decoding pictures
  ahead), adopts what preparation makes, and reads a kept session back,
  paused where it stood. A new session's snapshot reaches the disk before
  the session it replaces is deleted. `SessionEnvironment` is not a role
  but the clock, dispatcher and content rules it is given as one.
- `PreparationCoordinator` turns a pack the host picked into a session
  folder: it fetches and reads the pack, chooses its theme and music,
  checks for room, downloads every file three at a time, has each mystery
  star's portrait made and writes `assets.json`. Its progress lives in
  the coordinator, so a recreated screen shows it at once, and a
  preparation that is cancelled or fails deletes its own folder.
- `PortraitMaker` makes each mystery star's portrait during preparation,
  the first way down the contract's order that the pictures allow: it
  turns the pack's silhouette, or else the cutout itself, into a mask (a
  PNG whose transparency is the silhouette, coloured only when a slide
  draws it, so a theme change needs no new file), or has the person cut
  out on the device. A way that fails on the pictures themselves (a mask
  with no shape, a silhouette that is not the cutout's size) hands over
  to the next, down to the placeholder. `MaskGateway` is its boundary to
  the platform's decoder (`BitmapMaskGateway`); the arithmetic is in
  `core/portrait/MaskMath.kt`.
- `SegmentationGateway` is the boundary to on-device image segmentation,
  which cuts a mystery star out of an ordinary photo during preparation.
  `LiteRtSegmentationGateway` runs the bundled selfie segmentation model
  with LiteRT on the CPU: one interpreter per preparation, on a thread of
  its own, closed when the preparation ends. It cuts out the square around
  the face, keeps the largest piece of what the model finds with its holes
  filled, feathers the edge and holds the result to a quality gate; any
  failure, the runtime's own included, leaves that portrait to the
  placeholder. The arithmetic is in `core/portrait/CutOutMath.kt` and
  `MaskMath.kt`.
- `GlyphChecker` says whether the device's fonts can draw a piece of text,
  so preparation can flag emoji that an older TV would show as boxes.

### Pictures and music

- `BitmapLoader` decodes every picture a slide draws, within what a TV
  with little memory can afford: it reads the size first, refuses a
  picture over the pixel limits before decoding any of it, decodes the
  rest no larger than needed into a cache sized in bytes, and decodes
  only the current slide and the next ahead of time.
- `TypefaceLoader` loads the fonts a slide theme brings from the
  session's folder, off the main thread, and keeps them; a font that does
  not load leaves the app's own in its place.
- `CoverLoader` downloads a pack's cover for the pack list once, into the
  cache folder, checks that it is a picture within the limits, and
  decodes it through `BitmapLoader` at the size its card shows it.
- `MusicGateway` is the boundary to the music: the session coordinator
  says what the music should be doing and the gateway remembers it, so
  `ExoMusicGateway`'s one player, which exists only while a player
  screen is started, picks up from there. It loops the session's own
  track or the bundled one, and reports losing the audio to another app
  so the trivia pauses with it. A new player screen can start before the
  old one stops, so the gateway counts started screens (`PlayerScreens`)
  rather than pairing a player with a screen.

### The player

- `PlayerActivity` is a pure view of the session coordinator, drawn from
  `PlayerViewModel`'s state, which `playerUiStateOf` maps from the
  coordinator's: the slide, the overlay with its words, whether the leave
  dialog is up and whether the screen stays on. The remote's keys go
  through one pure function, `playerActionFor`, so the key table is
  tested without a device.
- When the show ends, the player hands over to `EndActivity` (`ui/end`),
  a screen of its own rather than an overlay, so the support reminder it
  shows never stands in the player: "That's the end of <pack>", Play
  again (the focus; the coordinator starts over and the player opens
  again) and Main menu (the coordinator stops, and the session goes), then
  every credit of the pack and the music's in full (`endUiStateOf`), and
  the reminder. Back keeps the finished trivia for the main menu, as Pause
  for later keeps a paused one.
- `SlideCanvasLayout` lays the slide artboard out at 960 by 540 dp, a
  1080p TV's own size, and scales it to fit the screen, centred, with bars
  in the slide theme's background colour. Slides are designed once, on
  that artboard, at the default text size whatever the device is set to
  (`artboardContextOf`); the overlays over it are app chrome on the
  screen's own scale and text size.
- `SlideRenderer` draws the artboard: the background (`SlideBackgroundView`:
  gradient, theme picture, glow), the chips and the countdown bar
  (`CountdownBarView`), and the slide's own content through a
  `SlideBinder`, one per kind of slide, inflated once. Binders paint
  their views from the slide theme in code; `inkOn` picks the readable
  ink for a theme colour that comes without one, and `standsOutOn` tells
  when a theme colour would all but vanish into what it is drawn on (under
  2:1), so an answer badge gains a hairline and a round's outline on a
  card gives way to the theme's muted colour.
- Every decision about what a slide shows is made by a pure mapper, one
  file per kind of question (`ChoiceContent`, `LineContent`,
  `TitleContent`, `EmojiContent`, `StarContent`), tested on the JVM: the
  words and their quote marks, which files arrived, each answer card's
  letter, colours and fading, where the missing words sit in a finished
  line, the mixed-up tiles, whether an emoji row is pictures or text, and
  what a mystery star's medallion shows (its silhouette or a question mark,
  then its cutout, the original photo or its initials). Binders only apply
  the result. Four custom views draw what a layout file cannot:
  `OptionGridLayout` (two to four equal answer cards, a third one
  centred), `LetterTilesView` (letter tiles on one row or two),
  `EmojiRowView` (pictures in a row, or the emoji as text) and
  `MedallionView` (a mystery star's ring and disc, with the mask filled in
  the theme's silhouette colour as it is drawn, the cutout, a photo, or the
  initials), each with its geometry in a pure function (`optionCellsOf`,
  `tileLayoutOf`, `emojiSlotsOf`, `portraitCropOf`).

### The menus

- `MainActivity` is the main menu and the launcher screen. Its state comes
  from `MainMenuComposer`, which reads the session store alone: every
  session on the go keeps a snapshot there from the moment it is ready,
  so the menu shows the trivia kept for later, and where it stands,
  without reading the session back from its folder. Resume, Start over
  and Stop go to the session coordinator, which reads a kept session back
  first when the app was closed since.
- `PackListActivity` lists the current server's packs; `packListContentOf`
  maps the catalog source's state to the list, its failures and its empty
  state, and orders packs in the language the app is shown in first.
- `TriviaNavigator.toMainMenu` is the one way back to the main menu from
  the player: it clears every screen above the menu and makes it again, so
  leaving a trivia never lands on the pack list or stacks a second menu.

### Settings, links and licences

- `SettingsActivity` binds its stores directly, as Dish's does, apart from
  the SERVER section. `SettingsViewModel` holds the server in use and the
  answer to Check connection, which asks the catalog source for the
  catalog afresh and waits until the server has answered
  (`CatalogState.isSettled`: a catalog still being read again is no
  answer). Picking another server drops a check under way, whose answer
  would be about the server left. `connectionStatusOf` maps the answer to
  the card's line, in the pack list's words for a failure.
- `CrashReportingStore` and `composer/CrashReportingController` are
  Dish's: the host's choice, on until turned off, and the controller that
  hands it to Crashlytics for the life of the process. A build without
  `google-services.json` has no Firebase, so the controller only records
  the choice.
- `UpdateNotices` is what the screens see of update notices, registered
  on the process lifecycle so checks run only while the app is on screen.
  The GitHub build binds Dish's `UpdateCoordinator`, which runs the pure
  `UpdateMachine` against `UpdatePreferenceStore`, `NetworkReachability`
  and `GitHubManifestGateway` (one GET of the latest release's
  `latest.json`, which `parseUpdateManifest` checks field by field); the
  Google Play build binds `NoUpdateNotices`, because Play updates what it
  distributes. A build of no release (0.0.0, built from a tree without a
  release tag) is never offered an update (`currentVersionOf`).
- Settings' UPDATES section and the main menu's update notice show only
  where `UpdateNotices.supported` says so, the GitHub build. UPDATES holds
  the switch for automatic checks, a card as crash reports' is, and a card
  whose words follow the check (`updateStatusLine`): it checks again, or
  opens the release on offer. The notice (`view_update_pill.xml`, drawn by
  `UpdatePill` from `updatePillCopy`) shows while a newer release is on
  offer, over the support reminder, with Skip this version (left out for
  a required update) and Download; `MainMenuComposer` joins the status
  with the menu's other inputs. Download opens the release through
  `openUpdate`: a TV shows the QR code of the newest release's page
  (github.com/TinkerNorth/trivia-android/releases/latest), a phone opens
  the release itself.
- `openLink` (`ui/common/QrDialog.kt`) opens a web page the way the device
  can: a TV shows the page's QR code first (`QrCodeView`: black on white,
  a four-module quiet zone, the short address under it), while a phone
  opens its browser and falls back to the code. `qrModulesOf` reads every
  code back with a scanner's decoder before it is drawn and moves to the
  next mask when the encoder's best-scoring one leaves the code
  unreadable.
- `ChoiceChipGroup` is a row of chips the D-pad enters on its chosen
  chip; `actAsSwitchFor` makes a card the control for the switch it
  shows.
- `LicensesActivity` lists the bundled fonts, music and model, then the
  build's libraries from `assets/licenses/licenses.json`, with licence
  names and addresses as plain text. `LicenseTextActivity` shows a
  bundled licence text in blocks the D-pad scrolls. Each flavor's list is
  written by the build's `generateLicenseManifests` from that flavor's
  release runtime classpath, walking up parent POMs for a licence a POM
  does not state itself, and `checkLicenseManifests`
  (`scripts/ci_local.sh`) fails while a committed list no longer matches
  the dependencies.

### Support

- Each build brings its own `ui/donate/DonateActivity`, under the one
  class name the shared navigation graph opens, because how a tip is left
  depends on where the app came from. Both start with why support matters
  (`donate_hero.xml`, `donate_why.xml` and the thanks, shared from
  `src/main`); on a TV that text sits beside the ways to leave a tip, in a
  card `scrollsTextWithDpad` lets the remote scroll.
- The Google Play build (`src/play`) is Dish's tip jar. `TipJarSource`
  talks to Play only once the Support screen opens: it lists the six
  tips and the monthly plans from `TipCatalog` through
  `PlayBillingGateway` (one product details query per product type, since
  Play refuses a query that mixes them), consumes every tip so it can be
  given again, acknowledges the monthly plan within Play's three days,
  and settles what an interrupted purchase left behind on every visit.
  `SupporterPlanStore` remembers which base plan a purchase token bought,
  since Play reports only the product, and publishes whether a plan is
  active. `DonateViewModel` keeps what Play last said about a purchase,
  and `donateStatusOf` says it on the screen's status line.
- The GitHub build (`src/github`) lists Dish's three ways to leave a tip,
  GitHub Sponsors (recommended, and the main button), Ko-fi and Buy Me a
  Coffee, each opened through `openLink`: a QR code first on a TV, the
  browser on a phone. On a TV the page that lists them all,
  tinkernorth.com/donate, stands at the top as a QR code beside the main
  button, which has the focus.
- The support reminder is Dish's pill as a row with two buttons, Not now
  and Support (`view_donate_pill.xml`, drawn by `DonatePill`). Dish's
  rule decides whether it shows (`donatePillShown`): always, unless the
  host said Not now within the last day (`DonatePillStore`, under Dish's
  backed-up key) or holds a monthly support plan (`SupporterStatus`: the
  Google Play build's `PlaySupporterStatus`, which asks Google Play again
  once per launch on a device that last saw a plan; the GitHub build's
  `NoSupporterStatus`). `MainMenuComposer` joins its inputs, and the menu
  weighs them against the wall clock as it is made, as Dish's screens do
  when they attach the pill; the end screen does the same. The player
  never shows it (`DonatePillPlacementTest`).
- Google Play's Payments policy forbids a Play-distributed app to point
  anywhere else to pay, so every external way to leave a tip lives in
  `src/github`; `PaymentRailGuardTest` fails the build if one reaches
  `src/main` or `src/play`. `play/products.json` is the catalog
  `scripts/play_products.py` creates in Play Console, and `TipCatalogTest`
  pins the app's product ids to it; `play/BILLING.md` is the operator's
  side.

## Where Trivia departs from Dish

- Dish keeps everything in `SharedPreferences`. Trivia keeps whole files
  too, all under the no-backup files folder: each session's folder, and
  the last catalog each server sent. Both can be fetched again, so neither
  belongs in a backup, and the system never clears that folder to free
  space the way it clears the cache.
- Dish passes a class's seams (its clock, its dispatcher) one parameter
  each. `PreparationCoordinator` and `SessionCoordinator` need more of
  them than detekt allows a constructor, so each takes its small ones as
  one object, `PreparationEnvironment` and `SessionEnvironment`.
- Dish's `*Copy` mappers each return a data class of string resource ids
  and arguments. Trivia's return one shared type, `UiText`
  (`ui/common/UiText.kt`), because the player's lines nest: parts joined
  by middle dots, a list inside a sentence. The screen resolves it with
  its own resources, and the tests resolve it against the strings files
  themselves, so they read the words the host reads.
- Dish's screens all lay out on the device's own scale. The slides do
  not: they are a fixed 960 by 540 dp artboard scaled to fit, so a slide
  looks the same on any TV and is letterboxed on a phone.
- Dish shows a dialog where an event asks for it. The player's leave
  dialog and the pack list's "Replace the trivia in progress?" are part of
  their screens' state instead, so a screen made again (a TV switching
  display modes) asks again rather than leaving the show paused, or the
  pack picked, with nothing on screen.
- Dish's ViewModels send one-off events through a `SharedFlow`. The pack
  list's pick and replace commands return whether they started a pack
  instead, so the screen opens the player in the same click, with no
  event to lose while it is stopped.
- Dish takes the focus away from a row that cannot be used. A pack that
  needs a newer version of the app keeps its focus on the pack list,
  without a click, so the remote can reach its card, read why it cannot be
  played and scroll past it; so does Settings' update card while automatic
  checks are off, whose line says so.
- Dish's Settings has no ViewModel. Trivia's SERVER section has one,
  because a connection check outlives the click that starts it: it waits
  for the server, and its answer has to go when the host picks another
  server.
- Dish's Support screen reports Google Play's answers in its notification
  banners. Trivia has none, so `DonateViewModel` keeps Play's last word and
  the screen shows it on a status line over the tips until something newer
  replaces it; the tip jar still hands each notice over once.
- Dish's support reminder is a floating pill with a small cross to dismiss
  it, which a remote's focus would rarely find. Trivia's is a row with
  two real buttons, Not now and Support, at the foot of the main menu's
  brand column on a TV and under its cards on a phone; it never takes a
  screen's first focus. Dish's pill reads the supporter flag straight
  from the preferences on each screen's creation; Trivia's menu follows
  `SupporterStatus` and `DonatePillStore` as flows, so the row also goes
  the moment a plan is bought.
- Dish's update notice is a floating pill picked as a whole, with a small
  cross to skip the version. Trivia's is a row with two real buttons, Skip
  this version and Download, over the support reminder, and never takes a
  screen's first focus. On a TV Download shows the QR code of the newest
  release's page, a short address that never changes, rather than the
  release's own.
- Dish's GitHub build opens each way to leave a tip in the browser, and has
  no QR code. Most TVs have no browser, so on a TV Trivia's shows the page
  that lists every way as a QR code with its short address, and each way
  opens as its own QR code first.
- Dish's Support screen is one scrolling column. On a TV Trivia's has two:
  the ways to leave a tip, focused on the first, beside why support
  matters in a card the remote scrolls, so no text sits where the remote
  cannot reach it.
- Dish opens a link in the browser and warns when there is none. On a TV,
  where there usually is none, Trivia shows the page's QR code first, and
  a phone falls back to it.
- Dish's licences screen lists its libraries and opens a licence in the
  browser. Trivia's also credits the bundled fonts, music and model, and
  shows every licence's name and address as text, with the bundled
  licence texts on a screen of their own.
- Dish generates one licences list into `src/main` from the release
  classpath while it builds a release, which stopped working when its
  flavors arrived. Trivia commits one list per flavor, generated from
  that flavor's classpath when the dependencies change, and the local CI
  check fails until a stale list is generated again.
- Dish's crash reports switch takes the focus itself. Trivia's card does,
  with the brand focus treatment, and speaks to a screen reader as the
  switch.
- Dish ships no native code. Trivia's on-device segmentation runtime,
  LiteRT, is native, so the app is built for `armeabi-v7a`, `arm64-v8a`
  and `x86_64`, keeps the runtime's classes whole under R8 (its native
  layer and its interpreter factory are reached by name), and leaves out
  the runtime's Google Play model delivery library and the JNI library of
  its newer API, which the classic interpreter never uses.
- Dish builds its release variants only when it publishes a release.
  Trivia's local gate (`scripts/ci_local.sh`) builds both flavors'
  release APKs on every run, minified exactly as shipped but unsigned,
  because R8 breaks code that is reached by name only when it runs on a
  device: the on-device segmentation runtime's native layer and
  kotlinx.serialization's serializers.
