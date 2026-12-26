//! Creates everything in the core and connects it. The only module that names concrete types.

mod databases;
mod library;
mod session;

use std::{path::Path, sync::Arc, time::SystemTime};

pub use library::Library;
pub use session::Session;
use tokio::runtime::Handle;

pub use crate::jellyfin::Device;
use crate::{
    Error,
    account::{self, Accounts, Book, Exit, Opened, SecretStore, Tokens},
    cache::{self, Cache, Cached, Stores},
    image::Images,
    jellyfin::{
        self, Exchange, Http, Identity, ServerAuth, ServerFinder, ServerLibrary, ServerReports, ServerSheets,
        ServerStreams,
    },
    playback::{Announced, Starter},
    runtime::Runtime,
    server::{self, Addresses, Logged, Reachable, Servers},
};

/// The core, as an app sees it. Each app creates one at launch and keeps it for the life of the process
#[cfg_attr(feature = "uniffi", derive(uniffi::Object))]
pub struct Client {
    runtime: Runtime,
    servers: Arc<Servers>,
    accounts: Arc<Accounts>,
    images: Arc<Images>,
    addresses: Arc<dyn Addresses>,
    identity: Identity,
    exchange: Arc<dyn Exchange>,
    auth: Arc<ServerAuth>,
    book: Arc<Book>,
    answers: Stores,
}

#[cfg_attr(feature = "uniffi", uniffi::export)]
impl Client {
    /// `folder` is where the core keeps its databases
    #[cfg_attr(feature = "uniffi", uniffi::constructor)]
    pub fn new(secrets: Arc<dyn SecretStore>, folder: String, device: Device) -> Result<Arc<Self>, Error> {
        let runtime = Runtime::start()?;
        let connections = jellyfin::connections()?;

        let database = databases::ephyra(Path::new(&folder), runtime.clone());
        let known = Arc::new(server::SqliteStore::new(database.clone()));
        let remembered = Arc::new(account::SqliteStore::new(database, known.clone()));
        let book = Arc::new(Book::new(remembered, Tokens::new(secrets, runtime.clone())));

        let stored = databases::cache(Path::new(&folder), runtime.clone());
        let answers: Stores = Arc::new(move |account| Arc::new(cache::SqliteStore::new(stored.clone(), account)));

        let finder = Arc::new(Logged::new(Arc::new(ServerFinder::new(connections.clone(), runtime.clone()))));
        let identity = Identity::new(&device);
        let addresses = Arc::new(Reachable::new(finder.clone(), known.clone()));
        let images = Arc::new(Images::new(addresses.clone()));
        let http =
            Http { connections, addresses: addresses.clone(), identity: identity.clone(), runtime: runtime.clone() };
        let exchange: Arc<dyn Exchange> = Arc::new(jellyfin::Logged(Arc::new(http)));
        let auth = Arc::new(ServerAuth { exchange: exchange.clone(), runtime: runtime.clone() });

        let servers = Arc::new(Servers::new(finder, known.clone()));
        let exit = Exit { auth: auth.clone(), book: book.clone(), answers: answers.clone(), runtime: runtime.clone() };
        let (codes, places) = (auth.clone(), addresses.clone());
        let accounts = Accounts::new(auth.clone(), codes, known, places, book.clone(), exit, runtime.clone());
        let accounts = Arc::new(accounts);

        Ok(Arc::new(Self { runtime, servers, accounts, images, addresses, identity, exchange, auth, book, answers }))
    }

    pub fn servers(&self) -> Arc<Servers> {
        self.servers.clone()
    }

    pub fn accounts(&self) -> Arc<Accounts> {
        self.accounts.clone()
    }

    pub fn images(&self) -> Arc<Images> {
        self.images.clone()
    }

    /// Opens an account that signed in before. It does no work yet, so it returns at once
    pub fn open(&self, account: String) -> Arc<Session> {
        let cache = Arc::new(Cache::new((self.answers)(&account)));
        let opened = Arc::new(Opened::new(account, self.book.clone()));
        let server = ServerLibrary { exchange: self.exchange.clone(), credentials: opened.clone() };
        let library = Arc::new(Cached::new(Arc::new(server), cache.clone()));

        let streams = ServerStreams {
            exchange: self.exchange.clone(),
            credentials: opened.clone(),
            addresses: self.addresses.clone(),
            identity: self.identity.clone(),
        };
        let reports = ServerReports { exchange: self.exchange.clone(), credentials: opened.clone() };
        let reports = Announced { reports: Arc::new(reports), changed: Arc::new(move || cache.invalidate()) };
        let playbacks = Starter::new(
            library.clone(),
            Arc::new(streams),
            Arc::new(reports),
            self.runtime.clone(),
            Arc::new(SystemTime::now),
        );

        let sheets = ServerSheets {
            credentials: opened.clone(),
            addresses: self.addresses.clone(),
            identity: self.identity.clone(),
        };

        Arc::new(Session {
            library: Arc::new(Library::new(library, self.runtime.clone())),
            playbacks,
            sheets: Arc::new(sheets),
            auth: self.auth.clone(),
            book: self.book.clone(),
            opened,
        })
    }
}

impl Client {
    /// The desktop runs its own work on it too. Not for Kotlin
    pub fn runtime(&self) -> &Handle {
        self.runtime.handle()
    }
}
