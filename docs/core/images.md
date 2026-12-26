# Rust core: image URLs

**Read when:** changing `image`, or loading pictures on a platform.
**Covers:** what an `Image` is, when and how its URL is built, and the previews of a video.
**The core as a whole:** [structure.md](structure.md).

The core builds image URLs; the platforms download, cache and draw them. Image bytes never pass through the core.

```rust
client.images().url(item.poster, width).await?     // works signed out
```

```rust
pub struct Image {
    pub server_id: String,
    pub id: String,         // only the integration that made it knows what it means
}
```

- **Items and accounts carry an `Image`, not a URL.** Its id changes when the picture does. It never holds the server's address, which can [change](servers.md#servers-and-addresses), and not the size or the format either.
- **What a picture is for is said by the field it is in,** such as `item.poster`. The `Image` does not say it, since only the integration needs to know what kinds of picture its server has.
- **It works without a session,** because the `Image` says which server it is on. The user selection screen shows pictures the same way as every other page. Only the integration fills in the server, so pages never deal with it.
- **`client.images()` is a small object,** `client::Images`, that passes each call on to the [`image::Finder`](structure.md#interfaces).
- **The platform caches by `Image` and width.** Pictures of two servers never mix, a changed picture gets a new entry, and moving to another address keeps every picture already downloaded.
- **The URL is built only for a picture that is not cached yet,** off the UI thread, with the address in use at that moment. If there is none yet, the call waits until one is found.
- **Requested at drawn size.** Each URL asks Jellyfin's image API for the exact pixel size and format the UI draws (for example `maxWidth=300&format=webp`), so the server resizes and the app downloads small files. It needs no token. Only a user's picture comes in its own size, since Jellyfin 12 cannot resize those.

### Jellyfin's pictures

`integrations/jellyfin/images.rs` has everything about them. `jellyfin::Image` has the fields that Jellyfin needs, and turns into an `image::Image`:

| `ImageKind` | The id of the `Image` |
| --- | --- |
| `Poster` | `Items/{owner_id}/Images/Primary?tag={tag}` |
| `Backdrop` | `Items/{owner_id}/Images/Backdrop?tag={tag}` |
| `Logo` | `Items/{owner_id}/Images/Logo?tag={tag}` |
| `Chapter { index }` | `Items/{owner_id}/Images/Chapter/{index}?tag={tag}` |
| `User` | `UserImage?userId={owner_id}&tag={tag}` |

- **The tag** is Jellyfin's fingerprint of the picture.
- **The id is never read back.** `jellyfin::ImageFinder` puts the server's address before it, and the format and width after it.
- **Only `jellyfin::Image` makes an id, and it stays as it is.** Another one for the same picture would download every stored picture again. A test holds each of them.

## Previews

Small pictures of a video, one every few seconds, that show where the user seeks to. Jellyfin calls them trickplay images. It makes them only when its owner turned that on for the library, so often there are none.

```rust
let previews = &details.versions[0].previews;                       // the narrowest first, empty when there are none
let sheet = session.preview_sheet(previews[0].clone(), 2).await?;   // where to download the third sheet
```

```rust
pub struct Previews {
    pub server_id: String,
    pub version_id: String,
    pub width: u32,             // of one picture
    pub height: u32,
    pub columns: u32,           // how many are next to each other on a sheet
    pub rows: u32,
    pub count: u32,             // of the whole video
    pub interval: Duration,
}
```

- **They come in sheets,** often of 10 × 10, so one download shows many minutes. The platform cuts the picture out.
- **They need the user's token,** unlike other pictures. So only a session can say where a sheet is, and `PreviewSheet` holds a URL and the headers to send, [never the token in the URL](logging.md#secrets).
- **They have an interface of their own,** `image::SheetFinder`, since `image::Finder` works without a user. `jellyfin::SheetFinder` implements it.
- **The platform caches a sheet as it does other pictures:** by everything that says which one it is, not by its URL.

## Decisions

| Decision | Buys | Costs |
| --- | --- | --- |
| An `Image` is a server and an id that only the integration understands | The features and the apps know nothing about the kinds of picture a server has; the key of a stored picture is the `Image` as it is | The compiler cannot check an id |
| Items and accounts carry an `Image` with its server's id, not a URL | Changing address keeps every cached picture, and stored answers keep working; pictures show before sign-in, and each platform sets up image loading once | One call to the core per picture downloaded; every `Image` repeats the server's id |
