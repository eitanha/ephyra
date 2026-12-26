use std::sync::Arc;

use async_trait::async_trait;
use rusqlite::Transaction;

use super::{Account, Store};
use crate::{
    Error,
    database::Database,
    server::{self, Server},
};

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

        Ok(rows.into_iter().filter_map(|row| row.into_account(&servers)).collect())
    }

    async fn save(&self, account: &Account) -> Result<(), Error> {
        let (account, image) = (account.clone(), image_json(account)?);
        self.database
            .run(move |database| {
                database.execute(
                    "INSERT INTO account (id, server, name, picture) VALUES (?1, ?2, ?3, ?4)
                     ON CONFLICT (id) DO UPDATE SET name = ?3, picture = ?4",
                    (&account.id, &account.server.id, &account.name, &image),
                )?;
                Ok(())
            })
            .await
    }

    async fn update(&self, account: &Account) -> Result<(), Error> {
        let (id, name, image) = (account.id.clone(), account.name.clone(), image_json(account)?);
        self.database
            .run(move |database| {
                database.execute("UPDATE account SET name = ?2, picture = ?3 WHERE id = ?1", (&id, &name, &image))
            })
            .await?;
        Ok(())
    }

    async fn delete(&self, account_id: &str) -> Result<(), Error> {
        let account_id = account_id.to_owned();
        self.database.run(move |database| database.execute("DELETE FROM account WHERE id = ?", [account_id])).await?;
        Ok(())
    }
}

/// An account as it is in the table
struct Row {
    id: String,
    name: String,
    image: Option<String>,
    server_id: String,
}

impl Row {
    /// None when its server was deleted meanwhile, and the account with it
    fn into_account(self, servers: &[Server]) -> Option<Account> {
        let server = servers.iter().find(|server| server.id == self.server_id)?.clone();
        let image = self.image.and_then(|json| serde_json::from_str(&json).ok());
        Some(Account { id: self.id, name: self.name, image, server })
    }
}

fn rows(database: &Transaction) -> rusqlite::Result<Vec<Row>> {
    let mut accounts = database.prepare("SELECT id, name, picture, server FROM account ORDER BY rowid")?;
    let accounts = accounts.query_map((), |row| {
        Ok(Row { id: row.get(0)?, name: row.get(1)?, image: row.get(2)?, server_id: row.get(3)? })
    })?;
    accounts.collect()
}

fn image_json(account: &Account) -> Result<Option<String>, Error> {
    account.image.as_ref().map(serde_json::to_string).transpose().map_err(Error::internal)
}

#[cfg(test)]
mod tests {
    use include_dir::{Dir, include_dir};

    use super::*;
    use crate::{database::Schema, image::Image, runtime::Runtime, server::Store as _};

    static MIGRATIONS: Dir = include_dir!("$CARGO_MANIFEST_DIR/migrations/ephyra");

    fn server(id: &str, addresses: &[&str]) -> Server {
        let addresses = addresses.iter().map(|address| address.parse().unwrap()).collect();
        Server { id: id.into(), name: format!("Server {id}"), addresses }
    }

    fn account(id: &str, name: &str, server: Server) -> Account {
        let image = Image { server_id: server.id.clone(), id: format!("{name}?tag=3f") };
        Account { id: id.into(), name: name.into(), image: Some(image), server }
    }

    fn stores(folder: &tempfile::TempDir, runtime: &Runtime) -> (Arc<server::SqliteStore>, SqliteStore) {
        let schema = Schema::Migrated((&MIGRATIONS).into());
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
