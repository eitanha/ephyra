#!/usr/bin/env python3
"""play.py [seconds]: how a film plays on the TV with styled subtitles, with plain ones and with none. About a minute and a half.

film       pictures of the film that were shown, those that were missing, and the longest time without a new one
page       frames of the app itself, which draws the subtitles. The words are explained in smooth.py
processor  how much of one core the app used
memory     what the app took, in MB, at the start and at the end

Needs what smooth.py needs, and the mock server: its first three movies are the same film with each kind of subtitles. See docs/mock-server.md"""
import re, subprocess, sys, threading, time
import smooth

FILMS = ["styled", "plain", "none"]  # The first cards in Movies
PICTURE = 1000 / 24  # How long each picture of the film is shown, in ms
TICKS = 100  # Of the processor's clock, in a second

def shell(command):
    return smooth.adb("shell", command, text=True).stdout

def film_layer():
    """The surface that the player draws the film on"""
    layers = [l for l in shell("dumpsys SurfaceFlinger --list").split("\n") if smooth.APP in l and "SurfaceView[" in l and "BLAST" in l]
    if not layers: sys.exit("No film is playing")
    return re.sub(r"^RequestedLayerState\{|\s+parentId=.*$", "", layers[0].strip())

def shown(layer):
    """When the last 128 pictures were shown, in ns"""
    rows = [line.split() for line in shell(f"dumpsys SurfaceFlinger --latency '{layer}'").split("\n")[1:]]
    return {int(row[1]) for row in rows if len(row) == 3 and 0 < int(row[1]) < 2 ** 62}

def processor(process):
    """Seconds of processor time that the app has used"""
    return sum(map(int, shell(f"cat /proc/{process}/stat").rsplit(")", 1)[1].split()[11:13])) / TICKS

def memory(process):
    return int(re.search(r"TOTAL PSS:\s+(\d+)", shell(f"dumpsys meminfo {process}"))[1]) // 1024

def measure(seconds):
    process, layer, pictures, page = shell(f"pidof {smooth.APP}").strip(), film_layer(), set(), []
    memory_before, used, start = memory(process), processor(process), time.time()
    recording = threading.Thread(target=lambda: page.append(smooth.record([], seconds)))
    recording.start()
    while recording.is_alive():
        pictures |= shown(layer)
        time.sleep(1.5)
    used = (processor(process) - used) / (time.time() - start)
    times = sorted(pictures)
    gaps = [(b - a) / 1e6 for a, b in zip(times, times[1:])]
    missing = sum(round(gap / PICTURE) - 1 for gap in gaps)
    print(f"  film       {len(times)} pictures, {missing} missing, longest {max(gaps):.0f} ms")
    print(f"  page       {smooth.measure(page[0])}")
    print(f"  processor  {used:.0%}")
    print(f"  memory     {memory_before} -> {memory(process)} MB", flush=True)

if __name__ == "__main__":
    for place, kind in enumerate(FILMS):
        subprocess.run(["bash", "-c", f". {smooth.HERE}/app.sh; open_home 4000"])
        if not smooth.in_front(): sys.exit(f"{smooth.APP} is not in front")
        smooth.keys(smooth.TO_MOVIES + ["press:UP", "wait:400"] + ["press:RIGHT", "wait:300"] * place + ["press:OK", "wait:2000", "press:OK", "wait:6000"])
        print(kind, flush=True)
        measure(int(sys.argv[1]) if len(sys.argv) > 1 else 12)
