use std::{sync::Arc, time::Duration};

use futures_util::future::join_all;
use tokio::time::timeout;

use super::{SavedAccounts, SignOut};
use crate::{
    Error,
    server::{self, Addresses},
};

/// How long a server that is being forgotten has to hear who signed out. Provisional
const SIGN_OUT_TIMEOUT: Duration = Duration::from_secs(2);

/// Signs out everyone who is on a server, and forgets the server
#[derive(Clone)]
pub(crate) struct ForgetServer {
    pub saved: Arc<SavedAccounts>,
    pub sign_out: SignOut,
    pub servers: Arc<dyn server::Store>,
    pub addresses: Arc<dyn Addresses>,
}

impl ForgetServer {
    pub async fn run(&self, server_id: &str) -> Result<(), Error> {
        let mut sign_outs = Vec::new();
        for account in self.saved.all().await?.iter().filter(|account| account.server.id == server_id) {
            sign_outs.push(self.sign_out.run(&account.id).await?);
        }
        // Before its addresses are gone. One that is off keeps nobody waiting for long
        let _ = timeout(SIGN_OUT_TIMEOUT, join_all(sign_outs)).await;
        self.servers.delete(server_id).await?;
        self.addresses.forget(server_id);
        Ok(())
    }
}
