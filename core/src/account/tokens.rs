use std::sync::Arc;

use secrecy::{ExposeSecret, SecretString};

use crate::{Error, runtime::Runtime};

/// Keeps access tokens, in the safe place each platform has. Its calls may hold their thread
#[cfg_attr(feature = "uniffi", uniffi::export(with_foreign))]
pub trait SecretStore: Send + Sync {
    fn get(&self, key: String) -> Result<Option<String>, Error>;
    fn put(&self, key: String, value: String) -> Result<(), Error>;
    fn delete(&self, key: String) -> Result<(), Error>;
}

/// The access token of each account. The only code that reads one from where the platform keeps it
pub(crate) struct Tokens {
    secrets: Arc<dyn SecretStore>,
    runtime: Runtime,
}

impl Tokens {
    pub fn new(secrets: Arc<dyn SecretStore>, runtime: Runtime) -> Self {
        Self { secrets, runtime }
    }

    pub async fn get(&self, account_id: &str) -> Result<Option<SecretString>, Error> {
        let (secrets, account_id) = (self.secrets.clone(), account_id.to_owned());
        self.runtime.run_blocking(move || Ok(secrets.get(account_id)?.map(SecretString::from))).await
    }

    pub async fn put(&self, account_id: &str, token: SecretString) -> Result<(), Error> {
        let (secrets, account_id) = (self.secrets.clone(), account_id.to_owned());
        self.runtime.run_blocking(move || secrets.put(account_id, token.expose_secret().to_owned())).await
    }

    pub async fn delete(&self, account_id: &str) -> Result<(), Error> {
        let (secrets, account_id) = (self.secrets.clone(), account_id.to_owned());
        self.runtime.run_blocking(move || secrets.delete(account_id)).await
    }
}
