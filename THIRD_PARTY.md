# Third-party attributions

This project bundles or derives from third-party material. The app's
compiled dependencies are listed in the app itself (*Settings* → *Open
source licences*), from a list written for each build from its release
runtime classpath: `app/src/github/assets/licenses/licenses.json` and
`app/src/play/assets/licenses/licenses.json`. The Google Play build's list
has four more libraries than the GitHub build's: Google Play Billing and
the Google Play services libraries it brings (`play-services-base`,
`play-services-location`, `play-services-places-placereport`).
`./gradlew :app:generateLicenseManifests` writes both lists, and
`./gradlew :app:checkLicenseManifests` fails while either is out of date.

Material that is not a build dependency is attributed here, together with
the libraries that bring material of their own into the app.

## Nord palette

Trivia uses the 16 colours of [Nord](https://www.nordtheme.com/) by
Sven Greb under the MIT License. The [upstream notice](https://github.com/nordtheme/nord/blob/005e87ea78245c9a2e48066d3c81f1d49919e2ac/license)
ships verbatim in [Nord-MIT.txt](app/src/main/assets/licenses/nord/Nord-MIT.txt)
and opens from the Nord row in Settings → Open source licences.

## Fonts: Inter and Roboto Mono

The app's own text is set in Inter and Roboto Mono, both under the SIL
Open Font License 1.1, which declares no Reserved Font Name for either.
The fonts live in `app/src/main/res/font/`, and their licence texts, with
the copyright lines below, ship in the app under
`app/src/main/assets/licenses/fonts/`, where the licences screen opens
them.

- **Inter 4.1** ("Version 4.001;git-9221beed3"), Copyright (c) 2016 The
  Inter Project Authors (https://github.com/rsms/inter):
  `inter_regular.ttf`, `inter_medium.ttf`, `inter_semibold.ttf` and
  `inter_bold.ttf`, from `extras/ttf/Inter-{Regular,Medium,SemiBold,Bold}.ttf`
  in https://github.com/rsms/inter/releases/download/v4.1/Inter-4.1.zip.
  Licence: `Inter-OFL.txt`.
- **Roboto Mono 3.001**, Copyright 2015 The Roboto Mono Project Authors
  (https://github.com/googlefonts/robotomono): `roboto_mono_regular.ttf`
  and `roboto_mono_bold.ttf` from
  `https://github.com/googlefonts/RobotoMono/raw/v3.001/fonts/ttf/RobotoMono-{Regular,Bold}.ttf`.
  `roboto_mono_semibold.ttf` is an instance of the variable font
  `https://github.com/googlefonts/RobotoMono/raw/v3.001/fonts/variable/RobotoMono%5Bwght%5D.ttf`
  at weight 600 (the first command below). Licence: `RobotoMono-OFL.txt`.

Every file was then subset to Latin text and a few symbols with fontTools
4.67.0, with the same command (the second below):

```
fonttools varLib.instancer --update-name-table -o RobotoMono-SemiBold.ttf "RobotoMono[wght].ttf" wght=600

pyftsubset <in.ttf> --unicodes="U+0000-00FF,U+0100-017F,U+0131,U+0152-0153,U+02BB-02BC,U+02C6,U+02DA,U+02DC,U+0304,U+0308,U+0329,U+2000-206F,U+20AC,U+2122,U+2190-2193,U+2212,U+2215,U+2713,U+2715,U+FEFF,U+FFFD" --no-hinting --layout-features=ccmp,dnom,frac,kern,liga,locl,mark,mkmk,numr,pnum,tnum --output-file=<out.ttf>
```

SHA-256 of the files as committed:

```
f7e89ce044f667e55d07a7e22c607658b7a81b5e018fb32c493ded4e4d5647a6  inter_bold.ttf
ceda8ddfdce4ef14edc4c6559a29b1a02618fc9dd15824bfb0a9fbab9d43a3ca  inter_medium.ttf
e9dd07a99f356eb38dfa276283310636ed9119a0dd2b8076c50a2ec788e0b0d4  inter_regular.ttf
0f670b7cc74c7d8da4f0648ceb837f780dec0be4b8ae73748900e0378c06630b  inter_semibold.ttf
81bee912c20f7ebde31af5a06aa09c260dd3a6c92472aaf124c62a0dea4023b2  roboto_mono_bold.ttf
4a7d5106a4e6b3e0eb1c7a68b7c278820d101d51cbf23fe930d5ddd9e69b417f  roboto_mono_regular.ttf
06f882da13f771481a463786e0053904e57a4f0a1216553b5475159b32a0b1aa  roboto_mono_semibold.ttf
262481e844521b326f5ecd053e59b98c8b2da78c8ee1bdbb6e8174305e54935a  Inter-OFL.txt
50ab8dd54680d3473f649c9db86fece88434d097c7834475c1c72d2f8c429215  RobotoMono-OFL.txt
```

## The default music: "Sneaky Snitch"

`app/src/main/res/raw/sneaky_snitch_loop.ogg` plays under the slides when
a pack brings no music of its own. It is "Sneaky Snitch" by Kevin MacLeod
(incompetech.com), licensed under
[Creative Commons Attribution 4.0](https://creativecommons.org/licenses/by/4.0/),
from https://incompetech.com/music/royalty-free/mp3-royaltyfree/Sneaky%20Snitch.mp3
(MP3, 320 kb/s).

It was changed for the app: trimmed to its first 131.5 seconds, which
drops the fade-out; loudness-normalised to -16 LUFS (true peak -1.5 dBTP);
resampled to 48 kHz; and arranged into a seamless loop, the body from 2.5
to 129.0 seconds followed by a 2.5 second equal-power crossfade of 129.0
to 131.5 seconds into 0 to 2.5 seconds. It is encoded as Ogg Vorbis at
quality 5 (160 kb/s): 129.0 seconds, 2,386,492 bytes, SHA-256
`563ccc32787f7caaf03e2032fffca1436ca6f3fba31cab54cafffec7431d29c3`.

The credit the licence asks for, with the changes noted, is shown word for
word on the licences screen, and in the pause overlay and on the end
screen of every trivia that plays the track:

> "Sneaky Snitch" Kevin MacLeod (incompetech.com). Licensed under Creative
> Commons: By Attribution 4.0. Trimmed, normalised and looped for Trivia.

## The selfie segmentation model

`app/src/main/assets/models/selfie_segmenter.tflite` is the MediaPipe
Selfie Segmentation model by Google (Tingbo Hou, Siargey Pisarchyk and
Karthik Raveendran; model card dated 2021-05-06), released under the
[Apache License 2.0](https://www.apache.org/licenses/LICENSE-2.0) as its
[model card](https://storage.googleapis.com/mediapipe-assets/Model%20Card%20MediaPipe%20Selfie%20Segmentation.pdf)
states. The app uses it to cut a mystery star out of an ordinary photo
while a pack is prepared, on the device.

- Source:
  https://storage.googleapis.com/mediapipe-models/image_segmenter/selfie_segmenter/float16/latest/selfie_segmenter.tflite
- The float16 model, unchanged: 249,537 bytes, SHA-256
  `191ac9529ae506ee0beefa6b2c945a172dab9d07d1e802a290a4e4038226658b`.
- Input 256 by 256 RGB pixels from 0 to 1; output a 256 by 256 map of how
  likely each pixel is part of a person.

## LiteRT and the notices of its native code

The model runs on LiteRT 2.3.0, Google's on-device runtime that was called
TensorFlow Lite (`com.google.ai.edge.litert:litert` and `litert-api`,
https://ai.google.dev/edge/litert, Apache License 2.0; its POM names The
MediaPipe Authors). The app uses its classic interpreter
(`org.tensorflow.lite`) on the CPU. Google Play's model delivery library,
`com.google.android.play:ai-delivery`, is left out of the build on
purpose: the model ships inside the app.

LiteRT's native library (`libLiteRt.so`, built for `armeabi-v7a`,
`arm64-v8a` and `x86_64`) compiles in other open source code: Abseil,
Eigen (MPL 2.0), FP16, the XNNPACK family, DirectX-Headers (MIT) and more.
Their notices ship as LiteRT's own `THIRD_PARTY_NOTICE.txt`, copied from
the 2.3.0 AAR with its line endings changed to LF and otherwise verbatim,
at `app/src/main/assets/licenses/litert/THIRD_PARTY_NOTICE.txt` (SHA-256
`43f00bb1acf6f0b19c5c44e361fc26fccd77ceac273ba6a6d6956b3a1e3df6d2`). The
app's licences screen opens it as *LiteRT third-party notices*.

LiteRT also brings `com.google.j2objc:j2objc-annotations` and
`org.jetbrains.kotlinx:kotlinx-coroutines-guava`, and moves Guava,
`failureaccess` and `error_prone_annotations` to newer versions; all of
them are in the licence lists.

## ZXing: QR codes

Most TVs have no browser, so on a TV the app shows a web address as a QR
code to scan with a phone. The codes are made with ZXing's core library
3.5.4 (`com.google.zxing:core`, https://github.com/zxing/zxing, Apache
License 2.0), and the unit tests read every code back with the same
library. It is in the licence lists like any other dependency; it is
named here because what it draws is shown on screen.

## Material Icons: the update arrow

`app/src/main/res/drawable/ic_arrow_upward.xml`, the arrow on the GitHub
build's update notice, uses the path of the `arrow_upward` icon from
Google's [Material Design icons](https://github.com/google/material-design-icons)
(Apache License 2.0), recoloured for the badge it sits on. Every other
icon in the app is drawn for it, apart from the launcher icon below.

## The app icon, the TV banner and the Play graphics

The question mark in the app icon (the adaptive icon's foreground and
monochrome layers, and the legacy launcher icons), in the TV banner and
in the Google Play icon, feature graphic and TV banner is the outline of
Inter Bold's question mark (Inter 4.1, SIL Open Font License 1.1), with
its dot replaced by a north-pointing arrowhead. The TV banner, the Play TV
banner and the feature graphic also set "Trivia" and "TinkerNorth" as
outlines of Roboto Mono Bold (Roboto Mono 3.001, SIL Open Font License
1.1). `scripts/render_brand_assets.py` draws all of them from the fonts in
`app/src/main/res/font/` while it runs on a developer's machine; the
outlines are part of the pictures, and no font file ships for them.

## The sample server's media

`api/sample/v1/` is a complete sample server for development and for
anyone who builds one. Its documents, and the media made for it, are
dedicated to the public domain under
[CC0 1.0](https://creativecommons.org/publicdomain/zero/1.0/) along with
the rest of the contract ([`api/README.md`](api/README.md#licence)). The app's built-in Movie night mix adapts twelve text questions from the two sample packs.
The instrumented tests' APK also carries the space pack's pictures to test on-device segmentation. Each sample
pack's `credits` carry the attributions below, and the app shows them.

- **Drawn and synthesised for the sample** by
  `scripts/render_sample_media.py`: the pictograms, the covers, the
  starfield, the star and `media/audio/sample-chime.ogg`. CC0 1.0.
- **Orbit** is an original fictional projector drawn for the space pack.
  The [source drawing](api/artwork/orbit.svg) and its two rendered portraits
  are dedicated to the public domain under CC0 1.0.
- **NASA portraits**, public domain, via Wikimedia Commons:
  - `media/space/sally-ride-original.jpg`, cropped to 768 by 960 pixels,
    from https://commons.wikimedia.org/wiki/File:Sally_Ride_(1984).jpg;
  - `media/space/neil-armstrong-silhouette.png` and
    `media/space/neil-armstrong-cutout.png`, 480 by 600 pixels, cut out
    from https://commons.wikimedia.org/wiki/File:Neil_Armstrong_pose.jpg;
  - `media/space/mae-jemison-cutout.webp`, 480 by 600 pixels, cut out from
    https://commons.wikimedia.org/wiki/File:Mae_Carol_Jemison.jpg.

  NASA material is not protected by copyright in the United States; NASA
  asks that its insignia not be used to imply endorsement. Credit line:
  "Photo: NASA, public domain, via Wikimedia Commons".
- **Twemoji** 15.1 by Twitter, Inc and other contributors
  (https://github.com/jdecked/twemoji), licensed under
  [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/) and rendered
  as 512 pixel PNG images: `media/movie-night/emoji/*.png`.
- **Roboto Mono** Bold 3.001 by The Roboto Mono Project Authors, subset to
  Latin, as the space theme's display font
  (`media/fonts/space-display.ttf`), under the SIL Open Font License 1.1,
  whose text is beside it in `media/fonts/OFL.txt`.

## What a trivia server sends

The questions, pictures, fonts and music of a pack come from the server
the host chooses, not from this repository, and that server's operator is
responsible for their licences. The contract gives a pack a `credits`
list and each portrait and music track a credit of its own
([`docs/api.md`](docs/api.md)). The app shows a pack's credits and its
music's in the pause overlay and on the end screen, and a portrait's
credit on its answer slide.
