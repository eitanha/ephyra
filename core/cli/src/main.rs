//! Drives the core from a terminal, without any UI.

use std::{collections::HashMap, env, process::ExitCode, sync::Arc, sync::Mutex};

use ephyra_core::{
    Error,
    account::SecretStore,
    client::{Client, Device},
};

const USAGE: &str = "usage: ephyra-cli server <address>";

fn main() -> ExitCode {
    let words: Vec<String> = env::args().skip(1).collect();
    let words: Vec<&str> = words.iter().map(String::as_str).collect();

    let result = match words[..] {
        ["server", address] => server(address),
        _ => {
            eprintln!("{USAGE}");
            return ExitCode::from(2);
        }
    };
    if let Err(error) = result {
        eprintln!("{error}");
        return ExitCode::FAILURE;
    }
    ExitCode::SUCCESS
}

fn server(address: &str) -> Result<(), Error> {
    let folder = env::temp_dir().join("ephyra-cli");
    std::fs::create_dir_all(&folder).map_err(|error| Error::Internal { detail: error.to_string() })?;
    let device = Device { id: "ephyra-cli".into(), name: "Terminal".into() };

    let client = Client::new(Arc::new(Memory::default()), folder.display().to_string(), device)?;
    let server = client.runtime().block_on(client.servers().add(address.into()))?;

    println!("{} ({})", server.name, server.id);
    for address in server.addresses {
        println!("{address}");
    }
    Ok(())
}

/// Forgets every token when the command ends
#[derive(Default)]
struct Memory(Mutex<HashMap<String, String>>);

impl SecretStore for Memory {
    fn get(&self, key: String) -> Result<Option<String>, Error> {
        Ok(self.0.lock().unwrap().get(&key).cloned())
    }

    fn put(&self, key: String, value: String) -> Result<(), Error> {
        self.0.lock().unwrap().insert(key, value);
        Ok(())
    }

    fn delete(&self, key: String) -> Result<(), Error> {
        self.0.lock().unwrap().remove(&key);
        Ok(())
    }
}
