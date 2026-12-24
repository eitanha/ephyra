# Rust core: image URLs

**Read when:** changing `image`, or loading pictures on a platform.
**Covers:** what an `Image` is, and when and how its URL is built.
**The core as a whole:** [structure.md](structure.md).

The core builds image URLs; the platforms download, cache and draw them. Image bytes never pass through the core.

```rust
client.images().url(&account.picture, width).await?     // works signed out
session.images().url(&item.poster, width).await?        // the same, from a session
```

```rust
pub struct Image {
    pub server: String,
    pub of: String,     // the id of the item or the user
    pub kind: Kind,     // Poster, Backdrop, Logo, Chapter or User. In Kotlin: ImageKind
    pub tag: String,
}
```

- **Items and accounts carry an `Image`, not a URL.** Its tag is a fingerprint that changes when the picture changes. It never holds the server's address, which can [change](servers.md#servers-and-addresses).
- **Two ways to the same `Images`.** `client.images()` and `session.images()` return the same type and make the same URLs, so code that holds only one of the two can use it.
- **It works without a session,** because the `Image` says which server it is on. The user selection screen shows pictures the same way as every other page. Only `jellyfin` fills in the server, so pages never deal with it.
- **The platform caches by `Image` and width.** Pictures of two servers never mix, a changed picture gets a new entry, and moving to another address keeps every picture already downloaded.
- **The URL is built only for a picture that is not cached yet,** off the UI thread, with the address in use at that moment. If there is none yet, the call waits until one is found.
- **Requested at drawn size.** Each URL asks Jellyfin's image API for the exact pixel size and format the UI draws (for example `maxWidth=300&format=webp`), so the server resizes and the app downloads small files. It needs no token. Only a user's picture comes in its own size, since Jellyfin 12 cannot resize those.

## Previews

Small pictures of a video, one every few seconds, that show where the user seeks to. Jellyfin calls them trickplay images. It makes them only when its owner turned that on for the library, so often there are none.

```rust
let previews = &details.versions[0].previews;                       // the narrowest first, empty when there are none
let sheet = session.preview_sheet(previews[0].clone(), 2).await?;   // where to download the third sheet
```

```rust
pub struct Previews {
    pub server: String,
    pub of: String,             // the id of the version
    pub width: u32,             // of one picture
    pub height: u32,
    pub columns: u32,           // how many are next to each other on a sheet
    pub rows: u32,
    pub count: u32,             // of the whole video
    pub interval_ms: u32,
}
```

- **They come in sheets,** often of 10 × 10, so one download shows many minutes. The platform cuts the picture out.
- **They need the user's token,** unlike other pictures. So only a session can say where a sheet is, and `Sheet` holds a URL and the headers to send, [never the token in the URL](logging.md#secrets).
- **`Sheets` is defined in `image` and implemented in `jellyfin`,** as `ServerSheets`.
- **The platform caches a sheet as it does other pictures:** by everything that says which one it is, not by its URL.

## Decisions

| Decision | Buys | Costs |
| --- | --- | --- |
| Items and accounts carry an `Image` with its server's id, not a URL | Changing address keeps every cached picture, and stored answers keep working; pictures show before sign-in, and each platform sets up image loading once | One call to the core per picture downloaded; every `Image` repeats the server's id |
