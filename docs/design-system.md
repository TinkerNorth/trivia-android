# Trivia Android: design system

A rigid, two-tier token system plus a small library of `TextAppearance`,
`Widget`, theme and activity-extension building blocks, tuned for a TV
watched from across a room. Every UI attribute that repeats in the app
reaches its callsite through one of the names enumerated below.

If a value is missing from this document, it is either deliberately
one-off (see "What's deliberately not in the design system") or new drift
to clean up: open the file it lives in, give it a name here, and route the
callsite through it.

The look is TinkerNorth's: the Nord palette and the Inter plus Roboto Mono
pairing of tinkernorth.com. The structure is Dish's, TinkerNorth's other
Android app; "Where Trivia departs from Dish" near the end lists every
difference and the reason for it.

---

## Token tiers

Two layers, every time:

1. **Primitives**: raw values (hex, dp, sp). They live in
   `*_primitives.xml` and are never referenced from layouts, drawables or
   Kotlin. The launcher icon's drawables are the one exception, because an
   icon is artwork with its own palette.
2. **Semantic**: names by role (`colorPrimary`, `spacing_md`,
   `corner_card`, `text_title`, `focus_ring_width`,
   `motion_duration_short`). The only names callsites use.

Why the indirection: a redesign that wants `spacing_md` to be 12dp instead
of 8dp repoints the semantic name at a different primitive without
renaming a single callsite. Primitives are value-encoded (`size_8` is
always 8dp, `text_18` always 18sp), so a grep for the literal number still
finds the token.

`LayoutResourceRulesTest` keeps primitives out of layouts, and
`DesignTokenRulesTest` keeps every semantic colour pointing at a primitive.

---

## Choosing a show

The home screen invites the host to choose a pack. The picker keeps the
included pack in reach while the catalog loads, and distinguishes a
saved list from a saved, playable pack. Use text as well as colour for
source, availability and retry. A background refresh keeps the host's
selection and D-pad focus.

After a pack is chosen, the Android time picker uses the device's clock
format and shows today or tomorrow alongside the start action. The
player uses this same local time on pause. The end screen gives focus to
the main menu when it is time for the movie.

## Tokens

### Colours

**Dark only.** The chrome has one palette, the dark one, in
`values/colors.xml`. There is no `values-night/` copy and no light chrome
palette. The system draws the starting window (the splash) from the
device's own configuration before any app code runs, and most TVs report
"not night", so a light palette in `values/` would flash a light splash
into a dark room before every movie night. `TriviaApplication` still pins
`AppCompatDelegate.MODE_NIGHT_YES`, which keeps the DayNight parent theme on
its dark base. There is no Appearance setting either: dark is
TinkerNorth's own default, and Google's TV guidance is to build from dark
themes.

**Slides are not chrome.** Slides take their colours from a slide theme
(the server's theme JSON, or the bundled TinkerNorth dark and light
themes), not from these resources, so a downloaded theme can restyle the
slides without touching menus, settings or dialogs.

| File | Role |
|---|---|
| `values/colors_primitives.xml` | the raw palette: Nord `nord0` to `nord15` plus the TinkerNorth extras `tn_*` |
| `values/colors.xml` | semantic roles mapped to primitives (dark only) |
| `values/colors_state.xml` | index of the state-list selectors in `res/color/` |

**Primitives.** Nord (Arctic Ice Studio, MIT License) hex for hex under its
own numbering, plus the values tinkernorth.com adds around it:

| Primitive | Hex | Use |
|---|---|---|
| `nord0` | `#2E3440` | page background, text on accent fills |
| `nord1` | `#3B4252` | card and dialog surface |
| `nord2` | `#434C5E` | raised surface: card hairline, dividers, focused chip |
| `nord3` | `#4C566A` | highest container tone |
| `nord4` | `#D8DEE9` | body text |
| `nord5` | `#E5E9F0` | inverse surface |
| `nord6` | `#ECEFF4` | strongest text (titles), text on red fills |
| `nord7` | `#8FBCBB` | slides only (an answer badge, a round chip) |
| `nord8` | `#88C0D0` | the accent: headings, wordmark, primary buttons, focus ring |
| `nord9` | `#81A1C1` | secondary accent |
| `nord10` | `#5E81AC` | primary container |
| `nord11` | `#BF616A` | error and support red (fills, borders, large text) |
| `nord12` | `#D08770` | slides only |
| `nord13` | `#EBCB8B` | spotlight yellow (tertiary) |
| `nord14` | `#A3BE8C` | success |
| `nord15` | `#B48EAD` | slides only |
| `tn_text_secondary_dark` | `#AAB4C4` | muted text, outlines |
| `tn_accent_light` | `#3F6491` | the accent on light surfaces (inverse primary) |
| `tn_red_fill` | `#AD4E57` | solid support button, error container |
| `tn_red_text_dark` | `#E89BA3` | red text that reads at body size |
| `tn_red_text_light` | `#9C434B` | light slide theme only |
| `tn_logo` | `#82CADF` | the logo artwork's own colour |
| `tn_green_text_light` | `#597542` | light slide theme only |
| `nord0_a80` | `#CC2E3440` | the page colour at 80%: the scrim |
| `black`, `white` | `#000000`, `#FFFFFF` | outside the palette, for QR codes only |

Entries nothing in the chrome paints with yet carry
`tools:ignore="UnusedResources"` and say why; the first chrome consumer of
an entry removes its ignore.

**Semantic tokens** (what layouts, styles and Kotlin reference). Two
families: the Material slots, named exactly like the Material 3 theme
attributes they back, and the app roles below.

| Token | Value | Role |
|---|---|---|
| `colorBackground` | `nord0` | page and window background, the splash |
| `colorSurface` | `nord1` | cards, chips at rest |
| `colorSurfaceStroke` | `nord2` | the 2dp card hairline (decorative) |
| `colorOnSurface` | `nord4` | body text, dialog body, chip labels |
| `colorOnSurfaceStrong` | `nord6` | titles a viewer picks, dialog titles |
| `colorMuted` | `tn_text_secondary_dark` | secondary text (`Body`, `Label`) |
| `colorPrimary` | `nord8` | accent: `Display`, `Headline`, filled buttons, checked chips |
| `colorOnPrimary` | `nord0` | text on accent fills |
| `colorFocus` | `nord8` | the focus ring |
| `colorOutline` | `tn_text_secondary_dark` | boundaries a viewer has to find: outlined buttons, chips, text fields |
| `colorError` | `nord11` | error fills, borders and large text |
| `colorSuccess` | `nord14` | a status line that went well: "Connected" under Check connection |
| `colorErrorText` | `tn_red_text_dark` | red text at body size: a failed status line, a text field's error |
| `colorSupport` | `nord11` | the support heart's badge, the dot of each reason on the Support screen, the support stroke |
| `colorOnSupport` | `nord6` | the heart drawn on its badge |
| `colorSupportFill` | `tn_red_fill` | the solid support button (`Button.Support`) |
| `colorSupportText` | `tn_red_text_dark` | red text at body size: the Support screen's eyebrow |
| `colorScrim` | `nord0_a80` | dims the paused slide under the pause card; no text sits on it |
| `colorQrDark`, `colorQrLight` | `black`, `white` | a link's QR code, whatever the theme around it: what every scanner reads best |

**Material slots.** `Theme.Trivia` pins all 46 Material 3 colour
attributes (primary, secondary and tertiary with their containers and
fixed variants, the surface and container ramp, the inverse, outline and
error families) to same-named semantic colours, so no Material widget
derives an off-brand tone from its default palette. The container ramp
walks up Polar Night: `colorSurfaceContainerLowest` and `colorSurfaceDim`
are `nord0`; `Low`, the default container and `High`, which dialogs sit
on, are `nord1`, the highest tone every text colour still reads on at AA;
`Highest` is `nord2` and `Bright` `nord3`. Secondary is `nord9`, tertiary
`nord13`; the secondary and tertiary containers are `nord3` and the
primary container `nord10`. `colors.xml` gives the reason for each family,
and `elevationOverlayEnabled` is off so raised surfaces never take a tint.

**Theme parent.** `Theme.Material3Expressive.DayNight.NoActionBar.FocusRings`,
as in Dish. FocusRings swaps the near-invisible focus state of every
Material widget, and of `?attr/selectableItemBackground`, for a drawn
ring; Trivia hands that ring its brand colours ("Focus treatment").

### State-list colours → `values/colors_state.xml` + `color/*.xml`

Android requires `<selector>` colours to live in `res/color/`, one per
file; `colors_state.xml` is their index.

| Selector (`res/color/`) | At rest → state |
|---|---|
| `card_trivia_stroke.xml` | `colorSurfaceStroke` → focused `colorFocus` |
| `chip_trivia_background.xml` | `colorSurface` → focused `colorSurfaceContainerHighest`, checked `colorPrimary` |
| `chip_trivia_text.xml` | `colorOnSurface` → focused `colorOnSurfaceStrong`, checked `colorOnPrimary` |
| `chip_trivia_stroke.xml` | `colorOutline` → checked `colorPrimary`, focused `colorFocus` |

Every selector has a `state_focused` item: on a TV, focus is the state the
viewer is looking for. Disabled-state items join when a layout first
disables the widget.

### Spacing and sizing → `values/dimens_primitives.xml` + `values/dimens.xml`

**Primitives** (value-encoded): dp `size_1` to `size_816`, sp `text_14` to
`text_56`, only the values in use. `0dp` is deliberately not a primitive:
it is Android's own "let the weight or constraint decide" sentinel. The sp
scale starts at 14sp because the smallest text still has to read from a
sofa; `DesignTokenRulesTest` fails on anything smaller in any values
folder.

**Semantic** (grouped by section in `dimens.xml`; TV values in brackets):

| Group | Names |
|---|---|
| spacing | `spacing_xs` (4), `spacing_md` (8), `spacing_3xl` (16), `spacing_6xl` (24) |
| screen safe margins | `screen_safe_margin_horizontal` (0 [48]), `screen_safe_margin_vertical` (0 [27]) |
| strokes and corners | `border_thin` (1), `border_card` (2), `corner_sm` (8), `corner_card` (16) |
| focus ring | `focus_ring_width` (3), `focus_ring_gap` (3) |
| card | `card_padding_horizontal` (24), `card_padding_vertical` (20) |
| main menu | `menu_column_max_width` (480), `menu_card_gap` (16 [12]), `menu_column_padding_horizontal` (24), `menu_column_padding_vertical` (8) |
| pack list | `pack_message_max_width` (560), `pack_cover_width` (128 [192]), `pack_cover_height` (72 [108]) |
| settings | `settings_section_gap` (24), `settings_card_gap` (12), `settings_chip_gap` (12), `settings_scroll_fade` (32) |
| licences | `licenses_section_gap` (24), `licenses_row_gap` (12) |
| support | `donate_hero_badge_size` (72), `donate_hero_heart_size` (40), `donate_badge_size` (40), `donate_heart_size` (24), `donate_why_dot_size` (8), `donate_section_gap` (24), `donate_card_gap` (12), `donate_column_gap` (24); the Google Play build's own `donate_tier_gap` (12), in its `dimens_donate.xml` |
| update notice | `update_badge_size` (40), `update_icon_size` (24) |
| dialogs | `dialog_content_padding_horizontal` (24), `qr_code_size` (200) |
| button | `button_min_height` (48 [56]), `button_padding_horizontal` (24 [32]) |
| chip | `chip_min_height` (40 [48]), `chip_padding_horizontal` (16 [20]) |
| slide artboard | `slide_*`: margins (48, 27), content top and bottom (96, 60), gaps, card corner, stroke and padding, chips, decorations, the countdown bar, the true or false cards, medallion, recap, verdict and badge, the answer cards with their letter and check badges, the quote card, the letter tiles, the hint, the emoji box, and the mystery star's medallion (288, ring 8), credit band, clue cards, name and reveal line; artboard dp, never overridden for TV |
| player overlays | `overlay_margin_horizontal` (24 [48]), `overlay_margin_vertical` (24 [27]), `overlay_card_max_width` (560 [816]), `overlay_card_padding` (24), `overlay_gap` (16 [20]), `overlay_button_gap` (12), `overlay_progress_thickness` (8) |
| text sizes | role-named `text_*`, see "Typography" |

The spacing names and values are Dish's T-shirt scale (`xs` 4, `sm` 6,
`md` 8, `lg` 10, `xl` 12, `2xl` 14, `3xl` 16, `4xl` 18, `5xl` 20, `6xl`
24), declared a step at a time: a step joins `dimens.xml` with its first
callsite, because lint fails the build on an unused resource. Icon sizes
(`icon_<where>`) join the same way, with the first icon a layout places.

### TV sizing → `values-television/dimens.xml`

A 1080p TV is a 960x540dp canvas watched from a sofa. The tablet qualifier
`sw600dp` never matches it (its smallest width is 540dp), so TV sizing
hangs off the `television` UI-mode qualifier instead.
`values-television/dimens.xml` overrides, under the same names, the tokens
a TV needs larger or different: the type scale (a step or two up), the
components that hold text (button and chip heights and paddings), the
screen safe margins and the player's overlay cards (wider, inside the
overscan margins). Spacing keeps its phone values. The `slide_*` tokens
are the exception: a slide is laid out on its own 960 by 540 dp artboard
and scaled to the screen, so its sizes are the same everywhere. A
`layout-television/` variant is for a screen whose structure differs on a
TV. The main menu is one: five cards stacked under the lockup and the
title do not fit a TV's 540dp height, so on a TV the brand sits in a
column of its own beside the cards, with the same view ids. The Support
screen (see "Distribution flavors") and the end screen are the others:
on a TV each sets its plain text in a card of its own beside its buttons
(focus treatment 11), so a remote can reach all of it.
`values-television/themes.xml` holds the one style a TV needs different:
`MaterialAlertDialog.Trivia`, whose room above and below a dialog is the
overscan-safe margin rather than Material's 80dp (see "Theme").

### Elevation → `values/elevations.xml`

| Token | Value | Use |
|---|---|---|
| `elevation_none` | 0dp | every surface: cards are flat, as on tinkernorth.com |

Depth comes from the surface ramp, not from shadows. A raised tier joins
when a surface first needs one.

### Motion → `values/motion.xml` + `interpolator/*.xml`

| Token | Value | Use |
|---|---|---|
| `motion_duration_short` | 150 ms | the focus lift on cards (`FocusScale.kt`): it has to settle before the next press of the D-pad |
| `motion_duration_medium` | 250 ms | screen transitions (`fade_through_enter`, `fade_through_exit`); a row sliding in or out (`PillMotion.kt`: the support reminder, the update notice) |
| `motion_duration_pulse` | 750 ms | one beat of the support reminder's heart (1 to 1.12 and back, for as long as the row shows) |

Both run on `trivia_ease_emphasized`, cubic-bezier(0.2, 0, 0, 1): a sharp
start and a long, decelerating tail. Every animation the app runs itself
checks `animationsDisabled()` (the system's "remove animations" setting):
screen transitions are skipped and the focus lift happens in one step.

### Typography → `values/text_appearance.xml` + `font/*`

**Fonts.** Static TTFs bundled in `res/font/`, one file per weight, subset
to Latin-1 plus Latin Extended-A (every planned locale; any other
character falls back to the system font). Both are under the SIL Open
Font License 1.1, whose texts ship in
`app/src/main/assets/licenses/fonts/`.

| Font resource | Face | Upstream |
|---|---|---|
| `inter_regular`, `inter_medium`, `inter_semibold`, `inter_bold` | Inter 400, 500, 600, 700 | Inter 4.1 (rsms/inter) static TTFs |
| `roboto_mono_regular`, `roboto_mono_bold` | Roboto Mono 400, 700 | Roboto Mono 3.001 (googlefonts/RobotoMono) static TTFs |
| `roboto_mono_semibold` | Roboto Mono 600 | the 3.001 variable font instanced at `wght` 600 |
| `inter`, `roboto_mono` | font families | `<font-family>` XMLs over the files above |

The family XMLs declare both the `android:` and the `app:` attributes:
AppCompat reads the `app:` copy on every API level, the platform reads the
`android:` copy from API 26. A role in regular or bold weight names the
family plus `textStyle`; a medium or semibold role names its own file,
because picking an in-between weight out of a family needs
`textFontWeight`, which Android honours only from API 28.

**Roles.** The closed set of `TextAppearance.Trivia.*` styles, every one
with `parent=""` so its attribute list is fully enumerated:

| Style | Phone | TV | Face | Colour | Tracking / line | Use |
|---|---|---|---|---|---|---|
| `Display` | 36sp | 48sp | Roboto Mono Bold | primary | 0.01 / 1.1 | the product title on the main menu |
| `Headline` | 24sp | 32sp | Roboto Mono SemiBold | primary | 0.01 / 1.15 | screen titles (the toolbar) |
| `Title` | 18sp | 22sp | Inter Medium | on-surface strong | none / 1.2 | card and row titles |
| `Title.Support` | 18sp | 22sp | Inter Medium | support text | none / 1.2 | a title on the Support screen: a way to leave a tip, the monthly plan |
| `Body` | 16sp | 18sp | Inter Regular | muted | none / 1.35 | descriptions, supporting copy |
| `Body.Support` | 16sp | 18sp | Inter Regular | support text | none / 1.35 | a line on the Support screen that leads somewhere or names the plan |
| `Body.Mono` | 16sp | 18sp | Roboto Mono Regular | on-surface | none / 1.2 | text read character by character or typed elsewhere: the server address, a web address, the version |
| `Label` | 14sp | 16sp | Roboto Mono SemiBold | muted | 0.08 / none | eyebrows, section headers, the lockup |
| `Label.Support` | 14sp | 16sp | Roboto Mono SemiBold | support text | 0.08 / none | the Support screen's eyebrow |
| `Button` | 16sp | 20sp | Inter Medium | per button style | none | button labels, sentence case |
| `Chip` | 14sp | 18sp | Roboto Mono SemiBold | per chip state | none | option chip labels |

Roboto Mono carries anything title-like (titles, labels, chips, the
wordmark) and Inter anything read, the website's pairing. `Label` has no
`textAllCaps`: strings written for eyebrows supply their own capitals, so
each translation decides its own case. Dialog text has two more styles
next to the dialog overlay in `themes.xml`:
`TextAppearance.Trivia.Dialog.Title` (22sp, TV 28sp, Roboto Mono SemiBold,
on-surface strong) and `.Dialog.Body` (16sp, TV 20sp, Inter Regular,
on-surface).

`Theme.Trivia` maps all fifteen Material type slots onto the set (the
Display, Headline, Title and Body slots onto the same-named roles,
`labelLarge`, Material's button slot, onto `Button`, the other label slots
onto `Label`), so no Material widget falls back to Material's own scale,
whose 11sp and 12sp steps cannot be read from a sofa.

**Application.** `style="@style/TextAppearance.Trivia.X"` on the
`TextView`, never `android:textAppearance`: the style form applies every
attribute including `lineSpacingMultiplier`, which `android:textAppearance`
silently drops. No inline `textSize`, `fontFamily`, `textColor`,
`textStyle`, `letterSpacing` or line spacing in a layout.
`LayoutResourceRulesTest` enforces both halves, and `DesignTokenRulesTest`
keeps every role reading its size from a role-named `text_*` token and its
colour from a semantic colour.

**Slide roles.** Slides are typeset on the 960x540dp slide artboard rather
than the chrome scale, so their roles have one size everywhere
(`values-television` never overrides a `text_slide_*` token) and the
artboard is scaled as a whole. Their colours are placeholders: a slide
paints every text in its theme's colours, and a theme's own fonts take the
place of these families in code (display for chips, badges and labels,
body for everything read). Text in a fixed box sizes itself down to its
`*_min` token (AppCompat autosize, uniform).
The artboard is inflated with the device's text size setting left at its
default (`artboardContextOf`): a slide is a composition scaled to the
screen as a whole, so a larger setting would only push the longest texts
out of their boxes. The overlays over the slide are app chrome and follow
the setting.
Every `*_min` is chosen so the longest text the contract allows still fits
its box; `api/fixtures/valid/pack-longest-text.json` holds that text, and
`api/README.md` shows how to play it on a device to check a change.
Mixed-up title letters are drawn by `LetterTilesView` in Roboto Mono Bold
(or the theme's display face) at whatever size the tiles take, which is no
text role: a tile is a picture of a letter, as big as the slide allows.
The same goes for the question mark and the initials `MedallionView`
draws on a mystery star's medallion, sized to the disc.

| Style | Size (min) | Face | Use |
|---|---|---|---|
| `Slide.Chip` | 18sp | Roboto Mono SemiBold, 0.08 | round and ANSWER chips |
| `Slide.Question` | 40sp (24) | Inter Bold, line 1.2 | the question, statement or line to finish (a full line on its answer down to 18sp); "Who is it?" |
| `Slide.Choice` | 36sp (24) | Inter Bold, 0.02 | TRUE and FALSE on the question's cards |
| `Slide.Option` | 28sp (16); answer slide 22sp (14) | Inter SemiBold, line 1.15 | a multiple choice answer card, a mystery star's clue |
| `Slide.Letter` | 32sp | Roboto Mono Bold | the A to D letter in a card's badge (`Slide.Badge` on the answer slide's smaller cards), a clue's number |
| `Slide.Verdict` | 56sp (32) | Inter Bold, 0.02 | the answer itself, an emoji question's film, and a mystery star's name (down to 28sp) |
| `Slide.Recap` | 24sp (16) | Inter SemiBold, line 1.25, muted | the question again above its answer, who says a line, a hint, the line that counts a mystery star's clues, its reveal line |
| `Slide.Badge` | 22sp | Roboto Mono Bold, 0.08 | the YEP or NOPE badge |
| `Slide.Label` | 16sp | Roboto Mono SemiBold, 0.08, muted | "FUN FACT", "IT'S…" |
| `Slide.FunFact` | 22sp (16) | Inter Regular, line 1.4 | the fun fact |
| `Slide.Emoji` | 96sp (28); answer slide 40sp (18) | the device's emoji font | an emoji question's emoji, when they show as text |
| `Slide.Credit` | 16sp | Inter Regular, line 1.2, muted | a mystery star portrait's credit, under the medallion |

---

## Components

### Theme

| Style | Where | Role |
|---|---|---|
| `Theme.Trivia` | `values/themes.xml` | the app theme, in five blocks: colour slots, type slots, focus ring, shape ramp, window chrome and default widget styles |
| `Theme.Trivia.Overlay` | `values/themes.xml`, cutout modes in `values-v28/` and `values-v30/` | full-screen screens (the player) |
| `Theme.App.Starting` | `values/themes.xml` | the launcher activity's splash: `colorBackground` and the launcher icon's foreground layer, then `Theme.Trivia` |
| `ThemeOverlay.Trivia.MaterialAlertDialog` | `values/themes.xml` | every `MaterialAlertDialogBuilder` dialog: the dialog type styles, a filled positive button and outlined negative and neutral ones |
| `MaterialAlertDialog.Trivia` | `values/themes.xml`, `values-television/themes.xml` | the dialog itself (`alertDialogStyle`): Material's on phones and tablets; on a TV the room above and below it is the overscan-safe margin, not Material's 80dp, which would cut a tall dialog on a 540dp screen |

**Shape ramp.** The brand has two radii, as on tinkernorth.com: 8dp for
small surfaces and 16dp for containers. `shapeAppearanceCornerExtraSmall`
and `Small` map to `ShapeAppearance.Trivia.Corner.Small` (`corner_sm`);
`Medium` and every larger slot, the expressive ones included, map to
`ShapeAppearance.Trivia.Corner.Card` (`corner_card`), so cards and dialogs
share a radius. Buttons and chips are pills through
`ShapeAppearance.Trivia.Corner.Pill` (a 50% corner). Nothing is rounder
than a card except a pill.

### Focus treatment

A viewer three metres away has to find the focused item at a glance, on
every screen. The brand treatment is a ring and a lift; the rest of this
list is what keeps them working.

1. **The ring** comes from the theme, on every focusable Material widget
   and on `?attr/selectableItemBackground`. The FocusRings parent draws it
   with Material's `FocusRingDrawable`, which reads the `focusRings*`
   attributes `Theme.Trivia` sets: 3dp of `colorFocus` with a 3dp gap
   (tinkernorth.com's 2px outline with a 2px offset, scaled up for a TV).
   The drawable paints inside the widget's bounds, so the gap is painted
   too, in `colorBackground`: against the page it reads as a gap, and on a
   filled accent button it is what keeps the ring visible against the
   fill. The ring cannot sit outside a card instead, because a
   `MaterialCardView` clips its drawing to its own outline.
2. **The lift**: `View.scaleOnFocus()` (`ui/common/FocusScale.kt`) grows a
   focused card to 1.05x over `motion_duration_short`, and back when focus
   leaves; with animations removed the size changes in one step. It takes
   over the view's `OnFocusChangeListener`.
3. **No clipping where a card grows, clipping where content scrolls.**
   The scaffold root, `screenContent` and every container that holds
   focusable cards set `clipChildren` and `clipToPadding` to `false`, so a
   lifted card is never cut at its parent's edge. A scrolling view is the
   exception: its parent keeps clipping it to its own bounds, or cards
   scrolled out of it would cover the title above it or run into the
   overscan margins, so the lift needs room inside it. A `RecyclerView`
   leaves its padding unclipped for that (the pack list). A scroll view
   clips its one child to that child's own bounds whatever it is told, so
   a scrolling column pads the column itself (the main menu on a TV). A
   scroll view also stops with the focused view flush against its edge,
   which cuts a lifted card's ring; Settings' scroll view has vertical
   fading edges (`settings_scroll_fade`), and a scroll view keeps the focus
   a fade's length from an edge that fades, which also shows there is
   more.
4. **Material's focused state layer** still applies. On a card it sits
   under the ring and lifts the focused fill from `nord1` to about `nord2`,
   which helps; on a filled accent button it is drawn over the ring and
   tints fill and ring a shade darker (`#7FB2C1`), still 5.38:1 against
   the page.
5. **Initial focus** is declared on every screen:
   `android:focusedByDefault="true"` (with `tools:targetApi="26"`) on the
   view, plus an explicit `requestFocus()` for API 24 and 25 and for
   content that arrives after the first layout. A screen that takes away
   the focused view moves the focus itself first (Stop trivia on the main
   menu hands it to Start new trivia), rather than leaving the system to
   pick.
6. **The toolbar back arrow** is visible but not focusable on a TV:
   `setupTriviaToolbar(toolbar)` takes it out of the focus order there,
   because the remote's Back key already does its job and a focus stop in
   the corner costs a press. It has to be done in code: `ImageButton`
   makes itself focusable in its own constructor, after any style.
7. **Every selector has a `state_focused` item** (see "State-list
   colours").
8. **A card that cannot be picked keeps the focus.** A pack this version
   cannot play stays focusable but not clickable, so the remote can reach
   it and read why. Material draws the ring only on a clickable card, so
   such a card shows the focus with its stroke, which
   `card_trivia_stroke` turns `colorFocus`, and the lift; its words are
   dimmed, never its focus.
9. **A row of choices is entered on its choice.** `ChoiceChipGroup`
   offers a focus search from outside the row only its chosen chip, so
   moving down Settings lands on each row's current choice rather than on
   whichever chip sits under the focus; inside the row left and right walk
   every chip. A screen reader and touch still reach every chip.
10. **A switch is its card.** A card whose only control is a switch (Share
    crash reports) takes the focus and the click itself, with the ring and
    the lift; the switch inside is neither focusable nor clickable and only
    shows the choice, and `actAsSwitchFor` makes the card speak to a screen
    reader as that switch, on or off.
11. **Text the screen cannot fit is a card the remote scrolls.** A column
    of plain text that can run past the screen (why support matters, on
    the Support screen) sits in a card that `scrollsTextWithDpad`
    (`ui/common/DpadScroll.kt`) makes focusable while, and only while, its
    text overflows. Focused, it shows the focus with its stroke, and up and
    down scroll it a third of the screen at a time (the page keys most of
    one, as on a licence's own screen); at either end the key moves the
    focus on. Without this a remote could never reach text below the fold,
    because nothing in it takes the focus.

### `Widget.Trivia.*` styles

| Style | Where | Parent | Adds | When to use |
|---|---|---|---|---|
| `Widget.Trivia.Button` | `themes.xml` | `Widget.Material3.Button` | pill, `Button` type, sentence case, `button_min_height`, `button_padding_horizontal`, no insets; colours from Material's selectors over the pinned accent | every filled button (the `materialButtonStyle` default) |
| `Widget.Trivia.Button.Outlined` | `themes.xml` | `Widget.Material3.Button.OutlinedButton` | the same, with Material's outline and accent text | secondary actions (`materialButtonOutlinedStyle`) |
| `Widget.Trivia.Button.Support` | `themes.xml` | `Widget.Trivia.Button` | `colorSupportFill` with `colorOnSupport` text (4.55:1) | the support reminder's Support, the GitHub build's main Support button |
| `Widget.Trivia.Button.Dialog`, `Widget.Trivia.Button.Outlined.Dialog` | `themes.xml` | the two above | start and top margins, so adjacent pills never touch, side by side or stacked (a three-button bar stacks on a TV) | the dialog button bar |
| `Widget.Trivia.Card` | `styles_widgets.xml` | `Widget.Material3.CardView.Outlined` | the card surface, a 2dp `card_trivia_stroke` hairline, no elevation | every `MaterialCardView` (`materialCardViewStyle`) |
| `Widget.Trivia.Card.Padded` | `styles_widgets.xml` | `Widget.Trivia.Card` | content padding | a card that holds what the viewer picks (a Settings row of chips) |
| `Widget.Trivia.Card.Support` | `styles_widgets.xml` | `Widget.Trivia.Card.Padded` | a `colorSupport` stroke | the support reminder's card, which takes no focus itself |
| `Widget.Trivia.Card.Focusable` | `styles_widgets.xml` | `Widget.Trivia.Card.Padded` | nothing more: the name says the card is picked | a card the viewer picks: the layout sets `clickable` and `focusable`, the screen calls `scaleOnFocus()` |
| `Widget.Trivia.Chip` | `styles_widgets.xml` | `Widget.Material3.Chip.Filter` | the `chip_trivia_*` selectors, pill, `Chip` type, no check mark | every `Chip`, an option among mutually exclusive choices (`chipStyle`); a row of them is a `ChoiceChipGroup` |
| `Widget.Trivia.TextInputLayout` | `styles_widgets.xml` | `Widget.Material3.TextInputLayout.OutlinedBox` | the error and its outline in `colorErrorText`, no error icon | every `TextInputLayout` (`textInputStyle`) |
| `Widget.Trivia.TextInputEditText.Address` | `styles_widgets.xml` | `Widget.Material3.TextInputEditText.OutlinedBox` | `Body.Mono` type | a field for a web address (the server dialog) |
| `Widget.Trivia.Toolbar` | `styles_widgets.xml` | `Widget.Material3.Toolbar` | page background, `Headline` title, back arrow spoken as "Back" | every `Toolbar` (`toolbarStyle`); call `setupTriviaToolbar` |

Buttons live in `themes.xml` next to `Theme.Trivia`, which wires them as
the defaults; everything else lives in `styles_widgets.xml`.

---

## Screen scaffold and TV safe margins

Standard screens extend `BaseScreenActivity` and call
`setScaffoldContent(XxxBinding::inflate)`, which inflates the screen into
`layout/screen_scaffold.xml`. The scaffold's root takes the system-bar
insets as padding (`applyTriviaSystemBars`), and its `screenContent`
container adds `screen_safe_margin_horizontal` and
`screen_safe_margin_vertical` inside them: 0dp on phones and tablets, where
the insets already keep content off the edge, and 48dp and 27dp on a TV,
the 5% band a television may crop (overscan) on a 960x540dp canvas, where
there are no system bars at all. Neither layer clips, so a lifted card or a
list scrolling under the margin draws into the padding instead of being
cut at its edge.

Full-screen screens extend `BaseImmersiveActivity` instead: no scaffold,
`Theme.Trivia.Overlay`, system bars hidden. They own the whole window and
keep their own content inside the safe area.

| Symbol (`ui/common/`) | Use |
|---|---|
| `applyTriviaSystemBars(root)` | edge to edge with transparent bars, the root padded by the system-bar insets |
| `applyTriviaActivityTransitions()` | the fade-through between screens, skipped when animations are removed |
| `setupTriviaToolbar(toolbar)` | the arrow goes back through `onBackPressedDispatcher`; on a TV it leaves the focus order |
| `View.scaleOnFocus()` | the 1.05x focus lift (`FocusScale.kt`) |
| `Context.animationsDisabled()` | the system's "remove animations" setting |
| `Context.isTelevision()` | the UI mode type is television: a D-pad, no touch, a viewer across the room |

New activity boilerplate goes into an extension like these; the two base
activities only wire them.

## Feedback on TV

No notification bus, and no Snackbars or Toasts for anything actionable. A
Snackbar never takes focus, so its action is out of a D-pad's reach, and a
Toast is gone before a viewer across the room has read it. Feedback is an
inline status row on the screen it concerns, or a dialog when the viewer
has to decide something; every dialog declares the button that takes the
initial focus.

## Distribution flavors

The two builds share every touchpoint from `src/main` and part ways
inside the Support screen, which each brings as its own
`ui/donate/DonateActivity` and `activity_donate.xml`: the GitHub build
links out to the ways to leave a tip, and the Google Play build takes
tips through Google Play's billing system, which Google Play's Payments
policy requires of an app it distributes. Neither build gates anything
behind a tip. Support copy says "Support", "Leave a tip", "tip",
"monthly supporter" and "What your support pays for", in every
language; resource names keep Dish's `donate_*` so the two codebases line
up.

**The support reminder** (`view_donate_pill.xml`, both builds): a
`Card.Support` with the heart on its badge, "Trivia is free and open
source." in `Title` and the build's ask line in `Body.Support`, then Not
now (outlined) and Support (`Button.Support`), in that order, so the
positive action ends the row as in a dialog and the remote coming from
the right meets it first. The card takes no focus; its buttons never take
a screen's first focus. It slides in (`motion_duration_medium`) and its
heart beats (`motion_duration_pulse`), both skipped with animations
removed. On a TV's main menu it stands at the foot of the brand column,
which scrolls only if its rows outgrow it, and the remote reaches it with
left from any card or down from the last; on a phone it follows the
cards. The end screen sets it at the foot of its buttons' column on a TV
and after the credits on a phone.

**The update notice** (`view_update_pill.xml`, the GitHub build only,
while a newer release is on offer): a `Card.Padded` with an arrow
pointing up on an accent badge, "Trivia 1.2.0 is available." in `Title`
and "Download it from GitHub →" in `Body`, then Skip this version
(outlined, left out for a required update) and Download, in that order.
Like the reminder it takes no focus itself, never a screen's first, and
slides in and out; on the main menu it stands over the reminder. Settings
shows its UPDATES section on the GitHub build alone: Check for updates
automatically, a card that is its switch, then a card whose title and
line follow the check, which checks again or, with a release on offer,
becomes Download update.

**Shared.** `donate_hero.xml` (the heart on its `colorSupport` badge, the
`Label.Support` eyebrow, the `Headline`, the lead), `donate_why.xml` (a
red dot and a paragraph per reason) and the thanks. Each build's
`strings_donate.xml` holds the words that differ, the lead among them.

**GitHub.** The recommended way, GitHub Sponsors, as the main button
(`Button.Support` with the heart), then a focusable card per way
(`donate_rail_card.xml`: the name in `Title.Support`, a RECOMMENDED badge
outlined in the support red on the first, the blurb, CADENCE and PAYS
WITH, and "Open … →"), each opened through `openLink`. On a phone
everything is one column under the hero. On a TV
(`layout-television/activity_donate.xml`) the left column starts with
the QR code of `tinkernorth.com/donate` (`qr_code_size`) beside "Every way
to leave a tip, on one page" and the page's short address, with the main
button under them holding the first focus, then the cards; the right
column is the same card of text as the Google Play build's.

**Google Play.** A status line, the one-time tips and the monthly plans
as outlined pill buttons in `Title.Support` cards (the plan already
chosen is a filled, unfocusable button marked "✓"), and while a plan is
active a card with its price and "Manage or cancel in Google Play →",
which on a TV shows the QR code of Google Play's subscriptions page with
the way there on the TV itself. On a phone everything is one column under
the hero; on a TV (`layout-television/activity_donate.xml`) the tips make
the left column, the first focused once Google Play's prices arrive, and
the hero, the reasons and the thanks fill a card on the right that takes
the focus, and scrolls, only while its text overflows; with no tip to
pick (Google Play not answered yet, or not on the device), that card has
the first focus. Each set of purchase options appears when Google Play
supplies its prices. The status line is muted while Google Play is asked,
green for thanks and in `colorErrorText` when billing is unavailable or a
purchase failed.

---

## Rules

### When to add a new token

1. Is the value one-off and inside Kotlin (a custom view's paint)? Keep it
   a named constant next to its use. In a layout every size is a `@dimen`
   (`LayoutResourceRulesTest`), so a one-off layout size gets a
   component-scoped semantic name.
2. Is it shared across 2+ callsites? Add a primitive and a semantic name.
3. Is it a per-component aspect (`card_padding_vertical`,
   `chip_min_height`)? Add a component-scoped name in the right
   `dimens.xml` section; changing it moves every callsite in lockstep.
4. Always primitive **then** semantic. Never reference a primitive from a
   callsite.
5. A token joins with its first consumer: lint treats warnings as errors
   and fails on an unused resource. A brand palette entry declared ahead of
   its consumer carries `tools:ignore="UnusedResources"` with the reason,
   and that first consumer removes the ignore.
6. A ten-foot size goes into `values-television/` under the same name,
   never into a layout.
7. Disabled-state selectors are added when a layout first disables the
   widget, not pre-baked.

### When to add a new style

- **2+ identical attribute combinations on a `TextView`**: adopt one of the
  `TextAppearance.Trivia.*` roles. If nothing fits, the callsite is the
  wrong shape: fix the layout before adding a role.
- **2+ identical attribute combinations on a Material widget**: add a
  `Widget.Trivia.<Component>.<Variant>` style in `styles_widgets.xml`.
- **A new Material component**: add a `Widget.Trivia.<Component>` parent
  style and, where Material has a default-style slot for it, wire it in
  `Theme.Trivia`.

### When to add a new layout composite

A multi-view structure repeated in 2+ callsites with identical geometry,
child types and child ids becomes `res/layout/<context>_<purpose>.xml`,
included with `<include android:id="…">`. The composite owns the shared
structure and the canonical child ids, which callsites reach through View
Binding; per-callsite differences stay at the include site.

### Recipes

A new button:

1. Drop a `MaterialButton` into the layout. `Theme.Trivia` wires
   `materialButtonStyle` to `Widget.Trivia.Button`, so it is a filled pill
   with no style attribute at all.
2. For a secondary action, set `style="?attr/materialButtonOutlinedStyle"`.
3. The string carries the capitalisation: sentence case ("Pause for
   later", not "PAUSE FOR LATER").
4. Override inline only what is truly per-callsite, such as a layout
   parameter.

A new `TextView`:

1. Pick the matching role: eyebrow → `Label`, supporting copy → `Body`,
   card or row title → `Title`, screen title → `Headline`.
2. Set `style="@style/TextAppearance.Trivia.X"`, never
   `android:textAppearance`.
3. No inline type or colour attributes; the tests reject them.

A new focusable card:

1. A `MaterialCardView` with `style="@style/Widget.Trivia.Card.Focusable"`
   and `android:clickable="true"` plus `android:focusable="true"` (being
   clickable is what gives it the ripple and the ring).
2. Call `scaleOnFocus()` on it from the screen.
3. Set `clipChildren` and `clipToPadding` to `false` on its container.
4. If it is the screen's initial focus: `android:focusedByDefault="true"`
   with `tools:targetApi="26"`, and `requestFocus()` in code.

---

## What's deliberately not in the design system

- **Slide colours.** Slides take every colour from the slide theme at run
  time; the chrome's colours never reach a slide, so a server theme cannot
  break a menu. Their type and spacing are in the token files, as the
  `Slide.*` roles and the `slide_*` tokens of the slide artboard.
- **Vector drawable canvas sizes.** A `<vector>`'s `width` and `height` are
  artwork geometry; the `ImageView` placing it sizes it with an `icon_*`
  token. Single-tone icons paint with a semantic colour
  (`ic_arrow_back.xml` uses `colorOnSurface`), never a hex.
- **Custom-view paint.** Views that draw with `Paint` read their colours
  from the slide theme or from semantic resources, set up in code.
- **`0dp`.** Android's sentinel for "let the weight or constraint decide";
  a token name would hide that intent.
- **API-26+ attributes in styles.** A style item cannot carry
  `tools:targetApi`, so attributes such as `focusedByDefault` stay at the
  callsite next to `tools:targetApi="26"`. The padding shorthands
  (`paddingHorizontal`, `paddingVertical`) are safe in layouts, because
  the build writes their left, right, top and bottom equivalents for older
  releases; in a style, spell them out.
- **Pre-baked disabled-state selectors**, a light chrome palette and an
  Appearance setting (see "Colours").

---

## Accessibility (WCAG AA contrast)

Round labels keep the preferred theme ink when it reaches 4.5:1 against
the chip. Otherwise they use black or white, whichever has higher contrast.

Every foreground and background pair the chrome paints, against the
WCAG 2.x relative-luminance formula. Targets: **4.5:1** for normal text,
**3:1** for large text (at least 24sp regular or 18.66sp bold) and for UI
components identified by their boundary. TV body sizes (18sp to 22sp
regular) are not "large" under that definition, so body pairs are held to
4.5:1.

### Text pairs

| Foreground | Background | Ratio | Grade |
|---|---|---|---|
| `colorOnSurface` (`nord4`) | `colorBackground` (`nord0`) | 9.25:1 | AAA |
| `colorOnSurface` (`nord4`) | `colorSurface` (`nord1`) | 7.45:1 | AAA |
| `colorOnSurfaceStrong` (`nord6`) | `colorBackground` (`nord0`) | 10.84:1 | AAA |
| `colorOnSurfaceStrong` (`nord6`) | `colorSurface` (`nord1`) | 8.73:1 | AAA |
| `colorOnSurfaceStrong` (`nord6`) | focused card fill (`#464E5E`) | 7.25:1 | AAA |
| `colorOnSurfaceStrong` (`nord6`) | focused chip (`colorSurfaceContainerHighest`, `nord2`) | 7.49:1 | AAA |
| `colorMuted` (`#AAB4C4`) | `colorBackground` (`nord0`) | 5.97:1 | AA |
| `colorMuted` (`#AAB4C4`) | `colorSurface` (`nord1`) | 4.81:1 | AA |
| `colorPrimary` (`nord8`) | `colorBackground` (`nord0`) | 6.24:1 | AA |
| `colorPrimary` (`nord8`) | `colorSurface` (`nord1`) | 5.03:1 | AA |
| `colorOnPrimary` (`nord0`) | `colorPrimary` (`nord8`) | 6.24:1 | AA |
| `colorOnPrimary` (`nord0`) | focused filled button (`#7FB2C1`) | 5.38:1 | AA |
| `colorSupportText` (`#E89BA3`) | `colorBackground` / `colorSurface` | 5.74:1 / 4.62:1 | AA |
| `colorErrorText` (`#E89BA3`) | `colorBackground` / `colorSurface` (a failed status line, a dialog field's error) | 5.74:1 / 4.62:1 | AA |
| `colorSuccess` (`nord14`) | `colorBackground` / `colorSurface` | 6.13:1 / 4.94:1 | AA |
| `colorOnSecondary` (`nord0`) | `colorSecondary` (`nord9`) | 4.64:1 | AA |
| `colorOnTertiary` (`nord0`) | `colorTertiary` (`nord13`) | 8.00:1 | AAA |
| `colorOnSecondaryContainer` (`nord6`) | `colorSecondaryContainer` (`nord3`) | 6.40:1 | AA |
| `colorOnTertiaryContainer` (`nord13`) | `colorTertiaryContainer` (`nord3`) | 4.72:1 | AA |
| `colorOnErrorContainer` (`nord6`) | `colorErrorContainer` (`tn_red_fill`) | 4.55:1 | AA |
| `colorOnSupport` (`nord6`) | `colorSupportFill` (`tn_red_fill`): the Support button | 4.55:1 | AA |
| `colorOnSurfaceInverse` (`nord0`) | `colorSurfaceInverse` (`nord5`) | 10.26:1 | AAA |
| `colorPrimaryInverse` (`#3F6491`) | `colorSurfaceInverse` (`nord5`) | 5.01:1 | AA |
| TV banner title (`nord6`) | the banner's `nord0` to `nord1` gradient and `nord8` glow, darkest pixel under the text | 8.69:1 | AAA |
| TV banner wordmark (`nord8`) | the same, under the wordmark | 5.00:1 | AA |

### Large text and fills only

These pairs pass only at large sizes. Use them for fills, borders and
large bold text, never for body copy.

| Pair | Ratio | Rule |
|---|---|---|
| `colorError` (`nord11`) on `colorBackground` | 3.05:1 | large text, borders and fills only; red text at body size uses `colorSupportText` |
| `colorError` (`nord11`) on `colorSurface` | 2.46:1 | never as text on a surface |
| `colorOnError` (`nord6`) on `colorError` (`nord11`) | 3.55:1 | large bold text on a red fill |
| `colorOnPrimaryContainer` (`nord6`) on `colorPrimaryContainer` (`nord10`) | 3.50:1 | large text or icons only |
| `colorMuted` on `nord2` | 4.12:1 | muted text stays off raised surfaces; dialogs sit on `nord1` for this reason |

### UI components and focus

| Element | Against | Ratio | Grade |
|---|---|---|---|
| focus ring (`colorFocus`, `nord8`) | `colorBackground` / `colorSurface` | 6.24:1 / 5.03:1 | passes 3:1 |
| focus ring on a filled button (`#7FB2C1`) | its painted gap (`nord0`) | 5.38:1 | passes 3:1 |
| `colorOutline` (`#AAB4C4`) | `colorBackground` / `colorSurface` | 5.97:1 / 4.81:1 | passes 3:1 |
| QR code modules (`colorQrDark`) | its quiet zone (`colorQrLight`) | 21:1 | the most a scanner can be given |
| the heart (`colorOnSupport`, `nord6`) | its badge (`colorSupport`, `nord11`) | 3.55:1 | passes 3:1 for a graphic; the words beside it carry the meaning |
| the update arrow (`colorOnPrimary`, `nord0`) | its badge (`colorPrimary`, `nord8`) | 6.24:1 | passes 3:1 |

### Decorative on purpose

| Token | Ratio | Why it is fine |
|---|---|---|
| `colorSurfaceStroke` (`nord2`) on `colorSurface` | 1.17:1 | the card hairline; a card is told apart by its fill and its content, and focus by the ring |
| `colorSurface` (`nord1`) on `colorBackground` | 1.24:1 | the card's fill against the page, the website's own pairing; never the only cue |
| `colorOutlineVariant` (`nord2`) on `colorBackground` | 1.45:1 | dividers: structure, not information |

If one of these ever has to carry meaning on its own (a border that alone
signals a selected state), it must be revisited.

### What this audit does not cover

- Slide colours come from the selected theme. The player checks the ink on
  round and answer chips, multiple-choice option letters and option text
  against their actual fills. It keeps theme ink at or above 4.5:1 and
  otherwise chooses black or white. See the theme section in `docs/api.md`.
- The launcher icon: artwork, with no text to read.
- Material's pressed and hovered state layers, sized by Material against
  the pinned colours.

---

## Writing rules (TinkerNorth)

- **Sentence case** for titles, buttons, cards and menu items ("Start new
  trivia"). Capitals appear only as styling for eyebrows and labels, and
  those strings are written in capitals.
- **"TinkerNorth"** is one word with two capitals, and every string that
  contains it is `translatable="false"`. The lockup is
  "TINKERNORTH · TRIVIA", with a middle dot.
- **No em dashes and no spaced en dashes**, in any string or locale
  (`scripts/check-translations.py` fails on both). Use a full stop, a
  comma, a colon or parentheses.
- "…" rather than three full stops, and "→" on a forward call to action.
- **No exclamation marks**, except the two Play thank-you strings.
- A plain, warm maker's voice in the chrome; the playfulness belongs in
  the questions. Contractions are fine.
- Prose in strings and docs uses Canadian and British spelling ("colour",
  "licence"); identifiers keep US spelling (`colorPrimary`).
- Positional placeholders (`%1$s`) and a translator comment above any
  string whose meaning is not obvious on its own.

---

## Where Trivia departs from Dish

| Area | Dish | Trivia | Why |
|---|---|---|---|
| Palette | cyan and navy, light and dark (`values-night/`), Appearance setting | Nord, dark only, no Appearance setting | TVs report "not night", so the system-drawn splash must be dark from `values/`; dark is TinkerNorth's default |
| Fonts | system `sans-serif` and `monospace` | bundled Inter and Roboto Mono | the brand's typefaces, offline and identical on every TV |
| Focus | FocusRings with Material's default colours | the same rings in brand colours, plus the 1.05x card lift | the primary input is a D-pad seen from a sofa |
| Sizing | phone scale; `sw600dp` for tablets | `values-television/` type scale, larger buttons and chips, scaffold safe margins | `sw600dp` never matches a 960x540dp TV |
| Corners | five radii from 4dp to 20dp | 8dp, 16dp and pills | the website's radii |
| Feedback | a Snackbar notification bus | inline status rows and dialogs | a Snackbar cannot take D-pad focus |
| Support screen on a TV | one scrolling column | two columns: the ways to leave a tip, and why support matters in a card the remote scrolls | text below the fold has nothing a remote can focus |
| Toolbar arrow | focusable | not focusable on a TV | the remote's Back key does its job |
| Rows that cannot be used | not focusable | focusable without a click, focus shown by the stroke and the lift | the remote has to reach a card to read why it cannot be picked, and to scroll past it |
| Reminder and update notices | floating pills picked as a whole, a small cross to dismiss | rows with two real buttons, never a screen's first focus | a remote's focus rarely finds a small cross, and a pill over a menu hides what it covers |
| Launcher art | a PNG foreground per density | vector foreground and monochrome layers, Android 7 PNGs, TV banner and Play graphics, all rendered by `scripts/render_brand_assets.py` | one geometry for every size, so they cannot drift apart |
| Splash icon | the adaptive launcher icon | the launcher icon's foreground layer | below Android 12 the backport shows only the middle 48dp of an adaptive icon, which would cut off the gear's teeth |
| Links | open in the browser, a warning when there is none | on a TV a QR code dialog and never the browser (black on white, quiet zone, short address, Close its only button); phones fall back to it | most TVs have no browser, and a phone held up to the screen is quicker anyway |
| Choice rows | a chip group the focus enters wherever it lands | `ChoiceChipGroup`, entered on its chosen chip | a viewer moving down reads each row's current choice |
| Switch rows | the switch takes the focus | the card does, and speaks as the switch | a large target with the brand focus treatment |
| Dialogs on a TV | Material's 80dp above and below | the overscan-safe margin | 80dp of a 540dp screen cut tall dialogs |

---

## Where everything lives

| Concern | File |
|---|---|
| Support screen, both builds | `app/src/main/res/layout/donate_hero.xml`, `donate_why.xml`, `drawable/ic_heart.xml`, `bg_support_badge.xml`, `bg_support_dot.xml`, `values/strings_donate.xml`; each build's `activity_donate.xml` and `strings_donate.xml` |
| Support screen, GitHub | `app/src/github/res/layout/activity_donate.xml`, `layout-television/activity_donate.xml`, `donate_rail_card.xml`, `drawable/bg_recommended_badge.xml` |
| Support screen, Google Play | `app/src/play/res/layout/activity_donate.xml`, `layout-television/activity_donate.xml`, `donate_supporter_card.xml`, `donate_tier_button.xml`, `donate_tier_button_current.xml` |
| Update notice and UPDATES, GitHub | `app/src/main/res/layout/view_update_pill.xml`, `settings_updates.xml`, `drawable/ic_arrow_upward.xml`, `bg_update_badge.xml`, `values/strings_update.xml`; `ui/update/` (`UpdatePill`, `updatePillCopy`, `updateStatusLine`) |
| Status lines | `ui/common/StatusLine.kt` (`StatusLine`, `StatusTone`, `statusColorOf`) |
| Colour primitives | `app/src/main/res/values/colors_primitives.xml` |
| Colour semantics | `app/src/main/res/values/colors.xml` |
| Colour state-list index | `app/src/main/res/values/colors_state.xml` |
| Colour state-list selectors | `app/src/main/res/color/*.xml` |
| Dimension primitives | `app/src/main/res/values/dimens_primitives.xml` |
| Dimension semantics | `app/src/main/res/values/dimens.xml` |
| Ten-foot overrides | `app/src/main/res/values-television/dimens.xml` |
| Elevation tokens | `app/src/main/res/values/elevations.xml` |
| Motion durations | `app/src/main/res/values/motion.xml` |
| Motion interpolators | `app/src/main/res/interpolator/*.xml` |
| Screen transitions | `app/src/main/res/anim/fade_through_enter.xml`, `fade_through_exit.xml` |
| Fonts | `app/src/main/res/font/` |
| Font licences | `app/src/main/assets/licenses/fonts/` |
| TextAppearance roles | `app/src/main/res/values/text_appearance.xml` |
| Widget styles (except buttons) | `app/src/main/res/values/styles_widgets.xml` |
| Themes, buttons, shape ramp, dialog overlay | `app/src/main/res/values/themes.xml` (cutout modes in `values-v28/`, `values-v30/`; the TV dialog in `values-television/themes.xml`) |
| Screen scaffold | `app/src/main/res/layout/screen_scaffold.xml`, `ui/common/BaseScreenActivity.kt` |
| Activity extensions | `app/src/main/java/com/tinkernorth/trivia/ui/common/ActivityExtensions.kt` |
| Focus lift | `app/src/main/java/com/tinkernorth/trivia/ui/common/FocusScale.kt` |
| Choice rows, switch cards | `ui/common/ChoiceChipGroup.kt`, `ui/common/SwitchCard.kt` |
| QR codes and links | `ui/common/QrCode.kt` (modules, placement, read-back), `QrCodeView.kt`, `QrDialog.kt` (`openLink`), `ExternalLinks.kt` |
| Text the remote scrolls | `ui/common/DpadScroll.kt` (`scrollDeltaFor`, `scrollsTextWithDpad`) |
| End screen | `app/src/main/res/layout/activity_end.xml`, `layout-television/activity_end.xml` |
| Resource rule tests | `app/src/test/java/com/tinkernorth/trivia/res/LayoutResourceRulesTest.kt`, `DesignTokenRulesTest.kt` |
| Launcher icon, TV banner, Play graphics | `scripts/render_brand_assets.py`, which writes `res/drawable/ic_launcher_*.xml`, `res/mipmap-*/ic_launcher.*`, `res/drawable-*dpi/banner.png` and `play/metadata/android/en-US/images/` |

## Naming

- Layout files: `activity_*` for a screen's content inflated through
  `setScaffoldContent` (or a full-screen root); `screen_scaffold` for the
  shared chrome; content-free composites by role (`section_*`, `view_*`,
  `overlay_*`, `dialog_*`, `item_*` for list rows, feature-prefixed rows).
- View ids: lowerCamelCase. Semantic names for containers and composites
  (`menuCards`, `cardStartNew`); a short type prefix only for leaf
  controls where the type is the point (`tvTitle`, `btnStart`).
- Styles: `TextAppearance.Trivia.<Role>`,
  `Widget.Trivia.<Component>[.<Variant>]`,
  `ShapeAppearance.Trivia.Corner.<Size>`, `Theme.Trivia[.<Variant>]`,
  `ThemeOverlay.Trivia.<Component>`.
- Selectors: `<component>_trivia_<role>.xml` (`chip_trivia_background`).
- Strings: `<feature>_<element>` (`menu_settings`), `action_*` for verbs
  (`action_back`), `brand_*` for untranslated brand marks.
