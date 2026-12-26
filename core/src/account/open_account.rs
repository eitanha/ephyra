use std::sync::Arc;

use async_trait::async_trait;
use secrecy::SecretString;
use tokio::sync::OnceCell;

use super::{Account, Auth, Credentials, SavedAccounts};
use crate::Error;

/// An account in use. It is read with the first request, once
pub(crate) struct OpenAccount {
    account_id: String,
    saved: Arc<SavedAccounts>,
    auth: Arc<dyn Auth>,
    loaded: OnceCell<(Account, SecretString)>,
}

impl OpenAccount {
    pub fn new(account_id: String, saved: Arc<SavedAccounts>, auth: Arc<dyn Auth>) -> Self {
        Self { account_id, saved, auth, loaded: OnceCell::new() }
    }

    /// As it was when it was opened. `Unauthorized` when the user has to sign in again
    pub async fn saved(&self) -> Result<&Account, Error> {
        self.load().await.map(|(account, _)| account)
    }

    /// As the server has it now, which this device then remembers
    pub async fn current(&self) -> Result<Account, Error> {
        let (account, token) = self.load().await?;
        let user = self.auth.user(&account.server.id, token).await?;
        self.saved.update(account, user).await
    }

    async fn load(&self) -> Result<&(Account, SecretString), Error> {
        self.loaded.get_or_try_init(|| self.saved.load(&self.account_id)).await
    }
}

#[async_trait]
impl Credentials for OpenAccount {
    async fn get(&self) -> Result<(String, SecretString), Error> {
        let (account, token) = self.load().await?;
        Ok((account.server.id.clone(), token.clone()))
    }
}
