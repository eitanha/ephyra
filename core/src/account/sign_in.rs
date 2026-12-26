use std::sync::Arc;

use super::{Account, Auth, SavedAccounts, SignInMethod};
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
    pub async fn run(&self, server: Server, method: SignInMethod) -> Result<Account, Error> {
        let (auth, saved) = (self.auth.clone(), self.saved.clone());
        self.runtime
            .run_command(async move {
                let result = auth.sign_in(&server.id, method).await?;
                saved.add(server, result).await
            })
            .await
    }
}
