# Trivia content API: client notes

The contract between the app and any trivia server (the server address,
URL rules, requests and responses, limits, documents, validation and
versioning) lives in ONE place: [`api.md`](api.md), with its
machine-readable side in `api/` (schemas, OpenAPI, fixtures and a sample
server, see [`api/README.md`](../api/README.md)). This client implements
version 1 of it; this file only records the Android side: where each
concept lands in the code, and what the client does to keep to it.

## Where the contract lands in this app

| Contract concept | Android home |
|---|---|
| The server address: what the host types, the catalog URL it leads to, the default server | `core/net/Urls.kt` (`normaliseServerAddress`, `DEFAULT_SERVER_ADDRESS`); kept by `source/store/ServerStore.kt` |
| Relative URLs, resolved as RFC 3986 says | `core/net/UriParts.kt` (`resolveReference`, `removeDotSegments`), through `resolveUrl` in `core/net/Urls.kt` |
| Usable URLs: characters, length, schemes, no user info | `core/net/Urls.kt` (`isContractUrlSyntax`, `isAllowedScheme`), `core/net/RequestUrl.kt` (`requestUrlOf`) |
| Redirects: at most 5, never from `https` to `http` | `core/net/TriviaHttpClient.kt`, with `redirectTarget` and `isDowngrade` in `core/net/RequestUrl.kt` |
| Requests: `User-Agent`, `Accept-Encoding: identity`, `If-None-Match` | `core/net/TriviaHttpClient.kt` (`userAgentFor`, `isEchoableEtag`) |
| Responses, and the one retry of a document | `core/net/FetchFailure.kt` (`isTransient`), `core/net/DocumentGateway.kt` (`DOCUMENT_RETRY_DELAY_MS`) |
| What the host is told when a catalog or a pack fails | `CatalogProblem` (`source/catalog/CatalogGateway.kt`) shown by `ui/packs/PackListUiState.kt`; `PreparationFailure` (`source/session/Preparation.kt`) shown by `ui/player/PreparationFailureCopy.kt` |
| The catalog's `ETag` and the last catalog the app could read | `source/catalog/CatalogCache.kt`, `source/catalog/HttpCatalogGateway.kt` |
| Size, count and length limits | `core/net/Limits.kt` (every number, pinned by `LimitsTest`); byte caps in `TriviaHttpClient` and `DownloadBudget` (`core/session/PackMedia.kt`), pixel limits in `core/media/ImageSizing.kt` |
| JSON: strict RFC 8259 reading, depth, `null` as absent, numbers by value | `core/content/StrictJson.kt` (`readStrictJson`), `core/content/FieldScreening.kt`, `core/content/JsonValues.kt` |
| Lengths in code points, optional text shortened with "…" | `core/content/JsonValues.kt` (`codePointLength`, `shortenedTo`) |
| Catalog | `core/content/CatalogReading.kt` (`readCatalog`) via `parseCatalog` (`core/content/ContentParsing.kt`); `core/model/CatalogDtos.kt`, `core/model/Catalog.kt` |
| Pack | `parsePack` (`core/content/ContentParsing.kt`); `core/model/PackDtos.kt`, `core/model/Pack.kt` |
| Questions, their six types and their rules | `core/content/QuestionType.kt` (`checkQuestion`), `core/content/RequiredFields.kt`, `core/content/QuestionBuilding.kt` (`buildQuestion`), `core/model/Question.kt` |
| Optional fields: defaults, clamping, shortening | `core/content/FieldReader.kt`, `core/content/Durations.kt` |
| Mixed-up titles and `scrambled` | `core/content/MixedUpTitles.kt` (`isValidScramble`), `core/slideshow/Scramble.kt` |
| Emoji, counted as a reader sees them | `core/content/Graphemes.kt` (`graphemesOf`) |
| Portrait order: Prepared, Derived, OnDevice, Placeholder | `core/portrait/PortraitDecisions.kt` (`portraitPlanFor`), `source/portrait/PortraitMaker.kt` |
| The transparency rule and on-device cut-outs | `core/portrait/MaskMath.kt` (`outlinesAShape`, `passesQualityGate`), `core/portrait/CutOutMath.kt`, `source/portrait/LiteRtSegmentationGateway.kt` |
| Theme: colours, and a theme merged over the default | `core/content/ColourParsing.kt` (`parseColour`), `core/content/ThemeMerge.kt` (`mergeTheme`), `core/model/ThemeDtos.kt`, `core/model/SlideTheme.kt` |
| Audio track and its `gainDb` | `core/model/AudioTrack.kt`, `musicVolume` (`core/slideshow/SlideshowSettings.kt`) |
| Built-in ids | `TINKERNORTH_THEME_ID` and `TINKERNORTH_LIGHT_THEME_ID` (`core/model/SlideTheme.kt`), `SNEAKY_SNITCH_AUDIO_ID` (`core/model/AudioTrack.kt`); the bundled themes in `res/raw/theme_tinkernorth*.json`, read by `source/theme/BundledThemes.kt` |
| Choosing a pack's theme and music | `core/session/ThemeAndMusic.kt` (`packThemeFor`, `packMusicFor`, `effectiveTheme`) |
| Formats recognised from their bytes | `core/media/MediaSniffing.kt` (`sniffImage`, `sniffFont`, `sniffAudio`) |
| Rejected documents, skipped items and the report | `core/model/ParseReport.kt` (`RejectReason`, `SkipReason`, `ParseReport`), `core/content/DocumentReader.kt` |
| The Ready line | `core/session/DegradeReport.kt` (`degradeReportOf`, `readyLineParts`), worded by `ui/player/PlayerCopy.kt` |
| `minAppVersion` | `core/model/AppVersion.kt` (`appVersionOf`, `parseAppVersion`) |
| `schemaVersion` above 1: "needs a newer version of Trivia" | `Parsed.Rejected.needsNewerApp` (`core/model/ParseReport.kt`), set in `core/content/ContentParsing.kt` |
| A server on the local network | `core/net/AddressScope.kt`, `source/system/LocalNetworkAccess.kt` (`needsLocalNetworkPermission`) |

## Client behaviours required by the contract

- **One way onto the network.** Every request is a `GET` through
  `TriviaHttpClient`, on `java.net.HttpURLConnection`, so on a device
  Android's own HTTP stack, network security config and certificate store
  apply. It never throws: every failure comes back as a `FetchFailure`.
  Connections time out after 10 seconds and reads after 15.
- **Limits while reading, not after.** A `Content-Length` over the cap is
  refused before a byte is read, and the cap holds as the body streams in,
  into memory for a document, into `<file>.tmp` for a download. A picture's
  size is read from its header and checked against 4096 pixels a side and
  16 million in all before any of it is decoded, and it is decoded no
  larger than it is drawn. A pack's downloads share its 250 MB: past it,
  files count as missing.
- **Redirects by hand.** The platform never follows a redirect itself:
  each `Location` resolves against the URL that sent it and is checked
  like a first URL, at most 5 times, and a redirect from `https` to `http`
  ends the request.
- **Cleartext in debug builds only.** A debug build may use plain `http`,
  and only to `localhost` and `127.0.0.1`. The client asks the network
  security config (`NetworkSecurityPolicy.isCleartextTrafficPermitted`)
  before every `http` request, because Android reports its own refusal as
  a plain `IOException` that looks like a network failure.
- **ETag cache.** The catalog's `ETag` is kept exactly as sent, weak or
  strong, and sent back in `If-None-Match`; a `304` serves the saved copy,
  read against the URL the `304` came from. An `ETag` that cannot travel
  in a request header is not kept. A saved pack can use its own validator
  when refreshing. Its local identity includes the catalog URL, entry ID
  and pack URL.
- **Stale on error.** The last catalog each server sent that the app could
  read (up to four servers) stands in, marked as the last list the app
  could load, when the server fails or sends something that is not a
  catalog. A saved copy that no longer reads is dropped, and the catalog
  is fetched in full.
- **Retries.** A document whose first answer is a `408`, a `429`, a `5xx`,
  a timeout or a dropped connection is asked for once more after 2 seconds,
  and the second answer stands. Media get no retry: a file that fails only
  degrades its slide.
- **Skipping.** Items are checked one at a time, in the order the contract
  gives, and skipped with the first reason that applies; a skipped
  question does not claim its `id`. An unknown question type counts as
  needing a newer version of Trivia, so a newer pack still plays in an
  older app.
- **Degrading.** A missing or unusable file never stops a pack: a missing
  picture becomes a placeholder, a missing background leaves the theme's
  colours, a missing font the app's own, and missing music the bundled
  track. The Ready line says what was lost. Downgrades the server checker
  cannot see (a silhouette that outlines no shape, a cut-out the device
  could not make) stay off the Ready line; the session's degrade report in
  `assets.json` counts the cut-outs the device could not make.
- **Formats from the bytes.** `Content-Type` and `Cache-Control` are
  ignored, and `Accept-Encoding: identity` keeps bodies uncompressed, so
  their first bytes say what they are.
- **The local network.** A server on a private or link-local address, or
  with a `.local` name, is asked nothing until the app holds
  `ACCESS_LOCAL_NETWORK` where Android enforces it (Android 17 and newer);
  the pack list and Check connection ask for it. This device's own
  loopback address is not gated.
- **Kept sessions keep to the contract too.** A session keeps its theme
  and music as the documents a catalog would send
  (`core/content/StoredDocuments.kt`), and reads them back through the
  same parser after a restart.

## Where the tests pin it

| Test | What it holds |
|---|---|
| `ApiSchemaFixturesTest` | Every fixture and sample document against `api/schema/`, with the verdict `api/fixtures/expected.json` records |
| `ApiFixtureParityTest` | The parser's outcome for every fixture and sample document, exactly as `expected.json` records it; `scripts/check_trivia_server.py --fixtures` replays the same file |
| `DtoSchemaDescriptorTest` | The DTOs and the schemas name the same fields, in both directions |
| `TriviaHttpClientTest`, `TriviaHttpClientRedirectTest`, `TriviaHttpClientDownloadTest`, `TriviaHttpClientTlsTest`, `DocumentGatewayTest`, `HttpCatalogGatewayTest` | The transport rules against an in-process server |
| `UrlsTest`, `UriPartsTest`, `RequestUrlTest` | The address, resolution and usable URL rules |
| `LimitsTest` | Every limit is the documented one |
| `BundledThemesTest` | The bundled dark theme is exactly the defaults table of `api.md` |
| `ContentDownloadIntegrationTest` (instrumented) | The same client on Android's own HTTP stack, against a server on the device |
