//! Reads and writes SQLite. Private to the core.

mod accounts;
mod answers;
mod database;
mod servers;

use std::path::Path;

pub use accounts::RememberedAccounts;
pub use answers::Answers;
pub use database::{Database, Shape};
pub use servers::KnownServers;

use crate::runtime::Runtime;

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

/// `cache.db`. A change to it, or to the JSON in it that old text would be misread as, needs a new version
const CACHE: Shape = Shape::Disposable {
    version: 1,
    tables: "
    CREATE TABLE answer (
        id INTEGER PRIMARY KEY, -- The newest has the highest
        account TEXT NOT NULL,
        name TEXT NOT NULL,
        size INTEGER NOT NULL,
        value TEXT NOT NULL,
        UNIQUE (account, name)
    ) STRICT;
",
};

/// The servers and accounts of this device
pub fn ephyra(folder: &Path, runtime: Runtime) -> Database {
    Database::new(folder.join("ephyra.db"), Shape::Steps(EPHYRA), runtime)
}

/// The stored answers of every account
pub fn cache(folder: &Path, runtime: Runtime) -> Database {
    Database::new(folder.join("cache.db"), CACHE, runtime)
}
