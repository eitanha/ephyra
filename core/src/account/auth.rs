use std::time::Duration;

use async_trait::async_trait;
use secrecy::SecretString;

use crate::{Error, image::Image};

/// Signs in and out on a server
#[async_trait]
pub trait Auth: Send + Sync {
    async fn sign_in_options(&self, server_id: &str) -> Result<Options, Error>;
    async fn sign_in(&self, server_id: &str, method: SignInMethod) -> Result<SignInResult, Error>;
    /// Whose token this is
    async fn user(&self, server_id: &str, token: &SecretString) -> Result<User, Error>;
    async fn sign_out(&self, server_id: &str, token: &SecretString) -> Result<(), Error>;
}

/// How a server lets people sign in, besides a username and password
#[derive(Debug, Clone, PartialEq, Eq)]
#[cfg_attr(feature = "uniffi", derive(uniffi::Record), uniffi(name = "SignInOptions"))]
pub struct Options {
    pub quick_connect: bool,
}

/// How a user proves who they are
#[derive(Debug, Clone)]
pub enum SignInMethod {
    Password {
        username: String,
        password: SecretString,
    },
    /// The secret of a Quick Connect code that was approved
    QuickConnect(SecretString),
}

/// What the server gives in return
#[derive(Debug, Clone)]
pub struct SignInResult {
    pub user: User,
    pub token: SecretString,
}

/// A user, as the server knows them
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct User {
    pub id: String,
    pub name: String,
    pub image: Option<Image>,
}

/// Quick Connect codes
#[async_trait]
pub trait Codes: Send + Sync {
    async fn request(&self, server_id: &str) -> Result<Code, Error>;
    /// Returns once the user has approved the code. `NotFound` when it is too late
    async fn wait_for_approval(&self, server_id: &str, code: &Code) -> Result<(), Error>;
}

/// A Quick Connect code. The user reads `code`; the server knows this device by `secret`
#[derive(Debug, Clone)]
pub struct Code {
    pub code: String,
    pub secret: SecretString,
    pub lifetime: Duration,
}
