# Rust core: calls and threads

**Read when:** adding or changing a method the UIs call, or spawning work in the core.
**Covers:** the shapes a call can have, what happens when the caller stops waiting, and which threads do what.
**The core as a whole:** [structure.md](structure.md).

The core exposes three call shapes. Each platform's view models turn them into state on the UI thread.

| Shape | Example | Use for | If the caller stops waiting |
| --- | --- | --- | --- |
| Read | `library().items(query, limit)`, `library().cached_items(query, limit)` | Data for a page. See [caching](caching.md) | It stops |
| Wait | `library().wait_for_change(since_version)`, `quick_connect.wait_for_approval()` | Returns once something has happened: that data [has changed](caching.md#live-changes), or a [Quick Connect](servers.md#signing-in) code was approved | It stops |
| Command | `accounts().sign_out(account_id)` | Something the user asked for; returns once the server has accepted it, or with the `Error` | It still finishes |

- **Pulled, not pushed.** UIs await each call. The core never calls into platform code from its own threads, except through the `PlayerBackend` and `SecretStore` traits.
- **Coarse.** Never one call per item. A page makes a few general calls, one per list it shows.

## Calls that stop

Leaving a page drops the calls it is waiting for. A dropped call stops at the `.await` it has reached; code between two `.await`s always runs to the end.

- **Reads and waits stop.** Nothing is needed for this: it is what a plain async function does.
- **Commands finish.** Otherwise pressing a button and leaving at once would lose the press. A command spawns its whole job, and tokio keeps a spawned task running when nobody waits for it:

```rust
async fn sign_out(&self, account_id: String) -> Result<(), Error> {
    let sign_out = self.sign_out.clone();
    // Spawned, so it finishes even if the caller stops waiting
    self.runtime.run_command(async move { sign_out.run(&account_id).await.map(drop) }).await
}
```

A command takes along only what it needs, as here. One that changes the component's own state takes all of it: `SavedTracks::choose` is called on `self: Arc<Self>`.

Since a call can stop at any `.await`, the state must be valid at every one:

- **Memory changes in one step,** after the waiting is done. A standard lock held across an `.await` does not compile, because the core's futures must be `Send`.
- **Several database changes go in one transaction,** so they all happen or none do, even if the system kills the app.
- **Clean-up is a guard's `Drop`,** never a line after the `.await`, which a stopped call does not reach.
- **A command killed with the app** leaves the server right and the stored copy [out of date](caching.md), so the next launch corrects it.

A test helper, `stop_everywhere`, stops a call at its first `.await`, then its second, and so on, and checks the state each time. Every command is tested with it.

## Runtime and threads

Network calls use `await` and hold no thread while waiting. Rust ships no event loop to resume them, so the core brings one: a tokio runtime, created by the `Client`. The async workers below *are* that event loop. Each app creates one `Client` at launch and keeps it for the life of the process; tests create their own.

| Threads | Count | For |
| --- | --- | --- |
| Async workers | 2 | Network requests and reading their responses, the server WebSocket, commands |
| Blocking pool | at most 2 | SQLite, and `SecretStore` calls, so a slow keychain never holds up SQLite or an async worker |
| Name lookups | at most 4 | Finding the address behind a server's host name, which the HTTP library does on a thread that waits |

- Two workers, not one, so parsing a large response never delays a button press; no more, to stay light on the TV.
- **Name lookups have threads of their own.** Without internet Android can take half a minute to give up on a name, and nothing can stop that earlier. On the threads of SQLite, two of them would keep every page from what is stored. So the blocking pool is a second, very small runtime.
- **Only the edges, commands and what has a time limit use the runtime.** `jellyfin`, `database`, the `SecretStore` calls and commands are given a share of it, and so is `SavedTracks`, since tokio's timers only work on its threads. Everything between them is plain async code that runs on whichever thread awaits it, so callers need no tokio of their own.

| Work | Uses |
| --- | --- |
| A network request, a session's WebSocket | `spawn` inside `tokio-util`'s `AbortOnDropHandle`, which stops it when dropped |
| A command | `Runtime::run_command`: `spawn` alone, which lets it finish |
| What is not worth a long wait, such as [the tracks chosen for a show](playback.md#tracks-for-a-whole-show) | `Runtime::run_with_timeout`: the same as a network request, with a limit |
| [Stops that wait for the server](playback.md#sending-it-later), once a page got an answer | `spawn` alone too. Nobody waits for it |
| SQLite, `SecretStore` | `Runtime::run_blocking` |

- **Code between the edges never uses tokio's timers or `tokio::spawn`.** It may run on a Kotlin thread, where they panic.
- **It stops when the last share is dropped,** not when the `Client` is. Android's garbage collector can take the `Client` while a page still uses the `Servers` it handed out, and a plain `Handle` would not keep the threads. This happened in the first release build: every request failed with `Internal`.
- **The desktop shares the runtime** through `client.runtime()`, which is not exported to Kotlin.
- Shared state sits behind short locks, never held across an `.await`.
- mpv's and ExoPlayer's own decoding threads are outside this budget.

## Decisions

| Decision | Buys | Costs |
| --- | --- | --- |
| A small tokio runtime of its own (2 workers, up to 2 blocking threads, up to 4 for name lookups) | Same behaviour in every app and in tests; Kotlin and Qt need no runtime of their own; a fixed, small thread count on the TV | Each command must be spawned, or leaving a page can lose it; code between the edges cannot use tokio's timers |
