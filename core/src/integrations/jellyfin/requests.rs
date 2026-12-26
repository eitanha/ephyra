use std::sync::Arc;

use secrecy::SecretString;

use super::{api, problem};
use crate::{
    Error,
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

    /// `server` is its id. Without a token, the request is signed out
    pub async fn send<T: Send + 'static>(
        &self,
        server: &str,
        token: Option<&SecretString>,
        request: api::Request<T>,
    ) -> Result<T, Error> {
        let request = Arc::new(request);
        let send = |address: Address| {
            let (api, token, request) = (self.api.clone(), token.cloned(), request.clone());
            async move {
                let answer = api.send(address.url(), token.as_ref(), &request).await;
                answer.map_err(|error| problem::failed(error, &address))
            }
        };
        self.connection.send(server, send).await.inspect_err(|error| tracing::warn!("{request}: {error}"))
    }
}
