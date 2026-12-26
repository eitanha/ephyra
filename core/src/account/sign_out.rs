use std::sync::Arc;

use tokio::task::JoinHandle;

use super::{Auth, SavedAccounts};
use crate::{Error, cache::StoreFactory, runtime::Runtime};

/// Signs accounts out: on this device first, and then on their server
#[derive(Clone)]
pub(crate) struct SignOut {
    pub auth: Arc<dyn Auth>,
    pub saved: Arc<SavedAccounts>,
    pub caches: StoreFactory,
    pub runtime: Runtime,
}

impl SignOut {
    /// Forgets the account and what is stored for it. Its server hears of it in the work that this returns, which nobody
    /// has to wait for
    pub async fn run(&self, account_id: &str) -> Result<JoinHandle<()>, Error> {
        let saved_account = self.saved.load(account_id).await;
        (self.caches)(account_id).clear().await;
        self.saved.remove(account_id).await?;

        let auth = self.auth.clone();
        Ok(self.runtime.spawn(async move {
            if let Ok((account, token)) = saved_account {
                let _ = auth.sign_out(&account.server.id, &token).await; // It was logged, and the user is signed out here
            }
        }))
    }
}
