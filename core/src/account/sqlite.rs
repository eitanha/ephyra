use std::sync::Arc;

use async_trait::async_trait;
use rusqlite::Transaction;

use super::{Account, Store};
use crate::{
    Error,
    database::Database,
    server::{self, Server},
};

/// They refer to the tables of `server`, which have to be in the same file
pub const TABLES: &str = "
    CREATE TABLE account (
        id TEXT PRIMARY KEY,
        server TEXT NOT NULL REFERENCES server (id),
        name TEXT NOT NULL
    ) STRICT;
";

/// A change to an older file
pub const PICTURE: &str = "
    ALTER TABLE account ADD COLUMN picture TEXT; -- As JSON
";

/// Keeps accounts in a database, each with only the id of its server
pub struct SqliteStore {
    database: Database,
    servers: Arc<dyn server::Store>,
}

impl SqliteStore {
    pub fn new(database: Database, servers: Arc<dyn server::Store>) -> Self {
        Self { database, servers }
    }
}

#[async_trait]
impl Store for SqliteStore {
    async fn all(&self) -> Result<Vec<Account>, Error> {
        let rows = self.database.run(rows).await?;
        // After the accounts: a server is never deleted before the accounts on it
        let servers = self.servers.all().await?;

        Ok(rows.into_iter().filter_map(|row| row.on(&servers)).collect())
    }

    async fn save(&self, account: &Account) -> Result<(), Error> {
        let (account, picture) = (account.clone(), picture(account)?);
        self.database
            .run(move |database| {
                database.execute(
                    "INSERT INTO account (id, server, name, picture) VALUES (?1, ?2, ?3, ?4)
                     ON CONFLICT (id) DO UPDATE SET name = ?3, picture = ?4",
                    (&account.id, &account.server.id, &account.name, &picture),
                )?;
                Ok(())
            })
            .await
    }

    async fn update(&self, account: &Account) -> Result<(), Error> {
        let (id, name, picture) = (account.id.clone(), account.name.clone(), picture(account)?);
        self.database
            .run(move |database| {
                database.execute("UPDATE account SET name = ?2, picture = ?3 WHERE id = ?1", (&id, &name, &picture))
            })
            .await?;
        Ok(())
    }

    async fn delete(&self, id: &str) -> Result<(), Error> {
        let id = id.to_owned();
        self.database.run(move |database| database.execute("DELETE FROM account WHERE id = ?", [id])).await?;
        Ok(())
    }
}

/// An account as it is in the table
struct Row {
    id: String,
    name: String,
    picture: Option<String>,
    server: String,
}

impl Row {
    /// None when its server was deleted meanwhile, and the account with it
    fn on(self, servers: &[Server]) -> Option<Account> {
        let server = servers.iter().find(|server| server.id == self.server)?.clone();
        let picture = self.picture.and_then(|json| serde_json::from_str(&json).ok());
        Some(Account { id: self.id, name: self.name, picture, server })
    }
}

fn rows(database: &Transaction) -> rusqlite::Result<Vec<Row>> {
    let mut accounts = database.prepare("SELECT id, name, picture, server FROM account ORDER BY rowid")?;
    let accounts = accounts.query_map((), |row| {
        Ok(Row { id: row.get(0)?, name: row.get(1)?, picture: row.get(2)?, server: row.get(3)? })
    })?;
    accounts.collect()
}

fn picture(account: &Account) -> Result<Option<String>, Error> {
    account.picture.as_ref().map(serde_json::to_string).transpose().map_err(Error::internal)
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::{
        database::Schema,
        image::{self, Image},
        runtime::Runtime,
        server::Store as _,
    };

    fn server(id: &str, addresses: &[&str]) -> Server {
        let addresses = addresses.iter().map(|address| address.parse().unwrap()).collect();
        Server { id: id.into(), name: format!("Server {id}"), addresses }
    }

    fn account(id: &str, name: &str, server: Server) -> Account {
        let picture = Image { server: server.id.clone(), of: name.into(), kind: image::Kind::User, tag: "3f".into() };
        Account { id: id.into(), name: name.into(), picture: Some(picture), server }
    }

    fn stores(folder: &tempfile::TempDir, runtime: &Runtime) -> (Arc<server::SqliteStore>, SqliteStore) {
        let schema = Schema::Steps(&[&[server::TABLES, TABLES, PICTURE]]);
        let database = Database::new(folder.path().join("test.db"), schema, runtime.clone());
        let servers = Arc::new(server::SqliteStore::new(database.clone()));
        (servers.clone(), SqliteStore::new(database, servers))
    }

    #[test]
    fn saving_again_changes_the_name() {
        let folder = tempfile::tempdir().unwrap();
        let runtime = Runtime::start().unwrap();
        let (servers, accounts) = stores(&folder, &runtime);
        let home = server("1", &["http://home.lan:8096"]);

        runtime.handle().block_on(async {
            servers.save(&home).await.unwrap();
            accounts.save(&account("1/a", "alice", home.clone())).await.unwrap();
            accounts.save(&account("1/a", "Alice", home.clone())).await.unwrap();
            assert_eq!(accounts.all().await.unwrap(), [account("1/a", "Alice", home)]);

            accounts.delete("1/a").await.unwrap();
            assert_eq!(accounts.all().await.unwrap(), []);
        });
    }

    #[test]
    fn an_update_brings_no_account_back() {
        let folder = tempfile::tempdir().unwrap();
        let runtime = Runtime::start().unwrap();
        let (servers, accounts) = stores(&folder, &runtime);
        let home = server("1", &["http://home.lan:8096"]);

        runtime.handle().block_on(async {
            servers.save(&home).await.unwrap();
            accounts.update(&account("1/a", "alice", home)).await.unwrap();

            assert_eq!(accounts.all().await.unwrap(), []);
        });
    }

    #[test]
    fn a_server_is_only_deleted_without_its_accounts() {
        let folder = tempfile::tempdir().unwrap();
        let runtime = Runtime::start().unwrap();
        let (servers, accounts) = stores(&folder, &runtime);
        let home = server("1", &["http://home.lan:8096", "https://example.com"]);
        let cabin = server("2", &["https://cabin.example.com"]);

        runtime.handle().block_on(async {
            servers.save(&home).await.unwrap();
            servers.save(&cabin).await.unwrap();
            accounts.save(&account("1/a", "alice", home.clone())).await.unwrap();

            servers.delete("1").await.unwrap_err();
            assert_eq!(servers.all().await.unwrap(), [home, cabin.clone()], "with all of its addresses");

            accounts.delete("1/a").await.unwrap();
            servers.delete("1").await.unwrap();
            assert_eq!(servers.all().await.unwrap(), [cabin]);
        });
    }
}
