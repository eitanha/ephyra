//! Every Jellyfin rule of Ephyra. What each module does is in `docs/core/structure.md`.

pub mod account;
mod byte_size;
pub mod cache;
pub mod client;
mod database;
mod error;
pub mod image;
mod integrations;
pub mod library;
pub mod log;
pub mod playback;
mod runtime;
pub mod server;

pub use error::Error;

#[cfg(feature = "uniffi")]
uniffi::setup_scaffolding!();
