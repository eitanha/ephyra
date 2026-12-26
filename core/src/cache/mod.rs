//! Stores answers, knows which are out of date, and wakes pages when something changes. Never asks the server.

#[expect(clippy::module_inception, reason = "the cache itself, beside where it keeps things")]
mod cache;
mod key;
mod memory;
mod sqlite;
mod store;

pub(crate) use cache::Cache;
pub use key::Key;
pub use memory::MemoryStore;
pub(crate) use sqlite::{SqliteStore, TABLES};
pub use store::{Store, StoreFactory};
