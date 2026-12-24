use std::sync::Arc;

use super::Library;
use crate::{
    Error,
    account::{Account, Auth, Book, Credentials, Opened},
    image::{Sheet, Sheets},
    media::{ItemId, Previews},
    playback::{self, PlayerBackend, Starter},
};

/// One user's open account. It is theirs for life: another user gets another session
#[cfg_attr(feature = "uniffi", derive(uniffi::Object), uniffi(name = "CoreSession"))]
pub struct Session {
    pub(super) library: Arc<Library>,
    pub(super) playbacks: Starter,
    pub(super) sheets: Arc<dyn Sheets>,
    pub(super) auth: Arc<dyn Auth>,
    pub(super) book: Arc<Book>,
    pub(super) opened: Arc<Opened>,
}

#[cfg_attr(feature = "uniffi", uniffi::export(name = "CoreSession"))]
impl Session {
    pub fn library(&self) -> Arc<Library> {
        self.library.clone()
    }

    /// Plays an item on the platform's player. `Unplayable` when neither the player nor the server can
    pub async fn play(
        &self,
        item: ItemId,
        player: Arc<dyn PlayerBackend>,
        config: playback::Config,
    ) -> Result<Arc<playback::Session>, Error> {
        self.playbacks.play(item, player, config).await
    }

    /// Where to download a sheet of previews. The first is 0
    pub async fn preview_sheet(&self, previews: Previews, number: u32) -> Result<Sheet, Error> {
        self.sheets.sheet(&previews, number).await
    }

    /// The account, as this device knows it
    pub async fn remembered_account(&self) -> Result<Account, Error> {
        self.opened.account().await.cloned()
    }

    /// The account, as the server has it now. `Unauthorized` when the user has to sign in again
    pub async fn account(&self) -> Result<Account, Error> {
        let account = self.opened.account().await?;
        let (server, token) = self.opened.get().await?;

        let user = self.auth.user(&server, &token).await?;
        self.book.update(account, user).await
    }
}
