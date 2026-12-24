use std::{
    path::{Path, PathBuf},
    sync::{Arc, Mutex},
};

use rusqlite::{Connection, Transaction};

use crate::{Error, runtime::Runtime};

/// One SQLite file. It is opened with the first job, so creating it holds nobody up at launch
#[derive(Clone)]
pub struct Database {
    file: Arc<File>,
    runtime: Runtime,
}

struct File {
    path: PathBuf,
    steps: &'static [&'static str],
    connection: Mutex<Option<Connection>>,
}

impl Database {
    pub fn new(path: PathBuf, steps: &'static [&'static str], runtime: Runtime) -> Self {
        let file = File { path, steps, connection: Mutex::default() };
        Self { file: Arc::new(file), runtime }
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
        let connection = match &mut *connection {
            Some(open) => open,
            closed => closed.insert(open(&self.path, self.steps)?),
        };

        let transaction = connection.transaction()?;
        let answer = job(&transaction)?;
        transaction.commit()?;
        Ok(answer)
    }
}

fn open(path: &Path, steps: &[&str]) -> rusqlite::Result<Connection> {
    let mut connection = Connection::open(path)?;
    connection.pragma_update(None, "foreign_keys", true)?;

    let done: usize = connection.pragma_query_value(None, "user_version", |row| row.get::<_, u32>(0))? as usize;
    for (index, step) in steps.iter().enumerate().skip(done) {
        let transaction = connection.transaction()?;
        transaction.execute_batch(step)?;
        transaction.pragma_update(None, "user_version", index as u32 + 1)?;
        transaction.commit()?;
    }
    Ok(connection)
}

#[cfg(test)]
mod tests {
    use super::*;

    const FIRST: &[&str] = &["CREATE TABLE a (value TEXT)"];
    const SECOND: &[&str] = &["CREATE TABLE a (value TEXT)", "ALTER TABLE a ADD COLUMN more TEXT"];

    #[test]
    fn a_new_version_keeps_what_was_there() {
        let folder = tempfile::tempdir().unwrap();
        let path = folder.path().join("test.db");
        open(&path, FIRST).unwrap().execute("INSERT INTO a VALUES ('kept')", ()).unwrap();

        let newer = open(&path, SECOND).unwrap();
        let again = open(&path, SECOND).unwrap();

        for connection in [newer, again] {
            let row = connection.query_row("SELECT value, more FROM a", (), |row| Ok((row.get(0)?, row.get(1)?)));
            assert_eq!(row, Ok(("kept".to_owned(), None::<String>)));
        }
    }

    #[test]
    fn a_job_that_fails_changes_nothing() {
        let folder = tempfile::tempdir().unwrap();
        let file = File { path: folder.path().join("test.db"), steps: FIRST, connection: Mutex::default() };

        let failed = file.run(|database| {
            database.execute("INSERT INTO a VALUES ('half')", ())?;
            database.execute("INSERT INTO nowhere VALUES (1)", ())
        });

        assert!(failed.is_err());
        let count = file.run(|database| database.query_row("SELECT count(*) FROM a", (), |row| row.get::<_, u32>(0)));
        assert_eq!(count, Ok(0));
    }
}
