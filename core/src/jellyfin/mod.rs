//! Talks to a Jellyfin server: HTTP, and its JSON. Private to the core.

mod finder;
mod problem;
mod tls;

use std::time::Duration;

pub use finder::ServerFinder;

use crate::Error;

/// How long to wait for a connection. Provisional
const CONNECT: Duration = Duration::from_secs(5);

/// The connections to every server
pub fn connections() -> Result<reqwest::Client, Error> {
    reqwest::Client::builder()
        .tls_backend_preconfigured(tls::config()?)
        .connect_timeout(CONNECT)
        .build()
        .map_err(Error::internal)
}
