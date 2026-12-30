//! Users, and signing in and out.

use reqwest::Method;
use secrecy::{ExposeSecret, SecretString};
use serde::{Deserialize, Deserializer};
use serde_json::json;

use super::Request;

#[derive(Deserialize)]
#[serde(rename_all = "PascalCase")]
pub struct User {
    pub id: String,
    pub name: String,
    pub primary_image_tag: Option<String>,
    #[serde(default)]
    pub configuration: UserConfiguration,
}

/// The user's own settings, which all their apps share
#[derive(Deserialize)]
#[serde(rename_all = "PascalCase", default)]
pub struct UserConfiguration {
    pub remember_audio_selections: bool,
    pub remember_subtitle_selections: bool,
}

impl Default for UserConfiguration {
    /// As the server has them until the user changes them
    fn default() -> Self {
        Self { remember_audio_selections: true, remember_subtitle_selections: true }
    }
}

#[derive(Deserialize)]
#[serde(rename_all = "PascalCase")]
pub struct AuthenticationResult {
    pub user: User,
    #[serde(deserialize_with = "secret")]
    pub access_token: SecretString,
}

pub fn sign_in(username: &str, password: &SecretString) -> Request<AuthenticationResult> {
    let body = json!({ "Username": username, "Pw": password.expose_secret() });
    Request::post("/Users/AuthenticateByName").body(body)
}

/// With the secret of a Quick Connect code that was approved
pub fn sign_in_with_code(code: &SecretString) -> Request<AuthenticationResult> {
    Request::post("/Users/AuthenticateWithQuickConnect").body(json!({ "Secret": code.expose_secret() }))
}

/// Ends the sign-in whose token is sent
pub fn sign_out() -> Request<()> {
    Request::command(Method::POST, "/Sessions/Logout")
}

/// The user whose token is sent
pub fn me() -> Request<User> {
    Request::get("/Users/Me")
}

pub(super) fn secret<'de, D: Deserializer<'de>>(json: D) -> Result<SecretString, D::Error> {
    String::deserialize(json).map(SecretString::from)
}
