# Rust core: errors

**Read when:** returning or showing an error, or deciding whether to repeat a request.
**Covers:** the kinds of error, what each one carries, and retries.
**The core as a whole:** [structure.md](structure.md).

The core returns one error enum. **A kind exists only if the screen shows something different for it.** UIs turn the kind into the message the user reads; the core never returns those sentences.

| Kind | What the user sees |
| --- | --- |
| `Unreachable` | The server cannot be reached or did not answer in time, with a retry button |
| `Unauthorized` | Sign-in. On the sign-in screen itself: wrong username or password |
| `UntrustedCertificate` | [A warning](servers.md#certificates-and-plain-http), with the choice to accept the certificate |
| `NotFound` | The item is no longer available. When adding a server: no Jellyfin server at this address |
| `Unplayable` | The video cannot be played, not even transcoded |
| `OutdatedServer` | Please update your Jellyfin server |
| `Forbidden` | The server does not allow this, for example when an admin has turned off [log uploads](logging.md#sending-logs) |
| `Server` | The server had a problem, with a retry button |
| `Internal` | Something went wrong in the app, including its own storage, with a way to [send the logs](logging.md#sending-logs) |

```rust
#[derive(Debug, thiserror::Error)]
#[cfg_attr(feature = "uniffi", derive(uniffi::Error), uniffi(name = "CoreError"))]
pub enum Error {
    #[error("server unreachable: {detail}")]      Unreachable { detail: String },
    #[error("not signed in: {detail}")]           Unauthorized { detail: String },
    #[error("certificate not trusted: {detail}")] UntrustedCertificate { address: String, fingerprint: String, changed: bool, detail: String },
    #[error("not found: {detail}")]               NotFound { detail: String },
    #[error("cannot be played: {detail}")]        Unplayable { detail: String },
    #[error("server too old: {detail}")]          OutdatedServer { detail: String },
    #[error("not allowed: {detail}")]             Forbidden { detail: String },
    #[error("server error: {detail}")]            Server { detail: String },
    #[error("internal error: {detail}")]          Internal { detail: String },
}

impl Error {
    pub fn detail(&self) -> &str;   // any kind's detail, without matching
}
```

- **An enum, crossing by value.** UniFFI accepts only enums as errors that cross by value. In Kotlin it becomes `CoreException`, a sealed class with one subclass per kind. Each platform turns a kind into text in one `when` or `match`, which stops compiling when a kind is added.
- **`detail`** is the technical cause, for the error popup's "More details" button: when Jellyfin answered, its HTTP status and the error message in its response; otherwise the underlying cause, such as a refused connection, a DNS or TLS failure, or a SQLite error. Shown as is, in English, and not translated.
- **Reading `detail` without matching:** Rust code calls `Error::detail()`. `ephyra-ffi-kotlin` adds one Kotlin extension property, `CoreException.detail`.
- **No secrets in `detail`,** by the same rules as [in the logs](logging.md#secrets).
- **Logged too.** The core logs every error it returns, with its detail.
- Release builds use `panic = "abort"`.

## Retries

**The core repeats a request, once, only if it could not connect.** The server never saw that request, so repeating it is safe for commands too. The second attempt goes to whichever of the server's [addresses](servers.md#servers-and-addresses) answers. `server::Connection` does this, for every kind of request.

A request that connected and then timed out or was cut off may have been carried out. It is not repeated: it returns `Unreachable`, and the UI's retry button calls the same method again. The next request looks for an address that works first. The exception is the [final stop report](playback.md#sending-it-later) of a playback, which can safely arrive twice. Before the core sends that again, it asks the server whether it still counts.

## Decisions

| Decision | Buys | Costs |
| --- | --- | --- |
| One error kind per different message on screen | UIs handle nine kinds; the cause stays readable in `detail` | A new kind of message needs a new kind of error |
| A request is repeated only if connecting failed | A command never acts twice | A request cut off halfway is left to the user to retry |
