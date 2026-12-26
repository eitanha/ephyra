use async_trait::async_trait;
use secrecy::SecretString;

use crate::Error;

/// Which server an account is on, and its token
#[async_trait]
pub trait Credentials: Send + Sync {
    async fn get(&self) -> Result<(String, SecretString), Error>;
}
