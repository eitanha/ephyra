use async_trait::async_trait;
use rusqlite::OptionalExtension;

use super::Store;
use crate::{byte_size::ByteSize, database::Database};

pub const TABLES: &str = "
    CREATE TABLE answer (
        id INTEGER PRIMARY KEY, -- The newest has the highest
        account TEXT NOT NULL,
        name TEXT NOT NULL,
        size INTEGER NOT NULL,
        value TEXT NOT NULL,
        UNIQUE (account, name)
    ) STRICT;
";

/// How much text to keep for one account. Provisional
const MAX_SIZE: ByteSize = ByteSize::from_mebibytes(16);

/// Keeps the answers of one account in a database
pub struct SqliteStore {
    database: Database,
    account_id: String,
}

impl SqliteStore {
    pub fn new(database: Database, account_id: &str) -> Self {
        Self { database, account_id: account_id.into() }
    }
}

#[async_trait]
impl Store for SqliteStore {
    async fn get(&self, key: &str) -> Option<String> {
        let (account_id, key) = (self.account_id.clone(), key.to_owned());
        let answer = self.database.run(move |database| {
            let sql = "SELECT value FROM answer WHERE account = ?1 AND name = ?2";
            database.query_row(sql, (account_id, key), |row| row.get(0)).optional()
        });
        answer.await.ok().flatten()
    }

    /// The new answer goes to the end, and the oldest ones make room for it
    async fn put(&self, key: &str, value: &str) {
        let (account_id, key, value) = (self.account_id.clone(), key.to_owned(), value.to_owned());
        let size = value.len() as i64;
        let written = self.database.run(move |database| {
            database.execute("DELETE FROM answer WHERE account = ?1 AND name = ?2", (&account_id, &key))?;
            database.execute(
                "INSERT INTO answer (account, name, size, value) VALUES (?1, ?2, ?3, ?4)",
                (&account_id, &key, size, &value),
            )?;
            database.execute(
                "DELETE FROM answer WHERE id IN (
                    SELECT id FROM (
                        SELECT id, sum(size) OVER (ORDER BY id DESC) AS total FROM answer WHERE account = ?1
                    ) WHERE total > ?2
                )",
                (&account_id, MAX_SIZE.as_bytes() as i64),
            )
        });
        // Logged already. Without a stored answer the page comes from the server
        let _ = written.await;
    }

    async fn clear(&self) {
        let account_id = self.account_id.clone();
        let cleared =
            self.database.run(move |database| database.execute("DELETE FROM answer WHERE account = ?1", [account_id]));
        let _ = cleared.await;
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::{database::Schema, runtime::Runtime};

    fn database(folder: &tempfile::TempDir, runtime: &Runtime) -> Database {
        let schema = Schema::Disposable { version: 1, tables: TABLES };
        Database::new(folder.path().join("test.db"), schema, runtime.clone())
    }

    fn of(account_id: &str, database: &Database) -> SqliteStore {
        SqliteStore::new(database.clone(), account_id)
    }

    #[test]
    fn each_account_has_its_own_answers_also_after_a_restart() {
        let folder = tempfile::tempdir().unwrap();
        {
            let runtime = Runtime::start().unwrap();
            let database = database(&folder, &runtime);
            runtime.handle().block_on(async {
                of("alice", &database).put("movies", "old").await;
                of("alice", &database).put("movies", "new").await;
                of("bob", &database).put("movies", "his").await;
            });
        }

        let runtime = Runtime::start().unwrap();
        let database = database(&folder, &runtime);
        let (alice, bob) = (of("alice", &database), of("bob", &database));
        runtime.handle().block_on(async {
            assert_eq!(alice.get("movies").await.as_deref(), Some("new"));
            alice.clear().await;
            assert_eq!(alice.get("movies").await, None);
            assert_eq!(bob.get("movies").await.as_deref(), Some("his"));
        });
    }

    #[test]
    fn the_oldest_answers_make_room() {
        let folder = tempfile::tempdir().unwrap();
        let runtime = Runtime::start().unwrap();
        let alice = of("alice", &database(&folder, &runtime));
        let big = "a".repeat(MAX_SIZE.as_bytes() as usize / 2 - 10);

        runtime.handle().block_on(async {
            alice.put("first", &big).await;
            alice.put("second", &big).await;
            alice.put("third", "small, but more than what is left").await;

            assert_eq!(alice.get("first").await, None);
            assert!(alice.get("second").await.is_some() && alice.get("third").await.is_some());
        });
    }
}
