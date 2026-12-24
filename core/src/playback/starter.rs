use std::sync::Arc;

use tokio::sync::broadcast;

use super::{
    Clock, Config, PlayerBackend, Reports, Session, Start, Streams, Tracks, Wanted, playing::Playing,
    reporter::Reporter,
};
use crate::{
    Error,
    media::{Details, ItemId, Library, Version},
    runtime::Runtime,
};

/// How many items can start before an older playback looks which. It looks at once
const STARTED: usize = 16;

/// Starts playbacks: works out what to play, from where, and with which tracks
#[derive(Clone)]
pub struct Starter {
    library: Arc<dyn Library>,
    streams: Arc<dyn Streams>,
    reports: Arc<dyn Reports>,
    runtime: Runtime,
    clock: Clock,
    /// Every item that starts, so that an older playback of it stops reporting
    started: broadcast::Sender<ItemId>,
}

impl Starter {
    pub fn new(
        library: Arc<dyn Library>,
        streams: Arc<dyn Streams>,
        reports: Arc<dyn Reports>,
        runtime: Runtime,
        clock: Clock,
    ) -> Self {
        Self { library, streams, reports, runtime, clock, started: broadcast::Sender::new(STARTED) }
    }

    pub fn play(&self, item: ItemId, player: Arc<dyn PlayerBackend>, config: Config) -> Arc<Session> {
        let starting = self.clone().start(item, player.clone(), config);
        Session::start(starting, player, &self.runtime)
    }

    async fn start(
        self,
        item: ItemId,
        player: Arc<dyn PlayerBackend>,
        config: Config,
    ) -> Result<(Playing, Reporter), Error> {
        let details = self.library.details(&item).await?;
        let version = version(&details, config.version.as_deref())?;
        let tracks = config.tracks.unwrap_or(Tracks {
            audio: version.default_audio.or_else(|| Some(version.audio.first()?.index)),
            subtitles: version.default_subtitles,
        });
        let start = Start { position_ms: config.start_ms.unwrap_or(details.item.position_ms), paused: config.paused };

        let wanted = Wanted { item: item.clone(), version: version.id.clone(), tracks };
        let chosen = self.streams.choose(&wanted, &player.capabilities()).await?;

        // Nobody may listen, which is fine
        let _ = self.started.send(item);
        let reporter = Reporter { reports: self.reports, started: self.started.subscribe(), clock: self.clock };
        Ok((Playing::start(self.streams, player, wanted, chosen, start), reporter))
    }
}

/// The one with this id. Without it, or when it is gone, the first
fn version<'a>(details: &'a Details, id: Option<&str>) -> Result<&'a Version, Error> {
    let chosen = details.versions.iter().find(|version| Some(version.id.as_str()) == id);
    chosen
        .or(details.versions.first())
        .ok_or_else(|| Error::Unplayable { detail: format!("{} has no file", details.item.id) })
}
