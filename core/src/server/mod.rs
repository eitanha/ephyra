//! Known servers: finding them, and choosing which address to use.

mod address;
mod addresses;
mod connection;
mod finder;
mod logging;
#[expect(clippy::module_inception, reason = "the server itself, beside what is done with one")]
mod server;
mod servers;
mod sqlite;
mod store;
mod working_addresses;

pub use address::Address;
pub use addresses::Addresses;
pub(crate) use connection::{Connection, SendError};
pub use finder::{Finder, Info};
pub(crate) use logging::WithLogging;
pub use server::Server;
pub use servers::Servers;
pub(crate) use sqlite::SqliteStore;
pub use store::Store;
pub(crate) use working_addresses::WorkingAddresses;
