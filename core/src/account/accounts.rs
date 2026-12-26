use std::{sync::Arc, time::Duration};

use futures_util::future::join_all;
use tokio::time::timeout;

use super::{Account, Auth, Codes, Options, Proof, QuickConnect, SavedAccounts, SignIn, SignOut};
use crate::{
    Error,
    runtime::Runtime,
    server::{self, Addresses},
};

/// How long a server that is being forgotten has to hear who signed out. Provisional
const HEAR: Duration = Duration::from_secs(2);

/// Signing in and out, and who did so on this device
#[cfg_attr(feature = "uniffi", derive(uniffi::Object), uniffi(name = "CoreAccounts"))]
pub struct Accounts {
    pub(crate) auth: Arc<dyn Auth>,
    pub(crate) codes: Arc<dyn Codes>,
    pub(crate) servers: Arc<dyn server::Store>,
    pub(crate) addresses: Arc<dyn Addresses>,
    pub(crate) saved: Arc<SavedAccounts>,
    pub(crate) sign_in: SignIn,
    pub(crate) sign_out: SignOut,
    pub(crate) runtime: Runtime,
}

#[cfg_attr(feature = "uniffi", uniffi::export(name = "CoreAccounts"))]
impl Accounts {
    /// Who signed in on this device, the first one first
    pub async fn remembered(&self) -> Result<Vec<Account>, Error> {
        self.saved.all().await
    }

    pub async fn sign_in_options(&self, server: String) -> Result<Options, Error> {
        self.auth.options(&server).await
    }

    pub async fn sign_in(&self, server: String, username: String, password: String) -> Result<Account, Error> {
        let proof = Proof::Password { username, password: password.into() };
        let server = self.servers.get(&server).await?;
        self.sign_in.run(server, proof).await
    }

    pub async fn quick_connect(&self, server: String) -> Result<Arc<QuickConnect>, Error> {
        let server = self.servers.get(&server).await?;
        let code = self.codes.request(&server.id).await?;

        Ok(Arc::new(QuickConnect { server, code, codes: self.codes.clone(), sign_in: self.sign_in.clone() }))
    }

    /// Forgets the account and what is stored for it, also when its server cannot be told
    pub async fn sign_out(&self, id: String) -> Result<(), Error> {
        let sign_out = self.sign_out.clone();
        // Without waiting for the server: one that is off would keep the user waiting too
        self.runtime.command(async move { sign_out.run(&id).await.map(drop) }).await
    }

    /// Signs out everyone who is on a server, and forgets the server
    pub async fn forget_server(&self, id: String) -> Result<(), Error> {
        let (sign_out, saved) = (self.sign_out.clone(), self.saved.clone());
        let (servers, addresses) = (self.servers.clone(), self.addresses.clone());
        self.runtime
            .command(async move {
                let mut heard = Vec::new();
                for account in saved.all().await?.iter().filter(|account| account.server.id == id) {
                    heard.push(sign_out.run(&account.id).await?);
                }
                // Before its addresses are gone. One that is off keeps nobody waiting for long
                let _ = timeout(HEAR, join_all(heard)).await;
                servers.delete(&id).await?;
                addresses.forget(&id);
                Ok(())
            })
            .await
    }
}
