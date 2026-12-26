//! Packs the core for Android, and holds what only Android needs.

#[cfg(target_os = "android")]
mod certificates;
#[cfg(target_os = "android")]
mod logcat;

use std::path::Path;

use ephyra_core::{
    Error,
    log::{self, Level},
};

uniffi::setup_scaffolding!();
ephyra_core::uniffi_reexport_scaffolding!();

/// Starts the core's log in `folder`. A development build logs more, and to Logcat too
#[uniffi::export]
pub fn start_log(folder: String, development: bool) -> Result<(), Error> {
    log::start(Path::new(&folder), if development { development_log() } else { log::Config::default() })
}

/// Adds a line from Kotlin to the core's log
#[uniffi::export]
pub fn log(level: Level, source: String, message: String) {
    log::write(level, &source, &message);
}

#[cfg(target_os = "android")]
fn development_log() -> log::Config {
    log::Config { level: Level::Debug, extra_writer: Some(Box::new(logcat::Logcat)) }
}

#[cfg(not(target_os = "android"))]
fn development_log() -> log::Config {
    log::Config { level: Level::Debug, extra_writer: Some(Box::new(std::io::stderr())) }
}
