use std::{
    fs,
    path::{Path, PathBuf},
    sync::{Arc, Mutex},
};

use rusqlite::{Connection, ErrorCode, Transaction};

use crate::{Error, runtime::Runtime};

/// One SQLite file. It is opened with the first job, so creating it holds nobody up at launch
#[derive(Clone)]
pub struct Database {
    file: Arc<File>,
    runtime: Runtime,
}

/// The tables of a file, and what happens to one that has others
#[derive(Clone, Copy)]
pub enum Shape {
    /// One step for each version. An older file gets the steps it misses, and keeps what is in it
    Steps(&'static [&'static str]),
    /// For what can be lost: a file of another version, or a broken one, is deleted and made again
    Disposable { version: u32, tables: &'static str },
}

impl Shape {
    /// Deletes a broken file if it can be lost, so that the next job makes a new one
    fn discard(self, path: &Path) {
        if let Self::Disposable { .. } = self {
            delete(path);
        }
    }
}

struct File {
    path: PathBuf,
    shape: Shape,
    connection: Mutex<Option<Connection>>,
}

impl Database {
    pub fn new(path: PathBuf, shape: Shape, runtime: Runtime) -> Self {
        Self { file: Arc::new(File { path, shape, connection: Mutex::default() }), runtime }
    }

    /// Runs a job in a transaction, so all of its changes happen or none do
    pub async fn run<T: Send + 'static>(
        &self,
        job: impl FnOnce(&Transaction) -> rusqlite::Result<T> + Send + 'static,
    ) -> Result<T, Error> {
        let file = self.file.clone();
        let answer = self.runtime.blocking(move || file.run(job).map_err(Error::internal)).await;
        answer.inspect_err(|error| tracing::error!("database: {error}"))
    }
}

impl File {
    fn run<T>(&self, job: impl FnOnce(&Transaction) -> rusqlite::Result<T>) -> rusqlite::Result<T> {
        let mut connection = self.connection.lock().unwrap();
        let open = match &mut *connection {
            Some(open) => open,
            closed => closed.insert(open(&self.path, self.shape)?),
        };

        let answer = transact(open, job);
        if answer.as_ref().is_err_and(is_broken) {
            *connection = None;
            self.shape.discard(&self.path);
        }
        answer
    }
}

fn transact<T>(
    connection: &mut Connection,
    job: impl FnOnce(&Transaction) -> rusqlite::Result<T>,
) -> rusqlite::Result<T> {
    let transaction = connection.transaction()?;
    let answer = job(&transaction)?;
    transaction.commit()?;
    Ok(answer)
}

fn open(path: &Path, shape: Shape) -> rusqlite::Result<Connection> {
    match shape {
        Shape::Steps(steps) => keep(path, steps),
        Shape::Disposable { version, tables } => reuse(path, version).or_else(|_| replace(path, version, tables)),
    }
}

fn keep(path: &Path, steps: &[&str]) -> rusqlite::Result<Connection> {
    let mut connection = Connection::open(path)?;
    connection.pragma_update(None, "foreign_keys", true)?;

    let done = version(&connection)? as usize;
    for (index, step) in steps.iter().enumerate().skip(done) {
        let transaction = connection.transaction()?;
        transaction.execute_batch(step)?;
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

fn is_broken(error: &rusqlite::Error) -> bool {
    matches!(error.sqlite_error_code(), Some(ErrorCode::DatabaseCorrupt | ErrorCode::NotADatabase))
}

#[cfg(test)]
mod tests {
    use super::*;

    const FIRST: &[&str] = &["CREATE TABLE a (value TEXT)"];
    const SECOND: &[&str] = &["CREATE TABLE a (value TEXT)", "ALTER TABLE a ADD COLUMN more TEXT"];

    fn disposable(version: u32) -> Shape {
        Shape::Disposable { version, tables: "CREATE TABLE a (value TEXT)" }
    }

    fn file(folder: &tempfile::TempDir, shape: Shape) -> File {
        File { path: folder.path().join("test.db"), shape, connection: Mutex::default() }
    }

    fn add(file: &File) -> rusqlite::Result<usize> {
        file.run(|database| database.execute("INSERT INTO a (value) VALUES ('kept')", ()))
    }

    fn count(file: &File) -> rusqlite::Result<u32> {
        file.run(|database| database.query_row("SELECT count(*) FROM a", (), |row| row.get(0)))
    }

    #[test]
    fn a_new_version_keeps_what_was_there() {
        let folder = tempfile::tempdir().unwrap();
        add(&file(&folder, Shape::Steps(FIRST))).unwrap();

        for _ in 0..2 {
            let newer = file(&folder, Shape::Steps(SECOND));
            let row = newer.run(|database| {
                database.query_row("SELECT value, more FROM a", (), |row| Ok((row.get(0)?, row.get(1)?)))
            });
            assert_eq!(row, Ok(("kept".to_owned(), None::<String>)));
        }
    }

    #[test]
    fn a_job_that_fails_changes_nothing() {
        let folder = tempfile::tempdir().unwrap();
        let file = file(&folder, Shape::Steps(FIRST));

        let failed = file.run(|database| {
            database.execute("INSERT INTO a VALUES ('half')", ())?;
            database.execute("INSERT INTO nowhere VALUES (1)", ())
        });

        assert!(failed.is_err());
        assert_eq!(count(&file), Ok(0));
    }

    #[test]
    fn a_disposable_file_is_kept_until_its_version_changes() {
        let folder = tempfile::tempdir().unwrap();
        add(&file(&folder, disposable(1))).unwrap();

        assert_eq!(count(&file(&folder, disposable(1))), Ok(1));
        assert_eq!(count(&file(&folder, disposable(2))), Ok(0));
    }

    #[test]
    fn a_disposable_file_that_breaks_later_is_made_again() {
        let folder = tempfile::tempdir().unwrap();
        let path = folder.path().join("test.db");
        add(&file(&folder, disposable(1))).unwrap();

        // Everything after the first page, which holds the version
        let mut bytes = fs::read(&path).unwrap();
        bytes[4096..].fill(0xAA);
        fs::write(&path, bytes).unwrap();

        let file = file(&folder, disposable(1));
        assert!(count(&file).is_err());
        assert_eq!(count(&file), Ok(0));
    }

    #[test]
    fn a_broken_disposable_file_is_made_again() {
        let folder = tempfile::tempdir().unwrap();
        fs::write(folder.path().join("test.db"), "this is no database, and it is long enough to be read as one")
            .unwrap();

        let file = file(&folder, disposable(1));
        assert_eq!(add(&file), Ok(1));
        assert_eq!(count(&file), Ok(1));
    }
}
