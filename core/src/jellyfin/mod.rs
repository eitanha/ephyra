//! Talks to a Jellyfin server: HTTP, and its JSON. Private to the core.

mod auth;
mod exchange;
mod finder;
mod identity;
mod items;
mod library;
mod problem;
mod profile;
mod reports;
mod sheets;
mod streams;
mod tls;
mod versions;

use std::time::Duration;

pub use auth::ServerAuth;
pub use exchange::{Call, Exchange, Http, Logged, read};
pub use finder::ServerFinder;
pub use identity::{Device, Identity};
pub use library::ServerLibrary;
pub use reports::ServerReports;
pub use sheets::ServerSheets;
pub use streams::ServerStreams;

use crate::Error;

/// How long to wait for a connection. Provisional
const CONNECT: Duration = Duration::from_secs(5);

/// Jellyfin counts time in ticks of 100 nanoseconds
const TICKS_PER_MS: u64 = 10_000;

/// Milliseconds. A time below zero is one the server does not have
fn ms(ticks: Option<i64>) -> Option<u64> {
    let ticks = u64::try_from(ticks?).ok()?;
    Some(ticks / TICKS_PER_MS)
}

/// A number that makes no sense, such as a year below zero, is one the server does not have
fn number(json: Option<i64>) -> Option<u32> {
    json?.try_into().ok()
}

/// The connections to every server
pub fn connections() -> Result<reqwest::Client, Error> {
    reqwest::Client::builder()
        .tls_backend_preconfigured(tls::config()?)
        .connect_timeout(CONNECT)
        .build()
        .map_err(Error::internal)
}
