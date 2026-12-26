use std::{sync::Arc, time::Duration};

use super::{Account, Code, Codes, SignIn, SignInMethod};
use crate::{Error, server::Server};

/// A code to show. The user approves it on a device where they are signed in
#[cfg_attr(feature = "uniffi", derive(uniffi::Object))]
pub struct QuickConnect {
    pub(super) server: Server,
    pub(super) code: Code,
    pub(super) codes: Arc<dyn Codes>,
    pub(super) sign_in: SignIn,
}

#[cfg_attr(feature = "uniffi", uniffi::export)]
impl QuickConnect {
    pub fn code(&self) -> String {
        self.code.code.clone()
    }

    /// How long the code works, from the moment it was made
    pub fn lifetime(&self) -> Duration {
        self.code.lifetime
    }

    /// Waits for the approval, then signs in. `NotFound` when the code is too old, and a new one is needed
    pub async fn wait_for_approval(&self) -> Result<Account, Error> {
        self.codes.wait_for_approval(&self.server.id, &self.code).await?;
        self.sign_in.run(self.server.clone(), SignInMethod::QuickConnect(self.code.secret.clone())).await
    }
}
