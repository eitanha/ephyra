use std::sync::Arc;

use super::{Account, Auth, Proof, SavedAccounts};
use crate::{Error, runtime::Runtime, server::Server};

/// Signs users in: on their server first, and then on this device
#[derive(Clone)]
pub(crate) struct SignIn {
    pub auth: Arc<dyn Auth>,
    pub saved: Arc<SavedAccounts>,
    pub runtime: Runtime,
}

impl SignIn {
    /// Finishes even if nobody waits for it any more
    pub async fn run(&self, server: Server, proof: Proof) -> Result<Account, Error> {
        let (auth, saved) = (self.auth.clone(), self.saved.clone());
        self.runtime
            .command(async move {
                let signed_in = auth.sign_in(&server.id, proof).await?;
                saved.add(server, signed_in).await
            })
            .await
    }
}
