use std::sync::Arc;

use secrecy::SecretString;

use super::{Account, Remembered, SignedIn, Tokens, User};
use crate::{Error, server::Server};

/// The accounts on this device, each with its token.
///
/// It writes the account first and removes it last, so a token never stays behind without its account.
pub(crate) struct Book {
    remembered: Arc<dyn Remembered>,
    tokens: Tokens,
}

impl Book {
    pub fn new(remembered: Arc<dyn Remembered>, tokens: Tokens) -> Self {
        Self { remembered, tokens }
    }

    pub async fn all(&self) -> Result<Vec<Account>, Error> {
        self.remembered.all().await
    }

    pub async fn add(&self, server: Server, signed_in: SignedIn) -> Result<Account, Error> {
        let User { id, name, picture } = signed_in.user;
        let account = Account { id: format!("{}/{id}", server.id), name, picture, server };

        self.remembered.save(&account).await?;
        self.tokens.put(&account.id, signed_in.token).await?;
        Ok(account)
    }

    /// An account with its token. `Unauthorized` means that the user has to sign in
    pub async fn open(&self, id: &str) -> Result<(Account, SecretString), Error> {
        let account = self.all().await?.into_iter().find(|account| account.id == id);
        let account = account.ok_or_else(|| signed_out("this device does not know the account"))?;

        let token = self.tokens.get(id).await?.ok_or_else(|| signed_out("the account has no token"))?;
        Ok((account, token))
    }

    /// Remembers the name and the picture that the user has now. One who has signed out meanwhile stays forgotten
    pub async fn update(&self, account: &Account, user: User) -> Result<Account, Error> {
        let old = account;
        let account = Account { name: user.name, picture: user.picture, ..old.clone() };
        if account == *old {
            return Ok(account);
        }
        self.remembered.update(&account).await?;
        Ok(account)
    }

    pub async fn remove(&self, id: &str) -> Result<(), Error> {
        self.tokens.delete(id).await?;
        self.remembered.delete(id).await
    }
}

fn signed_out(detail: &str) -> Error {
    Error::Unauthorized { detail: detail.into() }
}
