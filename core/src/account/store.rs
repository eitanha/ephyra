use async_trait::async_trait;

use super::Account;
use crate::Error;

/// Keeps the accounts that signed in on this device
#[async_trait]
pub trait Store: Send + Sync {
    async fn all(&self) -> Result<Vec<Account>, Error>;
    async fn save(&self, account: &Account) -> Result<(), Error>;

    /// Changes the name and the picture of an account that is still here
    async fn update(&self, account: &Account) -> Result<(), Error>;
    async fn delete(&self, account_id: &str) -> Result<(), Error>;
}
