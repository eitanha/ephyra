use std::{fs, path::Path};

use rusqlite::Connection;

/// The tables of a file, and what happens to one that has others
#[derive(Clone, Copy)]
pub enum Schema {
    /// One step for each version. An older file gets the steps it misses, and keeps what is in it
    Steps(&'static [Step]),
    /// For what can be lost: a file of another version, or a broken one, is deleted and made again
    Disposable { version: u32, tables: &'static str },
}

/// The SQL of one version. Each part can come from another module
pub type Step = &'static [&'static str];

impl Schema {
    /// Opens a file, and gives it these tables if it does not have them yet
    pub(super) fn open(self, path: &Path) -> rusqlite::Result<Connection> {
        match self {
            Self::Steps(steps) => keep(path, steps),
            Self::Disposable { version, tables } => reuse(path, version).or_else(|_| replace(path, version, tables)),
        }
    }

    /// Deletes a broken file if it can be lost, so that the next job makes a new one
    pub(super) fn discard(self, path: &Path) {
        if let Self::Disposable { .. } = self {
            delete(path);
        }
    }
}

fn keep(path: &Path, steps: &[Step]) -> rusqlite::Result<Connection> {
    let mut connection = Connection::open(path)?;
    connection.pragma_update(None, "foreign_keys", true)?;

    let done = version(&connection)? as usize;
    for (index, step) in steps.iter().enumerate().skip(done) {
        let transaction = connection.transaction()?;
        transaction.execute_batch(&step.concat())?;
        transaction.pragma_update(None, "user_version", index as u32 + 1)?;
        transaction.commit()?;
    }
    Ok(connection)
}

/// The file as it is, if it is of this version
fn reuse(path: &Path, expected: u32) -> rusqlite::Result<Connection> {
    let connection = Connection::open(path)?;
    if version(&connection)? != expected {
        return Err(rusqlite::Error::InvalidQuery);
    }
    hurry(connection)
}

fn replace(path: &Path, version: u32, tables: &str) -> rusqlite::Result<Connection> {
    delete(path);
    let connection = Connection::open(path)?;
    connection.execute_batch(tables)?;
    connection.pragma_update(None, "user_version", version)?;
    hurry(connection)
}

fn delete(path: &Path) {
    for end in ["", "-wal", "-shm", "-journal"] {
        // Most of them are not there
        let _ = fs::remove_file(format!("{}{end}", path.display()));
    }
}

/// Writes without waiting for the disk each time. After a power cut the newest answers may be gone
fn hurry(connection: Connection) -> rusqlite::Result<Connection> {
    connection.pragma_update(None, "journal_mode", "WAL")?;
    connection.pragma_update(None, "synchronous", "NORMAL")?;
    Ok(connection)
}

fn version(connection: &Connection) -> rusqlite::Result<u32> {
    connection.pragma_query_value(None, "user_version", |row| row.get(0))
}
