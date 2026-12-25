"""Posters, backdrops and logos: a made-up picture for every name, always the same one"""
import functools, random, struct, zlib

def png(width, height, rows, colour_type):
    part = lambda kind, data: struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data))
    head = struct.pack(">IIBBBBB", width, height, 8, colour_type, 0, 0, 0)
    return b"\x89PNG\r\n\x1a\n" + part(b"IHDR", head) + part(b"IDAT", zlib.compress(b"".join(b"\0" + row for row in rows), 1)) + part(b"IEND", b"")

@functools.lru_cache(maxsize=2000)
def scene(name, width, height):
    """A sky from one colour to another, with a lighter circle"""
    r = random.Random(name)
    top, bottom = [r.randint(20, 110) for _ in range(3)], [r.randint(60, 230) for _ in range(3)]
    x, y, radius = width * r.uniform(.25, .75), height * r.uniform(.25, .55), min(width, height) * r.uniform(.15, .3)
    rows = []
    for line in range(height):
        colour = bytes(int(a + (b - a) * line / height) for a, b in zip(top, bottom))
        half = max(0, radius ** 2 - (line - y) ** 2) ** .5
        left, right = max(0, int(x - half)), min(width, int(x + half))
        rows.append(colour * left + bytes(min(255, c + 70) for c in colour) * (right - left) + colour * (width - right))
    return png(width, height, rows, 2)

@functools.lru_cache(maxsize=200)
def logo(width, height):
    """White bars on a line, with nothing behind them"""
    white, clear = b"\xff" * 4, b"\0" * 4
    bars = b"".join(white if x * 12 // width % 2 == 0 else clear for x in range(width))
    row = lambda y: bars if .3 < y / height < .85 else white * width if .85 <= y / height < .95 else clear * width
    return png(width, height, [row(y) for y in range(height)], 6)
