use std::time::Duration;

use async_trait::async_trait;
use serde::Deserialize;
use tokio_util::task::AbortOnDropHandle;

use super::problem;
use crate::{
    Error,
    runtime::Runtime,
    server::{Address, Finder, Info},
};

const PUBLIC_INFO: &str = "/System/Info/Public";

/// How long a server has to say who it is. Provisional
const ANSWER: Duration = Duration::from_secs(10);

/// Finds servers over HTTP
pub struct ServerFinder {
    connections: reqwest::Client,
    runtime: Runtime,
}

impl ServerFinder {
    pub fn new(connections: reqwest::Client, runtime: Runtime) -> Self {
        Self { connections, runtime }
    }
}

#[async_trait]
impl Finder for ServerFinder {
    async fn info(&self, address: &Address) -> Result<Info, Error> {
        let asked = ask(self.connections.clone(), address.clone());
        AbortOnDropHandle::new(self.runtime.spawn(asked)).await.map_err(Error::internal)?
    }
}

async fn ask(connections: reqwest::Client, address: Address) -> Result<Info, Error> {
    let request = connections.get(address.join(PUBLIC_INFO)).timeout(ANSWER);

    let response = request.send().await.map_err(|error| problem::sending(error, &address))?;
    let answered =
        Address::of(response.url(), PUBLIC_INFO).ok_or_else(|| not_jellyfin("it sent us to another page"))?;
    if !response.status().is_success() {
        return Err(refused(problem::answered(response).await));
    }

    let info: InfoJson = response.json().await.map_err(|error| problem::reading(error, not_jellyfin))?;
    info.at(answered)
}

/// Another program can answer at this address too. Then there is no Jellyfin server here, whatever it says
fn refused(problem: Error) -> Error {
    match problem {
        Error::Server { .. } => problem,
        other => not_jellyfin(other.detail()),
    }
}

fn not_jellyfin(detail: &str) -> Error {
    Error::NotFound { detail: format!("no Jellyfin server here: {detail}") }
}

#[derive(Deserialize)]
#[serde(rename_all = "PascalCase")]
struct InfoJson {
    id: String,
    server_name: String,
    version: String,
    product_name: String,
}

impl InfoJson {
    fn at(self, address: Address) -> Result<Info, Error> {
        if self.product_name != "Jellyfin Server" {
            return Err(not_jellyfin(&format!("this is {:?}", self.product_name)));
        }
        let version = self.version.parse().map_err(|error: String| not_jellyfin(&error))?;
        Ok(Info { id: self.id, name: self.server_name, version, address })
    }
}
