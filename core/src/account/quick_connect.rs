use std::{sync::Arc, time::Duration};

use super::{Account, Auth, Book, Code, Codes, Proof};
use crate::{Error, runtime::Runtime, server::Server};

/// A code to show. The user approves it on a device where they are signed in
#[cfg_attr(feature = "uniffi", derive(uniffi::Object))]
pub struct QuickConnect {
    pub(super) server: Server,
    pub(super) code: Code,
    pub(super) codes: Arc<dyn Codes>,
    pub(super) auth: Arc<dyn Auth>,
    pub(super) book: Arc<Book>,
    pub(super) runtime: Runtime,
}

#[cfg_attr(feature = "uniffi", uniffi::export)]
impl QuickConnect {
    pub fn code(&self) -> String {
        self.code.code.clone()
    }

    /// How long the code works, from the moment it was made
    pub fn lasts(&self) -> Duration {
        self.code.lasts
    }

    /// Waits for the approval, then signs in. `NotFound` when the code is too old, and a new one is needed
    pub async fn approved(&self) -> Result<Account, Error> {
        self.codes.approved(&self.server.id, &self.code).await?;

        let (server, proof) = (self.server.clone(), Proof::Code(self.code.secret.clone()));
        let (auth, book) = (self.auth.clone(), self.book.clone());
        self.runtime
            .command(async move {
                let signed_in = auth.sign_in(&server.id, proof).await?;
                book.add(server, signed_in).await
            })
            .await
    }
}
