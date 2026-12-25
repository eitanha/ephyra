use async_trait::async_trait;
use rusqlite::{Row, Transaction};

use super::Database;
use crate::{
    Error,
    server::{Address, Known, Server},
};

/// The servers in `ephyra.db`
pub struct KnownServers(pub Database);

#[async_trait]
impl Known for KnownServers {
    async fn all(&self) -> Result<Vec<Server>, Error> {
        self.0.run(all).await
    }

    async fn save(&self, server: &Server) -> Result<(), Error> {
        let server = server.clone();
        self.0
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
        self.0
            .run(move |database| {
                database.execute("DELETE FROM address WHERE server = ?", [&id])?;
                database.execute("DELETE FROM server WHERE id = ?", [&id])
            })
            .await?;
        Ok(())
    }
}

pub(super) fn all(database: &Transaction) -> rusqlite::Result<Vec<Server>> {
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
