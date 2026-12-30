# Mock server

**Read when:** running or measuring an app without a real Jellyfin server, or adding a request to the core that the mock server has to answer.
**Covers:** starting it, signing in, what is in its library, and what it does not do.
**Code:** [`mock-server/`](../mock-server), in Python, without any packages.

It answers what the core asks a Jellyfin 12.4 server, with made-up titles that are the same every time. So a page looks the same in every run, and two measurements can be compared. Nobody's library, account or history is involved.

## Start it

```bash
python3 mock-server/server.py
```

The first start makes its films with `ffmpeg`, which has to be installed. That takes about 15 seconds and 450 MB in `target/mock-server/`. Delete that folder to have them made again.

**Only this computer can reach it.** An Android device does so through adb. Run this again after the device was disconnected:

```bash
adb reverse tcp:8099 tcp:8099
```

**With `--slow 0.5` each picture takes half a second longer.** Without it, everything loads too fast to see how a page waits for its pictures. The app stores pictures, so clear its storage first.

Then add the server `127.0.0.1:8099` in the app, and sign in with any name and the password `correct`. Use a second copy of the app for it, [as the measuring scripts do](android-tv/performance.md#measuring-smoothness), so the one in use keeps its own server.

## What is in it

| | |
| --- | --- |
| 47 movies and 14 shows of 3 seasons | Some watched, some begun, some without a logo, some with a flat one, one with a very long name. The movies "The Velvet Mirror", "The Quiet Signal" and "The Second Island", and the shows "Velvet Harbor", "Hollow Orchard" and "Golden Kingdom", have no overview, a short one and a long one |
| A film of 10 minutes | What every movie and episode plays: two sound tracks, two subtitle files, chapters and pictures for seeking. Episodes have an intro to skip |
| 6 films for subtitles, the first ones in Movies | 2 minutes each. They keep no place, so they always start at the beginning |
| `m7`, "The Distant Letters" | Cannot be played, for the page that says so |

| Film for subtitles | Shows |
| --- | --- |
| 1 Styled subtitles | ASS inside the file, with its fonts: a song, and signs that are turned, move, spin or are drawn |
| 2 Plain subtitles, 3 No subtitles | The same film with other subtitles selected, to compare with the first |
| 4 Styled subtitles, converted | The server converts it, so the subtitles and fonts are downloaded apart from the film |
| 5 Subtitles of every shape | Long lines, two at once, one at the top, italics, a colour, other alphabets, and subtitles that are pictures |
| 6 Compressed subtitles | The film of the first one, with styled, plain and picture subtitles that are [compressed](android-shared/structure.md#compressed-subtitles) |

The fonts are two that only a Mac has, and no phone or TV. Made on another computer, the styled films have no fonts of their own.

Watching something also gives it the date when it was last played, as in Jellyfin 12.4, which the core needs to know [whether a saved position still counts](core/playback.md#sending-it-later).

What the user does, such as watching, marking a favourite or choosing subtitles for a show, is forgotten when the server stops.

## What it does not do

- **It is not a test of the core.** It accepts anything, also requests a real server would refuse. The core has [its own tests](core/structure.md) with answers recorded from real servers.
- **Quick Connect shows a code** that nobody can approve.
- **Nothing is really converted.** The pieces of film 4 are ready from the start.
- **No HDR, no surround sound,** and no WebSocket.
