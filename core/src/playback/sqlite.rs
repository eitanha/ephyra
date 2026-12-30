use async_trait::async_trait;
use rusqlite::OptionalExtension;

use super::{SavedStop, StopStore};
use crate::{Error, database::Database};

/// Keeps the stops of one account in a database
pub struct SqliteStopStore {
    database: Database,
    account_id: String,
}

impl SqliteStopStore {
    pub fn new(database: Database, account_id: String) -> Self {
        Self { database, account_id }
    }
}

#[async_trait]
impl StopStore for SqliteStopStore {
    async fn all(&self) -> Result<Vec<SavedStop>, Error> {
        let account_id = self.account_id.clone();
        let rows = self.database.run(move |database| {
            let mut stops = database.prepare("SELECT content FROM saved_stop WHERE account = ?1")?;
            stops.query_map([account_id], |row| row.get(0))?.collect::<rusqlite::Result<Vec<String>>>()
        });
        Ok(rows.await?.iter().filter_map(|json| from_json(json)).collect())
    }

    async fn save(&self, stop: &SavedStop) -> Result<(), Error> {
        let (account_id, item_id, json) = (self.account_id.clone(), stop.report.item_id.0.clone(), to_json(stop)?);
        let saved = self.database.run(move |database| {
            database.execute(
                "INSERT INTO saved_stop (account, item, content) SELECT id, ?2, ?3 FROM account WHERE id = ?1
                 ON CONFLICT (account, item) DO UPDATE SET content = ?3",
                (account_id, item_id, json),
            )
        });
        saved.await.map(drop)
    }

    async fn delete(&self, stop: &SavedStop) -> Result<(), Error> {
        let (account_id, stop) = (self.account_id.clone(), stop.clone());
        let deleted = self.database.run(move |database| {
            let row = (&account_id, &stop.report.item_id.0);
            let sql = "SELECT content FROM saved_stop WHERE account = ?1 AND item = ?2";
            let json: Option<String> = database.query_row(sql, row, |row| row.get(0)).optional()?;

            // Not compared as text: another version of the app can have written the same stop differently
            if json.and_then(|json| from_json(&json)).as_ref() == Some(&stop) {
                database.execute("DELETE FROM saved_stop WHERE account = ?1 AND item = ?2", row)?;
            }
            Ok(())
        });
        deleted.await
    }
}

/// One that cannot be read acts as if it were missing
fn from_json(json: &str) -> Option<SavedStop> {
    serde_json::from_str(json).inspect_err(|error| tracing::warn!("cannot read a saved stop: {error}")).ok()
}

fn to_json(stop: &SavedStop) -> Result<String, Error> {
    serde_json::to_string(stop).map_err(Error::internal)
}

#[cfg(test)]
mod tests {
    use std::sync::Arc;

    use include_dir::{Dir, include_dir};
    use rusqlite::Transaction;
    use tempfile::TempDir;

    use super::*;
    use crate::{
        account::{self, Account, Store as _},
        database::{Migrations, Schema},
        playback::fakes::stop,
        runtime::Runtime,
        server::{self, Server, Store as _},
    };

    static MIGRATIONS: Dir = include_dir!("$CARGO_MANIFEST_DIR/migrations/ephyra");

    fn account() -> Account {
        let server =
            Server { id: "1".into(), name: "Home".into(), addresses: vec!["http://home:8096".parse().unwrap()] };
        Account { id: "1/a".into(), name: "alice".into(), image: None, server }
    }

    fn open() -> (TempDir, Runtime, Database) {
        let folder = tempfile::tempdir().unwrap();
        let runtime = Runtime::start().unwrap();
        let schema = Schema::Migrated(Migrations::from(&MIGRATIONS));
        let database = Database::new(folder.path().join("test.db"), schema, runtime.clone());
        (folder, runtime, database)
    }

    #[test]
    fn it_keeps_the_last_stop_of_each_item_as_long_as_the_account_is_there() {
        let (_folder, runtime, database) = open();
        let servers = Arc::new(server::SqliteStore::new(database.clone()));
        let accounts = account::SqliteStore::new(database.clone(), servers.clone());
        let stops = SqliteStopStore::new(database, "1/a".into());
        let (old, new, other) = (stop("m1", 100, 0, &[60]), stop("m1", 200, 5, &[]), stop("m2", 300, 9, &[]));

        runtime.handle().block_on(async {
            stops.save(&old).await.unwrap();
            assert_eq!(stops.all().await.unwrap(), [], "nobody is signed in");

            servers.save(&account().server).await.unwrap();
            accounts.save(&account()).await.unwrap();
            for stop in [&old, &other, &new] {
                stops.save(stop).await.unwrap();
            }
            stops.delete(&old).await.unwrap();
            accounts.save(&account()).await.unwrap(); // Signed in again
            let mut saved = stops.all().await.unwrap();
            saved.sort_by_key(|stop| stop.stopped_at);
            assert_eq!(saved, [new.clone(), other]);

            stops.delete(&new).await.unwrap();
            assert_eq!(stops.all().await.unwrap().len(), 1);
            accounts.delete("1/a").await.unwrap();
            stops.save(&new).await.unwrap();
            assert_eq!(stops.all().await.unwrap(), []);
        });
    }

    /// As the first version with saved stops wrote it, in another order. When this fails, a new field needs a default
    #[test]
    fn what_an_older_version_saved_can_be_read_and_deleted() {
        const CONTENT: &str = r#"{"stopped_at":{"secs_since_epoch":1000,"nanos_since_epoch":5},"server_positions":[{"secs":60,"nanos":0}],"is_dated":true,"series_id":"s1","season_id":null,
            "report":{"item_id":"m1","version_id":"v1","tracks":{"audio":1,"subtitles":null},"stream_id":"p1","method":"Direct","position":{"secs":906,"nanos":0},"paused":false}}"#;
        let (_folder, runtime, database) = open();
        let stops = SqliteStopStore::new(database.clone(), "1/a".into());

        runtime.handle().block_on(async {
            let add = |database: &Transaction| {
                database.execute("INSERT INTO server (id, name) VALUES ('1', '')", ())?;
                database.execute("INSERT INTO account (id, server, name) VALUES ('1/a', '1', '')", ())?;
                database.execute("INSERT INTO saved_stop (account, item, content) VALUES ('1/a', 'm1', ?1)", [CONTENT])
            };
            database.run(add).await.unwrap();

            let saved = stops.all().await.unwrap();
            assert_eq!(saved[0].report.position.as_secs(), 906);
            stops.delete(&saved[0]).await.unwrap();
            assert_eq!(stops.all().await.unwrap(), []);
        });
    }
}
