# Target audience: the default and what would change it

Play Console asks which age groups an app targets (*App content*, *Target
audience and content*): 5 and under, 6 to 8, 9 to 12, 13 to 15, 16 to 17,
and 18 and over. Choosing any group under 13 puts the app under Google
Play's Families policy. The choice is TinkerNorth's as the publisher;
this file records the default and what follows from each answer.

## The default: 13 and over, not designed for children

Select 13 to 15, 16 to 17, and 18 and over. Trivia is not designed for
children, so the Families policy does not apply.

Why:

- **The user is the host.** The person who uses Trivia is the one who
  runs the movie night: they pick a pack, start the show, pause it and
  change the settings. Every screen is a plain menu or setting for that
  person, down to a field for a server's address. Nobody else touches the device; the
  room watches the TV, as it would watch a film the host put on.
- **The app takes nothing from the audience.** No answers are entered, no
  scores kept, no names asked for. Children in the room give their
  answers out loud.
- **The Families rules do not fit the app as it is** (see below): crash
  reporting collects device identifiers and is on by default, the Google
  Play build offers tips and reminds the host about them, and the server
  address can point the app at content nobody has reviewed.

The packs carry their own audience line, such as "Ages 6 and up". That
is the pack author's advice to the host about the questions, shown on the
pack list, and not the age of the app's user.

## Keeping the default honest

- **The store listing speaks to the host.** Google may reject a 13 and
  over declaration when the listing looks aimed at children, for example
  with youthful animation or young characters in its graphics. The text
  talks to whoever runs the movie night, the graphics are the TinkerNorth
  brand, and the screenshots show the app's own screens with the sample
  packs' licence-clean content (`SCREENSHOT-STRATEGY.md`). Keep it that
  way: no cartoon characters and no calls to children.
- **Young teenagers.** Play notes that the 13 to 15 and 16 to 17 groups
  may be considered to include children in some locales. If Google
  raises that for a locale, the points below apply there.
- **Review.** Google reviews the declared audience to make sure it is
  accurate; the review can take up to seven days, longer in exceptional
  cases.

## If the publisher picks a group under 13

Selecting 5 and under, 6 to 8 or 9 to 12, whether the app is then for
children only or for everyone including children, makes the Families
policy apply in full. Before that answer goes in:

- **SDKs.** An app for children may contain only SDKs approved for
  child-directed services, and an app for everyone including children
  needs a neutral age screen before any other SDK collects data. Firebase
  Crashlytics sends the Firebase installation ID and other identifiers.
  Either check Firebase's terms for child-directed use and turn crash
  reporting off by default, or take Crashlytics out of the build. A
  neutral age screen fits badly in an app run by one host for a room.
- **Identifiers.** The policy forbids collecting persistent identifiers
  from children. Trivia sends none of those it lists (advertising ID,
  IMEI, MAC address and the like), but the crash reporting identifiers
  above would need checking against that rule.
- **Tips.** The tip screen and the support reminder on the main menu are
  offers of in-app purchases, and the policy forbids manipulative tactics
  around them. Review both, and consider hiding the reminder.
- **Content.** Content that children can reach must be appropriate for
  children. The server address lets the app play any server's packs, so
  a children's listing needs the field gone or limited to reviewed
  servers, and every pack on the default server reviewed for children.
  The policy also covers the pages the app links to: the privacy policy,
  the source code and the licences.
- **Privacy.** `PRIVACY.md` section 6 and `DATA_SAFETY.md` change, and the
  app must comply with COPPA, GDPR and the like for children's data.
- **Content rating and listing.** Answer the content rating
  questionnaire again (`CONTENT_RATING.md`) and review the listing for
  the new audience. An app designed for children may also be considered
  for Teacher Approved.

To change the answer later, open *App content*, *Target audience and
content*, and select *Manage*.
