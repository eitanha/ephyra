use std::sync::Arc;

use super::{
    Clock, Config, PlayerBackend, Reports, SavedStops, Session, Start, StopSender, StreamRequest, Streams, Tracks,
    active_playback::ActivePlayback, reporter::Reporter,
};
use crate::{
    Error,
    library::{Details, ItemId, Source, Version},
    runtime::Runtime,
};

/// Starts playbacks: works out what to play, from where, and with which tracks
#[derive(Clone)]
pub struct Starter {
    /// As the server and the cache have it, without what is saved
    pub library: Arc<dyn Source>,
    pub streams: Arc<dyn Streams>,
    pub reports: Arc<dyn Reports>,
    pub stops: Arc<SavedStops>,
    pub sender: Arc<StopSender>,
    pub clock: Arc<dyn Clock>,
    pub runtime: Runtime,
}

impl Starter {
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
        // Before the library: when it is gone by then, the stored answer is out of date already
        let saved = self.stops.find(&item_id).await;
        let details = self.library.details(&item_id).await?;
        let version = select_version(&details, config.version_id.as_deref())?;
        let tracks = config.tracks.unwrap_or(Tracks {
            audio: version.default_audio.or_else(|| Some(version.audio.first()?.index)),
            subtitles: version.default_subtitles,
        });
        let position = saved.as_ref().map_or(details.item.position, |stop| stop.position(&details.item));
        let start = Start { position: config.start.unwrap_or(position), paused: config.paused };

        let request = StreamRequest { item_id, version_id: version.id.clone(), tracks };
        let selected = self.streams.select(&request, &player.capabilities()).await?;

        let reporter = Reporter {
            reports: self.reports,
            stops: self.stops,
            sender: self.sender,
            clock: self.clock,
            saved,
            server_position: details.item.position,
            series_id: details.item.series_id,
            season_id: details.item.season_id,
        };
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
