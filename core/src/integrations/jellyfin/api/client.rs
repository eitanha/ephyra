use std::{collections::HashMap, error::Error as StdError, time::Duration};

use reqwest::{Response, header::AUTHORIZATION};
use secrecy::SecretString;
use serde::Deserialize;
use url::Url;

use super::{Error, Identity, Request, links, tls};

/// How long to wait for a connection. Provisional
const CONNECT: Duration = Duration::from_secs(5);

/// How long a server has to answer. Provisional
const ANSWER: Duration = Duration::from_secs(15);

/// How long a server has to say who it is. Provisional
const PUBLIC_ANSWER: Duration = Duration::from_secs(10);

const PUBLIC_INFO: &str = "/System/Info/Public";

/// Sends requests to any Jellyfin server, over connections that it keeps
#[derive(Clone)]
pub struct Client {
    http: reqwest::Client,
    identity: Identity,
}

/// What a server tells anyone who asks
#[derive(Deserialize)]
#[serde(rename_all = "PascalCase")]
pub struct PublicInfo {
    pub id: String,
    pub server_name: String,
    pub version: String,
    pub product_name: String,
}

impl Client {
    pub fn new(identity: Identity) -> Result<Self, Box<dyn StdError + Send + Sync>> {
        let http = reqwest::Client::builder().tls_backend_preconfigured(tls::config()?).connect_timeout(CONNECT);
        Ok(Self { http: http.build()?, identity })
    }

    /// `server` is its address. Without a token, the request is signed out
    pub async fn send<T>(&self, server: &Url, token: Option<&SecretString>, request: &Request<T>) -> Result<T, Error> {
        let mut http = self
            .http
            .request(request.method.clone(), links::on(server, &request.path))
            .header(AUTHORIZATION, self.identity.header(token))
            .query(&request.params)
            .timeout(ANSWER);
        if let Some(body) = &request.body {
            http = http.json(body);
        }

        let response = succeeded(http.send().await.map_err(Error::sending)?).await?;
        let answer = response.bytes().await.map_err(Error::sending)?;
        (request.read)(&answer).map_err(|error| Error::Unreadable(error.to_string()))
    }

    /// Who answers at this address, and where it did: it can send us on to another address
    pub async fn public_info(&self, server: &Url) -> Result<(PublicInfo, Url), Error> {
        let http = self.http.get(links::on(server, PUBLIC_INFO)).timeout(PUBLIC_ANSWER);
        let response = http.send().await.map_err(Error::sending)?;

        let elsewhere = || Error::Unreadable("it sent us to another page".into());
        let answered = links::server(response.url(), PUBLIC_INFO).ok_or_else(elsewhere)?;
        let info = succeeded(response).await?.json().await.map_err(Error::reading)?;
        Ok((info, answered))
    }

    /// For what someone else asks the server for, such as a player. They hold the token, so they must never reach a log
    pub fn headers(&self, token: &SecretString) -> HashMap<String, String> {
        let header = self.identity.header(Some(token));
        let text = header.to_str().unwrap_or_default();
        HashMap::from([(AUTHORIZATION.to_string(), text.into())])
    }

    /// This device's id, which the server gives to what it converts for us
    pub fn device_id(&self) -> &str {
        &self.identity.device_id
    }
}

async fn succeeded(response: Response) -> Result<Response, Error> {
    if response.status().is_success() { Ok(response) } else { Err(Error::answered(response).await) }
}
