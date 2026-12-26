//! Known servers: finding them, and choosing which address to use.

mod address;
mod address_finder;
mod addresses;
mod connection;
mod finder;
mod logging;
#[expect(clippy::module_inception, reason = "the server itself, beside what is done with one")]
mod server;
mod servers;
mod sqlite;
mod store;
mod version;

pub use address::Address;
pub(crate) use address_finder::AddressFinder;
pub use addresses::Addresses;
pub(crate) use connection::{Connection, Failed};
pub use finder::{Finder, Info};
pub(crate) use logging::WithLogging;
pub use server::Server;
pub use servers::Servers;
pub(crate) use sqlite::SqliteStore;
pub use store::Store;
pub use version::Version;
