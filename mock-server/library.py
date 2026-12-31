"""The made-up movies, shows and episodes, always the same ones, and what the person has watched since the server started"""
import random, time

SECOND = 10_000_000  # Jellyfin counts in ticks
FILM, SHORT = 600 * SECOND, 120 * SECOND

GENRES = ["Action", "Comedy", "Crime", "Drama", "Mystery", "Sci-Fi", "Thriller"]
FIRST = "Silent Paper Northern Golden Last Hidden Broken Distant Winter Electric Velvet Quiet Second Crimson Hollow".split()
LAST = "Harbor Garden Signal Orchard Letters River Kingdom Winter Machine Island Mirror Highway Station Summer Voyage".split()
STORY = ("After a letter arrives that should have been lost thirty years ago, a lighthouse keeper leaves the island and follows its trail "
         "through a town that would rather forget. What was hidden in the harbor changes everyone who helps to look.")
LONG_STORY = " ".join([STORY] * 3)

VIDEO = dict(Type="Video", Index=0, Codec="h264", Profile="High", Width=1920, Height=1080, VideoRangeType="SDR", BitDepth=8, RealFrameRate=24.0, BitRate=8_000_000, AspectRatio="16:9")

def audio(index, language):
    return dict(Type="Audio", Index=index, Codec="aac", Language=language, Channels=2, Profile="LC")

def subtitle(index, codec, language="eng", title=None, **more):
    return dict(Type="Subtitle", Index=index, Codec=codec, Language=language, **(dict(Title=title) if title else {}), **more)

USUAL = [VIDEO, audio(1, "eng"), audio(2, "spa"), subtitle(3, "subrip", IsExternal=True), subtitle(4, "subrip", "nld", IsExternal=True)]
STYLED = [VIDEO, audio(1, "jpn"), subtitle(2, "ass", title="Styled"), subtitle(3, "subrip", title="Plain")]
SHAPES = [dict(VIDEO, Height=800, AspectRatio="12:5"), audio(1, "eng"), subtitle(2, "subrip", title="Text"), subtitle(3, "pgssub", title="Pictures")]
COMPRESSED = [*STYLED, subtitle(4, "pgssub", title="Pictures")]

# Their names start with a digit, so they are the first ones in Movies. measure/play.py counts on their order
SUBTITLE_FILMS = [
    dict(Id="t1", Name="1 Styled subtitles", file="styled.mkv", streams=STYLED, subtitles=2),
    dict(Id="t2", Name="2 Plain subtitles", file="styled.mkv", streams=STYLED, subtitles=3),
    dict(Id="t3", Name="3 No subtitles", file="styled.mkv", streams=STYLED, subtitles=-1),
    dict(Id="t4", Name="4 Styled subtitles, converted", file=None, streams=STYLED, subtitles=2),
    dict(Id="t5", Name="5 Subtitles of every shape", file="shapes.mkv", streams=SHAPES, subtitles=2),
    dict(Id="t6", Name="6 Compressed subtitles", file="compressed.mkv", streams=COMPRESSED, subtitles=2),
]
NOT_PLAYABLE = "m7"

class Library:
    def __init__(self):
        self.items, self.random = {}, random.Random(4)
        self.preferences = {}  # What the app saved for each show, such as the chosen subtitles
        for film in SUBTITLE_FILMS:
            self.add(Type="Movie", ProductionYear=2026, Genres=["Drama", "Mystery"], RunTimeTicks=SHORT, Overview=STORY, BackdropImageTags=["b"], **film)
        for n in range(47): self.add_movie(n)
        for n in range(14): self.add_show(n)
        for id, part in [("m2", .4), ("s1a2e4", .3), ("s4a2e4", .72), ("m9", .1)]:
            self.items[id]["UserData"]["PlaybackPositionTicks"] = int(FILM * part)
            self.items[id]["watched_at"] = time.time() - ord(id[1])
        for id, story in [("m10", None), ("m11", "A short story."), ("m12", LONG_STORY), ("s10", None), ("s11", "A short story."), ("s12", LONG_STORY)]:
            self.items[id]["Overview"] = story
        self.count_unwatched()

    def add(self, Id, **more):
        self.items[Id] = dict(Id=Id, ImageTags={"Primary": "p"}, UserData=dict(Played=False, IsFavorite=False, PlaybackPositionTicks=0),
                              **{**dict(file="film.mp4", streams=USUAL, subtitles=-1), **more})
        return self.items[Id]

    def add_movie(self, n):
        name = f"The {FIRST[n % 15]} {LAST[(n * 7 + n // 15) % 15]}" + (" and the Very Long Name of the Second Voyage" if n == 5 else "")
        movie = self.add(f"m{n}", Type="Movie", Name=name, ProductionYear=1984 + (n * 11) % 42, Genres=self.random.sample(GENRES, 2),
                         OfficialRating=self.random.choice(["PG", "PG-13", "R", "TV-MA"]), RunTimeTicks=FILM, Overview=STORY, BackdropImageTags=["b"])
        if n % 3 == 0: movie["ImageTags"]["Logo"] = "l"
        if n % 5 == 1: movie["UserData"]["Played"] = True

    def add_show(self, n):
        id, name = f"s{n}", f"{FIRST[(n * 4) % 15]} {LAST[(n * 3) % 15]}"
        ended = dict(EndDate=f"{2006 + n}-05-01T00:00:00Z", Status="Ended") if n % 2 else dict(Status="Continuing")
        show = self.add(id, Type="Series", Name=name, ProductionYear=2001 + n, Genres=self.random.sample(GENRES, 2), OfficialRating="TV-14", ChildCount=3, RecursiveItemCount=24, Overview=STORY, BackdropImageTags=["b"], **ended)
        logo = dict(ParentLogoItemId=id, ParentLogoImageTag="l") if n % 2 == 0 else {}
        if logo: show["ImageTags"]["Logo"] = "l"
        for season in range(1, 4):
            self.add(f"{id}a{season}", Type="Season", Name=f"Season {season}", IndexNumber=season, SeriesId=id, SeriesName=name)
            for number in range(1, 9):
                episode = self.add(f"{id}a{season}e{number}", Type="Episode", Name=f"{LAST[(season * number + n) % 15]} by Night", IndexNumber=number, ParentIndexNumber=season,
                                   SeriesId=id, SeasonId=f"{id}a{season}", SeriesName=name, SeriesPrimaryImageTag="p", ParentBackdropItemId=id, ParentBackdropImageTags=["b"],
                                   RunTimeTicks=FILM, Overview=STORY, ProductionYear=2000 + n + season, **logo)
                episode["UserData"]["Played"] = season == 1 or (season == 2 and number < 4)

    def of_type(self, *types):
        return [item for item in self.items.values() if item["Type"] in types]

    def episodes(self, id):
        return [e for e in self.of_type("Episode") if id in (e["SeriesId"], e["SeasonId"])]

    def count_unwatched(self):
        for item in self.of_type("Series", "Season"):
            left = sum(not e["UserData"]["Played"] for e in self.episodes(item["Id"]))
            item["UserData"].update(UnplayedItemCount=left, Played=left == 0)

    def set_watched(self, id, watched, is_dated=False):
        for item in self.episodes(id) or [self.items[id]]:
            item["UserData"].update(Played=watched, PlaybackPositionTicks=0)
            if not watched: item["UserData"].pop("LastPlayedDate", None)
            elif is_dated or "LastPlayedDate" not in item["UserData"]: self.set_date(item)
        self.count_unwatched()

    def set_date(self, item):
        item["UserData"]["LastPlayedDate"] = time.strftime("%Y-%m-%dT%H:%M:%S.0000000Z", time.gmtime())

    def started(self, id):
        item = self.items.get(id)
        if item and not item["UserData"]["Played"]: self.set_date(item)

    def played_until(self, id, ticks):
        """The subtitle films keep no place, so each time they start in the same way"""
        item = self.items.get(id)
        if not item or item["RunTimeTicks"] == SHORT: return
        item["watched_at"] = time.time()
        if ticks > FILM * .9: self.set_watched(id, True)
        elif ticks > FILM * .02: item["UserData"]["PlaybackPositionTicks"] = ticks
        else: return
        self.set_date(item)

    def find(self, types, ids="", genre="", parent="", text="", watched="", sort=""):
        found = self.of_type(*types)
        if ids: found = [self.items[i] for i in ids.split(",") if i in self.items]
        if genre: found = [i for i in found if genre in i.get("Genres", [])]
        if parent: found = [i for i in found if parent in (i.get("SeriesId"), i.get("SeasonId"))]
        if text: found = [i for i in found if text.lower() in i["Name"].lower()]
        if watched: found = [i for i in found if i["UserData"]["Played"] == (watched == "true")]
        if sort.startswith("SortName"): return sorted(found, key=lambda i: (i.get("ParentIndexNumber", 0), i.get("IndexNumber", 0), i["Name"]))
        if sort.startswith("ProductionYear"): return sorted(found, key=lambda i: -i.get("ProductionYear", 0))
        if sort == "DatePlayed": return sorted((i for i in found if i.get("watched_at")), key=lambda i: -i["watched_at"])
        return found[::-1]  # The newest first

    def continue_watching(self):
        begun = [i for i in self.of_type("Movie", "Episode") if i["UserData"]["PlaybackPositionTicks"]]
        return sorted(begun, key=lambda i: -i.get("watched_at", 0))

    def next_up(self, shows):
        unwatched = [[e for e in self.episodes(show) if not e["UserData"]["Played"]] for show in shows]
        return [episodes[0] for episodes in unwatched if episodes]

    def similar(self, id):
        to = self.items[id]
        return [i for i in self.of_type(to["Type"]) if i is not to and set(i.get("Genres", [])) & set(to.get("Genres", []))][:12]

    def details(self, id):
        item = self.items[id]
        cast = [("Anna Verhoeven", "The Keeper", "Actor"), ("Tomas Lindqvist", "Harbor Master", "Actor"), ("Mei Tanaka", "Doctor Ito", "Actor"),
                ("Samuel Okafor", "The Stranger", "Actor"), ("Clara Jensen", "", "Director"), ("Paulo Reis", "", "Writer")]
        more = dict(CommunityRating=8.3, CriticRating=91, PremiereDate="2013-08-11T00:00:00Z", DateCreated="2024-02-03T00:00:00Z", Studios=[dict(Name="Harbor Pictures")], Tags=["island", "letters"],
                    People=[dict(Id=f"p{n}", Name=name, Role=role, Type=type, PrimaryImageTag="p" if n % 3 else None) for n, (name, role, type) in enumerate(cast)])
        if item["Type"] == "Movie": more.update(LocalTrailerCount=1, SpecialFeatureCount=2)
        if item["Type"] in ("Movie", "Episode"): more.update(self.media(item))
        return {**more, **item}

    def media(self, item):
        chosen = dict(DefaultAudioStreamIndex=1, **(dict(DefaultSubtitleStreamIndex=item["subtitles"]) if item["subtitles"] >= 0 else {}))
        length = item["RunTimeTicks"]
        chapters = ["Opening", "The Letter", "Low Tide", "The Harbor", "What Was Hidden", "Credits"]
        media = dict(MediaSources=[dict(Id=item["Id"], Name="1080p", Container="mkv", Size=2_400_000_000, Bitrate=8_000_000, MediaStreams=item["streams"], **chosen)],
                     Chapters=[dict(Name=name, StartPositionTicks=n * length // 6, ImageTag="c") for n, name in enumerate(chapters)])
        if length == FILM: media["Trickplay"] = {item["Id"]: {"320": dict(Width=320, Height=180, TileWidth=10, TileHeight=6, ThumbnailCount=60, Interval=10000)}}
        return media
