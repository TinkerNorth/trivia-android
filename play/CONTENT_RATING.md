# Content rating: answers for the IARC questionnaire

A quick reference for Play's content rating questionnaire (*App content*,
*Content rating*), which the International Age Rating Coalition (IARC)
turns into a rating from every board. Play removes apps without a rating,
and asks for the questionnaire again whenever the content changes.

## What gets rated

Trivia has little content of its own: its menus, two slide themes and
one bundled music track. Everything a slide shows, the questions, the
answers, the pictures and the music, comes from the trivia server. Rate
the app for the packs that TinkerNorth publishes on the default server,
`trivia.tinkernorth.com`: trivia about family films, photos of real
people for the mystery star rounds, emoji and drawn art.

Answer the questionnaire again before a pack that changes an answer
below goes up on the default server.

Category: the questionnaire's category for games, matching the store
listing's Games category and the manifest's `android:appCategory="game"`.

## Answers

| Question | Answer | Notes |
|---|---|---|
| Violence | No | The questions name films, and nothing shown is violent. |
| Fear or horror | No | Answer for the packs on the default server. |
| Sexuality or nudity | No | |
| Language, profanity or crude humour | No | |
| Drugs, alcohol or tobacco | No | |
| Gambling, real or simulated | No | There are no bets and no prizes. A tip is not a bet. |
| Hate speech or discrimination | No | |
| Users interact or exchange content | No | See "The server address" below. |
| Shares the user's location | No | The app has no location permission. |
| Shares personal information | No | There are no accounts, and nothing about the user is sent anywhere (`DATA_SAFETY.md`). |
| Digital purchases | Yes | Optional tips through Google Play in the Google Play build: one-time tips and a monthly supporter plan. They unlock nothing. |
| Random items for purchase (loot boxes) | No | A tip buys nothing. |
| Unrestricted internet access (a browser or a search engine) | No | Trivia only reads trivia packs. On a TV, a link shows as a QR code to scan with a phone. |
| Ads | No | Trivia shows no ads. Play's separate Ads declaration is also No. |

Digital purchases is Yes even though the tips unlock nothing: they are
digital purchases through Google Play all the same.

## The server address

Settings lets the host enter any trivia server, and Trivia then plays
that server's packs, which TinkerNorth neither hosts nor reviews. The
questionnaire's interaction questions are about users talking to or
sharing content with each other through the app, and Trivia has no such
path: no chat, no accounts, nothing posted, and nothing sent from the
device but requests for packs. A host who enters another server chooses
what their own screen shows, as with a film they pick.

If IARC or Google treats content from a server the host chose as
user-generated content, answer Yes to the question about users
interacting and explain the server address in the same words. That adds
an interactive-elements notice beside the rating; the age rating itself
comes from the content answers above.

Only the default server is part of the store listing, the screenshots
and this rating. Release builds connect to trivia servers over HTTPS
only.

## Expected rating

The lowest age band on every board (for example ESRB Everyone, PEGI 3,
USK 0), with a notice for in-app purchases.
