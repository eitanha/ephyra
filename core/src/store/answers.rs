use async_trait::async_trait;
use rusqlite::OptionalExtension;

use super::Database;
use crate::cache::Storage;

/// How much text to keep for one account, in bytes. Provisional
const KEEP: i64 = 16 * 1024 * 1024;

/// One account's answers in `cache.db`
pub struct Answers {
    pub database: Database,
    pub account: String,
}

#[async_trait]
impl Storage for Answers {
    async fn get(&self, key: &str) -> Option<String> {
        let (account, key) = (self.account.clone(), key.to_owned());
        let answer = self.database.run(move |database| {
            let sql = "SELECT value FROM answer WHERE account = ?1 AND name = ?2";
            database.query_row(sql, (account, key), |row| row.get(0)).optional()
        });
        answer.await.ok().flatten()
    }

    /// The new answer goes to the end, and the oldest ones make room for it
    async fn put(&self, key: &str, value: &str) {
        let (account, key, value) = (self.account.clone(), key.to_owned(), value.to_owned());
        let size = value.len() as i64;
        let stored = self.database.run(move |database| {
            database.execute("DELETE FROM answer WHERE account = ?1 AND name = ?2", (&account, &key))?;
            database.execute(
                "INSERT INTO answer (account, name, size, value) VALUES (?1, ?2, ?3, ?4)",
                (&account, &key, size, &value),
            )?;
            database.execute(
                "DELETE FROM answer WHERE id IN (
                    SELECT id FROM (
                        SELECT id, sum(size) OVER (ORDER BY id DESC) AS total FROM answer WHERE account = ?1
                    ) WHERE total > ?2
                )",
                (&account, KEEP),
            )
        });
        // Logged already. Without a stored answer the page comes from the server
        let _ = stored.await;
    }

    async fn clear(&self) {
        let account = self.account.clone();
        let cleared =
            self.database.run(move |database| database.execute("DELETE FROM answer WHERE account = ?1", [account]));
        let _ = cleared.await;
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::{runtime::Runtime, store::cache};

    fn answers(database: &Database, account: &str) -> Answers {
        Answers { database: database.clone(), account: account.into() }
    }

    #[test]
    fn each_account_has_its_own_answers_also_after_a_restart() {
        let folder = tempfile::tempdir().unwrap();
        {
            let runtime = Runtime::start().unwrap();
            let database = cache(folder.path(), runtime.clone());
            runtime.handle().block_on(async {
                answers(&database, "alice").put("movies", "old").await;
                answers(&database, "alice").put("movies", "new").await;
                answers(&database, "bob").put("movies", "his").await;
            });
        }

        let runtime = Runtime::start().unwrap();
        let database = cache(folder.path(), runtime.clone());
        let (alice, bob) = (answers(&database, "alice"), answers(&database, "bob"));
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
        let alice = answers(&cache(folder.path(), runtime.clone()), "alice");
        let big = "a".repeat(KEEP as usize / 2 - 10);

        runtime.handle().block_on(async {
            alice.put("first", &big).await;
            alice.put("second", &big).await;
            alice.put("third", "small, but more than what is left").await;

            assert_eq!(alice.get("first").await, None);
            assert!(alice.get("second").await.is_some() && alice.get("third").await.is_some());
        });
    }
}
