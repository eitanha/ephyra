//! Every Jellyfin rule of Ephyra. What each module does is in `docs/core/structure.md`.

pub mod client;
mod error;
mod jellyfin;
pub mod log;
mod runtime;
pub mod server;

pub use error::Error;

#[cfg(feature = "uniffi")]
uniffi::setup_scaffolding!();
