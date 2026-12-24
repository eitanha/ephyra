//! Creates everything in the core and connects it. The only module that names concrete types.

use std::sync::Arc;

use tokio::runtime::Handle;

use crate::{
    Error,
    jellyfin::{self, ServerFinder},
    runtime::Runtime,
    server::{Logged, Servers},
};

/// The core, as an app sees it. Each app creates one at launch and keeps it for the life of the process
#[cfg_attr(feature = "uniffi", derive(uniffi::Object))]
pub struct Client {
    runtime: Runtime,
    servers: Arc<Servers>,
}

#[cfg_attr(feature = "uniffi", uniffi::export)]
impl Client {
    #[cfg_attr(feature = "uniffi", uniffi::constructor)]
    pub fn new() -> Result<Arc<Self>, Error> {
        let runtime = Runtime::start()?;
        let connections = jellyfin::connections()?;

        let finder = Logged::new(Arc::new(ServerFinder::new(connections, runtime.clone())));
        let servers = Arc::new(Servers::new(Arc::new(finder)));

        Ok(Arc::new(Self { runtime, servers }))
    }

    pub fn servers(&self) -> Arc<Servers> {
        self.servers.clone()
    }
}

impl Client {
    /// The desktop runs its own work on it too. Not for Kotlin
    pub fn runtime(&self) -> &Handle {
        self.runtime.handle()
    }
}
