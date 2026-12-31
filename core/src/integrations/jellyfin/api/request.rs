use std::fmt;

use reqwest::Method;
use serde::de::DeserializeOwned;
use serde_json::Value;

use super::Error;

/// What comes after the `?`
pub type Params = Vec<(&'static str, String)>;

/// One request, which is answered with a `T`
pub struct Request<T> {
    pub raw: RawRequest,
    parse: fn(&[u8]) -> serde_json::Result<T>,
}

/// What is sent. It does not say which server it is for, or who asks, so it can be sent again to another address
#[derive(Clone)]
pub struct RawRequest {
    pub(super) method: Method,
    pub(super) path: String,
    /// They can hold a secret, so they are never logged
    pub(super) params: Params,
    pub(super) body: Option<Value>,
}

impl<T: DeserializeOwned> Request<T> {
    pub(super) fn get(path: impl Into<String>) -> Self {
        Self::new(Method::GET, path, |answer| serde_json::from_slice(answer))
    }

    pub(super) fn post(path: impl Into<String>) -> Self {
        Self::new(Method::POST, path, |answer| serde_json::from_slice(answer))
    }
}

impl Request<()> {
    /// Whatever the server answers, only its success matters
    pub(super) fn command(method: Method, path: impl Into<String>) -> Self {
        Self::new(method, path, |_| Ok(()))
    }
}

impl<T> Request<T> {
    fn new(method: Method, path: impl Into<String>, parse: fn(&[u8]) -> serde_json::Result<T>) -> Self {
        Self { raw: RawRequest { method, path: path.into(), params: Vec::new(), body: None }, parse }
    }

    pub(super) fn params(self, params: Params) -> Self {
        Self { raw: RawRequest { params, ..self.raw }, ..self }
    }

    pub(super) fn body(self, body: Value) -> Self {
        Self { raw: RawRequest { body: Some(body), ..self.raw }, ..self }
    }

    pub fn read(&self, answer: &[u8]) -> Result<T, Error> {
        (self.parse)(answer).map_err(|error| Error::Unreadable(error.to_string()))
    }
}

/// For the log, such as "GET /Items"
impl fmt::Display for RawRequest {
    fn fmt(&self, f: &mut fmt::Formatter) -> fmt::Result {
        write!(f, "{} {}", self.method, self.path)
    }
}
