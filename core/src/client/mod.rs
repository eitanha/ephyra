//! Creates everything in the core and connects it. The only module that names concrete types.

mod databases;
mod device;
mod images;
mod library;
mod session;

use std::{path::Path, sync::Arc};

pub use device::Device;
pub use images::Images;
pub use library::Library;
pub use session::Session;
use tokio::runtime::Handle;

use crate::{
    Error,
    account::{self, Accounts, Auth, ForgetServer, OpenAccount, SavedAccounts, SecretStore, SignIn, SignOut, Tokens},
    cache::{self, Cache, StoreFactory},
    database::Database,
    integrations::jellyfin::{
        self, AccountRequests, Clocks, HttpTransport, Requests, WithClocks,
        api::{self, Identity},
    },
    library::{Marks, WithCaching},
    playback::{
        CheckedStopSender, Reporter, ReporterFactory, SavedStops, SavedTracks, SqliteStopStore, Starter,
        WithForgottenStops, WithSavedStops, WithTrackChoices,
    },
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
    clocks: Arc<Clocks>,
    auth: Arc<dyn Auth>,
    saved: Arc<SavedAccounts>,
    caches: StoreFactory,
    database: Database,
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
        let server_store = Arc::new(server::SqliteStore::new(database.clone()));
        let account_store = Arc::new(account::SqliteStore::new(database.clone(), server_store.clone()));
        let saved = Arc::new(SavedAccounts::new(account_store, Tokens::new(secrets, runtime.clone())));

        let cache_database = databases::cache(Path::new(&folder), runtime.clone());
        let caches: StoreFactory =
            Arc::new(move |account_id| Arc::new(cache::SqliteStore::new(cache_database.clone(), account_id)));

        let finder = Arc::new(WithLogging::new(Arc::new(jellyfin::ServerFinder::new(api.clone(), runtime.clone()))));
        let addresses = Arc::new(WorkingAddresses::new(finder.clone(), server_store.clone()));
        let images = Arc::new(Images::new(Arc::new(jellyfin::ImageFinder::new(addresses.clone()))));
        let connection = Connection::new(addresses.clone(), runtime.clone());
        let clocks = Arc::<Clocks>::default();
        let transport = Arc::new(HttpTransport { api: api.clone(), connection });
        let transport = Arc::new(WithClocks { transport, clocks: clocks.clone() });
        let requests = Arc::new(Requests { transport, runtime: runtime.clone() });
        let auth: Arc<dyn Auth> = Arc::new(jellyfin::Auth { requests: requests.clone() });

        let servers = Arc::new(Servers::new(finder, server_store.clone()));
        let sign_in = SignIn { auth: auth.clone(), saved: saved.clone(), runtime: runtime.clone() };
        let sign_out =
            SignOut { auth: auth.clone(), saved: saved.clone(), caches: caches.clone(), runtime: runtime.clone() };
        let forget_server = ForgetServer {
            saved: saved.clone(),
            sign_out: sign_out.clone(),
            servers: server_store.clone(),
            addresses: addresses.clone(),
        };
        let accounts = Arc::new(Accounts {
            auth: auth.clone(),
            codes: Arc::new(jellyfin::Codes { requests: requests.clone(), runtime: runtime.clone() }),
            servers: server_store,
            saved: saved.clone(),
            sign_in,
            sign_out,
            forget_server,
            runtime: runtime.clone(),
        });

        Ok(Arc::new(Self {
            runtime,
            servers,
            accounts,
            images,
            addresses,
            api,
            requests,
            clocks,
            auth,
            saved,
            caches,
            database,
        }))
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
    pub fn open_session(&self, account_id: String) -> Arc<Session> {
        let cache = Arc::new(Cache::new((self.caches)(&account_id)));
        let stop_store = SqliteStopStore::new(self.database.clone(), account_id.clone());
        let account = Arc::new(OpenAccount::new(account_id, self.saved.clone(), self.auth.clone()));
        let account_requests =
            Arc::new(AccountRequests { requests: self.requests.clone(), credentials: account.clone() });
        let server = Arc::new(jellyfin::Library { account: account_requests.clone() });
        let choices = jellyfin::TrackChoiceStore { account: account_requests.clone() };
        let changed = cache.clone();
        let on_change: Arc<dyn Fn() + Send + Sync> = Arc::new(move || changed.invalidate());
        let saved_tracks = Arc::new(SavedTracks::new(Arc::new(choices), self.runtime.clone(), on_change.clone()));
        // Inside the cache, so that stored answers have the choices in them
        let source = WithTrackChoices { source: server.clone(), saved: saved_tracks.clone() };
        let library = Arc::new(WithCaching::new(Arc::new(source), cache));

        let streams = jellyfin::Streams {
            api: self.api.clone(),
            account: account_requests.clone(),
            credentials: account.clone(),
            addresses: self.addresses.clone(),
        };
        let reports = Arc::new(jellyfin::Reports { account: account_requests.clone() });
        let clock = Arc::new(jellyfin::Clock { clocks: self.clocks.clone(), credentials: account.clone() });

        let sender = CheckedStopSender { server, reports: reports.clone(), clock: clock.clone() };
        let stops = Arc::new(SavedStops::new(Arc::new(stop_store), Arc::new(sender), on_change.clone()));
        let reporter_stops = stops.clone();
        let reporter_clock = clock.clone();
        let reporters: ReporterFactory = Arc::new(move |item, saved| Reporter {
            reports: reports.clone(),
            stops: reporter_stops.clone(),
            clock: reporter_clock.clone(),
            saved,
            item,
        });
        let starter = Starter {
            library: library.clone(),
            streams: Arc::new(streams),
            stops: stops.clone(),
            reporters,
            runtime: self.runtime.clone(),
        };

        let marks = jellyfin::MarkStore { account: account_requests.clone(), clock };
        let marks = WithForgottenStops { store: Arc::new(marks), stops: stops.clone() };
        let marks = Marks { store: Arc::new(marks), runtime: self.runtime.clone(), on_change };
        let library = WithSavedStops { library, stops, runtime: self.runtime.clone() };

        let intros = jellyfin::IntroFinder { account: account_requests.clone() };
        let sheets = jellyfin::SheetFinder {
            api: self.api.clone(),
            credentials: account.clone(),
            addresses: self.addresses.clone(),
        };

        Arc::new(Session {
            library: Arc::new(Library::new(Arc::new(library))),
            marks: Arc::new(marks),
            saved_tracks,
            starter,
            intros: Arc::new(intros),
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
