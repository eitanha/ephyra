use std::{
    collections::HashMap,
    error::Error as StdError,
    time::{Duration, SystemTime},
};

use reqwest::{Response, header::AUTHORIZATION};
use secrecy::SecretString;
use serde::Deserialize;
use url::Url;

use super::{Error, Identity, Request, date, links, tls};

/// How long to wait for a connection. Provisional
const CONNECT_TIMEOUT: Duration = Duration::from_secs(5);

/// How long a server has to answer. Provisional
const RESPONSE_TIMEOUT: Duration = Duration::from_secs(15);

/// How long a server has to say who it is. Provisional
const PUBLIC_INFO_TIMEOUT: Duration = Duration::from_secs(10);

const PUBLIC_INFO_PATH: &str = "/System/Info/Public";

/// Sends requests to any Jellyfin server, over connections that it keeps
#[derive(Clone)]
pub struct Client {
    http: reqwest::Client,
    identity: Identity,
}

/// What a server answered
pub struct Answer<T> {
    pub content: T,
    /// None when it does not say
    pub sent_at: Option<SystemTime>,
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
        let http =
            reqwest::Client::builder().tls_backend_preconfigured(tls::config()?).connect_timeout(CONNECT_TIMEOUT);
        Ok(Self { http: http.build()?, identity })
    }

    /// Without a token, the request is signed out
    pub async fn send<T>(
        &self,
        server_url: &Url,
        token: Option<&SecretString>,
        request: &Request<T>,
    ) -> Result<Answer<T>, Error> {
        let mut http = self
            .http
            .request(request.method.clone(), links::resolve(server_url, &request.path))
            .header(AUTHORIZATION, self.identity.header(token))
            .query(&request.params)
            .timeout(RESPONSE_TIMEOUT);
        if let Some(body) = &request.body {
            http = http.json(body);
        }

        let response = check_status(http.send().await.map_err(Error::from_send)?).await?;
        let sent_at = date::sent_at(response.headers());
        let body = response.bytes().await.map_err(Error::from_send)?;
        let content = (request.parse)(&body).map_err(|error| Error::Unreadable(error.to_string()))?;
        Ok(Answer { content, sent_at })
    }

    /// Who answers at this address, and where it did: it can send us on to another address
    pub async fn public_info(&self, server_url: &Url) -> Result<(PublicInfo, Url), Error> {
        let http = self.http.get(links::resolve(server_url, PUBLIC_INFO_PATH)).timeout(PUBLIC_INFO_TIMEOUT);
        let response = http.send().await.map_err(Error::from_send)?;

        let redirected = || Error::Unreadable("it sent us to another page".into());
        let server_url = links::strip_path(response.url(), PUBLIC_INFO_PATH).ok_or_else(redirected)?;
        let info = check_status(response).await?.json().await.map_err(Error::from_read)?;
        Ok((info, server_url))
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

async fn check_status(response: Response) -> Result<Response, Error> {
    if response.status().is_success() { Ok(response) } else { Err(Error::from_response(response).await) }
}
