# Permission justifications for Play Console

The explanations for Play Console's permission questions, one per
permission in the release manifests that Gradle merges for the two
builds. Every permission is here, including those Play does not ask
about, so the whole posture is in one place. `PRIVACY.md` section 3
gives the same facts to users.

| Permission | GitHub build | Google Play build | Declared by |
|---|---|---|---|
| `INTERNET` | Yes | Yes | The app |
| `ACCESS_NETWORK_STATE` | Yes | Yes | The app |
| `ACCESS_LOCAL_NETWORK` | Yes | Yes | The app |
| `WAKE_LOCK` | Yes | Yes | Media3 ExoPlayer |
| `com.tinkernorth.trivia.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` | Yes | Yes | AndroidX Core |
| `com.android.vending.BILLING` | No | Yes | Google Play Billing Library |

To check the list after a dependency update, build the release variants
and read `app/build/intermediates/merged_manifests/<variant>/` or the
manifest merger reports in `app/build/outputs/logs/`, which name the
library behind every line.

## INTERNET

**Why we declare it:** Trivia plays packs from a trivia server. It
downloads the list of packs, then the pack the host picks with every
picture, font and music track it uses, from `trivia.tinkernorth.com` or
the server set in Settings. The same permission carries crash reports
and session records while they are on (`DATA_SAFETY.md`) and the GitHub
build's check for a newer release.

**When it is used:** the trivia server is asked when the pack list
opens, when Settings checks the connection, and while a pack is
prepared; nothing is fetched from it while the trivia plays. A normal
permission, granted at install.

## ACCESS_NETWORK_STATE

**Why we declare it:** to know whether the device is online. The GitHub
build asks GitHub for a newer release only when it is. In both builds
the Firebase SDKs read the network state too: a session record names the
type of network connection (`DATA_SAFETY.md`). A normal permission,
granted at install.

## ACCESS_LOCAL_NETWORK

**Why we declare it:** a trivia server can run on the host's own network,
on a private or link-local address or under a `.local` name. Android 17
and newer allow an app to reach such an address only with this
permission; older versions need only `INTERNET`.

**When it is requested:** at run time, on Android 17 and newer, and only
when the server set in Settings is on the local network: when its pack
list loads or Settings checks the connection. The default server never
triggers it, and neither does a server on the device itself. Declining
leaves every server on the internet working; the pack list then says
that Trivia needs the permission to reach devices on the local network.

## WAKE_LOCK

**Why it is declared:** Media3 ExoPlayer, the library that plays the
music, declares it for players that hold a wake lock while they play.
Trivia never asks it to (no wake mode) and takes no wake lock of its own.
While a pack is being prepared, waiting on its ready card or playing,
the player screen keeps the display on with a window flag
(`FLAG_KEEP_SCREEN_ON`), which needs no permission; paused or finished,
the screen may sleep. A normal permission, granted at install.

## com.tinkernorth.trivia.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION

**Why it is declared:** AndroidX Core adds it to every app that uses the
library. On Android versions before 13, which lack a flag for it,
`ContextCompat.registerReceiver` keeps a receiver registered as not
exported private with this permission. Its protection level is
`signature`, so only apps signed with Trivia's own certificate could hold
it. Nothing asks the user for it.

## com.android.vending.BILLING (Google Play build only)

**Why we declare it:** the Support screen of the Google Play build takes
tips, once or monthly, through Google Play's billing system. The Billing
Library adds the permission. Tips unlock nothing (`BILLING.md`). The
GitHub build has no billing code and does not declare it.

## Hardware features

Play filters devices by the features an app requires, and Trivia
requires none, so that one build installs on TVs, phones and tablets:

| Feature | Required | Why it is listed |
|---|---|---|
| `android.software.leanback` | No | Trivia is a TV app as well; phones have no Leanback launcher |
| `android.hardware.touchscreen` | No | TVs have no touchscreen; every screen works with the D-pad |
| `android.hardware.faketouch` | No | Not even basic touch emulation is needed, and TVs lack it |
| `android.hardware.npu` | No | Declared by LiteRT, the on-device image segmentation runtime, which runs on the CPU here |

## Permissions Trivia does not request

- Location, at any Android version.
- The advertising ID (`com.google.android.gms.permission.AD_ID`).
  Firebase Analytics is not in the build.
- Camera, microphone, contacts, calendar, SMS, call log, photos, media or
  files.
- Notifications (`POST_NOTIFICATIONS`): the app shows none.
- Foreground services. LiteRT's manifest asks for `FOREGROUND_SERVICE`
  and `FOREGROUND_SERVICE_DATA_SYNC` to download models through Google
  Play; Trivia's model ships inside the app, so its manifest removes both
  (`tools:node="remove"`).
- `REQUEST_INSTALL_PACKAGES` and `QUERY_ALL_PACKAGES`. The GitHub build
  never installs an update itself; it shows where to download one.
