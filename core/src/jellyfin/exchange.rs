use std::{sync::Arc, time::Duration};

use async_trait::async_trait;
use reqwest::{Method, StatusCode, header::AUTHORIZATION};
use secrecy::{ExposeSecret, SecretString};
use serde::de::DeserializeOwned;
use tokio_util::task::AbortOnDropHandle;

use super::{Identity, problem};
use crate::{
    Error,
    runtime::Runtime,
    server::{Address, Addresses},
};

/// How long a server has to answer. Provisional
const ANSWER: Duration = Duration::from_secs(15);

/// One request to a server, and nothing about where that server is
#[derive(Clone)]
pub struct Call {
    pub server: String,
    pub token: Option<SecretString>,
    pub method: Method,
    pub path: String,
    /// What comes after the `?`. It can hold a secret, so it is never logged
    pub params: Vec<(&'static str, String)>,
    pub body: Option<serde_json::Value>,
}

impl Call {
    /// Signed out, and with nothing but its path
    pub fn new(method: Method, server: &str, path: &str) -> Self {
        Self { server: server.into(), token: None, method, path: path.into(), params: Vec::new(), body: None }
    }
}

/// Sends a request, and returns what the server answered when it succeeded
#[async_trait]
pub trait Exchange: Send + Sync {
    async fn send(&self, call: Call) -> Result<Vec<u8>, Error>;
}

/// What an answer says
pub fn read<T: DeserializeOwned>(answer: &[u8]) -> Result<T, Error> {
    let answer = serde_json::from_slice(answer);
    answer.map_err(|error| Error::Server { detail: format!("an answer we do not understand: {error}") })
}

/// Sends requests over HTTP, to the address that works.
///
/// An address where the server did not answer is given up, so that the next request looks for one that works. A request
/// that could not connect is sent once more itself, since the server never saw it.
pub struct Http {
    pub connections: reqwest::Client,
    pub addresses: Arc<dyn Addresses>,
    pub identity: Identity,
    pub runtime: Runtime,
}

#[async_trait]
impl Exchange for Http {
    async fn send(&self, call: Call) -> Result<Vec<u8>, Error> {
        let address = self.addresses.current(&call.server).await?;

        match self.ask(&call, address).await {
            Err(Failed::ToConnect(_)) => {}
            answered => return answered.map_err(Failed::into_error),
        }
        let address = self.addresses.current(&call.server).await?;
        self.ask(&call, address).await.map_err(Failed::into_error)
    }
}

impl Http {
    async fn ask(&self, call: &Call, address: Address) -> Result<Vec<u8>, Failed> {
        let answer = self.exchange(call, address.clone()).await;
        if let Err(Failed::ToConnect(_) | Failed::Halfway(_)) = answer {
            self.addresses.lost(&call.server, &address);
        }
        answer
    }

    async fn exchange(&self, call: &Call, address: Address) -> Result<Vec<u8>, Failed> {
        let mut request = self
            .connections
            .request(call.method.clone(), address.join(&call.path))
            .header(AUTHORIZATION, self.identity.header(call.token.as_ref().map(ExposeSecret::expose_secret)))
            .query(&call.params)
            .timeout(ANSWER);
        if let Some(body) = &call.body {
            request = request.json(body);
        }

        let answer = AbortOnDropHandle::new(self.runtime.spawn(async move {
            let response = request.send().await.map_err(|error| Failed::sending(error, &address))?;
            let status = response.status();
            if !status.is_success() {
                return Err(Failed::answered(status, problem::answered(response).await));
            }
            let body = response.bytes().await;
            body.map(Vec::from).map_err(|error| Failed::Halfway(problem::sending(error, &address)))
        }));
        answer.await.map_err(|error| Failed::Answered(Error::internal(error)))?
    }
}

enum Failed {
    /// The server never saw the request
    ToConnect(Error),
    /// The server may have seen it, but its answer did not come through
    Halfway(Error),
    /// The server itself said no
    Answered(Error),
}

impl Failed {
    fn sending(error: reqwest::Error, address: &Address) -> Self {
        let connecting = error.is_connect();
        let error = problem::sending(error, address);
        if connecting { Self::ToConnect(error) } else { Self::Halfway(error) }
    }

    fn answered(status: StatusCode, error: Error) -> Self {
        if problem::is_in_front(status) { Self::Halfway(error) } else { Self::Answered(error) }
    }

    fn into_error(self) -> Error {
        match self {
            Self::ToConnect(error) | Self::Halfway(error) | Self::Answered(error) => error,
        }
    }
}

/// Logs every request that failed
pub struct Logged(pub Arc<dyn Exchange>);

#[async_trait]
impl Exchange for Logged {
    async fn send(&self, call: Call) -> Result<Vec<u8>, Error> {
        let request = format!("{} {}", call.method, call.path);
        self.0.send(call).await.inspect_err(|error| tracing::warn!("{request}: {error}"))
    }
}
