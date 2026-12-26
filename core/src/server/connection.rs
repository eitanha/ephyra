use std::sync::Arc;

use tokio_util::task::AbortOnDropHandle;

use super::{Address, Addresses};
use crate::{Error, runtime::Runtime};

/// Sends requests to the address of a server that works. What a request looks like, only its sender knows.
///
/// An address where the server did not answer is given up, so that the next request looks for one that works. A request
/// that could not connect is sent once more itself, since the server never saw it.
pub(crate) struct Connection {
    addresses: Arc<dyn Addresses>,
    runtime: Runtime,
}

/// Why a request failed, as far as it says something about the address
pub(crate) enum SendError {
    /// The server never saw the request
    Connect(Error),
    /// The server may have seen it, but its answer did not come through
    Interrupted(Error),
    /// The server itself said no
    Response(Error),
}

impl Connection {
    pub fn new(addresses: Arc<dyn Addresses>, runtime: Runtime) -> Self {
        Self { addresses, runtime }
    }

    /// `request` sends it to one address
    pub async fn send<T, Fut>(
        &self,
        server_id: &str,
        request: impl Fn(Address) -> Fut + Send + Sync,
    ) -> Result<T, Error>
    where
        T: Send + 'static,
        Fut: Future<Output = Result<T, SendError>> + Send + 'static,
    {
        match self.send_once(server_id, &request).await? {
            Err(SendError::Connect(_)) => {}
            result => return result.map_err(SendError::into_error),
        }
        self.send_once(server_id, &request).await?.map_err(SendError::into_error)
    }

    /// The outer error is for a server without an address that works
    async fn send_once<T, Fut>(
        &self,
        server_id: &str,
        request: &(impl Fn(Address) -> Fut + Send + Sync),
    ) -> Result<Result<T, SendError>, Error>
    where
        T: Send + 'static,
        Fut: Future<Output = Result<T, SendError>> + Send + 'static,
    {
        let address = self.addresses.current(server_id).await?;

        let sent = AbortOnDropHandle::new(self.runtime.spawn(request(address.clone())));
        let answer = sent.await.map_err(Error::internal)?;

        if let Err(SendError::Connect(_) | SendError::Interrupted(_)) = answer {
            self.addresses.mark_unreachable(server_id, &address);
        }
        Ok(answer)
    }
}

impl SendError {
    fn into_error(self) -> Error {
        match self {
            Self::Connect(error) | Self::Interrupted(error) | Self::Response(error) => error,
        }
    }
}

#[cfg(test)]
mod tests {
    use std::sync::Mutex;

    use async_trait::async_trait;

    use super::*;

    const HOME: &str = "http://192.168.1.10:8096";
    const PUBLIC: &str = "https://example.com";

    /// The addresses that are left, the best one first
    struct Places(Mutex<Vec<Address>>);

    #[async_trait]
    impl Addresses for Places {
        async fn current(&self, _: &str) -> Result<Address, Error> {
            let first = self.0.lock().unwrap().first().cloned();
            first.ok_or_else(|| Error::Unreachable { detail: "nowhere".into() })
        }

        fn mark_unreachable(&self, _: &str, address: &Address) {
            self.0.lock().unwrap().retain(|place| place != address);
        }

        fn forget(&self, _: &str) {}
    }

    /// Sends one request to a server at home and on the internet. Returns what came of it, where it was sent, and which
    /// address the next request would use
    async fn send(
        answer: fn(&str) -> Result<&'static str, SendError>,
    ) -> (Result<&'static str, Error>, Vec<String>, Option<String>) {
        let places = Arc::new(Places(Mutex::new(vec![HOME.parse().unwrap(), PUBLIC.parse().unwrap()])));
        let connection = Connection::new(places.clone(), Runtime::start().unwrap());
        let sent = Arc::new(Mutex::new(Vec::new()));

        let request = |address: Address| {
            sent.lock().unwrap().push(address.to_string());
            async move { answer(&address.to_string()) }
        };
        let result = connection.send("1", request).await;

        let next = places.current("1").await.ok().map(|address| address.to_string());
        (result, sent.lock().unwrap().clone(), next)
    }

    fn error() -> Error {
        Error::Unreachable { detail: "gone".into() }
    }

    #[tokio::test]
    async fn a_request_that_could_not_connect_goes_to_the_next_address() {
        let (result, sent, next) =
            send(|address| if address == HOME { Err(SendError::Connect(error())) } else { Ok("hello") }).await;

        assert_eq!(result, Ok("hello"));
        assert_eq!(sent, [HOME, PUBLIC]);
        assert_eq!(next.as_deref(), Some(PUBLIC));
    }

    #[tokio::test]
    async fn it_is_sent_again_only_once() {
        let (result, sent, next) = send(|_| Err(SendError::Connect(error()))).await;

        assert_eq!(result, Err(error()));
        assert_eq!(sent, [HOME, PUBLIC]);
        assert_eq!(next, None);
    }

    #[tokio::test]
    async fn a_request_that_the_server_may_have_seen_is_never_repeated() {
        let (result, sent, next) = send(|_| Err(SendError::Interrupted(error()))).await;

        assert_eq!(result, Err(error()));
        assert_eq!(sent, [HOME]);
        assert_eq!(next.as_deref(), Some(PUBLIC), "but the next one looks for an address that works");
    }

    #[tokio::test]
    async fn an_address_where_the_server_says_no_works() {
        let (result, sent, next) = send(|_| Err(SendError::Response(error()))).await;

        assert_eq!(result, Err(error()));
        assert_eq!(sent, [HOME]);
        assert_eq!(next.as_deref(), Some(HOME));
    }
}
