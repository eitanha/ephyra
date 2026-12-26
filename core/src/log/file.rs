use std::{
    fs, io,
    path::{Path, PathBuf},
};

use crate::byte_size::ByteSize;

pub struct Config {
    /// Both files together fit in one upload to the server, which takes 1 MB
    pub max_size: ByteSize,
}

impl Default for Config {
    fn default() -> Self {
        Self { max_size: ByteSize::from_kilobytes(500) }
    }
}

/// Writes to `ephyra.log`. When it is full, it becomes `ephyra.old.log` and a new one starts
pub struct File {
    folder: PathBuf,
    config: Config,
    file: fs::File,
    size: u64,
}

impl File {
    pub fn new(folder: &Path, config: Config) -> io::Result<Self> {
        fs::create_dir_all(folder)?;
        let file = fs::File::options().create(true).append(true).open(folder.join("ephyra.log"))?;
        let size = file.metadata()?.len();

        Ok(Self { folder: folder.to_owned(), config, file, size })
    }

    fn rotate(&mut self) -> io::Result<()> {
        let current = self.folder.join("ephyra.log");
        fs::rename(&current, self.folder.join("ephyra.old.log"))?;

        self.file = fs::File::options().create(true).append(true).open(current)?;
        self.size = 0;
        Ok(())
    }
}

impl io::Write for File {
    fn write(&mut self, line: &[u8]) -> io::Result<usize> {
        let full = self.size > 0 && self.size + line.len() as u64 > self.config.max_size.as_bytes();
        if full {
            self.rotate()?;
        }
        let written = self.file.write(line)?;
        self.size += written as u64;
        Ok(written)
    }

    fn flush(&mut self) -> io::Result<()> {
        self.file.flush()
    }
}

#[cfg(test)]
mod tests {
    use std::io::Write;

    use super::*;

    fn read(folder: &Path, name: &str) -> String {
        fs::read_to_string(folder.join(name)).unwrap()
    }

    #[test]
    fn a_full_file_becomes_the_old_one() {
        let folder = tempfile::tempdir().unwrap();
        let mut log = File::new(folder.path(), Config { max_size: ByteSize::from_bytes(10) }).unwrap();

        for line in ["one..\n", "two..\n", "three\n"] {
            log.write_all(line.as_bytes()).unwrap();
        }

        assert_eq!(read(folder.path(), "ephyra.log"), "three\n");
        assert_eq!(read(folder.path(), "ephyra.old.log"), "two..\n");
    }

    #[test]
    fn goes_on_after_a_restart() {
        let folder = tempfile::tempdir().unwrap();

        for line in ["one\n", "two\n"] {
            File::new(folder.path(), Config { max_size: ByteSize::from_bytes(10) })
                .unwrap()
                .write_all(line.as_bytes())
                .unwrap();
        }

        assert_eq!(read(folder.path(), "ephyra.log"), "one\ntwo\n");
    }

    #[test]
    fn a_line_longer_than_a_file_is_still_written() {
        let folder = tempfile::tempdir().unwrap();
        let mut log = File::new(folder.path(), Config { max_size: ByteSize::from_bytes(3) }).unwrap();

        log.write_all(b"a long line\n").unwrap();

        assert_eq!(read(folder.path(), "ephyra.log"), "a long line\n");
    }
}
