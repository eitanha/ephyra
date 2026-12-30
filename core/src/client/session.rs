use std::sync::Arc;

use super::{Library, Marks, TrackMemory};
use crate::{
    Error,
    account::{Account, OpenAccount},
    image::{Previews, Sheet, SheetFinder},
    library::ItemId,
    playback::{self, Intro, IntroFinder, PlayerBackend, Starter},
};

/// One user's open account. It is theirs for life: another user gets another session
#[cfg_attr(feature = "uniffi", derive(uniffi::Object), uniffi(name = "CoreSession"))]
pub struct Session {
    pub(super) library: Arc<Library>,
    pub(super) marks: Arc<Marks>,
    pub(super) track_memory: Arc<TrackMemory>,
    pub(super) starter: Starter,
    pub(super) intros: Arc<dyn IntroFinder>,
    pub(super) sheets: Arc<dyn SheetFinder>,
    pub(super) account: Arc<OpenAccount>,
}

#[cfg_attr(feature = "uniffi", uniffi::export(name = "CoreSession"))]
impl Session {
    pub fn library(&self) -> Arc<Library> {
        self.library.clone()
    }

    pub fn marks(&self) -> Arc<Marks> {
        self.marks.clone()
    }

    pub fn track_memory(&self) -> Arc<TrackMemory> {
        self.track_memory.clone()
    }

    /// Plays an item on the platform's player. It returns at once, and what goes wrong comes out of
    /// `wait_until_finished`
    pub fn play(
        &self,
        item_id: ItemId,
        player: Arc<dyn PlayerBackend>,
        config: playback::Config,
    ) -> Arc<playback::Session> {
        self.starter.play(item_id, player, config)
    }

    /// Where the intro of a file is. None when the server has not marked it
    pub async fn intro(&self, version_id: String) -> Result<Option<Intro>, Error> {
        self.intros.intro(&version_id).await
    }

    /// Where to download a sheet of previews. The first is 0
    pub async fn preview_sheet(&self, previews: Previews, index: u32) -> Result<Sheet, Error> {
        self.sheets.sheet(&previews, index).await
    }

    /// The account, as this device knows it
    pub async fn saved_account(&self) -> Result<Account, Error> {
        self.account.saved().await.cloned()
    }

    /// The account, as the server has it now. `Unauthorized` when the user has to sign in again
    pub async fn account(&self) -> Result<Account, Error> {
        self.account.current().await
    }
}
