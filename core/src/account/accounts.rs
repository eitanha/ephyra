use std::sync::Arc;

use super::{Account, Auth, Book, Codes, Options, Proof, QuickConnect};
use crate::{
    Error,
    cache::Storages,
    runtime::Runtime,
    server::{Known, Server},
};

/// Signing in and out, and who did so on this device
#[cfg_attr(feature = "uniffi", derive(uniffi::Object), uniffi(name = "CoreAccounts"))]
pub struct Accounts {
    auth: Arc<dyn Auth>,
    codes: Arc<dyn Codes>,
    known: Arc<dyn Known>,
    book: Arc<Book>,
    answers: Storages,
    runtime: Runtime,
}

impl Accounts {
    pub(crate) fn new(
        auth: Arc<dyn Auth>,
        codes: Arc<dyn Codes>,
        known: Arc<dyn Known>,
        book: Arc<Book>,
        answers: Storages,
        runtime: Runtime,
    ) -> Self {
        Self { auth, codes, known, book, answers, runtime }
    }

    async fn server(&self, id: &str) -> Result<Server, Error> {
        let server = self.known.all().await?.into_iter().find(|server| server.id == id);
        server.ok_or_else(|| Error::NotFound { detail: format!("no server {id} on this device") })
    }
}

#[cfg_attr(feature = "uniffi", uniffi::export(name = "CoreAccounts"))]
impl Accounts {
    /// Who signed in on this device, the first one first
    pub async fn remembered(&self) -> Result<Vec<Account>, Error> {
        self.book.all().await
    }

    pub async fn sign_in_options(&self, server: String) -> Result<Options, Error> {
        self.auth.options(&server).await
    }

    pub async fn sign_in(&self, server: String, username: String, password: String) -> Result<Account, Error> {
        let proof = Proof::Password { username, password: password.into() };
        let server = self.server(&server).await?;

        let (auth, book) = (self.auth.clone(), self.book.clone());
        self.runtime
            .command(async move {
                let signed_in = auth.sign_in(&server.id, proof).await?;
                book.add(server, signed_in).await
            })
            .await
    }

    pub async fn quick_connect(&self, server: String) -> Result<Arc<QuickConnect>, Error> {
        let server = self.server(&server).await?;
        let code = self.codes.request(&server.id).await?;

        Ok(Arc::new(QuickConnect {
            server,
            code,
            codes: self.codes.clone(),
            auth: self.auth.clone(),
            book: self.book.clone(),
            runtime: self.runtime.clone(),
        }))
    }

    /// Forgets the account and what is stored for it, also when its server cannot be told
    pub async fn sign_out(&self, id: String) -> Result<(), Error> {
        let (auth, book, runtime) = (self.auth.clone(), self.book.clone(), self.runtime.clone());
        let answers = (self.answers)(&id);
        self.runtime
            .command(async move {
                let opened = book.open(&id).await;
                answers.clear().await;
                book.remove(&id).await?;

                // Without waiting: a server that is off would keep the user waiting too
                if let Ok((account, token)) = opened {
                    runtime.spawn(async move { auth.sign_out(&account.server.id, &token).await });
                }
                Ok(())
            })
            .await
    }
}
