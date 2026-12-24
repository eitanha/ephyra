//! Drives the core from a terminal, without any UI.

use std::{env, process::ExitCode};

use ephyra_core::{Error, client::Client};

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
    let client = Client::new()?;
    let server = client.runtime().block_on(client.servers().add(address.into()))?;

    println!("{} ({})", server.name, server.id);
    for address in server.addresses {
        println!("{address}");
    }
    Ok(())
}
