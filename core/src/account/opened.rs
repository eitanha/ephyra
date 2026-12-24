use std::sync::Arc;

use async_trait::async_trait;
use secrecy::SecretString;
use tokio::sync::OnceCell;

use super::{Account, Book, Credentials};
use crate::Error;

/// An account in use. It is read with the first request, once
pub(crate) struct Opened {
    id: String,
    book: Arc<Book>,
    read: OnceCell<(Account, SecretString)>,
}

impl Opened {
    pub fn new(id: String, book: Arc<Book>) -> Self {
        Self { id, book, read: OnceCell::new() }
    }

    /// As it was when it was opened. `Unauthorized` when the user has to sign in again
    pub async fn account(&self) -> Result<&Account, Error> {
        self.read().await.map(|(account, _)| account)
    }

    async fn read(&self) -> Result<&(Account, SecretString), Error> {
        self.read.get_or_try_init(|| self.book.open(&self.id)).await
    }
}

#[async_trait]
impl Credentials for Opened {
    async fn get(&self) -> Result<(String, SecretString), Error> {
        let (account, token) = self.read().await?;
        Ok((account.server.id.clone(), token.clone()))
    }
}
