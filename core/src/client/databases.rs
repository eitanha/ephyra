//! The database files of the core, and which tables are in each.

use std::path::Path;

use crate::{
    account, cache,
    database::{Database, Schema},
    runtime::Runtime,
    server,
};

/// The servers and accounts of this device. One step for each version, and a step that was released never changes
const EPHYRA: Schema = Schema::Steps(&[
    &[server::TABLES, account::TABLES], // Accounts refer to servers, so they come second
    &[account::PICTURE],
]);

/// The stored answers of every account. A change to the tables, or to the JSON in them that old text would be misread
/// as, needs a new version
const CACHE: Schema = Schema::Disposable { version: 1, tables: cache::TABLES };

pub fn ephyra(folder: &Path, runtime: Runtime) -> Database {
    Database::new(folder.join("ephyra.db"), EPHYRA, runtime)
}

pub fn cache(folder: &Path, runtime: Runtime) -> Database {
    Database::new(folder.join("cache.db"), CACHE, runtime)
}

#[cfg(test)]
mod tests {
    use std::sync::Arc;

    use rusqlite::Connection;

    use super::*;
    use crate::{
        account::{Account, Store as _},
        server::{Server, Store as _},
    };

    /// What version 2 wrote. Every later version has to open it
    const VERSION_2: &str = "
        CREATE TABLE server (id TEXT PRIMARY KEY, name TEXT NOT NULL) STRICT;
        CREATE TABLE address (
            server TEXT NOT NULL REFERENCES server (id), address TEXT NOT NULL, UNIQUE (server, address)
        ) STRICT;
        CREATE TABLE account (
            id TEXT PRIMARY KEY, server TEXT NOT NULL REFERENCES server (id), name TEXT NOT NULL, picture TEXT
        ) STRICT;
        INSERT INTO server VALUES ('1', 'Home');
        INSERT INTO address VALUES ('1', 'http://home.lan:8096'), ('1', 'https://example.com');
        INSERT INTO account VALUES ('1/a', '1', 'alice', NULL);
        PRAGMA user_version = 2;
    ";

    fn stores(folder: &tempfile::TempDir, runtime: &Runtime) -> (Arc<server::SqliteStore>, account::SqliteStore) {
        let database = ephyra(folder.path(), runtime.clone());
        let servers = Arc::new(server::SqliteStore::new(database.clone()));
        (servers.clone(), account::SqliteStore::new(database, servers))
    }

    fn home() -> Server {
        let addresses = ["http://home.lan:8096", "https://example.com"].map(|address| address.parse().unwrap());
        Server { id: "1".into(), name: "Home".into(), addresses: addresses.into() }
    }

    fn account(id: &str, name: &str, server: Server) -> Account {
        Account { id: id.into(), name: name.into(), picture: None, server }
    }

    #[test]
    fn opens_the_file_of_an_older_version() {
        let folder = tempfile::tempdir().unwrap();
        Connection::open(folder.path().join("ephyra.db")).unwrap().execute_batch(VERSION_2).unwrap();
        let runtime = Runtime::start().unwrap();
        let (servers, accounts) = stores(&folder, &runtime);

        runtime.handle().block_on(async {
            assert_eq!(servers.all().await.unwrap(), [home()]);
            assert_eq!(accounts.all().await.unwrap(), [account("1/a", "alice", home())]);
        });
    }

    #[test]
    fn remembers_servers_and_accounts_after_a_restart() {
        let folder = tempfile::tempdir().unwrap();
        let cabin =
            Server { id: "2".into(), name: "Cabin".into(), addresses: vec!["https://cabin.org".parse().unwrap()] };

        for start in 0..2 {
            let runtime = Runtime::start().unwrap();
            let (servers, accounts) = stores(&folder, &runtime);

            runtime.handle().block_on(async {
                if start == 0 {
                    servers.save(&cabin).await.unwrap();
                    servers.save(&home()).await.unwrap();
                    accounts.save(&account("1/b", "bob", home())).await.unwrap();
                    accounts.save(&account("2/a", "alice", cabin.clone())).await.unwrap();
                }
                assert_eq!(servers.all().await.unwrap(), [cabin.clone(), home()]);
                let expected = [account("1/b", "bob", home()), account("2/a", "alice", cabin.clone())];
                assert_eq!(accounts.all().await.unwrap(), expected);
            });
        }
    }
}
