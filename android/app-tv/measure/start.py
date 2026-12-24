#!/usr/bin/env python3
"""start.py <package> [rounds] [ok]: how long a cold start takes on the TV, and the memory after it. About 12 s for a round.

window    until the app's first frame, as Android says it
settled   until the screen stops changing: the rows and their pictures are there. From a recording of the screen, to about 50 ms
home      with "ok", for an app that first asks who is watching: from pressing OK there until the screen stops changing
memory    of the app at its Home, in MB (PSS)

It works for any app, so also for the official one. Needs ffmpeg."""
import re, subprocess, sys, tempfile, time

APP = sys.argv[1]
SECONDS = 9
WIDTH, HEIGHT, RATE = 160, 90, 20

def adb(*command):
    return subprocess.run(["adb", *command], capture_output=True, text=True).stdout

def frames(file):
    """The recording as small grey pictures, at an even rate"""
    see = ["ffmpeg", "-v", "error", "-i", file, "-vf", f"fps={RATE},scale={WIDTH}:{HEIGHT},format=gray", "-f", "rawvideo", "-"]
    raw = subprocess.run(see, capture_output=True).stdout
    size = WIDTH * HEIGHT
    return [raw[at:at + size] for at in range(0, len(raw) - size + 1, size)]

def changes(pictures):
    """The numbers of the frames in which at least 1 of 200 points changed clearly"""
    clear = lambda a, b: sum(abs(x - y) > 12 for x, y in zip(a, b)) > len(a) / 200
    return [n for n in range(1, len(pictures)) if clear(pictures[n - 1], pictures[n])]

def movements(changed):
    """How long the screen kept changing each time, in ms. A second without a change ends one"""
    groups = []
    for n in changed:
        if groups and n - groups[-1][1] < RATE: groups[-1][1] = n
        else: groups.append([n, n])
    return [(last - first) * 1000 // RATE for first, last in groups]

def launcher(app):
    found = adb("shell", "cmd", "package", "resolve-activity", "--brief", "-a", "android.intent.action.MAIN",
                "-c", "android.intent.category.LEANBACK_LAUNCHER", app)
    return found.strip().split("\n")[-1]

def start(activity, ok):
    adb("shell", "am", "force-stop", APP)
    adb("shell", "input", "keyevent", "KEYCODE_HOME")
    time.sleep(1.5)
    video = "/data/local/tmp/start.mp4"
    recording = subprocess.Popen(["adb", "shell", "screenrecord", "--time-limit", str(SECONDS), video])
    time.sleep(1.2)
    window = re.search(r"TotalTime: (\d+)", adb("shell", "am", "start", "-W", "-n", activity))
    if ok:
        time.sleep(2)
        adb("shell", "input", "keyevent", "KEYCODE_DPAD_CENTER")
    recording.wait()

    with tempfile.NamedTemporaryFile(suffix=".mp4") as file:
        subprocess.run(["adb", "pull", video, file.name], capture_output=True)
        moved = movements(changes(frames(file.name))) + [None, None]
    adb("shell", "rm", video)
    memory = re.search(r"TOTAL PSS:\s+(\d+)", adb("shell", "dumpsys", "meminfo", APP))
    home = f"  home={moved[1]} ms" if ok else ""
    print(f"window={window and window[1]} ms  settled={moved[0]} ms{home}  memory={memory and int(memory[1]) // 1024} MB", flush=True)

if __name__ == "__main__":
    for _ in range(int(sys.argv[2]) if len(sys.argv) > 2 else 3):
        start(launcher(APP), ok="ok" in sys.argv)
