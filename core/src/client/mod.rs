//! Creates everything in the core and connects it. The only module that names concrete types.

mod library;
mod session;

use std::{path::Path, sync::Arc};

pub use library::Library;
pub use session::Session;
use tokio::runtime::Handle;

pub use crate::jellyfin::Device;
use crate::{
    Error,
    account::{Accounts, Book, Opened, SecretStore, Tokens},
    cache::{Cache, Cached, Memory},
    image::Images,
    jellyfin::{self, Exchange, Http, Identity, ServerAuth, ServerFinder, ServerLibrary},
    runtime::Runtime,
    server::{Logged, Reachable, Servers},
    store::{self, KnownServers, RememberedAccounts},
};

/// The core, as an app sees it. Each app creates one at launch and keeps it for the life of the process
#[cfg_attr(feature = "uniffi", derive(uniffi::Object))]
pub struct Client {
    runtime: Runtime,
    servers: Arc<Servers>,
    accounts: Arc<Accounts>,
    images: Arc<Images>,
    exchange: Arc<dyn Exchange>,
    auth: Arc<ServerAuth>,
    book: Arc<Book>,
}

#[cfg_attr(feature = "uniffi", uniffi::export)]
impl Client {
    /// `folder` is where the core keeps its databases
    #[cfg_attr(feature = "uniffi", uniffi::constructor)]
    pub fn new(secrets: Arc<dyn SecretStore>, folder: String, device: Device) -> Result<Arc<Self>, Error> {
        let runtime = Runtime::start()?;
        let connections = jellyfin::connections()?;

        let database = store::ephyra(Path::new(&folder), runtime.clone());
        let known = Arc::new(KnownServers(database.clone()));
        let book = Arc::new(Book::new(Arc::new(RememberedAccounts(database)), Tokens::new(secrets, runtime.clone())));

        let finder = Arc::new(Logged::new(Arc::new(ServerFinder::new(connections.clone(), runtime.clone()))));
        let addresses = Arc::new(Reachable::new(finder.clone(), known.clone()));
        let images = Arc::new(Images::new(addresses.clone()));
        let http = Http { connections, addresses, identity: Identity::new(&device), runtime: runtime.clone() };
        let exchange: Arc<dyn Exchange> = Arc::new(jellyfin::Logged(Arc::new(http)));
        let auth = Arc::new(ServerAuth { exchange: exchange.clone(), runtime: runtime.clone() });

        let servers = Arc::new(Servers::new(finder, known.clone()));
        let accounts = Arc::new(Accounts::new(auth.clone(), auth.clone(), known, book.clone(), runtime.clone()));

        Ok(Arc::new(Self { runtime, servers, accounts, images, exchange, auth, book }))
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
        let opened = Arc::new(Opened::new(account, self.book.clone()));
        let server = ServerLibrary { exchange: self.exchange.clone(), credentials: opened.clone() };
        let library = Cached::new(Arc::new(server), Arc::new(Cache::new(Arc::new(Memory::default()))));

        Arc::new(Session {
            library: Arc::new(Library::new(Arc::new(library), self.runtime.clone())),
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
