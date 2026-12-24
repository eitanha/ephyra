//! Reads and writes SQLite. Private to the core.

mod accounts;
mod database;
mod servers;

pub use accounts::RememberedAccounts;
pub use database::Database;
pub use servers::KnownServers;

/// Turns `ephyra.db` into its newest shape, one step for each version. A step that was released never changes
const EPHYRA: &[&str] = &[
    "
    CREATE TABLE server (
        id TEXT PRIMARY KEY,
        name TEXT NOT NULL
    ) STRICT;

    CREATE TABLE address (
        server TEXT NOT NULL REFERENCES server (id),
        address TEXT NOT NULL,
        UNIQUE (server, address)
    ) STRICT;

    CREATE TABLE account (
        id TEXT PRIMARY KEY,
        server TEXT NOT NULL REFERENCES server (id),
        name TEXT NOT NULL
    ) STRICT;
",
    "
    ALTER TABLE account ADD COLUMN picture TEXT; -- As JSON
",
];

/// The servers and accounts of this device
pub fn ephyra(folder: &std::path::Path, runtime: crate::runtime::Runtime) -> Database {
    Database::new(folder.join("ephyra.db"), EPHYRA, runtime)
}
