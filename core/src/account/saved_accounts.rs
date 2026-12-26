use std::sync::Arc;

use secrecy::SecretString;

use super::{Account, SignInResult, Store, Tokens, User};
use crate::{Error, server::Server};

/// The accounts on this device, each with its token.
///
/// It writes the account first and removes it last, so a token never stays behind without its account.
pub(crate) struct SavedAccounts {
    store: Arc<dyn Store>,
    tokens: Tokens,
}

impl SavedAccounts {
    pub fn new(store: Arc<dyn Store>, tokens: Tokens) -> Self {
        Self { store, tokens }
    }

    pub async fn all(&self) -> Result<Vec<Account>, Error> {
        self.store.all().await
    }

    pub async fn add(&self, server: Server, result: SignInResult) -> Result<Account, Error> {
        let User { id, name, image } = result.user;
        let account = Account { id: format!("{}/{id}", server.id), name, image, server };

        self.store.save(&account).await?;
        self.tokens.put(&account.id, result.token).await?;
        Ok(account)
    }

    /// An account with its token. `Unauthorized` means that the user has to sign in
    pub async fn load(&self, account_id: &str) -> Result<(Account, SecretString), Error> {
        let account = self.all().await?.into_iter().find(|account| account.id == account_id);
        let account = account.ok_or_else(|| unauthorized("this device does not know the account"))?;

        let token = self.tokens.get(account_id).await?.ok_or_else(|| unauthorized("the account has no token"))?;
        Ok((account, token))
    }

    /// Remembers the name and the picture that the user has now. One who has signed out meanwhile stays forgotten
    pub async fn update(&self, account: &Account, user: User) -> Result<Account, Error> {
        let old = account;
        let account = Account { name: user.name, image: user.image, ..old.clone() };
        if account == *old {
            return Ok(account);
        }
        self.store.update(&account).await?;
        Ok(account)
    }

    pub async fn remove(&self, account_id: &str) -> Result<(), Error> {
        self.tokens.delete(account_id).await?;
        self.store.delete(account_id).await
    }
}

fn unauthorized(detail: &str) -> Error {
    Error::Unauthorized { detail: detail.into() }
}
