use std::{sync::Arc, time::Duration};

use futures_util::future::join_all;
use tokio::time::timeout;

use super::{Account, Auth, Book, Codes, Exit, Options, Proof, QuickConnect};
use crate::{
    Error,
    runtime::Runtime,
    server::{Addresses, Known, Server},
};

/// How long a server that is being forgotten has to hear who signed out. Provisional
const HEAR: Duration = Duration::from_secs(2);

/// Signing in and out, and who did so on this device
#[cfg_attr(feature = "uniffi", derive(uniffi::Object), uniffi(name = "CoreAccounts"))]
pub struct Accounts {
    auth: Arc<dyn Auth>,
    codes: Arc<dyn Codes>,
    known: Arc<dyn Known>,
    addresses: Arc<dyn Addresses>,
    book: Arc<Book>,
    exit: Exit,
    runtime: Runtime,
}

impl Accounts {
    pub(crate) fn new(
        auth: Arc<dyn Auth>,
        codes: Arc<dyn Codes>,
        known: Arc<dyn Known>,
        addresses: Arc<dyn Addresses>,
        book: Arc<Book>,
        exit: Exit,
        runtime: Runtime,
    ) -> Self {
        Self { auth, codes, known, addresses, book, exit, runtime }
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
        let exit = self.exit.clone();
        // Without waiting for the server: one that is off would keep the user waiting too
        self.runtime.command(async move { exit.sign_out(&id).await.map(drop) }).await
    }

    /// Signs out everyone who is on a server, and forgets the server
    pub async fn forget_server(&self, id: String) -> Result<(), Error> {
        let (exit, book) = (self.exit.clone(), self.book.clone());
        let (known, addresses) = (self.known.clone(), self.addresses.clone());
        self.runtime
            .command(async move {
                let mut heard = Vec::new();
                for account in book.all().await?.iter().filter(|account| account.server.id == id) {
                    heard.push(exit.sign_out(&account.id).await?);
                }
                // Before its addresses are gone. One that is off keeps nobody waiting for long
                let _ = timeout(HEAR, join_all(heard)).await;
                known.delete(&id).await?;
                addresses.forget(&id);
                Ok(())
            })
            .await
    }
}
