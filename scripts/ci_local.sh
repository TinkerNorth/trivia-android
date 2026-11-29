#!/usr/bin/env bash
# Runs every gate Android CI runs, in the same order, against the local
# tree. Mirrors .github/workflows/android-ci.yml so a green run here means
# a green run there. Instrumented tests need a device: they run when one is
# attached and are skipped with a notice otherwise so the fast gates stay
# usable offline.
#
#   scripts/ci_local.sh                     fast gates + instrumented tests if a device is attached
#   scripts/ci_local.sh --no-instrumented   fast gates only
set -euo pipefail
cd "$(dirname "$0")/.."

INSTRUMENTED=1
for arg in "$@"; do
  case "$arg" in
    --no-instrumented) INSTRUMENTED=0 ;;
    *) echo "unknown flag: $arg" >&2; exit 2 ;;
  esac
done

if [ -z "${JAVA_HOME:-}" ]; then
  echo "JAVA_HOME is not set." >&2
  echo "Any JDK 17+ works; gradle/gradle-daemon-jvm.properties provisions the build JVM itself." >&2
  echo "  export JAVA_HOME=\"/Applications/Android Studio.app/Contents/jbr/Contents/Home\"   # macOS example" >&2
  echo "  export JAVA_HOME=\"C:/Program Files/Android/Android Studio/jbr\"                   # Windows example" >&2
  exit 1
fi

# The POSIX wrapper runs under Git Bash on Windows too, so one path covers
# every OS. Local dependency-verification metadata is gitignored and would
# drift from committed dependency bumps, so verification stays off locally.
GRADLE="./gradlew"
GRADLE_ARGS="--dependency-verification off --console=plain"

step() { echo ""; echo "=== $1 ==="; }

# The server checker carries its own copy of the content rules; replaying the
# contract fixtures through it keeps it in step with api/fixtures/expected.json.
step "API contract fixtures (scripts/check_trivia_server.py)"
if command -v python3 >/dev/null 2>&1; then
  python3 scripts/check_trivia_server.py --fixtures
  python3 -B -m unittest discover -s scripts
else
  echo "python3 not found: skipped here; CI runs it."
fi

# Every language carries every string of each strings file, placeholders included, and no string or
# Play listing text has an em dash or a spaced en dash. The pre-commit hook runs the same script, but a
# commit made without the hook skips it.
step "Translations and dashes (scripts/check-translations.py)"
if command -v python3 >/dev/null 2>&1; then
  python3 scripts/check-translations.py
else
  echo "python3 not found: skipped here; CI runs it."
fi

step "Play listing metadata (scripts/check_play_metadata.py)"
if command -v python3 >/dev/null 2>&1; then
  python3 scripts/check_play_metadata.py
else
  echo "python3 not found: skipped here; CI runs it."
fi

step "ktlint + detekt"
$GRADLE :app:ktlintCheck :app:detekt $GRADLE_ARGS

# Each flavor's licences screen reads a committed list of the libraries it ships; it must match the
# dependencies, so a version bump without a fresh list fails here. Run on its own: resolving the POMs
# keeps Gradle from caching the configuration of the run.
step "Licences lists (checkLicenseManifests)"
$GRADLE :app:checkLicenseManifests $GRADLE_ARGS

step "Android lint (github + play flavors)"
$GRADLE :app:lintGithubDebug :app:lintPlayDebug $GRADLE_ARGS

step "JVM unit tests (github + play flavors)"
$GRADLE :app:testGithubDebugUnitTest :app:testPlayDebugUnitTest $GRADLE_ARGS

step "Assemble debug APKs (github + play flavors)"
$GRADLE :app:assembleGithubDebug :app:assemblePlayDebug $GRADLE_ARGS

# R8 shrinks and renames release code, which breaks what reaches classes by name only on a device (the
# segmentation runtime's native layer, kotlinx.serialization's serializers), so both flavors' release
# builds run here, minified exactly as shipped. The signing variables are dropped: the gate never needs
# a keystore, and the APKs it leaves are unsigned.
step "Assemble minified release APKs, unsigned (github + play flavors)"
env -u TRIVIA_KEYSTORE_FILE -u TRIVIA_KEYSTORE_PASSWORD -u TRIVIA_KEY_ALIAS -u TRIVIA_KEY_PASSWORD \
  $GRADLE :app:assembleGithubRelease :app:assemblePlayRelease $GRADLE_ARGS

step "Release APK licence texts"
python3 scripts/check_packaged_licenses.py

if [ "$INSTRUMENTED" -eq 0 ]; then
  echo ""; echo "=== instrumented tests skipped (--no-instrumented) ==="
  echo "All non-instrumented gates passed."
  exit 0
fi

if [ ! -d app/src/androidTest ]; then
  echo ""; echo "=== instrumented tests skipped (no app/src/androidTest yet) ==="
  echo "All requested gates passed."
  exit 0
fi

ADB="adb"
command -v adb >/dev/null 2>&1 || {
  for root in "${ANDROID_HOME:-}" "${ANDROID_SDK_ROOT:-}" "${LOCALAPPDATA:-}/Android/Sdk"; do
    [ -n "$root" ] && [ -x "$root/platform-tools/adb" ] && ADB="$root/platform-tools/adb" && break
    [ -n "$root" ] && [ -x "$root/platform-tools/adb.exe" ] && ADB="$root/platform-tools/adb.exe" && break
  done
}
DEVICES=$("$ADB" devices 2>/dev/null | grep -c -w device || true)
if [ "${DEVICES:-0}" -ge 1 ]; then
  step "Instrumented tests (attached device)"
  $GRADLE :app:connectedGithubDebugAndroidTest $GRADLE_ARGS
  python3 scripts/check_device_tests.py app/build/outputs/androidTest-results/connected/debug/flavors/github
  # The tests above are shared by both builds. The Google Play build's own (src/androidTestPlay) follow:
  # its Support screen with the remote.
  step "Instrumented tests of the Google Play build's own screens (attached device)"
  $GRADLE :app:connectedPlayDebugAndroidTest $GRADLE_ARGS \
    -Pandroid.testInstrumentationRunnerArguments.package=com.tinkernorth.trivia.ui.donate
  python3 scripts/check_device_tests.py app/build/outputs/androidTest-results/connected/debug/flavors/play
else
  echo ""; echo "=== instrumented tests skipped (no device) ==="
  echo "Attach a device or emulator to run app/src/androidTest."
fi

echo ""; echo "All requested gates passed."
