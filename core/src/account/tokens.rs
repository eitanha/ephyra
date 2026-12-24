use std::sync::Arc;

use secrecy::{ExposeSecret, SecretString};

use super::SecretStore;
use crate::{Error, runtime::Runtime};

/// The access token of each account. The only code that reads one from where the platform keeps it
pub(crate) struct Tokens {
    secrets: Arc<dyn SecretStore>,
    runtime: Runtime,
}

impl Tokens {
    pub fn new(secrets: Arc<dyn SecretStore>, runtime: Runtime) -> Self {
        Self { secrets, runtime }
    }

    pub async fn get(&self, account: &str) -> Result<Option<SecretString>, Error> {
        let (secrets, account) = (self.secrets.clone(), account.to_owned());
        self.runtime.blocking(move || Ok(secrets.get(account)?.map(SecretString::from))).await
    }

    pub async fn put(&self, account: &str, token: SecretString) -> Result<(), Error> {
        let (secrets, account) = (self.secrets.clone(), account.to_owned());
        self.runtime.blocking(move || secrets.put(account, token.expose_secret().to_owned())).await
    }

    pub async fn delete(&self, account: &str) -> Result<(), Error> {
        let (secrets, account) = (self.secrets.clone(), account.to_owned());
        self.runtime.blocking(move || secrets.delete(account)).await
    }
}
