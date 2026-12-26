//! Opens a SQLite file, upgrades it, and runs jobs in it. Knows no tables. Private to the core.

mod migrations;
mod schema;

use std::{
    path::PathBuf,
    sync::{Arc, Mutex},
};

pub use migrations::Migrations;
use rusqlite::{Connection, ErrorCode, Transaction};
pub use schema::Schema;

use crate::{Error, runtime::Runtime};

/// One SQLite file. It is opened with the first job, so creating it holds nobody up at launch
#[derive(Clone)]
pub struct Database {
    file: Arc<File>,
    runtime: Runtime,
}

struct File {
    path: PathBuf,
    schema: Schema,
    connection: Mutex<Option<Connection>>,
}

impl Database {
    pub fn new(path: PathBuf, schema: Schema, runtime: Runtime) -> Self {
        Self { file: Arc::new(File { path, schema, connection: Mutex::default() }), runtime }
    }

    /// Runs a job in a transaction, so all of its changes happen or none do
    pub async fn run<T: Send + 'static>(
        &self,
        job: impl FnOnce(&Transaction) -> rusqlite::Result<T> + Send + 'static,
    ) -> Result<T, Error> {
        let file = self.file.clone();
        let result = self.runtime.run_blocking(move || file.run(job).map_err(Error::internal)).await;
        result.inspect_err(|error| tracing::error!("database: {error}"))
    }
}

impl File {
    fn run<T>(&self, job: impl FnOnce(&Transaction) -> rusqlite::Result<T>) -> rusqlite::Result<T> {
        let mut connection = self.connection.lock().unwrap();
        let open = match &mut *connection {
            Some(open) => open,
            closed => closed.insert(self.schema.open(&self.path)?),
        };

        let result = run_transaction(open, job);
        if result.as_ref().is_err_and(is_broken) {
            *connection = None;
            self.schema.discard(&self.path);
        }
        result
    }
}

fn run_transaction<T>(
    connection: &mut Connection,
    job: impl FnOnce(&Transaction) -> rusqlite::Result<T>,
) -> rusqlite::Result<T> {
    let transaction = connection.transaction()?;
    let result = job(&transaction)?;
    transaction.commit()?;
    Ok(result)
}

fn is_broken(error: &rusqlite::Error) -> bool {
    matches!(error.sqlite_error_code(), Some(ErrorCode::DatabaseCorrupt | ErrorCode::NotADatabase))
}

#[cfg(test)]
mod tests {
    use std::fs;

    use include_dir::{Dir, DirEntry};

    use super::*;

    const CREATE: DirEntry = DirEntry::File(include_dir::File::new("0001_a.sql", b"CREATE TABLE a (value TEXT)"));
    const MORE: DirEntry =
        DirEntry::File(include_dir::File::new("0002_more.sql", b"ALTER TABLE a ADD COLUMN more TEXT"));
    static FIRST: Dir = Dir::new("", &[CREATE]);
    static SECOND: Dir = Dir::new("", &[CREATE, MORE]);

    fn migrated(folder: &'static Dir<'static>) -> Schema {
        Schema::Migrated(folder.into())
    }

    fn disposable(version: u32) -> Schema {
        Schema::Disposable { version, tables: "CREATE TABLE a (value TEXT)" }
    }

    fn file(folder: &tempfile::TempDir, schema: Schema) -> File {
        File { path: folder.path().join("test.db"), schema, connection: Mutex::default() }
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
        add(&file(&folder, migrated(&FIRST))).unwrap();

        for _ in 0..2 {
            let newer = file(&folder, migrated(&SECOND));
            let row = newer.run(|database| {
                database.query_row("SELECT value, more FROM a", (), |row| Ok((row.get(0)?, row.get(1)?)))
            });
            assert_eq!(row, Ok(("kept".to_owned(), None::<String>)));
        }
    }

    #[test]
    fn a_job_that_fails_changes_nothing() {
        let folder = tempfile::tempdir().unwrap();
        let file = file(&folder, migrated(&FIRST));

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
