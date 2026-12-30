use std::sync::Arc;

use secrecy::SecretString;

use super::{api, error};
use crate::{
    Error,
    account::Credentials,
    server::{Address, Connection},
};

/// Sends requests to the servers that this device knows, and logs the ones that failed
pub struct Requests {
    api: api::Client,
    connection: Connection,
}

impl Requests {
    pub fn new(api: api::Client, connection: Connection) -> Self {
        Self { api, connection }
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
        self.connection.send(server_id, send).await.inspect_err(|error| tracing::warn!("{request}: {error}"))
    }
}
