#!/usr/bin/env python3
"""A virtual remote on the TV that can really hold a key. remote.py hold:RIGHT:5000 press:OK wait:500 ..."""
import json, subprocess, sys
KEYS = dict(UP=103, LEFT=105, RIGHT=106, DOWN=108, OK=28)  # The TV knows no Back on this remote: send that with `adb shell input keyevent BACK`
out = [dict(id=1, command="register", name="Test remote", vid=0x18d1, pid=0x5018, bus="usb",
            configuration=[dict(type=100, data=[1]), dict(type=101, data=list(KEYS.values()))]),
       dict(id=1, command="delay", duration=1200)]
def key(k, down): out.append(dict(id=1, command="inject", events=[1, KEYS[k], down, 0, 0, 0]))
def wait(ms): out.append(dict(id=1, command="delay", duration=ms))
for step in sys.argv[1:]:
    kind, *a = step.split(":")
    if kind == "wait": wait(int(a[0])); continue
    key(a[0], 1); wait(int(a[1]) if kind == "hold" else 40); key(a[0], 0); wait(200)
r = subprocess.run(["adb", "shell", "uinput", "-"], input="\n".join(map(json.dumps, out)), text=True, capture_output=True)
if r.stderr.strip() or r.returncode: print(r.stderr[-600:], file=sys.stderr)
