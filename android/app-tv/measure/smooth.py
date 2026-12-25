#!/usr/bin/env python3
"""smooth.py [rounds] [test...]: how Home, Movies and Details move on the TV, from Android's own record of every frame. About a minute for a round.

late     frames that came at least 8 ms later after the previous one than planned, so pauses with nothing to draw do not count
longer   those that were later than 25 ms, which is more than one frame
still    frames in the middle of a movement in which nothing moved. They are not late, but the eye sees them

Needs Perfetto's trace_processor, with its path in TRACE_PROCESSOR."""
import os, subprocess, sys, tempfile, time

APP = os.environ.get("APP", "ephyra.tv.measure")  # Another app can be measured when its Home is open: see measure_all
HERE = os.path.dirname(os.path.abspath(__file__))
TRACE = "/data/misc/perfetto-traces/smooth.pb"
CONFIG = f"""buffers: {{ size_kb: 32768 }}
data_sources: {{ config {{ name: "android.surfaceflinger.frametimeline" }} }}
data_sources: {{ config {{ name: "linux.ftrace" ftrace_config {{ atrace_apps: "{APP}" }} }} }}
duration_ms: %d
"""
QUERY = f"""with frame as (
  select a.ts + a.dur shown, e.ts + e.dur planned from actual_frame_timeline_slice a
  join expected_frame_timeline_slice e on a.surface_frame_token = e.surface_frame_token and a.upid = e.upid
  where a.layer_name glob '*{APP}/*' and a.present_type != 'Dropped Frame' group by a.surface_frame_token
), delay as (
  select ((shown - lag(shown) over (order by shown)) - (planned - lag(planned) over (order by shown))) / 1e6 ms from frame
), place as (
  select t.name, c.ts, c.value - lag(c.value) over (partition by t.id order by c.ts) moved,
    lead(c.value) over (partition by t.id order by c.ts) - c.value next,
    c.ts - lag(c.ts) over (partition by t.id order by c.ts) since, lead(c.ts) over (partition by t.id order by c.ts) - c.ts until
  from counter c join process_counter_track t on c.track_id = t.id where t.name in ('row', 'page', 'grid')
)
select count(*), sum(ms between 8 and 25), sum(ms > 25), cast(max(ms) as int),
  (select count(*) from place where moved = 0 and next != 0 and since < 4e7 and until < 4e7) from delay"""

TO_MOVIES = ["hold:UP:1500", "hold:LEFT:600", "press:RIGHT", "press:RIGHT", "press:OK", "wait:2000", "press:DOWN", "wait:500"]

# What the remote does before the recording and during it, and how many seconds that takes. Holding Up ends in the bar
TESTS = dict(
    down=([], ["hold:DOWN:1200", "hold:UP:1200", "hold:DOWN:1200"], 8),
    right=(["hold:UP:1500"] + ["press:DOWN"] * 4 + ["wait:500"], ["hold:RIGHT:2300", "wait:300", "hold:LEFT:1500"], 8),
    presses=(["hold:UP:1500", "press:DOWN"], ["press:DOWN", "wait:350"] * 4 + ["press:RIGHT", "wait:350"] * 4, 9),
    first=(["hold:UP:1500", "press:DOWN", "press:DOWN", "wait:500"], ["hold:RIGHT:600", "wait:300", "hold:LEFT:600"] + ["press:RIGHT", "wait:350"] * 3, 8),
    # A movie from Movies: its page opens, then down and up through its sections, then along a row
    opening=(TO_MOVIES, ["press:OK", "wait:1500"], 4),
    sections=(TO_MOVIES + ["press:OK", "wait:2000"], ["press:DOWN", "wait:450"] * 4 + ["press:UP", "wait:450"] * 4, 9),
    cards=(TO_MOVIES + ["press:OK", "wait:2000"] + ["press:DOWN", "wait:300"] * 2, ["hold:RIGHT:1500", "wait:300", "hold:LEFT:1500"], 7),
    movies=(TO_MOVIES, ["hold:DOWN:3000", "wait:300", "hold:UP:1500"], 8),
)
ON_A_PAGE = ["opening", "sections", "cards"]  # End on the page of a movie. It has no bar, so the next test could not get to Movies

def adb(*command, **how):
    return subprocess.run(["adb", *command], capture_output=True, **how)

def keys(steps):
    if steps: subprocess.run([sys.executable, f"{HERE}/remote.py", *steps])

def record(steps, seconds):
    recording = subprocess.Popen(["adb", "shell", f"perfetto --txt -c - -o {TRACE}"], stdin=subprocess.PIPE, stderr=subprocess.DEVNULL)
    recording.stdin.write((CONFIG % (seconds * 1000)).encode())
    recording.stdin.close()
    time.sleep(.7)
    keys(steps)
    recording.wait()
    return adb("exec-out", "cat", TRACE).stdout

def measure(trace):
    with tempfile.NamedTemporaryFile() as file:
        file.write(trace)
        file.flush()
        tool = [os.environ["TRACE_PROCESSOR"], "query", "--format", "csv", file.name, QUERY]
        rows = subprocess.run(tool, capture_output=True, text=True).stdout.strip().split("\n")
    return "frames=%-4s late=%-3s longer=%-3s longest=%3s ms  still=%s" % tuple(rows[1].split(","))

def in_front():
    return f"{APP}/" in next((l for l in adb("shell", "dumpsys", "activity", "activities", text=True).stdout.split("\n") if "topResumedActivity" in l), "")

def measure_all(tests):
    """Measures the app that is open now, at its Home"""
    for test in tests:
        before, steps, seconds = TESTS[test]
        if not in_front(): sys.exit(f"{APP} is not in front")
        keys(before)
        print(f"{test:8}", measure(record(steps, seconds)), flush=True)
        if test in ON_A_PAGE:
            adb("shell", "input keyevent BACK")
            time.sleep(.8)

if __name__ == "__main__":
    for _ in range(int(sys.argv[1]) if len(sys.argv) > 1 else 1):
        subprocess.run(["bash", "-c", f". {HERE}/app.sh; open_home 4000"])
        measure_all(sys.argv[2:] or TESTS)
