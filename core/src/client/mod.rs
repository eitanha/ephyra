//! Creates everything in the core and connects it. The only module that names concrete types.

mod databases;
mod device;
mod images;
mod library;
mod session;

use std::{path::Path, sync::Arc, time::SystemTime};

pub use device::Device;
pub use images::Images;
pub use library::Library;
pub use session::Session;
use tokio::runtime::Handle;

use crate::{
    Error,
    account::{self, Accounts, Auth, ForgetServer, OpenAccount, SavedAccounts, SecretStore, SignIn, SignOut, Tokens},
    cache::{self, Cache, Stores},
    integrations::jellyfin::{
        self, Requests,
        api::{self, Identity},
    },
    library::WithCaching,
    playback::{Starter, WithRefresh},
    runtime::Runtime,
    server::{self, Addresses, Connection, Servers, WithLogging, WorkingAddresses},
};

/// The core, as an app sees it. Each app creates one at launch and keeps it for the life of the process
#[cfg_attr(feature = "uniffi", derive(uniffi::Object))]
pub struct Client {
    runtime: Runtime,
    servers: Arc<Servers>,
    accounts: Arc<Accounts>,
    images: Arc<Images>,
    addresses: Arc<dyn Addresses>,
    api: api::Client,
    requests: Arc<Requests>,
    auth: Arc<dyn Auth>,
    saved: Arc<SavedAccounts>,
    answers: Stores,
}

#[cfg_attr(feature = "uniffi", uniffi::export)]
impl Client {
    /// `folder` is where the core keeps its databases
    #[cfg_attr(feature = "uniffi", uniffi::constructor)]
    pub fn new(secrets: Arc<dyn SecretStore>, folder: String, device: Device) -> Result<Arc<Self>, Error> {
        let runtime = Runtime::start()?;
        let version = env!("CARGO_PKG_VERSION");
        let identity = Identity { app: "Ephyra", version, device_id: device.id, device_name: device.name };
        let api = api::Client::new(identity).map_err(Error::internal)?;

        let database = databases::ephyra(Path::new(&folder), runtime.clone());
        let known = Arc::new(server::SqliteStore::new(database.clone()));
        let remembered = Arc::new(account::SqliteStore::new(database, known.clone()));
        let saved = Arc::new(SavedAccounts::new(remembered, Tokens::new(secrets, runtime.clone())));

        let stored = databases::cache(Path::new(&folder), runtime.clone());
        let answers: Stores = Arc::new(move |account| Arc::new(cache::SqliteStore::new(stored.clone(), account)));

        let finder = Arc::new(WithLogging::new(Arc::new(jellyfin::ServerFinder::new(api.clone(), runtime.clone()))));
        let addresses = Arc::new(WorkingAddresses::new(finder.clone(), known.clone()));
        let images = Arc::new(Images::new(Arc::new(jellyfin::ImageFinder::new(addresses.clone()))));
        let connection = Connection::new(addresses.clone(), runtime.clone());
        let requests = Arc::new(Requests::new(api.clone(), connection));
        let auth: Arc<dyn Auth> = Arc::new(jellyfin::Auth { requests: requests.clone() });

        let servers = Arc::new(Servers::new(finder, known.clone()));
        let sign_in = SignIn { auth: auth.clone(), saved: saved.clone(), runtime: runtime.clone() };
        let sign_out =
            SignOut { auth: auth.clone(), saved: saved.clone(), answers: answers.clone(), runtime: runtime.clone() };
        let forget_server = ForgetServer {
            saved: saved.clone(),
            sign_out: sign_out.clone(),
            servers: known.clone(),
            addresses: addresses.clone(),
        };
        let accounts = Arc::new(Accounts {
            auth: auth.clone(),
            codes: Arc::new(jellyfin::Codes { requests: requests.clone(), runtime: runtime.clone() }),
            servers: known,
            saved: saved.clone(),
            sign_in,
            sign_out,
            forget_server,
            runtime: runtime.clone(),
        });

        Ok(Arc::new(Self { runtime, servers, accounts, images, addresses, api, requests, auth, saved, answers }))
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
        let account = Arc::new(OpenAccount::new(account, self.saved.clone(), self.auth.clone()));
        let server = jellyfin::Library { requests: self.requests.clone(), credentials: account.clone() };
        let library = Arc::new(WithCaching::new(Arc::new(server), cache.clone()));

        let streams = jellyfin::Streams {
            api: self.api.clone(),
            requests: self.requests.clone(),
            credentials: account.clone(),
            addresses: self.addresses.clone(),
        };
        let reports = jellyfin::Reports { requests: self.requests.clone(), credentials: account.clone() };
        let reports = WithRefresh { reports: Arc::new(reports), changed: Arc::new(move || cache.invalidate()) };
        let playbacks = Starter::new(
            library.clone(),
            Arc::new(streams),
            Arc::new(reports),
            self.runtime.clone(),
            Arc::new(SystemTime::now),
        );

        let sheets = jellyfin::SheetFinder {
            api: self.api.clone(),
            credentials: account.clone(),
            addresses: self.addresses.clone(),
        };

        Arc::new(Session {
            library: Arc::new(Library::new(library, self.runtime.clone())),
            playbacks,
            sheets: Arc::new(sheets),
            account,
        })
    }
}

impl Client {
    /// The desktop runs its own work on it too. Not for Kotlin
    pub fn runtime(&self) -> &Handle {
        self.runtime.handle()
    }
}
