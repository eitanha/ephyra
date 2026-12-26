use std::fmt;

use reqwest::Method;
use serde::de::DeserializeOwned;
use serde_json::Value;

/// What comes after the `?`
pub type Params = Vec<(&'static str, String)>;

/// One request, which is answered with a `T`. It does not say which server it is for, or who asks, so it can be sent
/// again to another address
pub struct Request<T> {
    pub(super) method: Method,
    pub(super) path: String,
    /// They can hold a secret, so they are never logged
    pub(super) params: Params,
    pub(super) body: Option<Value>,
    pub(super) parse: fn(&[u8]) -> serde_json::Result<T>,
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
        Self { method, path: path.into(), params: Vec::new(), body: None, parse }
    }

    pub(super) fn params(self, params: Params) -> Self {
        Self { params, ..self }
    }

    pub(super) fn body(self, body: Value) -> Self {
        Self { body: Some(body), ..self }
    }
}

/// For the log, such as "GET /Items"
impl<T> fmt::Display for Request<T> {
    fn fmt(&self, f: &mut fmt::Formatter) -> fmt::Result {
        write!(f, "{} {}", self.method, self.path)
    }
}
