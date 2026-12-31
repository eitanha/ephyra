use std::sync::Arc;

use secrecy::SecretString;

use super::{
    api::{RawAnswer, Request},
    error,
    transport::Transport,
};
use crate::{Error, account::Credentials, runtime::Runtime};

/// Asks the servers that this device knows, and logs what failed
pub struct Requests {
    pub transport: Arc<dyn Transport>,
    pub runtime: Runtime,
}

impl Requests {
    /// As one account, to its server
    pub async fn send_as<T: Send + 'static>(&self, account: &dyn Credentials, request: Request<T>) -> Result<T, Error> {
        let (server_id, token) = account.get().await?;
        self.send(&server_id, Some(&token), request).await
    }

    /// Without a token, the request is signed out
    pub async fn send<T: Send + 'static>(
        &self,
        server_id: &str,
        token: Option<&SecretString>,
        request: Request<T>,
    ) -> Result<T, Error> {
        let name = request.raw.to_string();
        let result = match self.transport.send(server_id, token, &request.raw).await {
            Ok(answer) => self.read(request, answer).await,
            Err(error) => Err(error),
        };
        result.inspect_err(|error| tracing::warn!("{name}: {error}"))
    }

    /// A long list takes a while, and the thread that waits for it can be the one of the UI
    async fn read<T: Send + 'static>(&self, request: Request<T>, answer: RawAnswer) -> Result<T, Error> {
        let reading = self.runtime.spawn(async move { request.read(&answer.body) });
        reading.await.map_err(Error::internal)?.map_err(error::to_read_error)
    }
}

#[cfg(test)]
mod tests {
    use async_trait::async_trait;

    use super::*;
    use crate::integrations::jellyfin::api::{RawRequest, quick_connect};

    /// Always answers this
    struct Server(&'static str);

    #[async_trait]
    impl Transport for Server {
        async fn send(&self, _: &str, _: Option<&SecretString>, _: &RawRequest) -> Result<RawAnswer, Error> {
            Ok(RawAnswer { body: self.0.into(), sent_at: None })
        }
    }

    #[tokio::test]
    async fn an_answer_that_makes_no_sense_is_an_error_of_the_server() {
        let ask = async |answer| {
            let requests = Requests { transport: Arc::new(Server(answer)), runtime: Runtime::start().unwrap() };
            requests.send("1", None, quick_connect::is_enabled()).await
        };

        assert_eq!(ask("true").await, Ok(true));
        assert!(matches!(ask("<html>").await, Err(Error::Server { .. })));
    }
}
