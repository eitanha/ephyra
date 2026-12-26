use async_trait::async_trait;

use super::Address;
use crate::Error;

/// Says where a server is now
#[async_trait]
pub trait Addresses: Send + Sync {
    /// The address that works. Looks for one if there is none yet
    async fn current(&self, server_id: &str) -> Result<Address, Error>;

    /// The server does not answer at this address any more
    fn mark_unreachable(&self, server_id: &str, address: &Address);

    /// This device does not know the server any more
    fn forget(&self, server_id: &str);
}
