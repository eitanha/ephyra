use std::time::Duration;

use async_trait::async_trait;
use secrecy::SecretString;

use crate::{Error, image::Image};

/// Signs in and out on a server
#[async_trait]
pub trait Auth: Send + Sync {
    async fn options(&self, server: &str) -> Result<Options, Error>;
    async fn sign_in(&self, server: &str, proof: Proof) -> Result<SignedIn, Error>;
    /// Whose token this is
    async fn user(&self, server: &str, token: &SecretString) -> Result<User, Error>;
    async fn sign_out(&self, server: &str, token: &SecretString) -> Result<(), Error>;
}

/// How a server lets people sign in, besides a username and password
#[derive(Debug, Clone, PartialEq, Eq)]
#[cfg_attr(feature = "uniffi", derive(uniffi::Record), uniffi(name = "SignInOptions"))]
pub struct Options {
    pub quick_connect: bool,
}

/// How a user proves who they are
#[derive(Debug, Clone)]
pub enum Proof {
    Password {
        username: String,
        password: SecretString,
    },
    /// The secret of a Quick Connect code that was approved
    Code(SecretString),
}

/// What the server gives in return
#[derive(Debug, Clone)]
pub struct SignedIn {
    pub user: User,
    pub token: SecretString,
}

/// A user, as the server knows them
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct User {
    pub id: String,
    pub name: String,
    pub picture: Option<Image>,
}

/// Quick Connect codes
#[async_trait]
pub trait Codes: Send + Sync {
    async fn request(&self, server: &str) -> Result<Code, Error>;
    /// Returns once the user has approved the code. `NotFound` when it is too late
    async fn approved(&self, server: &str, code: &Code) -> Result<(), Error>;
}

/// A Quick Connect code. The user reads `code`; the server knows this device by `secret`
#[derive(Debug, Clone)]
pub struct Code {
    pub code: String,
    pub secret: SecretString,
    pub lasts: Duration,
}
