//! Signing in and out, and the users this device remembers.

mod accounts;
mod book;
mod exit;
mod opened;
mod quick_connect;
mod tokens;

use std::time::Duration;

use async_trait::async_trait;
use secrecy::SecretString;

pub use accounts::Accounts;
pub(crate) use book::Book;
pub(crate) use exit::Exit;
pub(crate) use opened::Opened;
pub use quick_connect::QuickConnect;
pub(crate) use tokens::Tokens;

use crate::{Error, image::Image, server::Server};

/// A user who signed in on this device. The same person on two servers has two
#[derive(Debug, Clone, PartialEq, Eq)]
#[cfg_attr(feature = "uniffi", derive(uniffi::Record))]
pub struct Account {
    pub id: String,
    pub name: String,
    pub picture: Option<Image>,
    pub server: Server,
}

/// How a server lets people sign in, besides a username and password
#[derive(Debug, Clone, PartialEq, Eq)]
#[cfg_attr(feature = "uniffi", derive(uniffi::Record), uniffi(name = "SignInOptions"))]
pub struct Options {
    pub quick_connect: bool,
}

/// A user, as the server knows them
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct User {
    pub id: String,
    pub name: String,
    pub picture: Option<Image>,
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

/// Signs in and out on a server
#[async_trait]
pub trait Auth: Send + Sync {
    async fn options(&self, server: &str) -> Result<Options, Error>;
    async fn sign_in(&self, server: &str, proof: Proof) -> Result<SignedIn, Error>;
    /// Whose token this is
    async fn user(&self, server: &str, token: &SecretString) -> Result<User, Error>;
    async fn sign_out(&self, server: &str, token: &SecretString) -> Result<(), Error>;
}

/// Which server an account is on, and its token
#[async_trait]
pub trait Credentials: Send + Sync {
    async fn get(&self) -> Result<(String, SecretString), Error>;
}

/// A Quick Connect code. The user reads `code`; the server knows this device by `secret`
#[derive(Debug, Clone)]
pub struct Code {
    pub code: String,
    pub secret: SecretString,
    pub lasts: Duration,
}

/// Quick Connect codes
#[async_trait]
pub trait Codes: Send + Sync {
    async fn request(&self, server: &str) -> Result<Code, Error>;
    /// Returns once the user has approved the code. `NotFound` when it is too late
    async fn approved(&self, server: &str, code: &Code) -> Result<(), Error>;
}

/// Remembers accounts
#[async_trait]
pub trait Remembered: Send + Sync {
    async fn all(&self) -> Result<Vec<Account>, Error>;
    async fn save(&self, account: &Account) -> Result<(), Error>;

    /// Changes the name and the picture of an account that is still remembered
    async fn update(&self, account: &Account) -> Result<(), Error>;
    async fn delete(&self, id: &str) -> Result<(), Error>;
}

/// Keeps access tokens, in the safe place each platform has. Its calls may hold their thread
#[cfg_attr(feature = "uniffi", uniffi::export(with_foreign))]
pub trait SecretStore: Send + Sync {
    fn get(&self, key: String) -> Result<Option<String>, Error>;
    fn put(&self, key: String, value: String) -> Result<(), Error>;
    fn delete(&self, key: String) -> Result<(), Error>;
}
