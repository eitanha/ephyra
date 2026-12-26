use async_trait::async_trait;
use tokio_util::task::AbortOnDropHandle;

use super::{addresses, api, error, version::Version};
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
    fn candidates(&self, input: &str) -> Vec<Address> {
        addresses::candidates(input)
    }

    async fn info(&self, address: &Address) -> Result<Info, Error> {
        let request = fetch_info(self.api.clone(), address.clone());
        AbortOnDropHandle::new(self.runtime.spawn(request)).await.map_err(Error::internal)?
    }
}

async fn fetch_info(api: api::Client, address: Address) -> Result<Info, Error> {
    let (info, final_url) = api.public_info(address.url()).await.map_err(|error| to_info_error(error, &address))?;
    if info.product_name != "Jellyfin Server" {
        return Err(not_jellyfin(&format!("this is {:?}", info.product_name)));
    }

    let version: Version = info.version.parse().map_err(|error: String| not_jellyfin(&error))?;
    if version < Version::OLDEST {
        let detail = format!("the server has version {version}, and {} or newer is needed", Version::OLDEST);
        return Err(Error::OutdatedServer { detail });
    }

    let address = final_url.try_into().map_err(|error: String| not_jellyfin(&error))?;
    Ok(Info { id: info.id, name: info.server_name, version: version.to_string(), address })
}

/// Another program can answer at this address too. Then there is no Jellyfin server here, whatever it says
fn to_info_error(error: api::Error, address: &Address) -> Error {
    if let api::Error::Unreadable(what) = error {
        return not_jellyfin(&what);
    }
    match error::to_error(error, address) {
        Error::Unauthorized { detail } | Error::Forbidden { detail } | Error::NotFound { detail } => {
            not_jellyfin(&detail)
        }
        other => other,
    }
}

fn not_jellyfin(detail: &str) -> Error {
    Error::NotFound { detail: format!("no Jellyfin server here: {detail}") }
}
