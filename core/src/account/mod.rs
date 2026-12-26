//! Signing in and out, and the users this device remembers.

#[expect(clippy::module_inception, reason = "the account itself, beside what is done with one")]
mod account;
mod accounts;
mod auth;
mod credentials;
mod forget_server;
mod open_account;
mod quick_connect;
mod saved_accounts;
mod sign_in;
mod sign_out;
mod sqlite;
mod store;
mod tokens;

pub use account::Account;
pub use accounts::Accounts;
pub use auth::{Auth, Code, Codes, Options, SignInMethod, SignInResult, User};
pub use credentials::Credentials;
pub(crate) use forget_server::ForgetServer;
pub(crate) use open_account::OpenAccount;
pub use quick_connect::QuickConnect;
pub(crate) use saved_accounts::SavedAccounts;
pub(crate) use sign_in::SignIn;
pub(crate) use sign_out::SignOut;
pub(crate) use sqlite::SqliteStore;
pub use store::Store;
pub use tokens::SecretStore;
pub(crate) use tokens::Tokens;
