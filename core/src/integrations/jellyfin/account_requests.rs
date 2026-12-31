use std::sync::Arc;

use super::{Requests, api::Request};
use crate::{Error, account::Credentials};

/// Asks the server of one account, as that account
pub struct AccountRequests {
    pub requests: Arc<Requests>,
    pub credentials: Arc<dyn Credentials>,
}

impl AccountRequests {
    pub async fn send<T: Send + 'static>(&self, request: Request<T>) -> Result<T, Error> {
        self.send_with_server_id(request).await.map(|(_, answer)| answer)
    }

    /// Also says which server answered, since pictures have to know
    pub async fn send_with_server_id<T: Send + 'static>(&self, request: Request<T>) -> Result<(String, T), Error> {
        let (server_id, token) = self.credentials.get().await?;
        let answer = self.requests.send(&server_id, Some(&token), request).await?;
        Ok((server_id, answer))
    }
}
