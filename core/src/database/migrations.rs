use include_dir::Dir;
use rusqlite::Connection;

/// The SQL that brings a file to its newest version, one piece for each version
#[derive(Clone)]
pub struct Migrations(Vec<&'static str>);

/// From a folder with `0001_name.sql`, `0002_name.sql` and so on. The number is the version that a file has after it
impl From<&'static Dir<'static>> for Migrations {
    /// Panics when a number is missing or there twice, since that would leave files in different shapes
    fn from(folder: &'static Dir<'static>) -> Self {
        let mut files: Vec<_> = folder.files().collect();
        files.sort_by_key(|file| file.path());

        for (index, file) in files.iter().enumerate() {
            let (name, number) = (file.path().display().to_string(), index + 1);
            assert!(name.starts_with(&format!("{number:04}_")), "{name} should be migration {number:04}");
        }
        Self(files.iter().map(|file| file.contents_utf8().expect("a migration is text")).collect())
    }
}

impl Migrations {
    /// Runs the ones that this file has not had yet. The file remembers how many those are
    pub(super) fn run(&self, connection: &mut Connection) -> rusqlite::Result<()> {
        let done: u32 = connection.pragma_query_value(None, "user_version", |row| row.get(0))?;

        for (sql, version) in self.0.iter().zip(1..).skip(done as usize) {
            let transaction = connection.transaction()?;
            transaction.execute_batch(sql)?;
            transaction.pragma_update(None, "user_version", version)?;
            transaction.commit()?;
        }
        Ok(())
    }
}

#[cfg(test)]
mod tests {
    use include_dir::{DirEntry, File};

    use super::*;

    #[test]
    fn they_run_in_the_order_of_their_numbers() {
        static FOLDER: Dir = Dir::new(
            "",
            &[DirEntry::File(File::new("0002_b.sql", b"second")), DirEntry::File(File::new("0001_a.sql", b"first"))],
        );

        assert_eq!(Migrations::from(&FOLDER).0, ["first", "second"]);
    }

    #[test]
    #[should_panic(expected = "0002_c.sql should be migration 0003")]
    fn two_with_the_same_number_are_refused() {
        static FOLDER: Dir = Dir::new(
            "",
            &[
                DirEntry::File(File::new("0001_a.sql", b"")),
                DirEntry::File(File::new("0002_b.sql", b"")),
                DirEntry::File(File::new("0002_c.sql", b"")),
            ],
        );

        let _ = Migrations::from(&FOLDER);
    }

    #[test]
    fn one_that_fails_keeps_those_before_it_and_runs_again() {
        let mut connection = Connection::open_in_memory().unwrap();
        let version = |connection: &Connection| -> u32 {
            connection.pragma_query_value(None, "user_version", |row| row.get(0)).unwrap()
        };
        let [first, second] = ["CREATE TABLE a (value TEXT)", "CREATE TABLE b (value TEXT)"];
        let [broken, third] = ["CREATE TABLE c (value TEXT); nonsense", "CREATE TABLE c (value TEXT)"];
        Migrations(vec![first]).run(&mut connection).unwrap();

        Migrations(vec![first, second, broken]).run(&mut connection).unwrap_err();
        assert_eq!(version(&connection), 2);

        // It would fail if a or b were made twice, or if half of the broken one had stayed
        Migrations(vec![first, second, third]).run(&mut connection).unwrap();
        assert_eq!(version(&connection), 3);
    }
}
