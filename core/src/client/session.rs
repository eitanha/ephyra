use std::sync::Arc;

use secrecy::SecretString;
use tokio::sync::OnceCell;

use crate::{
    Error,
    account::{Account, Auth, Book},
};

/// One user's open account. It is theirs for life: another user gets another session
#[cfg_attr(feature = "uniffi", derive(uniffi::Object), uniffi(name = "CoreSession"))]
pub struct Session {
    id: String,
    auth: Arc<dyn Auth>,
    book: Arc<Book>,
    /// Read with the first request, once
    opened: OnceCell<(Account, SecretString)>,
}

impl Session {
    pub(super) fn new(id: String, auth: Arc<dyn Auth>, book: Arc<Book>) -> Self {
        Self { id, auth, book, opened: OnceCell::new() }
    }
}

#[cfg_attr(feature = "uniffi", uniffi::export(name = "CoreSession"))]
impl Session {
    /// The account, as the server has it now. `Unauthorized` when the user has to sign in again
    pub async fn account(&self) -> Result<Account, Error> {
        let (account, token) = self.opened.get_or_try_init(|| self.book.open(&self.id)).await?;

        let user = self.auth.user(&account.server.id, token).await?;
        self.book.rename(account.clone(), user.name).await
    }
}
