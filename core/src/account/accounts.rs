use std::sync::Arc;

use super::{Account, Auth, Codes, ForgetServer, Options, QuickConnect, SavedAccounts, SignIn, SignInMethod, SignOut};
use crate::{Error, runtime::Runtime, server};

/// Signing in and out, and who did so on this device
#[cfg_attr(feature = "uniffi", derive(uniffi::Object), uniffi(name = "CoreAccounts"))]
pub struct Accounts {
    pub(crate) auth: Arc<dyn Auth>,
    pub(crate) codes: Arc<dyn Codes>,
    pub(crate) servers: Arc<dyn server::Store>,
    pub(crate) saved: Arc<SavedAccounts>,
    pub(crate) sign_in: SignIn,
    pub(crate) sign_out: SignOut,
    pub(crate) forget_server: ForgetServer,
    pub(crate) runtime: Runtime,
}

#[cfg_attr(feature = "uniffi", uniffi::export(name = "CoreAccounts"))]
impl Accounts {
    /// Who signed in on this device, the first one first
    pub async fn saved(&self) -> Result<Vec<Account>, Error> {
        self.saved.all().await
    }

    pub async fn sign_in_options(&self, server_id: String) -> Result<Options, Error> {
        self.auth.sign_in_options(&server_id).await
    }

    pub async fn sign_in(&self, server_id: String, username: String, password: String) -> Result<Account, Error> {
        let method = SignInMethod::Password { username, password: password.into() };
        let server = self.servers.get(&server_id).await?;
        self.sign_in.run(server, method).await
    }

    pub async fn start_quick_connect(&self, server_id: String) -> Result<Arc<QuickConnect>, Error> {
        let server = self.servers.get(&server_id).await?;
        let code = self.codes.request(&server.id).await?;

        Ok(Arc::new(QuickConnect { server, code, codes: self.codes.clone(), sign_in: self.sign_in.clone() }))
    }

    /// Forgets the account and what is stored for it, also when its server cannot be told
    pub async fn sign_out(&self, account_id: String) -> Result<(), Error> {
        let sign_out = self.sign_out.clone();
        // Without waiting for the server: one that is off would keep the user waiting too
        self.runtime.run_command(async move { sign_out.run(&account_id).await.map(drop) }).await
    }

    /// Signs out everyone who is on a server, and forgets the server
    pub async fn forget_server(&self, server_id: String) -> Result<(), Error> {
        let forget_server = self.forget_server.clone();
        self.runtime.run_command(async move { forget_server.run(&server_id).await }).await
    }
}
