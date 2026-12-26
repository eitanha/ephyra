use std::{sync::Arc, time::Duration};

use futures_util::future::join_all;
use tokio::time::timeout;

use super::{SavedAccounts, SignOut};
use crate::{
    Error,
    server::{self, Addresses},
};

/// How long a server that is being forgotten has to hear who signed out. Provisional
const HEAR: Duration = Duration::from_secs(2);

/// Signs out everyone who is on a server, and forgets the server
#[derive(Clone)]
pub(crate) struct ForgetServer {
    pub saved: Arc<SavedAccounts>,
    pub sign_out: SignOut,
    pub servers: Arc<dyn server::Store>,
    pub addresses: Arc<dyn Addresses>,
}

impl ForgetServer {
    pub async fn run(&self, id: &str) -> Result<(), Error> {
        let mut heard = Vec::new();
        for account in self.saved.all().await?.iter().filter(|account| account.server.id == id) {
            heard.push(self.sign_out.run(&account.id).await?);
        }
        // Before its addresses are gone. One that is off keeps nobody waiting for long
        let _ = timeout(HEAR, join_all(heard)).await;
        self.servers.delete(id).await?;
        self.addresses.forget(id);
        Ok(())
    }
}
