//! Jellyfin. `api` talks to its servers, and the rest implements the interfaces of the features with it.

pub mod api;
mod auth;
mod images;
mod library;
mod problem;
mod profile;
mod reports;
mod requests;
mod servers;
mod streams;

pub use auth::ServerAuth;
pub use images::{ImageFinder, SheetFinder};
pub use library::Library;
pub use reports::ServerReports;
pub use requests::Requests;
pub use servers::ServerFinder;
pub use streams::ServerStreams;
