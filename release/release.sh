#!/bin/bash
# release.sh stable|nightly: builds both apps from the current commit and signs them, to install by hand.
#
# stable   the app itself, with the version in the build files
# nightly  an app of its own next to it, "Ephyra Nightly", with the commit in its version
#
# Each has its own key, which has to stay the same for an update to install. It comes from the home folder and
# the Keychain, or from RELEASE_KEYSTORE_FILE and RELEASE_KEYSTORE_PASSWORD, as in CI.
set -euo pipefail
cd "$(dirname "$0")/../android"

fail() { echo "$1" >&2; exit 1; }

version=$(sed -n 's/.*versionName = "\(.*\)"/\1/p' app-tv/build.gradle.kts)
commit=$(git rev-parse --short HEAD)
case "${1:-}" in
  stable) type=release task=Release key=ephyra-release.jks item="Ephyra release key" missing="Restore it from your backup: with a new key, everyone has to reinstall the app." ;;
  nightly) type=nightly task=Nightly key=ephyra-nightly.jks item="Ephyra nightly key" missing="Create it with create-nightly-key.sh." ;;
  *) fail "Usage: release.sh stable|nightly" ;;
esac

[ -z "$(git status --porcelain)" ] || fail "Commit your changes first, so that the apps match a commit."
if [ "$1" = stable ] && released=$(git rev-parse -q --verify "refs/tags/v$version^{commit}") && [ "$released" != "$(git rev-parse HEAD)" ]; then
  fail "$version was released from another commit. Raise the version, or check out v$version."
fi

if [ -z "${RELEASE_KEYSTORE_FILE:-}" ]; then
  RELEASE_KEYSTORE_FILE="$HOME/$key"
  [ -e "$RELEASE_KEYSTORE_FILE" ] || fail "$RELEASE_KEYSTORE_FILE is missing. $missing"
  RELEASE_KEYSTORE_PASSWORD=$(security find-generic-password -a ephyra -s "$item" -w) || fail "The Keychain has no \"$item\". $missing"
fi
export RELEASE_KEYSTORE_FILE RELEASE_KEYSTORE_PASSWORD

# Without the configuration cache, which would keep the password on the disk. CI runs all of lint
./gradlew ":app-tv:assemble$task" ":app-mobile:assemble$task" -x "lintVital$task" "-Pcommit=$commit" --no-configuration-cache

[ "$1" = stable ] || version="$version-nightly.$commit"
mkdir -p build/releases
for app in tv mobile; do
  file="$PWD/build/releases/ephyra-$app-$version.apk"
  cp "app-$app/build/outputs/apk/$type/app-$app-$type.apk" "$file"
  echo "$file"
done
