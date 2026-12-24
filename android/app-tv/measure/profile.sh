#!/bin/bash
# Records the Baseline Profile: what the app runs while it opens and while Home moves. Run it again after larger changes to a screen
. "$(dirname "$0")/app.sh"
build Record || exit 1
adb install -r "$here/../build/outputs/apk/record/app-tv-record.apk" | tail -1
adb shell cmd package compile --reset $app >/dev/null

for _ in 1 2; do
  open_home
  keys press:DOWN press:RIGHT press:RIGHT hold:RIGHT:1500 press:DOWN hold:DOWN:1500 hold:UP:800 \
    press:RIGHT hold:RIGHT:2500 hold:LEFT:1000 press:OK wait:600 press:BACK wait:800 hold:UP:2500 press:DOWN
done

receiver=$app/androidx.profileinstaller.ProfileInstallReceiver
adb shell am broadcast -a androidx.profileinstaller.action.SAVE_PROFILE $receiver >/dev/null
sleep 1
adb shell cmd package dump-profiles --dump-classes-and-methods $app | tail -1
adb exec-out cat /data/misc/profman/$app-primary.prof.txt > "$here/../src/main/baseline-prof.txt"
wc -l "$here/../src/main/baseline-prof.txt"
