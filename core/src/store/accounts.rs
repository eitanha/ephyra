use async_trait::async_trait;

use super::{Database, servers};
use crate::{
    Error,
    account::{Account, Remembered},
};

/// The accounts in `ephyra.db`
pub struct RememberedAccounts(pub Database);

#[async_trait]
impl Remembered for RememberedAccounts {
    async fn all(&self) -> Result<Vec<Account>, Error> {
        self.0
            .run(|database| {
                let servers = servers::all(database)?;
                let mut accounts = database.prepare("SELECT id, name, picture, server FROM account ORDER BY rowid")?;
                let accounts = accounts.query_map((), |row| {
                    let (id, name, picture, server): (_, _, Option<String>, String) = row.try_into()?;
                    let picture = picture.and_then(|json| serde_json::from_str(&json).ok());
                    // Always there: the database refuses an account without its server
                    let server = servers.iter().find(|known| known.id == server).cloned();
                    Ok(server.map(|server| Account { id, name, picture, server }))
                })?;
                accounts.filter_map(Result::transpose).collect()
            })
            .await
    }

    async fn save(&self, account: &Account) -> Result<(), Error> {
        let (account, picture) = (account.clone(), picture(account)?);
        self.0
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
        self.0
            .run(move |database| {
                database.execute("UPDATE account SET name = ?2, picture = ?3 WHERE id = ?1", (&id, &name, &picture))
            })
            .await?;
        Ok(())
    }

    async fn delete(&self, id: &str) -> Result<(), Error> {
        let id = id.to_owned();
        self.0.run(move |database| database.execute("DELETE FROM account WHERE id = ?", [id])).await?;
        Ok(())
    }
}

fn picture(account: &Account) -> Result<Option<String>, Error> {
    account.picture.as_ref().map(serde_json::to_string).transpose().map_err(Error::internal)
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::{
        image::{self, Image},
        runtime::Runtime,
        server::{Known, Server},
        store::{KnownServers, ephyra},
    };

    fn server(id: &str, addresses: &[&str]) -> Server {
        let addresses = addresses.iter().map(|address| address.parse().unwrap()).collect();
        Server { id: id.into(), name: format!("Server {id}"), addresses }
    }

    fn account(id: &str, name: &str, server: Server) -> Account {
        let picture = Image { server: server.id.clone(), of: name.into(), kind: image::Kind::User, tag: "3f".into() };
        Account { id: id.into(), name: name.into(), picture: Some(picture), server }
    }

    #[test]
    fn remembers_servers_and_accounts_after_a_restart() {
        let folder = tempfile::tempdir().unwrap();
        let home = server("1", &["http://home.lan:8096"]);
        let cabin = server("2", &["https://cabin.example.com"]);

        for start in 0..2 {
            let runtime = Runtime::start().unwrap();
            let database = ephyra(folder.path(), runtime.clone());
            let (servers, accounts) = (KnownServers(database.clone()), RememberedAccounts(database));

            runtime.handle().block_on(async {
                if start == 0 {
                    servers.save(&cabin).await.unwrap();
                    servers.save(&home).await.unwrap();
                    accounts.save(&account("1/b", "bob", home.clone())).await.unwrap();
                    accounts.save(&account("2/a", "alice", cabin.clone())).await.unwrap();
                }
                assert_eq!(servers.all().await.unwrap(), [cabin.clone(), home.clone()]);
                let expected = [account("1/b", "bob", home.clone()), account("2/a", "alice", cabin.clone())];
                assert_eq!(accounts.all().await.unwrap(), expected);
            });
        }
    }

    #[test]
    fn saving_again_adds_the_address_and_changes_the_name() {
        let folder = tempfile::tempdir().unwrap();
        let runtime = Runtime::start().unwrap();
        let database = ephyra(folder.path(), runtime.clone());
        let (servers, accounts) = (KnownServers(database.clone()), RememberedAccounts(database));

        runtime.handle().block_on(async {
            servers.save(&server("1", &["http://home.lan:8096"])).await.unwrap();
            servers.save(&server("1", &["https://example.com"])).await.unwrap();
            let both = server("1", &["http://home.lan:8096", "https://example.com"]);
            assert_eq!(servers.all().await.unwrap(), std::slice::from_ref(&both));

            accounts.save(&account("1/a", "alice", both.clone())).await.unwrap();
            accounts.save(&account("1/a", "Alice", both.clone())).await.unwrap();
            assert_eq!(accounts.all().await.unwrap(), [account("1/a", "Alice", both)]);

            accounts.delete("1/a").await.unwrap();
            assert_eq!(accounts.all().await.unwrap(), []);
        });
    }

    #[test]
    fn a_server_is_only_deleted_without_its_accounts() {
        let folder = tempfile::tempdir().unwrap();
        let runtime = Runtime::start().unwrap();
        let database = ephyra(folder.path(), runtime.clone());
        let (servers, accounts) = (KnownServers(database.clone()), RememberedAccounts(database));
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
