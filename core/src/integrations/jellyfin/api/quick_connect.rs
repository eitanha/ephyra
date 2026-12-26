//! Codes that a user approves on a device where they are signed in already.

use secrecy::{ExposeSecret, SecretString};
use serde::Deserialize;

use super::{Request, users::secret};

#[derive(Deserialize)]
#[serde(rename_all = "PascalCase")]
pub struct Code {
    /// What the user types
    pub code: String,
    /// What this device asks about it with, and signs in with
    #[serde(deserialize_with = "secret")]
    pub secret: SecretString,
}

#[derive(Deserialize)]
#[serde(rename_all = "PascalCase")]
pub struct State {
    pub authenticated: bool,
}

pub fn is_enabled() -> Request<bool> {
    Request::get("/QuickConnect/Enabled")
}

pub fn start() -> Request<Code> {
    Request::post("/QuickConnect/Initiate")
}

pub fn state(code: &SecretString) -> Request<State> {
    Request::get("/QuickConnect/Connect").params(vec![("secret", code.expose_secret().into())])
}
