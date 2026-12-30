use std::sync::Arc;

use tokio::sync::broadcast;

use super::{
    Clock, Config, PlayerBackend, Reports, Session, Start, StreamRequest, Streams, Tracks,
    active_playback::ActivePlayback, reporter::Reporter,
};
use crate::{
    Error,
    library::{Details, ItemId, Source, Version},
    runtime::Runtime,
};

/// How many items can start before an older playback looks which. It looks at once
const STARTED_CAPACITY: usize = 16;

/// Starts playbacks: works out what to play, from where, and with which tracks
#[derive(Clone)]
pub struct Starter {
    library: Arc<dyn Source>,
    streams: Arc<dyn Streams>,
    reports: Arc<dyn Reports>,
    runtime: Runtime,
    clock: Clock,
    /// Every item that starts, so that an older playback of it stops reporting
    started_items: broadcast::Sender<ItemId>,
}

impl Starter {
    pub fn new(
        library: Arc<dyn Source>,
        streams: Arc<dyn Streams>,
        reports: Arc<dyn Reports>,
        runtime: Runtime,
        clock: Clock,
    ) -> Self {
        Self { library, streams, reports, runtime, clock, started_items: broadcast::Sender::new(STARTED_CAPACITY) }
    }

    pub fn play(&self, item_id: ItemId, player: Arc<dyn PlayerBackend>, config: Config) -> Arc<Session> {
        let startup = self.clone().start(item_id, player.clone(), config);
        Session::start(startup, player, &self.runtime)
    }

    async fn start(
        self,
        item_id: ItemId,
        player: Arc<dyn PlayerBackend>,
        config: Config,
    ) -> Result<(ActivePlayback, Reporter), Error> {
        let details = self.library.details(&item_id).await?;
        let version = select_version(&details, config.version_id.as_deref())?;
        let defaults = Tracks {
            audio: version.default_audio.or_else(|| Some(version.audio.first()?.index)),
            subtitles: version.default_subtitles,
        };
        let tracks = config.selections.into_iter().fold(defaults, Tracks::with);
        let start = Start { position: config.start.unwrap_or(details.item.position), paused: config.paused };

        let request = StreamRequest { item_id: item_id.clone(), version_id: version.id.clone(), tracks };
        let selected = self.streams.select(&request, &player.capabilities()).await?;

        // Nobody may listen, which is fine
        let _ = self.started_items.send(item_id);
        let reporter =
            Reporter { reports: self.reports, started_items: self.started_items.subscribe(), clock: self.clock };
        Ok((ActivePlayback::start(self.streams, player, request, selected, start), reporter))
    }
}

/// The one with this id. Without it, or when it is gone, the first
fn select_version<'a>(details: &'a Details, version_id: Option<&str>) -> Result<&'a Version, Error> {
    let selected = details.versions.iter().find(|version| Some(version.id.as_str()) == version_id);
    selected
        .or(details.versions.first())
        .ok_or_else(|| Error::Unplayable { detail: format!("{} has no file", details.item.id) })
}
