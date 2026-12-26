//! Stores answers, knows which are out of date, and wakes pages when something changes. Never asks the server.

#[expect(clippy::module_inception, reason = "the cache itself, beside the library that uses it")]
mod cache;
mod key;
mod library;
mod memory;
mod sqlite;
mod store;

pub(crate) use cache::Cache;
pub use key::Key;
pub(crate) use library::Cached;
pub use memory::MemoryStore;
pub(crate) use sqlite::{SqliteStore, TABLES};
pub use store::{Store, Stores};
