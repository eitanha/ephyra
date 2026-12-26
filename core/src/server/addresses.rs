use async_trait::async_trait;

use super::Address;
use crate::Error;

/// Says where a server is now
#[async_trait]
pub trait Addresses: Send + Sync {
    /// The address that works. Looks for one if there is none yet
    async fn current(&self, server: &str) -> Result<Address, Error>;

    /// The server does not answer at this address any more
    fn lost(&self, server: &str, address: &Address);

    /// This device does not know the server any more
    fn forget(&self, server: &str);
}
