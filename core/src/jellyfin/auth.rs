use std::{sync::Arc, time::Duration};

use async_trait::async_trait;
use reqwest::Method;
use secrecy::{ExposeSecret, SecretString};
use serde::{Deserialize, de::DeserializeOwned};
use serde_json::json;
use tokio::time::{Instant, sleep};
use tokio_util::task::AbortOnDropHandle;

use super::{Call, Exchange};
use crate::{
    Error,
    account::{Auth, Code, Codes, Options, Proof, SignedIn, User},
    runtime::Runtime,
};

/// Jellyfin forgets a code after 10 minutes. It does not say so in its answer
const LASTS: Duration = Duration::from_secs(10 * 60);

/// How often to ask whether a code was approved
const ASK_AGAIN: Duration = Duration::from_secs(2);

/// Signs in and out over HTTP
#[derive(Clone)]
pub struct ServerAuth {
    pub exchange: Arc<dyn Exchange>,
    pub runtime: Runtime,
}

impl ServerAuth {
    async fn ask<T: DeserializeOwned>(&self, call: Call) -> Result<T, Error> {
        let body = self.exchange.send(call).await?;
        serde_json::from_slice(&body)
            .map_err(|error| Error::Server { detail: format!("an answer we do not understand: {error}") })
    }

    async fn is_approved(&self, server: &str, secret: &SecretString) -> Result<bool, Error> {
        let params = vec![("secret", secret.expose_secret().to_owned())];
        let state: CodeJson = self.ask(Call { params, ..get(server, "/QuickConnect/Connect") }).await?;
        Ok(state.authenticated)
    }

    async fn wait(&self, server: &str, code: &Code) -> Result<(), Error> {
        let end = Instant::now() + code.lasts;

        while Instant::now() < end {
            match self.is_approved(server, &code.secret).await {
                Ok(true) => return Ok(()),
                // The user may be approving it right now, so a bad connection does not end the wait
                Ok(false) | Err(Error::Unreachable { .. } | Error::Server { .. }) => sleep(ASK_AGAIN).await,
                Err(error) => return Err(error),
            }
        }
        Err(Error::NotFound { detail: "the Quick Connect code is too old".into() })
    }
}

#[async_trait]
impl Auth for ServerAuth {
    async fn options(&self, server: &str) -> Result<Options, Error> {
        let quick_connect = self.ask(get(server, "/QuickConnect/Enabled")).await?;
        Ok(Options { quick_connect })
    }

    async fn sign_in(&self, server: &str, proof: Proof) -> Result<SignedIn, Error> {
        let (path, body) = match proof {
            Proof::Password { username, password } => {
                ("/Users/AuthenticateByName", json!({ "Username": username, "Pw": password.expose_secret() }))
            }
            Proof::Code(secret) => ("/Users/AuthenticateWithQuickConnect", json!({ "Secret": secret.expose_secret() })),
        };
        let answer: SignedInJson = self.ask(Call { body: Some(body), ..post(server, path) }).await?;
        Ok(SignedIn { user: answer.user.into(), token: answer.access_token })
    }

    async fn user(&self, server: &str, token: &SecretString) -> Result<User, Error> {
        let user: UserJson = self.ask(Call { token: Some(token.clone()), ..get(server, "/Users/Me") }).await?;
        Ok(user.into())
    }

    async fn sign_out(&self, server: &str, token: &SecretString) -> Result<(), Error> {
        self.exchange.send(Call { token: Some(token.clone()), ..post(server, "/Sessions/Logout") }).await?;
        Ok(())
    }
}

#[async_trait]
impl Codes for ServerAuth {
    async fn request(&self, server: &str) -> Result<Code, Error> {
        let answer: NewCodeJson = self.ask(post(server, "/QuickConnect/Initiate")).await?;
        Ok(Code { code: answer.code, secret: answer.secret, lasts: LASTS })
    }

    async fn approved(&self, server: &str, code: &Code) -> Result<(), Error> {
        let (auth, server, code) = (self.clone(), server.to_owned(), code.clone());
        let waiting = self.runtime.spawn(async move { auth.wait(&server, &code).await });
        AbortOnDropHandle::new(waiting).await.map_err(Error::internal)?
    }
}

fn get(server: &str, path: &str) -> Call {
    call(Method::GET, server, path)
}

fn post(server: &str, path: &str) -> Call {
    call(Method::POST, server, path)
}

fn call(method: Method, server: &str, path: &str) -> Call {
    Call { server: server.into(), token: None, method, path: path.into(), params: Vec::new(), body: None }
}

#[derive(Deserialize)]
#[serde(rename_all = "PascalCase")]
struct SignedInJson {
    user: UserJson,
    #[serde(deserialize_with = "secret")]
    access_token: SecretString,
}

#[derive(Deserialize)]
#[serde(rename_all = "PascalCase")]
struct UserJson {
    id: String,
    name: String,
}

impl From<UserJson> for User {
    fn from(json: UserJson) -> Self {
        Self { id: json.id, name: json.name }
    }
}

#[derive(Deserialize)]
#[serde(rename_all = "PascalCase")]
struct NewCodeJson {
    code: String,
    #[serde(deserialize_with = "secret")]
    secret: SecretString,
}

#[derive(Deserialize)]
#[serde(rename_all = "PascalCase")]
struct CodeJson {
    authenticated: bool,
}

fn secret<'de, D: serde::Deserializer<'de>>(json: D) -> Result<SecretString, D::Error> {
    String::deserialize(json).map(SecretString::from)
}
