# Rust core: logging

**Read when:** logging anything, handling a secret, or changing how logs are sent.
**Covers:** the log files, keeping secrets out of them, crashes, and sending the logs.
**The core as a whole:** [structure.md](structure.md).

All logs go through `tracing`, the standard Rust logging library. Every Rust crate logs with `tracing`'s macros; Kotlin, Qt and the players are bridged into it, so one log holds the whole app's timeline. The bridges are in their components' docs.

```text
tracing → File
        → Terminal or Logcat (development builds)
```

- **No logging interface of our own.** `tracing` writes to anything that implements Rust's standard `Write`, and can write to two places at once. `File` is the only destination we write ourselves.
- **Two files of at most 500 KB:** `ephyra.log`, and `ephyra.old.log` with what came before it. A full file replaces the old one. Together they fit in one [upload](#sending-logs).
- **Each line is written at once,** on the thread that logs it, so a crash loses nothing and there is nothing to wait for. If a TV's storage proves too slow for this, a background thread is added as a decorator around `File`.
- **Set up once, at launch, before the `Client` is created,** with `log::start(folder, config)` (`startLog` in Kotlin), so a problem while creating the `Client` is logged too. `config` can add a second place to write to: the terminal or Logcat, in development builds.
- **Bridges** call `log::write(level, target, message)`.
- **Level:** `info` in release builds. The players' more detailed messages are never passed on, since they can contain request headers.

## Secrets

Secrets never become text, so there is nothing to strip from the logs.

- **Tagged:** access tokens, passwords and Quick Connect secrets are held as a `SecretString`, from the `secrecy` library. It prints as `[REDACTED]`, and the value can only be read by calling `expose_secret()`.
- **Never in a link:** the token is always sent as a header, for requests, streams and the WebSocket. The core removes it from links the server gives.
- **Quick Connect** has to send its secret in a link, so the core logs and returns its errors without the link (`without_url()`).
- **A stream's headers are never logged,** only its URL. The tag does not reach Kotlin, so this rule holds there too.

## Crashes

A crash is written to the normal log; there is no separate crash file.

- **Rust:** a panic hook logs the panic and its location before the app aborts.
- **Kotlin:** the [uncaught exception handler](../android-shared/structure.md#logging) logs the exception.
- **Not covered:** crashes inside native libraries, such as mpv.

## Sending logs

A "Send logs" button calls `session.send_logs()`, which uploads both files to the user's own Jellyfin server (`POST /ClientLog/Document`). On a TV there is no other easy way to get a file off the device.

- **Any signed-in user can send; only an admin can read them,** in Jellyfin's dashboard.
- **At most 1 MB,** or Jellyfin refuses the upload.
- **An admin can turn uploads off.** The error is then `Forbidden`.
- **It needs a sign-in.** After a sign-in problem, the log can be sent once signed in, since the earlier lines are still there.

## Decisions

| Decision | Buys | Costs |
| --- | --- | --- |
| `tracing` for all logs, with Kotlin, Qt and the players bridged into it | An established library instead of our own; one timeline across languages | Four small bridges |
| Each log line written at once, with no background thread | A crash loses nothing; no waiting and no dropped lines | Logging waits on the disk, which is still to be measured on a TV |
| Secrets tagged, and never put in a link | No searching through log text; no list of tokens to keep up to date | No safety net: a secret that becomes text some other way is not caught |
