#!/bin/bash
# Installs the release with its Baseline Profile compiled, as an app store would
. "$(dirname "$0")/app.sh"
build Release || exit 1
adb install -r "$here/../build/outputs/apk/release/app-tv-release.apk" | tail -1
adb shell cmd package compile --reset $app >/dev/null
adb shell am broadcast -a androidx.profileinstaller.action.INSTALL_PROFILE $app/androidx.profileinstaller.ProfileInstallReceiver | tail -1
sleep 1
adb shell am force-stop $app
compile
