use std::{sync::Arc, time::SystemTime};

use secrecy::SecretString;

use super::{api, clocks::Clocks, error};
use crate::{
    Error,
    account::Credentials,
    server::{Address, Connection},
};

/// Sends requests to the servers that this device knows, and logs the ones that failed
pub struct Requests {
    api: api::Client,
    connection: Connection,
    clocks: Clocks,
}

impl Requests {
    pub fn new(api: api::Client, connection: Connection) -> Self {
        Self { api, connection, clocks: Clocks::default() }
    }

    /// As one account, to its server
    pub async fn send_as<T: Send + 'static>(
        &self,
        account: &dyn Credentials,
        request: api::Request<T>,
    ) -> Result<T, Error> {
        let (server_id, token) = account.get().await?;
        self.send(&server_id, Some(&token), request).await
    }

    /// Without a token, the request is signed out
    pub async fn send<T: Send + 'static>(
        &self,
        server_id: &str,
        token: Option<&SecretString>,
        request: api::Request<T>,
    ) -> Result<T, Error> {
        let request = Arc::new(request);
        let send = |address: Address| {
            let (api, token, request) = (self.api.clone(), token.cloned(), request.clone());
            async move {
                let result = api.send(address.url(), token.as_ref(), &request).await;
                result.map_err(|error| error::to_send_error(error, &address))
            }
        };
        let answer = self.connection.send(server_id, send).await;
        let answer = answer.inspect_err(|error| tracing::warn!("{request}: {error}"))?;

        if let Some(sent_at) = answer.sent_at {
            self.clocks.set(server_id, sent_at, SystemTime::now());
        }
        Ok(answer.content)
    }

    /// What time it is on the server of an account. The time of this device until the server has said it
    pub async fn now(&self, account: &dyn Credentials) -> SystemTime {
        match account.get().await {
            Ok((server_id, _)) => self.clocks.get(&server_id, SystemTime::now()),
            Err(_) => SystemTime::now(),
        }
    }
}
