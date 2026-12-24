# Sourced by the other scripts. They work on a second copy of the app, next to the one in use: ephyra.tv.measure.
# Someone has to be signed in there already, and be the first one in "Who's watching".
app=ephyra.tv.measure
here=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)

build() { (cd "$here/../.." && ./gradlew -q ":app-tv:assemble$1" -Psuffix=.measure); }
keys() { python3 "$here/remote.py" "$@"; }

# Opens Home, as the first user
open_home() {
  adb shell am force-stop $app
  adb shell am start -W -n $app/ephyra.tv.SignInActivity | grep TotalTime
  sleep 1.5
  keys press:OK wait:"${1:-3000}"
}

# Android runs an app faster once it has compiled what its profile names. An app store does that when it installs
compile() { adb shell cmd package compile -f -m speed-profile $app; }
