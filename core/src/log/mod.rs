//! Writes the log files. Everything is logged with `tracing`; this decides where it goes.

mod file;

use std::{io, panic, path::Path, sync::Mutex};

use tracing_subscriber::{Layer, filter::Targets, fmt::MakeWriter, layer::SubscriberExt, registry::LookupSpan};

pub use file::File;
use tracing::{Subscriber, level_filters::LevelFilter};

use crate::Error;

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
#[cfg_attr(feature = "uniffi", derive(uniffi::Enum), uniffi(name = "LogLevel"))]
pub enum Level {
    Error,
    Warn,
    Info,
    Debug,
}

pub struct Config {
    /// How much Ephyra's own code logs. Libraries never log more than `Info`
    pub level: Level,
    /// A second place to write to: the terminal or Logcat, in development builds
    pub also: Option<Box<dyn io::Write + Send>>,
}

impl Default for Config {
    fn default() -> Self {
        Self { level: Level::Info, also: None }
    }
}

/// Starts logging to files in `folder`, crashes included. Called once, before the `Client` is created
pub fn start(folder: &Path, config: Config) -> Result<(), Error> {
    let file = File::new(folder, file::Config::default()).map_err(Error::internal)?;

    let log = tracing_subscriber::registry()
        .with(lines(Mutex::new(file), config.level))
        .with(config.also.map(|place| lines(Mutex::new(place), config.level)));
    tracing::subscriber::set_global_default(log).map_err(Error::internal)?;

    log_panics();
    Ok(())
}

/// For what is logged outside Rust. `source` is the part of the app it comes from
pub fn write(level: Level, source: &str, message: &str) {
    match level {
        Level::Error => tracing::error!("{source}: {message}"),
        Level::Warn => tracing::warn!("{source}: {message}"),
        Level::Info => tracing::info!("{source}: {message}"),
        Level::Debug => tracing::debug!("{source}: {message}"),
    }
}

fn lines<S, W>(place: W, level: Level) -> impl Layer<S>
where
    S: Subscriber + for<'a> LookupSpan<'a>,
    W: for<'a> MakeWriter<'a> + Send + Sync + 'static,
{
    let levels = Targets::new().with_default(LevelFilter::INFO.min(level.into())).with_target("ephyra", level);
    tracing_subscriber::fmt::layer().with_ansi(false).with_writer(place).with_filter(levels)
}

fn log_panics() {
    let usual = panic::take_hook();

    panic::set_hook(Box::new(move |panic| {
        tracing::error!("{panic}");
        usual(panic);
    }));
}

impl From<Level> for LevelFilter {
    fn from(level: Level) -> Self {
        match level {
            Level::Error => Self::ERROR,
            Level::Warn => Self::WARN,
            Level::Info => Self::INFO,
            Level::Debug => Self::DEBUG,
        }
    }
}
