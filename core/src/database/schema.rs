use std::{fs, path::Path};

use rusqlite::Connection;

use super::Migrations;

/// The tables of a file, and what happens to one that has others
#[derive(Clone)]
pub enum Schema {
    /// An older file gets the migrations it misses, and keeps what is in it
    Migrated(Migrations),
    /// For what can be lost: a file of another version, or a broken one, is deleted and made again
    Disposable { version: u32, tables: &'static str },
}

impl Schema {
    /// Opens a file, and gives it these tables if it does not have them yet
    pub(super) fn open(&self, path: &Path) -> rusqlite::Result<Connection> {
        match self {
            Self::Migrated(migrations) => migrate(path, migrations),
            Self::Disposable { version, tables } => {
                open_current(path, *version).or_else(|_| recreate(path, *version, tables))
            }
        }
    }

    /// Deletes a broken file if it can be lost, so that the next job makes a new one
    pub(super) fn discard(&self, path: &Path) {
        if let Self::Disposable { .. } = self {
            delete(path);
        }
    }
}

fn migrate(path: &Path, migrations: &Migrations) -> rusqlite::Result<Connection> {
    let mut connection = Connection::open(path)?;
    connection.pragma_update(None, "foreign_keys", true)?;
    migrations.run(&mut connection)?;
    Ok(connection)
}

/// The file as it is, if it is of this version
fn open_current(path: &Path, expected: u32) -> rusqlite::Result<Connection> {
    let connection = Connection::open(path)?;
    let version: u32 = connection.pragma_query_value(None, "user_version", |row| row.get(0))?;
    if version != expected {
        return Err(rusqlite::Error::InvalidQuery);
    }
    relax_durability(connection)
}

fn recreate(path: &Path, version: u32, tables: &str) -> rusqlite::Result<Connection> {
    delete(path);
    let connection = Connection::open(path)?;
    connection.execute_batch(tables)?;
    connection.pragma_update(None, "user_version", version)?;
    relax_durability(connection)
}

fn delete(path: &Path) {
    for suffix in ["", "-wal", "-shm", "-journal"] {
        // Most of them are not there
        let _ = fs::remove_file(format!("{}{suffix}", path.display()));
    }
}

/// Writes without waiting for the disk each time. After a power cut the newest answers may be gone
fn relax_durability(connection: Connection) -> rusqlite::Result<Connection> {
    connection.pragma_update(None, "journal_mode", "WAL")?;
    connection.pragma_update(None, "synchronous", "NORMAL")?;
    Ok(connection)
}
