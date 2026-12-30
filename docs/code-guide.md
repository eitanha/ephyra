# Code guide

**Read when:** writing, designing or reviewing code in any component.
**Covers:** what clean code means in this project: looking at what is there first, components, interfaces, dependencies, composition and naming.
**UI code:** each UI has its own guide, since frameworks differ too much: [Android TV](android-tv/ui-guide.md) and [Android mobile](android-mobile/ui-guide.md). The others are not written yet.
**Project overview:** [structure.md](structure.md).

A **component** is a type with behaviour that other code depends on. Plain data (records, enums, ids) and pure functions are not components: they need no interface and are never injected.

## Before writing something new

Search the code for how it is done now, before designing it and again before writing it: what already does this job, and what solves a similar problem for something else.

- **What does the job is used.** When it almost fits, it is made more general, not written a second time, unless a doc says that each place has its own.
- **A similar problem gets the same solution:** the same shape, the same kind of name, the same place. The tracks that a user chose are kept the way the accounts were kept before them.
- **A better way replaces the old one everywhere,** or it waits. Two ways to do one thing never stay side by side, except while old code that breaks this guide waits to be replaced. When replacing it is more than the task, propose it to the user.
- **This guide comes before the code.** Code that breaks it is not a pattern to repeat, however often it is there: new code follows the guide, and you name the old code to the user.

## Components

- **One responsibility each.** If describing a component takes an "and", it is two components.
- **Split into components, not private helpers.** A private helper is fine for naming a step. When helpers pile up, there can be a second component inside the first. First [simplify](#when-not-to-split); if a whole job is left in them, move it to its own type and inject it.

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

### A new feature adds a component

- **A new job gets a new component,** also when an existing one has the connection or the data it needs. Those are passed to both.
- **A method joins a component only when it is part of the job that one has.** First see whether a [general method](#interfaces) can do it with a new value.
- **Other components change only when their own job does.** What connects them gets a few lines: the wiring, and the facade that hands the new component out.

```rust
// Bad: every feature left a method in the component that was there
impl Library {
    pub async fn items(&self, query: Query, limit: u32) -> Result<Vec<Item>, Error> { ... }
    pub async fn mark(&self, item_id: ItemId, mark: Mark) -> Result<(), Error> { ... }
    pub async fn choose_track(&self, item: Item, version: Version, selection: Selection) -> Result<(), Error> { ... }
}

// Good: Library only reads, and what the user changes has components of its own
session.library().items(query, 100).await?;
session.marks().set(item_id, mark).await?;
session.saved_tracks().choose(item, version, selection).await?;
```

### When not to split

Splitting moves logic to another file. It does not make it less, and each component is one more thing to connect and to know about. So these rules come before the ones that split:

- **Simplify first.** When a component has too much logic, look for cases, state and options it can do without.
- **Split only when a part has a whole job,** which you can describe without the part it came from.
- **Two are one component when their users always need both,** and have to call them in the right order.
- **Logic without state or dependencies is a function,** or a method of the data it is about.

### Components that keep data

A new component in the core that keeps track of something is built like `SavedTracks`:

- **It is named after what it holds:** `SavedAccounts`, `SavedTracks`.
- **What has to outlast the app is behind a [`Store`](#rust),** which reads and writes it. The rules about the data are in the component.
- **It is a plain struct, and the wiring puts one `Arc` around it.** A field for its own state has no `Arc`, unless work that outlives a call needs that field too.
- **It calls `on_change` when the open pages have to ask again.** That is a function from the wiring, so it does not know who listens.
- **It has no interface of its own.** Other components hold it as it is, and tests can give it a fake `Store`. Its methods still follow the rules for [interfaces](#interfaces): a handful, and general.

```rust
pub struct SavedTracks {
    store: Arc<dyn TrackChoiceStore>,
    on_change: Arc<dyn Fn() + Send + Sync>,
    unsaved: Mutex<Vec<(ItemId, TrackChoices)>>,
    ...
}

// Where the app is wired
let on_change = Arc::new(move || cache.invalidate());
let tracks = Arc::new(SavedTracks::new(Arc::new(store), runtime, on_change));
```

## Control flow

- **Flat.** Handle the failure or empty case first and return early, so the main path reads top to bottom.
- **At most two levels of nesting in a function.** Past that, [simplify it](#when-not-to-split), and split it only when that is not enough.

```rust
// Bad
fn resume_at(item: &Item) -> Option<Duration> {
    if let Some(progress) = &item.progress {
        if !progress.finished {
            if progress.position > Duration::ZERO {
                return Some(progress.position);
            }
        }
    }
    None
}

// Good
fn resume_at(item: &Item) -> Option<Duration> {
    let progress = item.progress.as_ref()?;
    if progress.finished || progress.position == Duration::ZERO {
        return None;
    }
    Some(progress.position)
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
- **Abstract.** Components depend on each other's interfaces, never on concrete types: `Arc<dyn Trait>` in Rust, an interface in Kotlin. The exception is a component that [keeps data](#components-that-keep-data).
- **Wired in one place.** Concrete types are created only where the app is put together, so that code shows the whole composition.
- **No dependency injection framework.** Constructors are enough.

### Settings in Rust: a config struct with `Default`

Required dependencies are arguments to `new`. Everything optional goes in one `Config` struct that implements `Default`. No long parameter lists and no builders. If the required dependencies alone make a long list, the component does too much: split it.

```rust
// Bad
let file = log::File::new(folder, 1_000_000, 5, true, None);
let file = log::File::builder(folder).max_size(ByteSize::from_kilobytes(1000)).build();

// Good
let file = log::File::new(folder, log::file::Config {
    max_size: ByteSize::from_kilobytes(1000),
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

**Telling the open pages about a change is not always a decorator.** For a component that changes the user's data, such as `Marks` or `SavedTracks`, it is part of the job, so it calls `on_change` itself. A decorator does it only around an interface that has another job, as `playback::WithRefresh` does around `Reports`: that only sends reports, and only the last one changes what the pages show.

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

Names are the usual programming terms for what they name, and read fluently where they are used: `library.details(itemId)`, `player.seekTo(position)`.

- **Types and values are nouns, actions are verbs:** `SearchResults`, `servers.saved()`, `session.stop()`.
- **Booleans read as a question, callbacks as an event:** `isOpen`, `onClick`.
- **Ids say what they are the id of:** `serverId`, `itemId`.
- **A unit is in the type, not in the name:** `position: Duration`, in Rust and in Kotlin.
- **One thing has one name everywhere,** in every component.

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

**A [decorator](#decorators) is called by what it adds and its interface:** `RetryingNetworkClient`.

**A constant is in capitals** and says what it limits: `MAX_ROW_ITEMS`. A composable is a noun in `PascalCase`, like a type.

### Rust types exported to Kotlin

UniFFI drops the module, so two exported types called `Session` do not compile. Give every exported type whose name needs its module a Kotlin name, on the type and on each exported `impl`:

```rust
#[cfg_attr(feature = "uniffi", derive(uniffi::Object), uniffi(name = "PlaybackSession"))]
pub struct Session { ... }

#[cfg_attr(feature = "uniffi", uniffi::export(name = "PlaybackSession"))]
impl Session { ... }
```

A struct is exported from its own module, as `account::Accounts` and `playback::SavedTracks` are. It needs no second one in `client` that passes calls on.

Traits have no such attribute (UniFFI 0.33):

- **Implemented only in Rust:** do not export it. Export a struct that holds it and passes each call on, one line per method, and name that struct as above: `client::Library` is `CoreLibrary` in Kotlin. An exported trait lacks the methods of the trait it extends, and `Library` would clash with a `Library` that the generated code imports.
- **Implemented in Kotlin,** such as `SecretStore`: do not rename it. The app builds, then crashes at launch. Choose a Rust name that makes sense alone.

Enums and data types cannot have constructors in Kotlin, so a page writes `Query.Items(Filter(...))` in full. A field whose type is an enum cannot have a default there either.

### Both

Name a type for its job, not for the design pattern it follows: `WithLogging`, not `ErrorLoggingLibraryDecorator`.
