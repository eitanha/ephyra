use std::{sync::Arc, time::SystemTime};

use async_trait::async_trait;
use secrecy::SecretString;

use super::{
    api::{RawAnswer, RawRequest},
    clocks::Clocks,
    transport::Transport,
};
use crate::Error;

/// Remembers what time each server says it is when it answers
pub struct WithClocks {
    pub transport: Arc<dyn Transport>,
    pub clocks: Arc<Clocks>,
}

#[async_trait]
impl Transport for WithClocks {
    async fn send(
        &self,
        server_id: &str,
        token: Option<&SecretString>,
        request: &RawRequest,
    ) -> Result<RawAnswer, Error> {
        let answer = self.transport.send(server_id, token, request).await?;
        if let Some(sent_at) = answer.sent_at {
            self.clocks.set(server_id, sent_at, SystemTime::now());
        }
        Ok(answer)
    }
}

#[cfg(test)]
mod tests {
    use std::time::Duration;

    use super::*;
    use crate::integrations::jellyfin::api::items;

    /// A server where it is always this time
    struct Server(Option<SystemTime>);

    #[async_trait]
    impl Transport for Server {
        async fn send(&self, _: &str, _: Option<&SecretString>, _: &RawRequest) -> Result<RawAnswer, Error> {
            Ok(RawAnswer { body: b"hello".into(), sent_at: self.0 })
        }
    }

    #[tokio::test]
    async fn an_answer_says_what_time_it_is_on_its_server() {
        let now = SystemTime::now();
        let tomorrow = now + Duration::from_hours(24);

        for (sent_at, is_ahead) in [(Some(tomorrow), true), (None, false)] {
            let clocks = Arc::new(Clocks::default());
            let transport = WithClocks { transport: Arc::new(Server(sent_at)), clocks: clocks.clone() };

            let answer = transport.send("1", None, &items::details("m1").raw).await.unwrap();

            assert_eq!(answer.body, b"hello");
            assert_eq!(clocks.get("1", now) > now + Duration::from_hours(23), is_ahead);
            assert_eq!(clocks.get("2", now), now, "nothing is known about another server");
        }
    }
}
