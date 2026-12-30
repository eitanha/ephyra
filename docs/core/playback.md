# Rust core: playback

**Read when:** changing `playback`, a platform's player, or the player screen.
**Covers:** the `PlayerBackend` interface, choosing a stream, the tracks for a whole show, intros, what happens when playback fails, reporting to the server, and where a video goes on.
**The core as a whole:** [structure.md](structure.md).

The core decides what to play and keeps the server informed; the platform's player opens a URL and reports events. Play, pause and seek go straight from the UI to the player, so the core only hears about them.

```rust
let playback = session.play(item.id, player, Config::default());   // returns playback::Session at once

playback.select(Selection::Audio(2));   // or Selection::Subtitles(None)
playback.wait_until_finished().await?;  // waits for the end, or for what went wrong
playback.stop().await?;                 // when the user leaves
```

- **`Config` holds what is optional:** where to start (by default [where the user left](#where-the-user-left)), whether it starts paused, which version of the item, and the tracks that the user chose. For one they did not choose, the core takes the default.
- **`play` returns before anything has happened,** and an error at the start comes out of `wait_until_finished()` too. If it were a call to wait for, a page that closes just as it returns would never get the session, and the film would play on without a page.
- **It first asks the [library](server-data.md#items-and-details) for the item's `Details`,** which say all three. The page that was just open has usually asked for them already, so this costs no request.
- **Closing the session without `stop()` stops it too.** `stop()` is for a caller that wants to know whether the server got the last position.

## The player

```rust
/// Implemented in Kotlin (Media3, through UniFFI) and in ephyra-player (mpv, directly in Rust).
#[cfg_attr(feature = "uniffi", uniffi::export(with_foreign))]
pub trait PlayerBackend: Send + Sync {
    fn capabilities(&self) -> Capabilities;
    fn load(&self, stream: Stream, start: Start, events: Arc<EventSender>);
    fn select(&self, tracks: Tracks);
    fn stop(&self);
}

pub struct Start {
    pub position: Duration,
    pub paused: bool,                       // otherwise it plays as soon as it can
}

pub struct Stream {
    pub url: String,
    pub headers: HashMap<String, String>,   // holds the token, so it is never logged
    pub audio: Vec<u32>,                    // the audio tracks inside, in the order of the file
    pub subtitles: Vec<Subtitles>,          // every one the player can show, inside or in a file of its own
    pub fonts: Vec<String>,                 // where the fonts of its styled subtitles are, when they are not inside
    pub tracks: Tracks,                     // the ones to start with
}

pub struct Tracks {
    pub audio: Option<u32>,
    pub subtitles: Option<u32>,             // none means off
}

pub enum Event {
    Playing,
    Paused,
    Position { position: Duration },
    Ended,
    Failed { detail: String },   // the detail is only for the log
}
```

- **Only what the core calls is in the interface.** The player's own type also has play, pause and seek, for the UI.
- **`capabilities()` is asked before each playback,** because they can change, for example when a TV is connected to a sound system.
- **`load` opens a stream,** replacing the one before, and plays it unless the user had paused. `Stream` holds everything the player needs. `select` is only for changing the tracks during playback.
- **Tracks have the server's numbers.** Players number them in their own way, so a player finds one by its place: the second in `audio` is the second audio track in the file.
- **Each `load` gets its own `EventSender`.** The player reports with `events.send(Event::Ended)`, which only queues. Each has its own queue, and the old one is gone after a new `load`, so late events of an old stream reach nobody.
- **Failures are events,** never errors from `load`: they can come an hour later.
- **Methods return at once** and may be called from any thread.
- **`Position` is sent at most once a second,** and at once after a jump, so the core always knows where to continue. Seek bars read the position from the player.
- In Kotlin these types are called `PlaybackSession`, `PlaybackStream`, `PlaybackStart`, `PlaybackConfig`, `PlaybackTracks`, `PlaybackSelection`, `PlayerEvent`, `PlayerEventSender` and `PlayerCapabilities`.

### Capabilities

```rust
pub struct Capabilities {
    pub containers: Vec<Container>,         // Matroska, Mp4, MpegTs
    pub video: Vec<VideoSupport>,           // a codec, its highest level and size, and whether it decodes 10 bits
    pub audio: Vec<AudioSupport>,           // a codec, and how many channels
    pub ranges: Vec<Range>,                 // what the screen shows: Sdr, Hdr10, Hlg, DolbyVision
    pub subtitles: Vec<SubtitleFormat>,
}
```

- **Only facts about the device.** What Jellyfin calls them, and what follows from them, is in `integrations/jellyfin/playback/profile.rs`: a screen with HDR10 also shows Dolby Vision that has an HDR10 layer.
- **Lists are in the order the player prefers.** When the server has to convert, it converts to the first.

## Choosing a stream

The core sends the server a device profile, built from the player's capabilities, with a PlaybackInfo request. There are two ways to play:

| Way | What the player opens |
| --- | --- |
| Direct play | The original file. Always used when the server says the device can play it |
| Transcoding | A link the server gives, to a version it converts during playback. The server decides how much to convert: often only the sound, with the video copied |

- **Every request names the version and the audio track.** Otherwise Jellyfin 12.4 can offer direct play for a file whose sound the device cannot play. Both are known from the item's `Details`.
- **Tracks** start as the ones the user [chose for the whole show](#tracks-for-a-whole-show). Without a choice, or when an episode has nothing that fits it, they are the ones the server marked as default, from the user's account preferences.
- **Selecting other subtitles** switches inside the stream, if it has them. **Selecting other audio** asks the server again, since only it knows whether the device can play that track directly. If it can, the player switches inside the file. In every other case the core loads a new stream at the same position, and a paused film stays paused.
- **The film goes on while the server is asked,** and its events are still heard. So a new stream starts where the film is by then, not where it was when the user chose.
- **A `Selection` changes one thing,** the audio or the subtitles, and the core adds it to what was chosen last. So choosing a second thing while the first still waits keeps both.
- **When a selection fails,** such as without a connection, what played goes on. The player says which tracks it plays, so the menu never shows one that is not on.
- **A converted stream is HLS, with the whole length of the video,** so jumping works as in a file. When the core leaves one for another, it tells the server to stop converting the old one.
- **Subtitles of a converted stream** come as text files. The server draws pictures, such as those of a Blu-ray, into the video.
- **Styled subtitles (ASS) are never converted,** since any other format would lose their look. They often use fonts that are attached to the video file. A converted stream has none of its attachments, so `fonts` says where the server has them. In the original file the player finds them by itself, and `fonts` is empty.
- **No limit on the bitrate** until the app has a quality setting.
- **The token goes in a header,** [never in the URL](logging.md#secrets). The links the server gives contain it, so the core removes it from them.

## Tracks for a whole show

What the user picks in a menu, on a Details page or in the player, holds for every episode of the show until they pick something else. "Off" is a choice as well. A movie has none of this.

Each episode is compared with the choice for the show, and not with the episode before it:

1. **The same language and the same forced setting.** Both have to match. Subtitles whose title says that they are forced, or only for signs or songs, such as "Signs & Songs", count as forced, also when the file does not mark them. Otherwise they could be taken in place of the full dialogue, only because their format fits. A commentary, which its title says, is only taken when the choice is one too, for the same reason.
2. **The same title,** when several are left. A choice without a title skips this step.
3. **The same format,** when there are still several. This tells an ASS and an SRT track in the same language apart.
4. **When nothing passes the first step,** the server's default for that episode.

- **A title or format that differs never rules a track out.** It only decides between several.
- **Of those that fit equally well,** a choice without a title takes one without a title. Then what else the menu shows decides: the kind of format (such as DTS-HD), the channels, and whether subtitles are in a file of their own. Then the server's default comes first, and then the first in the file. So the episode in which the user chose finds the same track again, unless the file has two that differ in none of this.
- **Audio follows the same steps,** without "forced" and without "Off".
- **Languages are compared as the server says them.** Two names for one language count as different.
- **Only the user changes the choice.** What an episode falls back to is never saved.
- **The number of a track is not saved,** since it can be another track in the next file. A `TrackDescription` has what finds it again.
- **The choice becomes the defaults of a `Version`.** `WithTrackChoices` does this, so the player, the Details page and the next episode all get it from `default_audio` and `default_subtitles`.

For example, the choice is English ASS:

| The episode has | It plays |
| --- | --- |
| English ASS and English SRT | English ASS |
| Only English SRT | English SRT. The choice stays English ASS |
| English ASS again, in the episode after that | English ASS |
| English SRT with the full dialogue, and English ASS called "Signs & Songs" | English SRT |
| Nothing in English | The server's default. The choice stays English ASS |

**It is saved in the user's Jellyfin account,** so every device with Ephyra knows it:

- **Two settings of the account decide whether choices are remembered:** `RememberSubtitleSelections` and `RememberAudioSelections`. They are on unless the user turned them off. When one is off, that choice is neither saved nor used.
- **Jellyfin 12.4 has no place of its own for this.** It only remembers tracks per episode. So the choice is in `CustomPrefs` of `/DisplayPreferences/{id}`, with the id of the show and the client name `Ephyra`. Other Jellyfin apps do not use it. That the server keeps it, also after a restart, was tried on 12.4.0.
- **A save replaces everything there,** so the core reads it first, changes one value, and sends all of it back. Saves go one after the other, in the order the user chose. Otherwise one of two at once could be lost, or the older one could stay.
- **The next episode has a choice at once, also while it is still being saved.** `SavedTracks` knows it until then, and it counts before what the server says. After that the server's answer counts again, so a later choice on another device does too. The stored `Details` are [out of date](caching.md) from the moment the user chose.
- **A choice that could not be saved is forgotten,** and the stored `Details` are out of date again. It still holds for what plays now. They are also out of date again after a save that took longer than an episode waits.
- **An episode starts also when the choices cannot be read,** with the server's default. It waits 3 seconds at most (provisional) for them. Also for a choice that is still being saved, since the same answer says whether the account remembers any. Its stored `Details` then have the server's default until they are out of date.
- **It costs two small requests** for each episode's `Details`, sent together, after the one for the episode. A movie asks for nothing more.

## Intros

```rust
let intro = session.intro(version_id).await?;    // Option<Intro>: where it starts and ends
```

- **A question of its own,** because it takes a request of its own and only the player needs it. It has an interface of its own too, `IntroFinder`. Nothing is stored, since the player needs the server anyway.
- **None when the server has not marked it.** Each file has its own, since another cut can have another intro.
- **Jellyfin marks no intros by itself.** A plugin does, such as Chapter Segments Provider or Intro Skipper. `jellyfin::IntroFinder` asks with `GET /MediaSegments/{version_id}` and `includeSegmentTypes=Intro`. Servers older than 10.10 do not know the address, and answer with `NotFound`.

## When playback fails

When a stream fails, or ends well before the item's length, the core looks at whether it played at all:

- **It played:** the device can play it, so the core loads the same `Method` again from that position.
- **It never got going:** the core tries the next `Method`. When none is left, the error is `Unplayable`.

`Method` is how the video is played, in the order they are tried: `Direct`, `Transcoded`, then `FullyTranscoded` (video and audio both converted, nothing copied).

- **"Played"** means it moved more than 10 seconds (provisional) from where it started.
- **Each attempt asks the server for a stream again,** on an [address](servers.md#servers-and-addresses) that answers. If none does, the error is `Unreachable`.
- **If the server cannot be asked again,** that is the error: `Unreachable`, not `Unplayable`.
- **Ending too early** is how mpv reports a lost connection, so it is handled like a failure. But a stream that ends without having played is at its real end, because the listed length can be wrong.
- **Full transcoding comes last** because it is heavy for the server. It is needed when the device wrongly claims to support the video: normal transcoding would copy that video, and fail again.

**So far only the first step is written:** after a failure the core asks the server for a stream again, but only to know whether it still answers. It does not load that stream. The user can press "Try again", which starts at the same position.

## Reporting to the server

The core reports the start, the progress and the stop, so the user can resume on any device.

- **One report at a time, always the latest.** Progress is reported every 10 seconds (provisional), and at once on pause and resume. A position that is newer replaces one still waiting to be sent.
- **Nothing is reported after the stop.** A progress report that arrives after it moves the resume point back.
- **The stop is always reported:** it is a [command](calls.md#calls-that-stop), sent also when the page closes without calling `stop()`, and [sent again](#where-the-user-left) until it arrives. It also ends the server's transcoding.
- **If the app is killed** while the server answers, the last progress report is the resume point.

## Where the user left

Play goes on where the user left the video on this device, also when the server has not heard of it yet. So the core saves the stop on the device **before** it sends it, and deletes it once the server has it.

- **Play and the pages use the saved position** while there is one, also in the first 5% and the last 10% of a video, where Jellyfin keeps none. Jellyfin's rule applies once it has the stop. Only in the last 10 seconds the video starts from the beginning.
- **Play can be pressed before the last playback has closed,** since the player's page goes away slowly. For the same item it first waits for that stop to be saved, for 1 second at most (provisional).
- **The [cache](caching.md) never holds a saved position.** `WithSavedStops` is in front of it, and lays the saved positions over what it says. No item is added to a list, and the order stays.
- **Over stored answers a position also stays after it is deleted,** in memory, until the server has answered about that item once. The answers from before do not have it, and a page shows those first. Otherwise it would go back to the old position for a moment, just when the stop arrives. After that answer, another list that was stored earlier can still show the old position until its own answer comes, as any stored answer does.
- **Saving a stop, and deleting it, makes every stored answer out of date,** so the open page asks again after both, also when its [last answer was an error](caching.md#live-changes).
- **During playback a position is only saved when a progress report fails,** and only when it has changed. So a normal film writes nothing to the disk, and an app that is killed without a server loses little.
- **What is in memory counts.** The store, a table in `ephyra.db`, is read once and is for the next start of the app. One that fails loses nothing before that.

### Sending it later

The first attempt is made at once. Four more follow after 1, 5, 20 and 60 seconds. Beside those, a page that gets an answer has all saved stops sent, also after a restart, but at most once a minute (all provisional). Nothing runs in the background, so when nobody opens a page, the server hears of it the next time somebody does.

**A saved position never undoes what was watched elsewhere.** Every attempt after the first asks the server for the item, and so does the first when it is made more than 10 seconds after the user left, since a TV can sleep in between:

| The server says | Then |
| --- | --- |
| It was last played after the user left it here, **and** it is at a position that this device does not know | It was watched elsewhere, or the stop has arrived already: delete it, send nothing |
| It has no date, although it had one: from before the playback, or because the server had heard that the playback started, **and** it is at a position that this device does not know | It was set to unwatched elsewhere: delete it, send nothing |
| Anything else | Send it, then delete it |
| The item is in no list and has no page | Delete it |
| Any other error, also `NotFound` for the list, which a proxy can answer while the server is off | Keep it |

Play and the pages follow the first row too: then they use the server's position. The second row is only for `CheckedStopSender`, which asks the server itself: a stored answer can be from before the item had a date. So after that mark the pages are right once the stop is deleted.

- **The date alone is not enough.** When a device goes silent for more than 5 minutes, Jellyfin ends the playback itself, and from 12.2 on it sets a new date with that. The item is then still at a position that this device knows: the one from before the playback, or one that it reported since, also when that report seemed to fail. 0 never counts as known, since something that was watched to the end is there too.
- **That the server is at the position of the stop does not mean that it has arrived.** The progress report of a pause brings it there too.
- **Dates are by the clock of the server,** also when the user left. A TV can be hours off. `Clock` tells the server's time, which each answer says in its `Date` header.
- **One stop at a time, and never while the item plays again.** The first progress report of the new playback that arrives deletes the older stop, and leaving again replaces it. An attempt that had to wait first looks whether its stop is still saved.
- **A [mark](server-data.md#user-changes) as watched or unwatched deletes the saved stop,** and for a series or season those of its episodes. It can be pressed before the player has closed, so it first waits for that stop to be saved, for 1 second at most, as Play does. Then it waits for a stop that is on its way, and holds the others back until the server has the mark. So none arrives after it, unless the player takes longer to close.
- **Signing out deletes them,** with the account.

Known limits:

- Jellyfin takes the moment when a stop arrives as its date. So an item whose stop arrives late moves to the front of Continue watching.
- A mark as watched in an app that sends no date with it leaves the old one. The server's answer then looks the same as after a playback that it ended itself near the end, so the position that waits here comes back. Ephyra and Jellyfin's web app send the date. From 12.2 on the mark wins anyway once Jellyfin has ended the silent playback, which gave the item a new date.
- An item that is set to unwatched elsewhere looks like one that was never played, when it had no date before and the server has not heard that the playback here started. The position comes back then too.
- What is marked or watched elsewhere while Jellyfin still counts on the silent playback, about the first 5 to 10 minutes, is undone by Jellyfin itself: it ends that playback, and puts its position back.
- A film that was first started just before the server went away is not in Continue watching until its stop has arrived.
- A film that was reported past 90%, and then moved back without the server, is watched for Jellyfin, with a new date. Its saved position is deleted.

## Components

| Component | Its one job |
| --- | --- |
| `Starter` | Starts a playback: works out what to play, from where, and with which tracks |
| `Session` | Coordinates one playback. Takes calls and events one at a time, a stop first |
| `Streams` | Asks the server for a stream, and lets go of one. Implemented by `jellyfin::Streams` |
| `Reporter` | Decides when to report, and in what order, and saves the stop |
| `Reports` | Sends one report. Implemented by `jellyfin::Reports` |
| `SavedStops` | Keeps where the user left each video, until the server has it. The one place that knows when a stop is sent, in what order, and what the stored answers do not have yet |
| `StopStore` | Keeps them on the device. Implemented by `SqliteStopStore` |
| `StopSender` | Brings one stop to the server, and knows nothing of order. Implemented by `CheckedStopSender`, which first asks whether it still counts |
| `WithSavedStops` | Is the library with the saved stops in it: lays them over the answers, and has them sent when one came. A decorator around `library::Cached` |
| `WithForgottenStops` | Lets a mark as watched or unwatched delete the saved stops, and none arrive after it. A decorator around `library::MarkStore` |
| `PlayingItems` | Knows which items play now, and waits until one no longer does |
| `Clock` | Tells the time by the clock of the server. Implemented by `jellyfin::Clock` |
| `SavedTracks` | Remembers the tracks that the user chose in an episode, for the whole show. The one place that knows the order of saves, and what is not saved yet |
| `TrackChoiceStore` | Keeps those choices, and knows nothing of order. Implemented by `jellyfin::TrackChoiceStore` |
| `TrackDescription` | Finds a chosen track again in another file, by the rules above |
| `WithTrackChoices` | Makes what `SavedTracks` has the defaults of the show's episodes |
| `IntroFinder` | Finds where the intro of a file is. Implemented by `jellyfin::IntroFinder` |

## Playback info overlay

A plain text overlay the user can open during playback.

| Shows | Known by |
| --- | --- |
| Direct play or transcoding, with the server's reasons for transcoding | Core |
| Decoder in use, dropped frames | Player |

## Planned for later

- **Transcoding warning:** a pop-up, which the user can turn on or off, that says when the server is transcoding a video and why. The core already knows both, for the [overlay](#playback-info-overlay). To decide then: whether it only informs, or asks before playback starts. Asking means `play` must report its choice of stream before loading it.

## Decisions

| Decision | Buys | Costs |
| --- | --- | --- |
| Direct play first, transcoding when the server or the player says no | Original quality and almost no server work; most playback failures recover by themselves | A file the player wrongly accepts takes a failed attempt before it plays |
| After a failure, the core only asks whether the stream played at all | No list of each player's errors, and nothing to remember between attempts | A connection lost just as a video opens can start transcoding for nothing; a missing file and an unsupported format show the same message |
| `PlayerBackend` holds only what the core calls | Pause and seek react at once; a small interface to implement twice | Remote control from another device would need its own interface |
| The stop is saved on the device before it is sent | Play is right at once, also with a slow server, and no position is lost when the server or the app goes away | A write and a delete for each video that is left; the open page asks twice; a rule for what was watched elsewhere |
| The tracks for a show kept in the user's Jellyfin account, and turned into the defaults of each episode | Every device knows them, and no page or player needs a rule of its own | Two more requests for each episode; other Jellyfin apps do not know the choice |
| Playback preferences from the user's Jellyfin account | The server picks default tracks; same behaviour on every device and in Jellyfin's own clients; no local copy to sync | No per-device preferences (a local override can be added later) |
