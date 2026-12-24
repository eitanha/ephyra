# Rust core: playback

**Read when:** changing `playback`, a platform's player, or the player screen.
**Covers:** the `PlayerBackend` interface, choosing a stream, what happens when playback fails, and reporting to the server.
**The core as a whole:** [structure.md](structure.md).

The core decides what to play and keeps the server informed; the platform's player opens a URL and reports events. Play, pause and seek go straight from the UI to the player, so the core only hears about them.

```rust
let playback = session.play(item.id, player, Config::default()).await?;   // returns playback::Session

playback.select(tracks);          // other audio or subtitles
playback.stop().await?;           // when the user leaves
playback.finished().await?;       // waits for the end, or the error
```

`Config` holds what is optional: where to start (the resume point by default), which version of the item, and which tracks.

## The player

```rust
/// Implemented in Kotlin (Media3, through UniFFI) and in ephyra-player (mpv, directly in Rust).
#[cfg_attr(feature = "uniffi", uniffi::export(with_foreign))]
pub trait PlayerBackend: Send + Sync {
    fn capabilities(&self) -> Capabilities;
    fn load(&self, stream: Stream, start_ms: u64, events: Arc<EventSender>);
    fn select(&self, tracks: Tracks);
    fn stop(&self);
}

pub enum Event {
    Playing,
    Paused,
    Position { ms: u64 },
    Ended,
    Failed { detail: String },   // the detail is only for the log
}
```

- **Only what the core calls is in the interface.** The player's own type also has play, pause and seek, for the UI.
- **`capabilities()` is asked before each playback,** because they can change, for example when a TV is connected to a sound system.
- **`load` opens a stream and starts playing,** replacing the one before. `Stream` holds everything the player needs: the URL, its headers, and the audio and subtitles to start with. `select` is only for changing them during playback.
- **Each `load` gets its own `EventSender`.** The player reports with `events.send(Event::Ended)`, which only queues. A late event from an old stream is recognised and ignored.
- **Failures are events,** never errors from `load`: they can come an hour later.
- **Methods return at once** and may be called from any thread.
- **`Position` is sent at most once a second,** and at once after a jump, so the core always knows where to continue. Seek bars read the position from the player.
- In Kotlin these types are called `PlaybackSession`, `PlaybackStream`, `PlaybackConfig`, `PlaybackTracks`, `PlayerEvent`, `PlayerEventSender` and `PlayerCapabilities`.

## Choosing a stream

The core sends the server a device profile, built from the player's capabilities, with a PlaybackInfo request. There are two ways to play:

| Way | What the player opens |
| --- | --- |
| Direct play | The original file. Always used when the server says the device can play it |
| Transcoding | A link the server gives, to a version it converts during playback. The server decides how much to convert: often only the sound, with the video copied |

- **Every request names the version and the audio track.** Otherwise Jellyfin 12.4 can offer direct play for a file whose sound the device cannot play. If the default audio track is not known yet, the core asks once to learn it and again to name it.
- **Tracks** start as the ones the server marked as default, from the user's account preferences. Selecting another one switches inside the current stream when possible, otherwise the core loads a new stream at the same position.
- **The token goes in a header,** [never in the URL](logging.md#secrets). The links the server gives contain it, so the core removes it from them.

## When playback fails

When a stream fails, or ends well before the item's length, the core looks at whether it played at all:

- **It played:** the device can play it, so the core loads the same `Method` again from that position.
- **It never got going:** the core tries the next `Method`. When none is left, the error is `Unplayable`.

`Method` is how the video is played, in the order they are tried: `Direct`, `Transcoded`, then `FullyTranscoded` (video and audio both converted, nothing copied).

- **"Played"** means it moved more than 10 seconds (provisional) from where it started.
- **Each attempt asks the server for a stream again,** on an [address](servers.md#servers-and-addresses) that answers. If none does, the error is `Unreachable`.
- **Ending too early** is how mpv reports a lost connection, so it is handled like a failure. But a stream that ends without having played is at its real end, because the listed length can be wrong.
- **Full transcoding comes last** because it is heavy for the server. It is needed when the device wrongly claims to support the video: normal transcoding would copy that video, and fail again.

## Reporting to the server

The core reports the start, the progress and the stop, so the user can resume on any device.

- **One report at a time, always the latest.** Progress is reported every 10 seconds (provisional), and at once on pause and resume. A position that is newer replaces one still waiting to be sent.
- **Nothing is reported after the stop.** A progress report that arrives after it moves the resume point back.
- **The stop is always reported:** it is a [command](calls.md#calls-that-stop), sent also when the page closes without calling `stop()`, and [retried](errors.md#retries). It also ends the server's transcoding.
- **If the app is killed,** the last progress report is the resume point.

## Components

| Component | Its one job |
| --- | --- |
| `Session` | Coordinates one playback. Takes calls and events one at a time, a stop first |
| `Streams` | Asks the server for a stream |
| `Reporter` | Decides when to report, and in what order |
| `Reports` | Sends one report |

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
| Playback preferences from the user's Jellyfin account | The server picks default tracks; same behaviour on every device and in Jellyfin's own clients; no local copy to sync | No per-device preferences (a local override can be added later) |
