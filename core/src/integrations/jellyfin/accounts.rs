use std::{sync::Arc, time::Duration};

use async_trait::async_trait;
use secrecy::SecretString;
use tokio::time::{Instant, sleep};
use tokio_util::task::AbortOnDropHandle;

use super::{
    Requests,
    api::{self, quick_connect, users},
    images::{Image, ImageKind},
};
use crate::{
    Error,
    account::{self, Code, Options, Proof, SignedIn, User},
    runtime::Runtime,
};

/// Jellyfin forgets a code after 10 minutes. It does not say so in its answer
const LASTS: Duration = Duration::from_secs(10 * 60);

/// How often to ask whether a code was approved
const ASK_AGAIN: Duration = Duration::from_secs(2);

/// Signs in and out over HTTP
pub struct Auth {
    pub requests: Arc<Requests>,
}

#[async_trait]
impl account::Auth for Auth {
    async fn options(&self, server: &str) -> Result<Options, Error> {
        let quick_connect = self.requests.send(server, None, quick_connect::is_enabled()).await?;
        Ok(Options { quick_connect })
    }

    async fn sign_in(&self, server: &str, proof: Proof) -> Result<SignedIn, Error> {
        let request = match proof {
            Proof::Password { username, password } => users::sign_in(&username, &password),
            Proof::Code(secret) => users::sign_in_with_code(&secret),
        };
        let answer = self.requests.send(server, None, request).await?;
        Ok(SignedIn { user: user(answer.user, server), token: answer.access_token })
    }

    async fn user(&self, server: &str, token: &SecretString) -> Result<User, Error> {
        Ok(user(self.requests.send(server, Some(token), users::me()).await?, server))
    }

    async fn sign_out(&self, server: &str, token: &SecretString) -> Result<(), Error> {
        self.requests.send(server, Some(token), users::sign_out()).await
    }
}

/// Quick Connect codes over HTTP
#[derive(Clone)]
pub struct Codes {
    pub requests: Arc<Requests>,
    pub runtime: Runtime,
}

impl Codes {
    async fn is_approved(&self, server: &str, secret: &SecretString) -> Result<bool, Error> {
        let state = self.requests.send(server, None, quick_connect::state(secret)).await?;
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
impl account::Codes for Codes {
    async fn request(&self, server: &str) -> Result<Code, Error> {
        let answer = self.requests.send(server, None, quick_connect::start()).await?;
        Ok(Code { code: answer.code, secret: answer.secret, lasts: LASTS })
    }

    async fn approved(&self, server: &str, code: &Code) -> Result<(), Error> {
        let (codes, server, code) = (self.clone(), server.to_owned(), code.clone());
        let waiting = self.runtime.spawn(async move { codes.wait(&server, &code).await });
        AbortOnDropHandle::new(waiting).await.map_err(Error::internal)?
    }
}

/// As the core knows them. `server` is who sent it
fn user(user: api::User, server: &str) -> User {
    let picture = |tag| Image { server: server.into(), of: user.id.clone(), kind: ImageKind::User, tag }.into();
    User { picture: user.primary_image_tag.map(picture), id: user.id, name: user.name }
}
