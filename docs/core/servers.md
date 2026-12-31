# Rust core: servers and sign-in

**Read when:** changing `server` or `account`, a sign-in screen, or how a connection is trusted.
**Covers:** finding servers and choosing an address, signing in and out, the device id, certificates and plain HTTP.
**The core as a whole:** [structure.md](structure.md).

The UIs draw the screens; each platform supplies `SecretStore`, its [`Device`](#device-id), and a call to [`reconnect()`](structure.md#client-and-session) after a gap.

## Servers and addresses

A server is its Jellyfin server id, its name, and its addresses, such as a home address and a public one. Sign-in and settings belong to the server id, so they hold whichever address is in use. The core supports Jellyfin 10.10 and newer.

- **Adding a server:** picked from automatic discovery on the local network (Jellyfin's UDP broadcast), or typed. For a typed address the core fills in a missing scheme and port, then reads the server's public info for its id, name and version. A server older than 10.10 is refused with `OutdatedServer`; versions are compared as numbers, so 10.9 is older than 10.10. An address whose id is already known is added to that server.
- **A typed address** can be copied from a browser: `/web` and what follows it, and a user name in it, are left out. What is missing is tried, all at once, and the first of these that works is used:

| Typed | Tried, best first |
| --- | --- |
| Neither scheme nor port | `https://host`, `http://host:8096`, `http://host`, `https://host:8920` |
| A port | `https`, then `http`, both with that port |
| A scheme | That scheme as typed, then with Jellyfin's usual port: 8920 for `https`, 8096 for `http` |
| Both | Only that |

- **What is about Jellyfin is in its integration:** the table above, `/web`, and the oldest version. `server` asks all of what an address can mean and chooses the answer.
- **When none works, the user sees the error that tells the most:** `OutdatedServer`, then `UntrustedCertificate`, `Server`, `NotFound`, and last `Unreachable`. A redirect is followed, and the address it ends at is the one that is kept.
- **Choosing an address:** the core asks every address at once for its server id, and uses the first that answers with the right one. It does this before a session's first request, after an address stopped working, and on `reconnect()`. Requests made meanwhile share one search, and also its failure, so a page knows after one search that the server is away.
- **An address stopped working** when a request could not connect, got no answer in time, or was answered by something in front of the server, such as a proxy with a 502. What the server itself answers never counts, also not an error.
- **`servers().check_connection(server_id)`** asks the same question for a list of servers, without a session: it succeeds when an address answers with the right id, and otherwise says what is wrong. Each call asks anew, and nothing is kept.
- **The token is sent only after that check,** since a home address can be a different machine on another network. This prevents accidents, not a deliberate attack; only HTTPS prevents that.
- **If no address works,** calls return `OutdatedServer` or `UntrustedCertificate` if one was refused for that, otherwise `Unreachable`. Another server at the address counts as `Unreachable`, however old it is: the version is only looked at once the id is right.
- **Switching while playing:** the current stream carries on. If it breaks, playback [loads it again](playback.md#when-playback-fails) from the new address, at the same position.

## Signing in

| Method | How | Offered |
| --- | --- | --- |
| Quick Connect | The app shows a code, approved on a device already signed in | First on TV; hidden if the server has it turned off |
| Username and password | A form, with the server's public users to pick from. The list can be empty, so a name can always be typed | First on mobile and desktop; fallback on TV |

```rust
let accounts = client.accounts();

let options = accounts.sign_in_options(server.id).await?;   // Quick Connect on or off, and the public users with their pictures

let account = accounts.sign_in(server.id, username, password).await?;

let quick_connect = accounts.start_quick_connect(server.id).await?;
show(quick_connect.code());
let account = quick_connect.wait_for_approval().await?;     // waits for the approval, then signs in
```

- Several servers, and several users per server. Each (server, user) pair is one account with its own access token in `SecretStore`. Signing in to it again replaces its token.
- **Saved accounts:** after a sign-in the core keeps the user (id, name, server, picture) in SQLite and their access token in `SecretStore`. The password is never stored. The account stays until that user signs out. The picture is an [`Image`](images.md), updated each time the account is opened.
- **A Quick Connect code works for 10 minutes.** Jellyfin does not say so in its answer, so the core does, in `quick_connect.lifetime()`. After that, or when the server has forgotten the code, `wait_for_approval()` fails with `NotFound`, and the UI asks for a new one. A connection that fails while waiting does not end the wait.
- **Nothing is saved until the server accepts.** Then the account is saved first and its token second. Signing out goes the other way: the token, the stored answers, then the account, so neither remains without its account.
- **Launch:** the app always opens the user selection screen. The core does not remember the last used user. The screen lists the users signed in on each server; picking one opens their `Session` with the saved token, with no password and no server check first. So the screen does not say which servers can be reached: the first page does. A revoked token fails with `Unauthorized`, and the UI shows sign-in.
- **Sign-out:** `accounts().sign_out(account_id)`, for any saved account, open or not. If its session is open, none of its pages may still be loading, or their answer would be stored afterwards. An answer about the account itself does no harm: it changes only one that is still saved. The core then deletes the token, that user's [stored answers](caching.md#storage), the account and [where they left each video](playback.md#where-the-user-left), and tells the server to end that sign-in. It succeeds even if the server cannot be reached; the server then keeps the old sign-in until that user signs in on this device again, or an administrator removes the device.
- **Forgetting a server:** `accounts().forget_server(server_id)` signs out everyone who is on it, then deletes the server and its addresses, also the one in use. A search for an address that is still on its way is not kept, so a server that is added again is only asked where the user says it is. It belongs to the accounts, since no account can stay without its server. A sign-out needs an address, so the server first gets 2 seconds (provisional) to hear of all of them. One that is off keeps nobody waiting longer, and then keeps the old sign-ins as above. Nothing else changes on the server.

Who does what, in `account`:

| Component | Its one job |
| --- | --- |
| `Accounts` | What the UIs call. Passes each call on |
| `SignIn` | Signs a user in on the server, then remembers the account. For a password and for Quick Connect |
| `SignOut` | Forgets an account and its stored answers, then tells the server |
| `ForgetServer` | Signs out everyone who is on a server, then forgets the server |
| `SavedAccounts` | The accounts on this device, each with its token |
| `OpenAccount` | The account of one `Session`: read once, and [compared with the server](structure.md#client-and-session) |
| `Auth`, `Codes` | The requests to the server. Implemented in `integrations/jellyfin/accounts.rs` |

## Device id

Jellyfin asks every client for a device id and name, and lists them on its Devices page. The platform passes them to the `Client` as `Device { id, name }`:

| Platform | Id | Name |
| --- | --- | --- |
| [Android](../android-shared/structure.md#storage) | `ANDROID_ID`, as in Jellyfin's own Kotlin SDK | The one in Android's settings, or the maker and model |
| [Desktop](../desktop-ui/structure.md#platform-duties) | Random, made on first start and saved | The computer's name |

- **One id for every account on the device.** Jellyfin keeps one sign-in per user and device id, so signing in again replaces the old one and leaves nothing behind.
- **This needs a recent server.** Jellyfin 10.8 keeps one sign-in per device id whoever the user is, so a second user would sign out the first.

## Certificates and plain HTTP

- HTTPS uses the operating system's trusted certificates, then the certificate saved for that address, if any.
- **Self-signed certificates:** the core returns `UntrustedCertificate` with the fingerprint, and the UI shows a warning. If the user accepts, the UI calls `servers().trust(address, fingerprint)`, and the core saves that one certificate for that address. If it later changes, `changed` is true and the UI shows a stronger warning; trust never carries over to a new certificate.
- **Every connection honours the saved certificate,** including the ones that do not go through the core. The platforms set it on theirs: [ExoPlayer and Coil](../android-shared/structure.md#network), [QML images](../desktop-ui/structure.md#images), [mpv](../desktop-player/structure.md#mpv).
- **`servers().trusts(address, fingerprint)`** says whether the user accepted a certificate for an address. It answers from memory, so a platform can ask it during a connection.
- Plain HTTP is allowed, for home networks.

## Decisions

| Decision | Buys | Costs |
| --- | --- | --- |
| All of a server's addresses asked at once; the first to answer wins | One sign-in works at home and away; one rule, with no order or history to keep; the id check costs no extra request | At home the public address can win by chance, and is used until the next `reconnect()` |
| One device id for every account on a device | Signing in again replaces the old sign-in; the same id works for Quick Connect, where the user is not known beforehand | Servers older than 10.10 are not supported |
| Self-signed certificates trusted one at a time, after a warning | Home servers work without a public certificate; a changed certificate is noticed | Core, OkHttp, Qt and mpv must each be given the saved certificate |
