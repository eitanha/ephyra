"""The films the mock server plays, made with ffmpeg the first time. They stay in target/, which git ignores"""
import os, struct, subprocess, sys
from concurrent.futures import ThreadPoolExecutor
from compress import compress

HERE = os.path.dirname(os.path.abspath(__file__))
FOLDER = os.path.join(HERE, "..", "target", "mock-server")
SECONDS = 120  # How long the films with the hard subtitles are

# Fonts that no phone or TV has, so the screen shows whether the film's own ones were used. Only a Mac has them
FONTS = [p for p in ("/System/Library/Fonts/Supplemental/Luminari.ttf", "/System/Library/Fonts/Supplemental/Chalkduster.ttf") if os.path.exists(p)]

def path(name):
    return os.path.join(FOLDER, name)

def clock(seconds, before_fraction):
    return f"{seconds // 3600:02}:{seconds // 60 % 60:02}:{seconds % 60:02}{before_fraction}000"

def srt(cues):
    return "".join(f"{n}\n{clock(start, ',')} --> {clock(end, ',')}\n{text}\n\n" for n, (start, end, text) in enumerate(cues, 1))

def webvtt(cues):
    """As Jellyfin converts a text track: every line in one region, at 90%"""
    head = "WEBVTT\n\nRegion: id:subtitle width:80% lines:3 regionanchor:50%,100% viewportanchor:50%,90%\n\n"
    return head + "".join(f"{clock(start, '.')} --> {clock(end, '.')} region:subtitle line:90%\n{text}\n\n" for start, end, text in cues)

PLAIN = [(s, s + 2, f"Plain line at {s} s") for s in range(0, SECONDS, 2)]

SHAPES = [(start + a, start + b, text) for start in range(0, SECONDS - 31, 32) for a, b, text in [
    (0, 4, "I counted it twice last night.\nIt still doesn’t add up."),
    (4, 8, "– Did you lock it?\n– I thought you did."),
    (8, 12, "<i>Meet me at noon.</i> [door slams]"),
    (12, 16, "This is one long line that nobody has broken, so the app has to do it, with both halves about as long."),
    (16, 24, "The older one stays below"),
    (18, 24, "The newer one goes above it"),
    (18, 24, "{\\an8}This one belongs at the top"),
    (24, 28, '<font color="#ffff00">Yellow, since the file says so</font>'),
    (28, 32, "♪ Кто там? Ποιος είναι; ♪\nמי שם?"),
]]

STYLES = """[Script Info]
ScriptType: v4.00+
PlayResX: 1920
PlayResY: 1080
WrapStyle: 0
ScaledBorderAndShadow: yes
YCbCr Matrix: TV.709

[V4+ Styles]
Format: Name, Fontname, Fontsize, PrimaryColour, SecondaryColour, OutlineColour, BackColour, Bold, Italic, Underline, StrikeOut, ScaleX, ScaleY, Spacing, Angle, BorderStyle, Outline, Shadow, Alignment, MarginL, MarginR, MarginV, Encoding
Style: Main,Luminari,72,&H00FFFFFF,&H000000FF,&H00A03000,&H80000000,0,0,0,0,100,100,0,0,1,5,3,2,60,60,50,1
Style: Song,Chalkduster,60,&H0000FFFF,&H00FFFFFF,&H00000000,&H00000000,0,0,0,0,100,100,0,0,1,4,0,8,60,60,40,1
Style: Sign,Chalkduster,64,&H00FFFFFF,&H000000FF,&H000000C0,&H00000000,0,0,0,0,100,100,0,0,1,4,0,5,0,0,0,1

[Events]
Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
"""

def styled():
    """A new line every 2 s, and for every 8 s a song and four signs: turned, moving, drawn, and growing while it spins"""
    line = lambda start, seconds, style, text: f"Dialogue: 0,0:{start // 60:02}:{start % 60:02}.00,0:{(start + seconds) // 60:02}:{(start + seconds) % 60:02}.00,{style},,0,0,0,,{text}\n"
    lines = [line(s, 2, "Main", f"Line at {s} s\\Nwith {{\\i1}}slant{{\\i0}} and {{\\c&H00FF00&}}green{{\\r}}") for s in range(0, SECONDS, 2)]
    for s in range(0, SECONDS, 8):
        lines += [
            line(s, 8, "Song", "".join(f"{{\\kf100}}{part}" for part in ("Ka", "ra", "o", "ke ", "line ", "goes ", "on"))),
            line(s, 8, "Sign", "{\\pos(420,420)\\frz20}Turned sign"),
            line(s, 8, "Sign", "{\\move(1100,300,1750,300)\\fad(500,500)}Moving"),
            line(s, 8, "Sign", "{\\pos(1450,640)\\c&HFF8000&\\bord6\\p1}m 0 0 l 100 -160 200 0 100 160{\\p0}"),
            line(s, 8, "Sign", "{\\pos(960,560)\\t(0,4000,\\fscx180\\fscy180\\frz360)\\t(4000,8000,\\fscx100\\fscy100\\frz0)}Spin"),
        ]
    return STYLES + "".join(lines)

def pictures(film_width=1920, film_height=800, width=600, height=80):
    """Subtitles that are pictures (PGS, as on a Blu-ray): a white bar with a grey edge, 3 of every 4 seconds"""
    def segment(at, kind, data):
        return b"PG" + struct.pack(">IIBH", at * 90000, 0, kind, len(data)) + data
    def run(pixels, colour):
        return bytes([0, 0xC0 | pixels >> 8, pixels & 255, colour])
    edge, middle = run(width, 1), run(40, 1) + run(width - 80, 2) + run(40, 1)
    picture = b"".join((edge if y < 8 or y >= height - 8 else middle) + b"\0\0" for y in range(height))
    x, y = (film_width - width) // 2, film_height - height - 40
    window = struct.pack(">BBHHHH", 1, 0, x, y, width, height)
    head = lambda at, state, objects: struct.pack(">HHBHBBBB", film_width, film_height, 0x10, at, state, 0, 0, objects)
    colours = bytes([0, 0, 1, 235, 128, 128, 255, 2, 81, 240, 90, 255])
    whole = struct.pack(">HBB", 0, 0, 0xC0) + (len(picture) + 4).to_bytes(3, "big") + struct.pack(">HH", width, height) + picture
    out = b""
    for at in range(0, SECONDS, 4):
        shown = head(at, 0x80, 1) + struct.pack(">HBBHH", 0, 0, 0, x, y)
        out += segment(at, 0x16, shown) + segment(at, 0x17, window) + segment(at, 0x14, colours) + segment(at, 0x15, whole) + segment(at, 0x80, b"")
        out += segment(at + 3, 0x16, head(at + 3, 0, 0)) + segment(at + 3, 0x17, window) + segment(at + 3, 0x80, b"")
    return out

def ffmpeg(name, *arguments):
    """Written under another name first, so a film that was stopped halfway is made again"""
    if os.path.exists(path(name)): return
    print(f"Making {name}", flush=True)
    half = path("half-" + name)
    subprocess.run(["ffmpeg", "-v", "error", "-y", *arguments, half], check=True)
    os.rename(half, path(name))

def write(name, content):
    with open(path(name), "wb") as file: file.write(content if isinstance(content, bytes) else content.encode())

def picture(source, seconds):
    return ["-f", "lavfi", "-i", f"{source}:r=24:d={seconds}"]

def sound(tone, seconds):
    return ["-f", "lavfi", "-i", f"sine=f={tone}:d={seconds}"]

H264 = ["-c:v", "libx264", "-preset", "veryfast", "-pix_fmt", "yuv420p", "-g", "48", "-c:a", "aac", "-ac", "2"]

def long_film():
    ffmpeg("film.mp4", *picture("testsrc2=s=1280x720", 600), *sound(220, 600), *sound(330, 600), "-map", "0", "-map", "1", "-map", "2", *H264, "-movflags", "+faststart")
    ffmpeg("sheet.jpg", "-skip_frame", "nokey", "-i", path("film.mp4"), "-vf", "fps=1/10,scale=320:180,tile=10x6", "-frames:v", "1", "-update", "1")

def with_subtitles(name, *subtitles):
    """The same film every time, with its fonts and with these subtitles"""
    files = [a for file in ("video.mp4", *subtitles) for a in ("-i", path(file))]
    maps = [a for n in range(1 + len(subtitles)) for a in ("-map", f"{n}")]
    fonts = [a for n, font in enumerate(FONTS) for a in ("-attach", font, f"-metadata:s:t:{n}", "mimetype=font/ttf")]
    ffmpeg(name, *files, *maps, "-c", "copy", *fonts)

def styled_film():
    ffmpeg("video.mp4", *picture("testsrc2=s=1920x1080", SECONDS), *sound(220, SECONDS), *H264, "-b:v", "4M")
    with_subtitles("styled.mkv", "styled.ass", "plain.srt")
    compressed_film()
    if os.path.exists(path("converted.m3u8")): return
    pieces = ["-hls_time", "6", "-hls_playlist_type", "vod", "-hls_segment_filename", path("converted%d.ts")]
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", path("video.mp4"), "-c", "copy", "-f", "hls", *pieces, path("converted.m3u8")], check=True)

def compressed_film():
    if os.path.exists(path("compressed.mkv")): return
    with_subtitles("uncompressed.mkv", "styled.ass", "plain.srt", "pictures-1080.sup")
    with open(path("uncompressed.mkv"), "rb") as file: write("compressed.mkv", compress(file.read()))
    os.remove(path("uncompressed.mkv"))

def shapes_film():
    slope = "gradients=s=1920x800:c0=white:c1=0x202428:x0=0:y0=0:x1=1920:y1=0:speed=0.00001"
    ffmpeg("shapes.mkv", *picture(slope, SECONDS), *sound(220, SECONDS), "-i", path("shapes.srt"), "-i", path("pictures.sup"),
           "-map", "0", "-map", "1", "-map", "2", "-map", "3", *H264, "-c:s", "copy")

def make():
    os.makedirs(FOLDER, exist_ok=True)
    for name, content in {"styled.ass": styled(), "plain.srt": srt(PLAIN), "plain.vtt": webvtt(PLAIN), "shapes.srt": srt(SHAPES), "pictures.sup": pictures(), "pictures-1080.sup": pictures(film_height=1080)}.items(): write(name, content)
    with ThreadPoolExecutor() as pool:
        for film in [pool.submit(f) for f in (long_film, styled_film, shapes_film)]: film.result()

if __name__ == "__main__":
    make()
