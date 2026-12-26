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
    account::{self, Code, Options, SignInMethod, SignInResult, User},
    runtime::Runtime,
};

/// Jellyfin forgets a code after 10 minutes. It does not say so in its answer
const CODE_LIFETIME: Duration = Duration::from_secs(10 * 60);

/// How often to ask whether a code was approved
const POLL_INTERVAL: Duration = Duration::from_secs(2);

/// Signs in and out over HTTP
pub struct Auth {
    pub requests: Arc<Requests>,
}

#[async_trait]
impl account::Auth for Auth {
    async fn sign_in_options(&self, server_id: &str) -> Result<Options, Error> {
        let quick_connect = self.requests.send(server_id, None, quick_connect::is_enabled()).await?;
        Ok(Options { quick_connect })
    }

    async fn sign_in(&self, server_id: &str, method: SignInMethod) -> Result<SignInResult, Error> {
        let request = match method {
            SignInMethod::Password { username, password } => users::sign_in(&username, &password),
            SignInMethod::QuickConnect(secret) => users::sign_in_with_code(&secret),
        };
        let answer = self.requests.send(server_id, None, request).await?;
        Ok(SignInResult { user: user(answer.user, server_id), token: answer.access_token })
    }

    async fn user(&self, server_id: &str, token: &SecretString) -> Result<User, Error> {
        Ok(user(self.requests.send(server_id, Some(token), users::me()).await?, server_id))
    }

    async fn sign_out(&self, server_id: &str, token: &SecretString) -> Result<(), Error> {
        self.requests.send(server_id, Some(token), users::sign_out()).await
    }
}

/// Quick Connect codes over HTTP
#[derive(Clone)]
pub struct Codes {
    pub requests: Arc<Requests>,
    pub runtime: Runtime,
}

impl Codes {
    async fn is_approved(&self, server_id: &str, secret: &SecretString) -> Result<bool, Error> {
        let state = self.requests.send(server_id, None, quick_connect::state(secret)).await?;
        Ok(state.authenticated)
    }

    async fn poll_approval(&self, server_id: &str, code: &Code) -> Result<(), Error> {
        let deadline = Instant::now() + code.lifetime;

        while Instant::now() < deadline {
            match self.is_approved(server_id, &code.secret).await {
                Ok(true) => return Ok(()),
                // The user may be approving it right now, so a bad connection does not end the wait
                Ok(false) | Err(Error::Unreachable { .. } | Error::Server { .. }) => sleep(POLL_INTERVAL).await,
                Err(error) => return Err(error),
            }
        }
        Err(Error::NotFound { detail: "the Quick Connect code is too old".into() })
    }
}

#[async_trait]
impl account::Codes for Codes {
    async fn request(&self, server_id: &str) -> Result<Code, Error> {
        let answer = self.requests.send(server_id, None, quick_connect::start()).await?;
        Ok(Code { code: answer.code, secret: answer.secret, lifetime: CODE_LIFETIME })
    }

    async fn wait_for_approval(&self, server_id: &str, code: &Code) -> Result<(), Error> {
        let (codes, server_id, code) = (self.clone(), server_id.to_owned(), code.clone());
        let waiting = self.runtime.spawn(async move { codes.poll_approval(&server_id, &code).await });
        AbortOnDropHandle::new(waiting).await.map_err(Error::internal)?
    }
}

/// As the core knows them. `server_id` is who sent it
fn user(user: api::User, server_id: &str) -> User {
    let image =
        |tag| Image { server_id: server_id.into(), owner_id: user.id.clone(), kind: ImageKind::User, tag }.into();
    User { image: user.primary_image_tag.map(image), id: user.id, name: user.name }
}
