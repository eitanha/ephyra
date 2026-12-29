use async_trait::async_trait;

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
            let mut stops = database.prepare("SELECT stop FROM stop WHERE account = ?1")?;
            stops.query_map([account_id], |row| row.get(0))?.collect::<rusqlite::Result<Vec<String>>>()
        });
        Ok(rows.await?.iter().filter_map(|json| from_json(json)).collect())
    }

    async fn save(&self, stop: &SavedStop) -> Result<(), Error> {
        let (account_id, item_id, json) = (self.account_id.clone(), stop.report.item_id.0.clone(), to_json(stop)?);
        let saved = self.database.run(move |database| {
            database.execute(
                "INSERT INTO stop (account, item, stop) SELECT id, ?2, ?3 FROM account WHERE id = ?1
                 ON CONFLICT (account, item) DO UPDATE SET stop = ?3",
                (account_id, item_id, json),
            )
        });
        saved.await.map(drop)
    }

    async fn delete(&self, stop: &SavedStop) -> Result<(), Error> {
        let (account_id, item_id, json) = (self.account_id.clone(), stop.report.item_id.0.clone(), to_json(stop)?);
        let deleted = self.database.run(move |database| {
            let sql = "DELETE FROM stop WHERE account = ?1 AND item = ?2 AND stop = ?3";
            database.execute(sql, (account_id, item_id, json))
        });
        deleted.await.map(drop)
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

    #[test]
    fn it_keeps_the_last_stop_of_each_item_as_long_as_the_account_is_there() {
        let folder = tempfile::tempdir().unwrap();
        let runtime = Runtime::start().unwrap();
        let schema = Schema::Migrated(Migrations::from(&MIGRATIONS));
        let database = Database::new(folder.path().join("test.db"), schema, runtime.clone());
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
}
