use async_trait::async_trait;
use tokio_util::task::AbortOnDropHandle;

use super::{api, problem};
use crate::{
    Error,
    runtime::Runtime,
    server::{Address, Finder, Info},
};

/// Finds servers over HTTP
pub struct ServerFinder {
    api: api::Client,
    runtime: Runtime,
}

impl ServerFinder {
    pub fn new(api: api::Client, runtime: Runtime) -> Self {
        Self { api, runtime }
    }
}

#[async_trait]
impl Finder for ServerFinder {
    async fn info(&self, address: &Address) -> Result<Info, Error> {
        let asked = ask(self.api.clone(), address.clone());
        AbortOnDropHandle::new(self.runtime.spawn(asked)).await.map_err(Error::internal)?
    }
}

async fn ask(api: api::Client, address: Address) -> Result<Info, Error> {
    let (info, answered) = api.public_info(address.url()).await.map_err(|error| refused(error, &address))?;
    if info.product_name != "Jellyfin Server" {
        return Err(not_jellyfin(&format!("this is {:?}", info.product_name)));
    }

    let version = info.version.parse().map_err(|error: String| not_jellyfin(&error))?;
    let address = answered.try_into().map_err(|error: String| not_jellyfin(&error))?;
    Ok(Info { id: info.id, name: info.server_name, version, address })
}

/// Another program can answer at this address too. Then there is no Jellyfin server here, whatever it says
fn refused(error: api::Error, address: &Address) -> Error {
    if let api::Error::Unreadable(what) = error {
        return not_jellyfin(&what);
    }
    match problem::error(error, address) {
        Error::Unauthorized { detail } | Error::Forbidden { detail } | Error::NotFound { detail } => {
            not_jellyfin(&detail)
        }
        other => other,
    }
}

fn not_jellyfin(detail: &str) -> Error {
    Error::NotFound { detail: format!("no Jellyfin server here: {detail}") }
}
