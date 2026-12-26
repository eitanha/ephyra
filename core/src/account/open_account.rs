use std::sync::Arc;

use async_trait::async_trait;
use secrecy::SecretString;
use tokio::sync::OnceCell;

use super::{Account, Auth, Credentials, SavedAccounts};
use crate::Error;

/// An account in use. It is read with the first request, once
pub(crate) struct OpenAccount {
    id: String,
    saved: Arc<SavedAccounts>,
    auth: Arc<dyn Auth>,
    read: OnceCell<(Account, SecretString)>,
}

impl OpenAccount {
    pub fn new(id: String, saved: Arc<SavedAccounts>, auth: Arc<dyn Auth>) -> Self {
        Self { id, saved, auth, read: OnceCell::new() }
    }

    /// As it was when it was opened. `Unauthorized` when the user has to sign in again
    pub async fn remembered(&self) -> Result<&Account, Error> {
        self.read().await.map(|(account, _)| account)
    }

    /// As the server has it now, which this device then remembers
    pub async fn current(&self) -> Result<Account, Error> {
        let (account, token) = self.read().await?;
        let user = self.auth.user(&account.server.id, token).await?;
        self.saved.update(account, user).await
    }

    async fn read(&self) -> Result<&(Account, SecretString), Error> {
        self.read.get_or_try_init(|| self.saved.open(&self.id)).await
    }
}

#[async_trait]
impl Credentials for OpenAccount {
    async fn get(&self) -> Result<(String, SecretString), Error> {
        let (account, token) = self.read().await?;
        Ok((account.server.id.clone(), token.clone()))
    }
}
