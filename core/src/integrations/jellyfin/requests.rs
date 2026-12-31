use std::sync::Arc;

use secrecy::SecretString;

use super::{api, transport::Transport};
use crate::{Error, account::Credentials};

/// Asks the servers that this device knows, and logs what failed
pub struct Requests {
    pub transport: Arc<dyn Transport>,
}

impl Requests {
    /// As one account, to its server
    pub async fn send_as<T>(&self, account: &dyn Credentials, request: api::Request<T>) -> Result<T, Error> {
        let (server_id, token) = account.get().await?;
        self.send(&server_id, Some(&token), request).await
    }

    /// Without a token, the request is signed out
    pub async fn send<T>(
        &self,
        server_id: &str,
        token: Option<&SecretString>,
        request: api::Request<T>,
    ) -> Result<T, Error> {
        let answer = self.transport.send(server_id, token, &request.raw).await;
        let result = answer
            .and_then(|answer| request.read(&answer.body).map_err(|error| Error::Server { detail: error.to_string() }));
        result.inspect_err(|error| tracing::warn!("{}: {error}", request.raw))
    }
}
