#!/usr/bin/env python3
"""server.py [port] [--slow seconds]: a mock Jellyfin server with made-up titles, for running and measuring the apps. See docs/mock-server.md

Any name can sign in, with the password "correct". Only this computer can reach it: a device does so through `adb reverse tcp:8099 tcp:8099`, an emulator also as 10.0.2.2."""
import argparse, json, os, re, threading, time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import parse_qs, unquote, urlparse
import films, pictures
from library import GENRES, NOT_PLAYABLE, SECOND, USUAL, Library

options = argparse.ArgumentParser(description="A mock Jellyfin server")
options.add_argument("port", nargs="?", type=int, default=8099)
options.add_argument("--slow", type=float, default=0, metavar="SECONDS", help="how long each picture takes")
options = options.parse_args()

KINDS = dict(mkv="video/x-matroska", mp4="video/mp4", ts="video/mp2t", m3u8="application/vnd.apple.mpegurl", jpg="image/jpeg", ttf="font/ttf", ass="text/x-ssa", vtt="text/vtt", srt="application/x-subrip")

FLAT_LOGOS = ["s0", "s4", "s8", "s12"]  # Every second show that has a logo

library, lock = Library(), threading.Lock()

def playback(id):
    """How a film is played: t4 is converted by the server, all the others as they are"""
    if id == NOT_PLAYABLE: return dict(MediaSources=[], ErrorCode="NoCompatibleStream")
    item = library.items.get(id) or dict(file="film.mp4", streams=USUAL)  # A trailer or an extra
    converted = item["file"] is None
    def delivered(stream):
        if stream["Type"] != "Subtitle": return stream
        if not converted and not stream.get("IsExternal"): return dict(stream, DeliveryMethod="Embed")
        kind = "srt" if not converted else "ass" if stream["Codec"] == "ass" else "vtt"
        return dict(stream, DeliveryMethod="External", DeliveryUrl=f"/Videos/{id}/{id}/Subtitles/{stream['Index']}/0/Stream.{kind}")
    source = dict(Id=id, SupportsDirectPlay=not converted, SupportsTranscoding=True, MediaStreams=[delivered(s) for s in item["streams"]])
    if converted: source["TranscodingUrl"] = f"/videos/{id}/converted.m3u8"
    if any(s["Codec"] == "ass" for s in item["streams"]):
        source["MediaAttachments"] = [dict(Index=n, FileName=os.path.basename(font), MimeType="font/ttf", DeliveryUrl=f"/Videos/{id}/{id}/Attachments/{n}") for n, font in enumerate(films.FONTS)]
    return dict(PlaySessionId=f"play-{id}", MediaSources=[source])

def spoken(language):
    return films.srt([(s, s + 3, f"{language} line {s // 4 + 1}, spoken by the keeper") for s in range(0, 600, 4)])

class Handler(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"

    def log_message(self, format, *values):
        print(self.command, self.path[:200], values[1] if len(values) > 1 else "", flush=True)

    # Answers

    def answer(self, content, kind="application/json", status=200):
        body = content if isinstance(content, bytes) else content.encode() if isinstance(content, str) else json.dumps(content).encode()
        self.send_response(status)
        self.send_header("Content-Type", kind)
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def nothing(self, status=204):
        self.send_response(status)
        if status != 204: self.send_header("Content-Length", "0")
        self.end_headers()

    def page(self, items):
        """A part of a list, as `startIndex` and `limit` ask"""
        start = int(self.asked("startindex", 0))
        self.answer(dict(Items=items[start:start + int(self.asked("limit", 1000))], TotalRecordCount=len(items)))

    def file(self, path):
        size = os.path.getsize(path)
        part = re.match(r"bytes=(\d+)-(\d*)", self.headers.get("Range", ""))
        start, end = (int(part[1]), int(part[2] or size - 1)) if part else (0, size - 1)
        self.send_response(206 if part else 200)
        self.send_header("Content-Type", KINDS[path.rsplit(".", 1)[1]])
        self.send_header("Accept-Ranges", "bytes")
        self.send_header("Content-Length", str(end - start + 1))
        if part: self.send_header("Content-Range", f"bytes {start}-{end}/{size}")
        self.end_headers()
        with open(path, "rb") as file:
            file.seek(start)
            left = end - start + 1
            while left > 0:
                piece = file.read(min(65536, left))
                self.wfile.write(piece)
                left -= len(piece)

    # Questions

    def asked(self, name, otherwise=""):
        return self.query.get(name, [otherwise])[0]

    def handle_request(self):
        address = urlparse(self.path)
        self.query = {name.lower(): values for name, values in parse_qs(address.query).items()}
        sent = self.rfile.read(int(self.headers.get("Content-Length") or 0))
        self.sent = json.loads(sent) if sent else {}
        method = "GET" if self.command == "GET" else "CHANGE"
        for wanted, pattern, reply in ROUTES:
            match = re.fullmatch(pattern, unquote(address.path))
            if not match or wanted != method: continue
            try: return reply(self, *match.groups())
            except KeyError: return self.nothing(404)
            except (BrokenPipeError, ConnectionResetError): self.close_connection = True  # The player has enough, or jumped
            return
        self.nothing(404)

    do_GET = do_POST = do_DELETE = handle_request

    # Signing in

    def about(self):
        self.answer(dict(ServerName="Home", Version="12.4.0", ProductName="Jellyfin Server", Id="8cf04a9734132302f96da8e113e80ce5", StartupWizardCompleted=True))

    def sign_in(self):
        name = self.sent["Username"]
        if self.sent["Pw"] != "correct": return self.nothing(401)
        self.answer(dict(User=dict(Id=name, Name=name), AccessToken=f"tok-{name}"))

    def me(self):
        name = re.search(r'tok-([^"]+)', unquote(self.headers.get("Authorization", "")))
        self.answer(dict(Id=name[1], Name=name[1])) if name else self.nothing(401)

    # Titles

    def titles(self):
        types = self.asked("includeitemtypes", "Movie").split(",")
        self.page(library.find(types, self.asked("ids"), self.asked("genres"), self.asked("parentid"), self.asked("searchterm"), self.asked("isplayed"), self.asked("sortby")))

    def episodes(self, show):
        episodes, beside = library.episodes(show), self.asked("adjacentto")
        place = next((n for n, e in enumerate(episodes) if e["Id"] == beside), None)
        self.page(episodes if place is None else episodes[max(0, place - 1):place + 2])

    def trailers(self, id):
        self.answer([dict(Id="x1", Name="Official trailer", ExtraType="Trailer", RunTimeTicks=95 * SECOND, ImageTags=dict(Primary="p"))])

    def extras(self, id):
        self.answer([dict(Id=id, Name=name, ExtraType=kind, RunTimeTicks=seconds * SECOND, ImageTags=dict(Primary="p"))
                     for id, name, kind, seconds in [("x2", "Making of the harbor", "BehindTheScenes", 840), ("x3", "A last interview", "Interview", 300)]])

    def picture(self, id, kind, number=""):
        time.sleep(options.slow)
        wide = kind in ("Backdrop", "Chapter") or re.search(r"e\d+$|^x", id)
        width = min(int(self.asked("maxwidth", 400)), 900 if wide else 500)
        if kind == "Logo": return self.answer(pictures.logo(width, int(width * (.15 if id in FLAT_LOGOS else .42))), "image/png")
        self.answer(pictures.scene(f"{id}{kind}{number or None}", width, int(width * 9 / 16 if wide else width * 1.5)), "image/png")

    def set_mark(self, mark, id):
        with lock:
            if mark == "UserPlayedItems": library.set_watched(id, self.command == "POST", bool(self.asked("dateplayed", "")))
            else: library.items[id]["UserData"]["IsFavorite"] = self.command == "POST"
        self.answer(library.items[id]["UserData"])

    def save_preferences(self, id):
        with lock: library.preferences[id] = self.sent
        self.nothing()

    # Playing

    def film(self, id):
        self.file(films.path(library.items[id]["file"] if id in library.items else "film.mp4"))

    def subtitles(self, id, index, kind):
        if id == "t4": return self.file(films.path("styled.ass" if kind == "ass" else "plain.vtt"))
        self.answer(spoken("English" if index == "3" else "Dutch"), KINDS["srt"])

    def intro(self, id):
        self.answer(dict(Items=[dict(StartTicks=20 * SECOND, EndTicks=65 * SECOND)] if id.startswith("s") else []))

    def start(self):
        with lock: library.started(self.sent.get("ItemId"))
        self.nothing()

    def progress(self):
        with lock: library.played_until(self.sent.get("ItemId"), self.sent.get("PositionTicks") or 0)
        self.nothing()

ID = r"(\w+)"
ROUTES = [
    ("GET", "/System/Info/Public", Handler.about),
    ("GET", "/QuickConnect/Enabled", lambda h: h.answer(True)),
    ("CHANGE", "/QuickConnect/Initiate", lambda h: h.answer(dict(Code="482913", Secret="x"))),
    ("GET", "/QuickConnect/Connect", lambda h: h.answer(dict(Authenticated=False))),  # Nobody ever approves it
    ("CHANGE", "/Users/AuthenticateByName", Handler.sign_in),
    ("GET", "/Users/Me", Handler.me),
    ("GET", "/Items", Handler.titles),
    ("GET", "/Genres", lambda h: h.answer(dict(Items=[dict(Name=g) for g in GENRES]))),
    ("GET", "/UserItems/Resume", lambda h: h.page(library.continue_watching())),
    ("GET", "/Shows/NextUp", lambda h: h.page(library.next_up(h.query.get("seriesid") or ["s0", "s7"]))),
    ("GET", f"/Shows/{ID}/Episodes", Handler.episodes),
    ("GET", f"/Items/{ID}", lambda h, id: h.answer(library.details(id))),
    ("GET", f"/Items/{ID}/Similar", lambda h, id: h.page(library.similar(id))),
    ("GET", f"/Items/{ID}/LocalTrailers", Handler.trailers),
    ("GET", f"/Items/{ID}/SpecialFeatures", Handler.extras),
    ("GET", rf"/Items/{ID}/Images/(\w+)(?:/(\d+))?", Handler.picture),
    ("CHANGE", f"/(UserPlayedItems|UserFavoriteItems)/{ID}", Handler.set_mark),
    ("CHANGE", f"/Items/{ID}/PlaybackInfo", lambda h, id: h.answer(playback(id))),
    ("GET", f"/Videos/{ID}/stream", Handler.film),
    ("GET", f"/videos/{ID}/(converted[.\\w]+)", lambda h, id, name: h.file(films.path(name))),
    ("GET", rf"/Videos/{ID}/\w+/Subtitles/(\d+)/0/Stream\.(\w+)", Handler.subtitles),
    ("GET", rf"/Videos/{ID}/\w+/Attachments/(\d)", lambda h, id, n: h.file(films.FONTS[int(n)])),
    ("GET", f"/Videos/{ID}/Trickplay/.*", lambda h, id: h.file(films.path("sheet.jpg"))),
    ("GET", f"/MediaSegments/{ID}", Handler.intro),
    ("CHANGE", "/Sessions/Playing", Handler.start),
    ("CHANGE", "/Sessions/Playing/(?:Progress|Stopped)", Handler.progress),
    ("GET", f"/DisplayPreferences/{ID}", lambda h, id: h.answer(library.preferences.get(id, dict(CustomPrefs={})))),
    ("CHANGE", f"/DisplayPreferences/{ID}", Handler.save_preferences),
    ("CHANGE", ".*", lambda h: h.nothing()),
]

if __name__ == "__main__":
    films.make()
    print(f'Mock server on http://127.0.0.1:{options.port}. Any name, password "correct"', flush=True)
    ThreadingHTTPServer(("127.0.0.1", options.port), Handler).serve_forever()
