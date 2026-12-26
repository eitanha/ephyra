use async_trait::async_trait;
use rusqlite::{Row, Transaction};

use super::{Address, Server, Store};
use crate::{Error, database::Database};

/// Keeps servers in a database
pub struct SqliteStore {
    database: Database,
}

impl SqliteStore {
    pub fn new(database: Database) -> Self {
        Self { database }
    }
}

#[async_trait]
impl Store for SqliteStore {
    async fn all(&self) -> Result<Vec<Server>, Error> {
        self.database.run(read_all).await
    }

    async fn save(&self, server: &Server) -> Result<(), Error> {
        let server = server.clone();
        self.database
            .run(move |database| {
                database.execute(
                    "INSERT INTO server (id, name) VALUES (?1, ?2) ON CONFLICT (id) DO UPDATE SET name = ?2",
                    (&server.id, &server.name),
                )?;
                for address in &server.addresses {
                    database.execute(
                        "INSERT OR IGNORE INTO address (server, address) VALUES (?1, ?2)",
                        (&server.id, address.to_string()),
                    )?;
                }
                Ok(())
            })
            .await
    }

    async fn delete(&self, server_id: &str) -> Result<(), Error> {
        let server_id = server_id.to_owned();
        self.database
            .run(move |database| {
                database.execute("DELETE FROM address WHERE server = ?", [&server_id])?;
                database.execute("DELETE FROM server WHERE id = ?", [&server_id])
            })
            .await?;
        Ok(())
    }
}

fn read_all(database: &Transaction) -> rusqlite::Result<Vec<Server>> {
    let mut servers = database.prepare("SELECT id, name FROM server ORDER BY rowid")?;
    let servers = servers.query_map((), |row| Ok((row.get(0)?, row.get(1)?)))?;

    servers.map(|server| read_server(database, server?)).collect()
}

fn read_server(database: &Transaction, (id, name): (String, String)) -> rusqlite::Result<Server> {
    let mut addresses = database.prepare("SELECT address FROM address WHERE server = ? ORDER BY rowid")?;
    let addresses = addresses.query_map([&id], read_address)?.collect::<Result<_, _>>()?;

    Ok(Server { id, name, addresses })
}

fn read_address(row: &Row) -> rusqlite::Result<Address> {
    let text: String = row.get(0)?;
    text.parse().map_err(|error: String| {
        rusqlite::Error::FromSqlConversionFailure(0, rusqlite::types::Type::Text, error.into())
    })
}

#[cfg(test)]
mod tests {
    use include_dir::{Dir, include_dir};

    use super::*;
    use crate::{database::Schema, runtime::Runtime};

    static MIGRATIONS: Dir = include_dir!("$CARGO_MANIFEST_DIR/migrations/ephyra");

    fn server(id: &str, addresses: &[&str]) -> Server {
        let addresses = addresses.iter().map(|address| address.parse().unwrap()).collect();
        Server { id: id.into(), name: format!("Server {id}"), addresses }
    }

    #[test]
    fn saving_again_adds_the_address() {
        let folder = tempfile::tempdir().unwrap();
        let runtime = Runtime::start().unwrap();
        let database =
            Database::new(folder.path().join("test.db"), Schema::Migrated((&MIGRATIONS).into()), runtime.clone());
        let store = SqliteStore::new(database);

        runtime.handle().block_on(async {
            store.save(&server("1", &["http://home.lan:8096"])).await.unwrap();
            store.save(&server("1", &["https://example.com"])).await.unwrap();

            let both = server("1", &["http://home.lan:8096", "https://example.com"]);
            assert_eq!(store.get("1").await, Ok(both.clone()));
            assert_eq!(store.all().await, Ok(vec![both]));

            store.delete("1").await.unwrap();
            assert_eq!(store.all().await, Ok(vec![]));
            assert!(matches!(store.get("1").await, Err(Error::NotFound { .. })));
        });
    }
}
