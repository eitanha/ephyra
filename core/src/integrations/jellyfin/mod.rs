//! Jellyfin. `api` talks to its servers, and the rest implements the interfaces of the features with it.

pub mod api;
mod auth;
mod images;
mod items;
mod library;
mod problem;
mod profile;
mod reports;
mod requests;
mod servers;
mod streams;
mod versions;

pub use auth::ServerAuth;
pub use images::{ImageFinder, SheetFinder};
pub use library::ServerLibrary;
pub use reports::ServerReports;
pub use requests::Requests;
pub use servers::ServerFinder;
pub use streams::ServerStreams;

/// Milliseconds. A time below zero is one the server does not have
fn ms(ticks: Option<i64>) -> Option<u64> {
    let ticks = u64::try_from(ticks?).ok()?;
    Some(ticks / api::TICKS_PER_MS)
}

/// A number that makes no sense, such as a year below zero, is one the server does not have
fn number(json: Option<i64>) -> Option<u32> {
    json?.try_into().ok()
}
