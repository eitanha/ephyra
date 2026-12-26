use std::sync::Arc;

use tokio::task::JoinHandle;

use super::{Auth, SavedAccounts};
use crate::{Error, cache::Stores, runtime::Runtime};

/// Signs accounts out: on this device first, and then on their server
#[derive(Clone)]
pub(crate) struct SignOut {
    pub auth: Arc<dyn Auth>,
    pub saved: Arc<SavedAccounts>,
    pub answers: Stores,
    pub runtime: Runtime,
}

impl SignOut {
    /// Forgets the account and what is stored for it. Its server hears of it in the work that this returns, which nobody
    /// has to wait for
    pub async fn run(&self, id: &str) -> Result<JoinHandle<()>, Error> {
        let opened = self.saved.open(id).await;
        (self.answers)(id).clear().await;
        self.saved.remove(id).await?;

        let auth = self.auth.clone();
        Ok(self.runtime.spawn(async move {
            if let Ok((account, token)) = opened {
                let _ = auth.sign_out(&account.server.id, &token).await; // It was logged, and the user is signed out here
            }
        }))
    }
}
