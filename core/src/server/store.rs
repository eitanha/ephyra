use async_trait::async_trait;

use super::Server;
use crate::Error;

/// Keeps the servers that this device knows
#[async_trait]
pub trait Store: Send + Sync {
    async fn all(&self) -> Result<Vec<Server>, Error>;

    /// Adds the server, or its addresses if it is known already
    async fn save(&self, server: &Server) -> Result<(), Error>;

    /// Deletes the server and its addresses. Fails while someone is signed in on it
    async fn delete(&self, server_id: &str) -> Result<(), Error>;

    /// `NotFound` when this device does not know it
    async fn get(&self, server_id: &str) -> Result<Server, Error> {
        let server = self.all().await?.into_iter().find(|server| server.id == server_id);
        server.ok_or_else(|| Error::NotFound { detail: format!("no server {server_id} on this device") })
    }
}
