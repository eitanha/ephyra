//! The database files of the core, and the tables in each.

use std::path::Path;

use include_dir::{Dir, include_dir};

use crate::{
    cache,
    database::{Database, Migrations, Schema},
    runtime::Runtime,
};

/// The tables of `ephyra.db`. A migration that was released never changes: a change is a new one
static EPHYRA: Dir = include_dir!("$CARGO_MANIFEST_DIR/migrations/ephyra");

/// The tables of `cache.db`. A change to them, or to the JSON in them that old text would be misread as, needs a new
/// version
const CACHE: Schema = Schema::Disposable { version: 3, tables: cache::TABLES };

/// The servers and accounts of this device
pub fn ephyra(folder: &Path, runtime: Runtime) -> Database {
    Database::new(folder.join("ephyra.db"), Schema::Migrated(Migrations::from(&EPHYRA)), runtime)
}

/// The stored answers of every account
pub fn cache(folder: &Path, runtime: Runtime) -> Database {
    Database::new(folder.join("cache.db"), CACHE, runtime)
}

#[cfg(test)]
mod tests {
    use std::sync::Arc;

    use aws_lc_rs::digest::{SHA256, digest};
    use rusqlite::Connection;

    use super::*;
    use crate::{
        account::{self, Account, Store as _},
        image::Image,
        server::{self, Server, Store as _},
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
        INSERT INTO account VALUES
            ('1/a', '1', 'alice', '{\"server\":\"1\",\"of\":\"a\",\"kind\":\"User\",\"tag\":\"3f\"}'),
            ('1/b', '1', 'bob', '{\"server\":\"1\",\"id\":\"UserImage?userId=b&tag=3f\"}');
        PRAGMA user_version = 2;
    ";

    /// Every migration, and the SHA-256 of its file
    const UNCHANGED: &[(&str, &str)] = &[
        ("0001_servers_and_accounts.sql", "99f6cd015202288c75193d3f322d0d8d9d5dea6cd491234637b156017a6d9fbc"),
        ("0002_account_picture.sql", "60e77d9924de7afa2e190e5dc1f0d3aea9b113427b2b198a6b373952bcb6a2ab"),
        ("0003_saved_stops.sql", "3b936b8b9930326abd4d80b04a503855e0b50edc7e760fbdcad3aa704bd9cd0a"),
    ];

    #[test]
    fn a_released_migration_never_changes() {
        for file in EPHYRA.files() {
            let name = file.path().display().to_string();
            let hash: String =
                digest(&SHA256, file.contents()).as_ref().iter().map(|byte| format!("{byte:02x}")).collect();

            assert!(
                UNCHANGED.contains(&(name.as_str(), hash.as_str())),
                "{name} is new or was changed. Was it released? Then undo the change and add a new migration, since \
                 devices that ran it do not run it again. If not, put it in UNCHANGED with {hash}"
            );
        }
        assert_eq!(EPHYRA.files().count(), UNCHANGED.len(), "a released migration is never deleted");
    }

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
        Account { id: id.into(), name: name.into(), image: None, server }
    }

    #[test]
    fn opens_the_file_of_an_older_version() {
        let folder = tempfile::tempdir().unwrap();
        Connection::open(folder.path().join("ephyra.db")).unwrap().execute_batch(VERSION_2).unwrap();
        let runtime = Runtime::start().unwrap();
        let (servers, accounts) = stores(&folder, &runtime);

        runtime.handle().block_on(async {
            assert_eq!(servers.all().await.unwrap(), [home()]);
            // Alice has no picture: it was written in another way at first. The first page asks the server for it
            let image = Image { server_id: "1".into(), id: "UserImage?userId=b&tag=3f".into() };
            let bob = Account { image: Some(image), ..account("1/b", "bob", home()) };
            assert_eq!(accounts.all().await.unwrap(), [account("1/a", "alice", home()), bob]);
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
