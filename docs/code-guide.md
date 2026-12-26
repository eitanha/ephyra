# Code guide

**Read when:** writing, designing or reviewing code in any component.
**Covers:** what clean code means in this project: components, interfaces, dependencies, composition and naming.
**UI code:** each UI has its own guide, since frameworks differ too much: [Android TV](android-tv/ui-guide.md) and [Android mobile](android-mobile/ui-guide.md). The others are not written yet.
**Project overview:** [structure.md](structure.md).

A **component** is a type with behaviour that other code depends on. Plain data (records, enums, ids) and pure functions are not components: they need no interface and are never injected.

## Components

- **One responsibility each.** If describing a component takes an "and", it is two components.
- **Split into components, not private helpers.** A private helper is fine for naming a step. When helpers pile up, or a helper uses only some of the fields, there is a second component inside the first: move it to its own type and inject it.

```rust
// Bad: three jobs hidden behind private helpers
impl Session {
    fn pick_audio(&self) -> track::Id { ... }
    fn pick_subtitle(&self) -> Option<track::Id> { ... }
    fn report_due(&self) -> bool { ... }
    fn build_report(&self) -> Report { ... }
}

// Good: Session only coordinates; each job is its own component
pub struct Session {
    player: Arc<dyn Player>,
    tracks: Arc<dyn track::Picker>,
    progress: Arc<dyn progress::Reporter>,
}
```

## Control flow

- **Flat.** Handle the failure or empty case first and return early, so the main path reads top to bottom.
- **At most two levels of nesting in a function.** Past that, split it, usually into a new component.

```rust
// Bad
fn resume_at(item: &Item) -> Option<u64> {
    if let Some(progress) = &item.progress {
        if !progress.finished {
            if progress.position_ms > 0 {
                return Some(progress.position_ms);
            }
        }
    }
    None
}

// Good
fn resume_at(item: &Item) -> Option<u64> {
    let progress = item.progress.as_ref()?;
    if progress.finished || progress.position_ms == 0 {
        return None;
    }
    Some(progress.position_ms)
}
```

## Interfaces

- **A handful of general methods.** An interface that keeps growing one method per use case is missing an abstraction.
- **Methods that differ only in what they ask for** become one method that takes a value describing the request.
- **Methods that do different jobs** become separate interfaces. A caller depends only on the ones it uses.
- **Every implementation supports every method.** A "not supported" method means the interface joins two jobs.

```rust
// Bad: a new method for every screen
#[async_trait]
pub trait Library: Send + Sync {
    async fn movies(&self) -> Result<Vec<Item>, Error>;
    async fn movies_by_genre(&self, genre: &str) -> Result<Vec<Item>, Error>;
    async fn latest_episodes(&self) -> Result<Vec<Item>, Error>;
    // ...17 more
}

// Good: one general method; a new screen is a new Query value
#[async_trait]
pub trait Library: Send + Sync {
    async fn items(&self, query: &Query, limit: u32) -> Result<Vec<Item>, Error>;
}
```

## Dependencies

- **Injected.** A component receives its dependencies from whoever creates it. It never builds them, looks them up or reads a global.
- **Abstract.** Components depend on each other's interfaces, never on concrete types: `Arc<dyn Trait>` in Rust, an interface in Kotlin.
- **Wired in one place.** Concrete types are named only where the app is put together, so that code shows the whole composition.
- **No dependency injection framework.** Constructors are enough.

### Settings in Rust: a config struct with `Default`

Required dependencies are arguments to `new`. Everything optional goes in one `Config` struct that implements `Default`. No long parameter lists and no builders. If the required dependencies alone make a long list, the component does too much: split it.

```rust
// Bad
let file = log::File::new(folder, 1_000_000, 5, true, None);
let file = log::File::builder(folder).max_bytes(1_000_000).build();

// Good
let file = log::File::new(folder, log::file::Config {
    max_bytes: 1_000_000,
    ..Default::default()
});
```

In Kotlin, named arguments with default values do the same job; no config class is needed.

## Composition

Interfaces give polymorphism; composition gives code reuse. Inheritance is used for neither.

### What counts as inheritance

**Inheritance is subclassing: a class that extends another class.** Implementing an interface is not inheritance, in any language.

| | Is it inheritance? | Use it? |
| --- | --- | --- |
| A Rust trait, with or without provided methods | No. Rust has no inheritance; a trait is an interface | Yes |
| A Kotlin `interface`, with or without default methods | No | Yes |
| Holding another component and calling it | No, composition | Yes |
| Kotlin `by` | No, composition | Yes |
| An `open` or `abstract` class of our own | Yes | No |
| Subclassing a framework type, such as an Android `Fragment` or `ViewModel`, or a `QObject` | Yes | Only where the framework requires it |

Two ways to write something once for many implementations of a trait:

- **A provided method,** when it needs only the trait's own methods. `Iterator` works this way: a type implements `next` and gets `map`, `filter` and the rest.
- **An implementation for every type that has other traits.** The trait stays open to any type, and the types that qualify get it for free:

```rust
pub trait Reload {
    fn reload(self: Pin<&mut Self>);
}

// Automatic for anything with a feed and a loader
impl<T: HasFeed + HasLoader> Reload for T { ... }

// By hand for anything else
impl Reload for Settings { ... }
```

### Decorators

A component holds only its core logic. Behaviour that wraps a call, such as logging, retries or timing, is a decorator: it implements the same interface, holds the inner component, and adds one thing. Decorators are stacked where the app is wired.

```rust
/// Logs every error, then passes it on
pub struct WithLogging {
    inner: Arc<dyn Source>,
}

#[async_trait]
impl Source for WithLogging {
    async fn items(&self, query: &Query, limit: u32) -> Result<Vec<Item>, Error> {
        self.inner.items(query, limit).await.inspect_err(|error| tracing::warn!("{error}"))
    }
}

// Where the app is wired
let library = WithLogging::new(Arc::new(library));
```

In Kotlin, `by` forwards everything the decorator does not change: `class RetryingLibrary(private val inner: Library) : Library by inner`.

### Factories

A component that must create others while running cannot name their concrete type, so it is given a function that creates them. A factory is just a virtual constructor: use a function or lambda, not a factory type. The function captures the shared dependencies, so the caller passes only what differs.

```rust
pub type Connect = Arc<dyn Fn(Address) -> Arc<dyn Server> + Send + Sync>;

// Where the app is wired
let connect: Connect = Arc::new(move |address| Arc::new(Http::new(address, client.clone())));

// In the component that needs servers
let server = (self.connect)(address);
```

## Naming

**A name is a term, not a piece of a sentence.** Someone who knows the platform can guess it, search for it, and tell from it alone whether it is a thing, an action or a question. Fluent means that a call reads well with those terms: `library.details(itemId)`, `player.seekTo(positionMs)`. Whole sentences are for comments, docs and the names of tests.

| A name for | Is | Bad | Good |
| --- | --- | --- | --- |
| A type | A noun that says what it is | `LeftAt`, `Found`, `GoingOn` | `PlaybackSnapshot`, `SearchResults`, `ContinueWatching` |
| A function that does something | A verb, and what it acts on unless the receiver says it | `goingOn(started, next)`, `seekingTo(ms)` | `mergeContinueWatching(started, next)`, `seekTo(positionMs)` |
| A function or property that only gives something, also as a `Flow` | A noun, without `get` | `library.getDetails(id)`, `servers.remembered()` | `library.details(itemId)`, `servers.saved()` |
| A conversion | `to…`, `as…`, `from…` | `bitmap.onGpu()` | `bitmap.toHardwareBitmap()` |
| A boolean | `is…`, `has…`, `can…` or `should…` | `answers`, `open`, `on` | `isReachable`, `isOpen`, `isSelected` |
| A callback | `on…` and what happened | `press`, `play` | `onClick`, `onPlay` |
| An id, or a number with a unit | Says which id, or which unit | `server: String`, `left: Long` | `serverId: String`, `remainingMs: Long` |
| A parameter | A noun. `from` and `to` are fine for two ends | `of`, `at`, `by` | `previews`, `position`, `replacement` |

- **The usual term comes first.** When the platform, the language or the field has a word for it, use that word: `Navigator`, `Shimmer`, `Dispatcher`, `retry`. Make up a name only for what has none.
- **One word for one thing, everywhere:** `error`, not also `problem`; `image`, not also `picture`; `select`, not also `choose`; `retry`, not also `try again`. A new word means a new thing.
- **No suffix that adds nothing,** such as `Manager`, `Helper` or `Impl`. Add a role, such as `Loader`, `Store` or `Formatter`, when the name alone does not say what the type does: `HomeLoader` beside `Home`.
- **As short as it stays clear.** One to three words are enough for nearly everything. `Library` needs no `Repository`.
- **What the user reads is not a name.** The button says "Try again", and the function is `retry()`.

**The core follows these rules. The Android code does not yet,** and neither do some samples in its docs. It is renamed part by part, starting with [the shared layer](https://linear.app/eitanha/issue/EPH-33). Follow the rules, not the code around you, and do not mix a rename into other work.

### Rust

A public name and its module are read together, so neither repeats the other. Callers import the module and write `module::Name`.

| Bad | Good |
| --- | --- |
| `playback::PlaybackSession` | `playback::Session` |
| `server::discover_servers()` | `server::discover()` |
| `image::build_image_url(...)` | `image::url(...)` |
| `log::LogFile` | `log::File` |

Methods follow the same rule with their receiver: `session.stop()`, not `session.stop_session()`.

**A boolean field can be an adjective without `is_`,** as is usual in Rust: `start.paused`. A method that answers a question has it: `accounts.is_approved(…)`.

**An interface that keeps data is a `Store`,** in every module: `server::Store`, `account::Store`. What implements it is named after what it is built on, and so is its file: `server::SqliteStore` in `server/sqlite.rs`.

**A [decorator](#decorators) is called `With` and what it adds:** `library::WithCaching`, `server::WithLogging`, `playback::WithRefresh`.

### Kotlin

Types are imported and used without their package, so a type name must make sense alone: `PlaybackSession`, not `Session`. Repeating the package name is fine there. Methods still never repeat the receiver: `session.stop()`.

**A [decorator](#decorators) is called by what it adds and its interface,** since `WithRetry` does not say what it wraps: `RetryingNetworkClient`.

**A constant is in capitals** and says what it limits: `MAX_ROW_ITEMS`, not `LENGTH`. A composable is a noun in `PascalCase`, like a type.

### Rust types exported to Kotlin

UniFFI drops the module, so two exported types called `Session` do not compile. Give every exported type whose name needs its module a Kotlin name, on the type and on each exported `impl`:

```rust
#[cfg_attr(feature = "uniffi", derive(uniffi::Object), uniffi(name = "PlaybackSession"))]
pub struct Session { ... }

#[cfg_attr(feature = "uniffi", uniffi::export(name = "PlaybackSession"))]
impl Session { ... }
```

Traits have no such attribute (UniFFI 0.33):

- **Implemented only in Rust:** do not export it. Export a struct that holds it and passes each call on, one line per method, and name that struct as above: `client::Library` is `CoreLibrary` in Kotlin. An exported trait lacks the methods of the trait it extends, and `Library` would clash with a `Library` that the generated code imports.
- **Implemented in Kotlin,** such as `SecretStore`: do not rename it. The app builds, then crashes at launch. Choose a Rust name that makes sense alone.

Enums and data types cannot have constructors in Kotlin, so a page writes `Query.Items(Filter(...))` in full. A field whose type is an enum cannot have a default there either.

### Both

Name a type for its job, not for the design pattern it follows: `WithLogging`, not `ErrorLoggingLibraryDecorator`.
