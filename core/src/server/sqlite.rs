use async_trait::async_trait;
use rusqlite::{Row, Transaction};

use super::{Address, Server, Store};
use crate::{Error, database::Database};

pub const TABLES: &str = "
    CREATE TABLE server (
        id TEXT PRIMARY KEY,
        name TEXT NOT NULL
    ) STRICT;

    CREATE TABLE address (
        server TEXT NOT NULL REFERENCES server (id),
        address TEXT NOT NULL,
        UNIQUE (server, address)
    ) STRICT;
";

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
        self.database.run(all).await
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

    async fn delete(&self, id: &str) -> Result<(), Error> {
        let id = id.to_owned();
        self.database
            .run(move |database| {
                database.execute("DELETE FROM address WHERE server = ?", [&id])?;
                database.execute("DELETE FROM server WHERE id = ?", [&id])
            })
            .await?;
        Ok(())
    }
}

fn all(database: &Transaction) -> rusqlite::Result<Vec<Server>> {
    let mut servers = database.prepare("SELECT id, name FROM server ORDER BY rowid")?;
    let servers = servers.query_map((), |row| Ok((row.get(0)?, row.get(1)?)))?;

    servers.map(|server| with_addresses(database, server?)).collect()
}

fn with_addresses(database: &Transaction, (id, name): (String, String)) -> rusqlite::Result<Server> {
    let mut addresses = database.prepare("SELECT address FROM address WHERE server = ? ORDER BY rowid")?;
    let addresses = addresses.query_map([&id], address)?.collect::<Result<_, _>>()?;

    Ok(Server { id, name, addresses })
}

fn address(row: &Row) -> rusqlite::Result<Address> {
    let text: String = row.get(0)?;
    text.parse().map_err(|problem: String| {
        rusqlite::Error::FromSqlConversionFailure(0, rusqlite::types::Type::Text, problem.into())
    })
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::{database::Schema, runtime::Runtime};

    fn server(id: &str, addresses: &[&str]) -> Server {
        let addresses = addresses.iter().map(|address| address.parse().unwrap()).collect();
        Server { id: id.into(), name: format!("Server {id}"), addresses }
    }

    #[test]
    fn saving_again_adds_the_address() {
        let folder = tempfile::tempdir().unwrap();
        let runtime = Runtime::start().unwrap();
        let database = Database::new(folder.path().join("test.db"), Schema::Steps(&[&[TABLES]]), runtime.clone());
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
