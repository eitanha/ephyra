#!/bin/bash
# Records the Baseline Profile: what the app runs while it opens, and on every page. Sign in to a
# server for testing: it plays something. Run it again after larger changes to a screen
. "$(dirname "$0")/app.sh"
build Record || exit 1
adb install -r "$here/../build/outputs/apk/record/app-tv-record.apk" | tail -1
adb shell cmd package compile --reset $app >/dev/null

back() { adb shell input keyevent KEYCODE_BACK; sleep 1; }

# After every page: Android only stores what ran shortly before
save() {
  adb shell dumpsys activity activities | grep -q "topResumedActivity.*$app/" || { echo "$app is not in front: do the keys below still fit its pages?"; exit 1; }
  adb shell am broadcast -a androidx.profileinstaller.action.SAVE_PROFILE $app/androidx.profileinstaller.ProfileInstallReceiver >/dev/null
  sleep 2
}

# Opens the selected poster, goes down the page and along its rows, and back up to Play
details() {
  keys press:OK wait:1800 press:DOWN wait:300 hold:RIGHT:1200 press:DOWN hold:RIGHT:900 press:DOWN press:DOWN press:DOWN press:UP hold:UP:900
  save
}

# To a page in the bar, counted from the user at its left end
tab() {
  local right=(); for _ in $(seq "$1"); do right+=(press:RIGHT); done
  keys hold:UP:1500 hold:LEFT:600 "${right[@]}" press:OK wait:2000
}

open_home
keys press:DOWN press:RIGHT press:RIGHT hold:RIGHT:1500 press:DOWN hold:DOWN:1500 press:UP hold:RIGHT:2000 hold:LEFT:1000 press:UP
save

tab 2 # Movies
keys press:DOWN press:RIGHT press:DOWN hold:DOWN:2000 hold:UP:600
save
details

# The film: seeks, goes on from there, and opens the chapters
keys press:OK wait:3500 press:RIGHT press:RIGHT hold:RIGHT:800 press:OK wait:600 press:DOWN wait:300 press:DOWN press:RIGHT press:OK wait:800 press:RIGHT
save
back; back; back; back; back # From the chapters, the controls, the film, its page and Movies, to Home

tab 3 # TV Shows
keys press:DOWN hold:DOWN:800
details

adb shell cmd package dump-profiles --dump-classes-and-methods $app | tail -1
adb exec-out cat /data/misc/profman/$app-primary.prof.txt > "$here/../src/main/baseline-prof.txt"
wc -l "$here/../src/main/baseline-prof.txt"
for page in home browse details player; do echo "$page: $(grep -c "ephyra/tv/$page/" "$here/../src/main/baseline-prof.txt")"; done # Each has hundreds
