//! Every Jellyfin rule of Ephyra. What each module does is in `docs/core/structure.md`.

pub mod account;
pub mod client;
mod error;
mod jellyfin;
pub mod log;
mod runtime;
pub mod server;
mod store;

pub use error::Error;

#[cfg(feature = "uniffi")]
uniffi::setup_scaffolding!();
