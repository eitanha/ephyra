"""Compresses the subtitles of an MKV with zlib. mkvmerge does that with many films, and ffmpeg cannot"""
import zlib

# The parts of an MKV, by the numbers they have in the file
SEGMENT, TRACKS, CLUSTER, CUES = 0x18538067, 0x1654AE6B, 0x1F43B675, 0x1C53BB6B
TRACK, TRACK_NUMBER, TRACK_TYPE, SUBTITLES = 0xAE, 0xD7, 0x83, 17
GROUP, BLOCK, SIMPLE_BLOCK = 0xA0, 0xA1, 0xA3
CUE, CUE_PLACES, CUE_CLUSTER, CUE_BLOCK = 0xBB, 0xB7, 0xF1, 0xF0
ENCODINGS, ENCODING, COMPRESSION, COMPRESSION_KIND = 0x6D80, 0x6240, 0x5034, 0x4254
SEEK_HEAD, EMPTY, CLUSTER_PLACE, CLUSTER_BEFORE = 0x114D9B74, 0xEC, 0xA7, 0xAB  # Only true for the old file, and not needed

def number(data):
    return int.from_bytes(data, "big")

def elements(data):
    """The parts in it: where each starts, which one it is, and its content"""
    at = 0
    while at < len(data):
        start, numbers = at, []
        for _ in range(2):  # Which one it is, and how long. Each begins with as many zeros as bytes follow its first one
            length = 9 - data[at].bit_length()
            numbers.append(number(data[at:at + length]))
            at += length
        size = numbers[1] - (1 << 7 * length)
        yield start, numbers[0], data[at:at + size]
        at += size

def element(id, content):
    return id.to_bytes((id.bit_length() + 7) // 8, "big") + (1 << 56 | len(content)).to_bytes(8, "big") + content

def changed(data, changes, without=()):
    """The same parts, with a change for some of them"""
    return b"".join(element(id, changes[id](content) if id in changes else content) for _, id, content in elements(data) if id not in without)

def compress(film):
    (_, start, header), (_, _, segment) = elements(film)
    parts = list(elements(segment))
    subtitles = set()

    def track(content):
        about = {id: value for _, id, value in elements(content)}
        if number(about[TRACK_TYPE]) != SUBTITLES: return content
        subtitles.add(number(about[TRACK_NUMBER]))
        return content + element(ENCODINGS, element(ENCODING, element(COMPRESSION, element(COMPRESSION_KIND, b"\0"))))

    def block(content):
        """Its first four bytes are the track, the time and some bits"""
        return content[:4] + zlib.compress(content[4:]) if content[0] & 0x7F in subtitles else content

    def cues(places):
        """Where the film can be entered. Every number is as long as any other, so the length is always the same"""
        moved = {CUE_CLUSTER: lambda old: places[number(old)].to_bytes(8, "big")}
        return element(CUES, changed(content[CUES], {CUE: lambda cue: changed(cue, {CUE_PLACES: lambda c: changed(c, moved, without=[CUE_BLOCK])})}))

    content = {id: content for _, id, content in parts}
    rest = b"".join(element(id, changed(c, {TRACK: track}) if id == TRACKS else c) for _, id, c in parts if id not in (SEEK_HEAD, EMPTY, CLUSTER, CUES))
    blocks = {SIMPLE_BLOCK: block, GROUP: lambda group: changed(group, {BLOCK: block})}
    clusters = {at: element(CLUSTER, changed(c, blocks, without=[CLUSTER_PLACE, CLUSTER_BEFORE])) for at, id, c in parts if id == CLUSTER}

    at, places = len(rest) + len(cues(dict.fromkeys(clusters, 0))), {}
    for old, cluster in clusters.items():
        places[old] = at
        at += len(cluster)
    return element(start, header) + element(SEGMENT, rest + cues(places) + b"".join(clusters.values()))
