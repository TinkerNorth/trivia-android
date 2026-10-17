#!/bin/bash
set -euo pipefail

cd "$(dirname "$0")/.."

git config core.hooksPath .githooks
chmod +x .githooks/*

echo "✓ core.hooksPath → .githooks"
echo
echo "The pre-commit hook needs only git and python3: it checks staged Kotlin"
echo "files for the SPDX licence header, and staged string resources for"
echo "missing translations and em dashes."
echo
echo "Kotlin formatting and static analysis (ktlint, detekt) run in CI via"
echo "'./gradlew' tasks; './gradlew ktlintFormat' fixes formatting locally."
