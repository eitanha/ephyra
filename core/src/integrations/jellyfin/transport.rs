use async_trait::async_trait;
use secrecy::SecretString;

use super::{
    api::{self, RawAnswer, RawRequest},
    error,
};
use crate::{
    Error,
    server::{Address, Connection},
};

/// Brings a request to a server that this device knows, and its answer back. What they mean, only [`Requests`] knows
///
/// [`Requests`]: super::Requests
#[async_trait]
pub trait Transport: Send + Sync {
    /// Without a token, the request is signed out
    async fn send(
        &self,
        server_id: &str,
        token: Option<&SecretString>,
        request: &RawRequest,
    ) -> Result<RawAnswer, Error>;
}

/// Sends it to the address of the server that works
pub struct HttpTransport {
    pub api: api::Client,
    pub connection: Connection,
}

#[async_trait]
impl Transport for HttpTransport {
    async fn send(
        &self,
        server_id: &str,
        token: Option<&SecretString>,
        request: &RawRequest,
    ) -> Result<RawAnswer, Error> {
        let send = |address: Address| {
            let (api, token, request) = (self.api.clone(), token.cloned(), request.clone());
            async move {
                let result = api.send(address.url(), token.as_ref(), &request).await;
                result.map_err(|error| error::to_send_error(error, &address))
            }
        };
        self.connection.send(server_id, send).await
    }
}
