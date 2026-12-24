use std::sync::Arc;

use super::{Config, PlayerBackend, Reports, Session, Streams, Tracks, Wanted, playing::Playing, reporter::Reporter};
use crate::{
    Error,
    media::{Details, ItemId, Library, Version},
    runtime::Runtime,
};

/// Starts playbacks: works out what to play, from where, and with which tracks
pub struct Starter {
    pub library: Arc<dyn Library>,
    pub streams: Arc<dyn Streams>,
    pub reports: Arc<dyn Reports>,
    pub runtime: Runtime,
}

impl Starter {
    pub async fn play(
        &self,
        item: ItemId,
        player: Arc<dyn PlayerBackend>,
        config: Config,
    ) -> Result<Arc<Session>, Error> {
        let details = self.library.details(&item).await?;
        let version = version(&details, config.version.as_deref())?;
        let tracks = config.tracks.unwrap_or(Tracks {
            audio: version.default_audio.or_else(|| Some(version.audio.first()?.index)),
            subtitles: version.default_subtitles,
        });
        let start_ms = config.start_ms.unwrap_or(details.item.position_ms);

        let wanted = Wanted { item, version: version.id.clone(), tracks };
        let chosen = self.streams.choose(&wanted, &player.capabilities()).await?;

        let playing = Playing::start(self.streams.clone(), player.clone(), wanted, chosen, start_ms);
        Ok(Session::start(playing, player, Reporter(self.reports.clone()), &self.runtime))
    }
}

/// The one with this id. Without it, or when it is gone, the first
fn version<'a>(details: &'a Details, id: Option<&str>) -> Result<&'a Version, Error> {
    let chosen = details.versions.iter().find(|version| Some(version.id.as_str()) == id);
    chosen
        .or(details.versions.first())
        .ok_or_else(|| Error::Unplayable { detail: format!("{} has no file", details.item.id) })
}
