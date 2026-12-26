//! What the tests share: a `Client` on a new device, and a stand-in for Jellyfin.
#![allow(dead_code, reason = "each test file uses its own part of it")]

use std::{
    collections::HashMap,
    pin::pin,
    sync::{Arc, Mutex},
    time::Duration,
};

use ephyra_core::{
    Error,
    account::SecretStore,
    client::{Client, Device, Session},
    server::Server,
};
use tempfile::TempDir;
use wiremock::{
    Mock, MockServer, Request, ResponseTemplate,
    matchers::{body_json, method, path, query_param},
};

/// As Jellyfin 12.4 sends it
pub const INFO: &str = r#"{"LocalAddress":"http://172.17.0.2:8096","ServerName":"Home","Version":"12.4.0","ProductName":"Jellyfin Server","OperatingSystem":"","Id":"f0b3381645f04afb9a0e392e74b6a1b0","StartupWizardCompleted":true}"#;

pub const TOKEN: &str = "5f1c1f1c4c0b4c5e8a3f";

/// A token store that a test can look into
#[derive(Default)]
pub struct Secrets(pub Mutex<HashMap<String, String>>);

impl SecretStore for Secrets {
    fn get(&self, key: String) -> Result<Option<String>, Error> {
        Ok(self.0.lock().unwrap().get(&key).cloned())
    }

    fn put(&self, key: String, value: String) -> Result<(), Error> {
        self.0.lock().unwrap().insert(key, value);
        Ok(())
    }

    fn delete(&self, key: String) -> Result<(), Error> {
        self.0.lock().unwrap().remove(&key);
        Ok(())
    }
}

/// A TV, with what it keeps between two starts of the app
pub struct Tv {
    folder: TempDir,
    pub secrets: Arc<Secrets>,
}

impl Tv {
    pub fn new() -> Self {
        Self { folder: tempfile::tempdir().unwrap(), secrets: Arc::default() }
    }

    pub fn start(&self) -> Arc<Client> {
        let device = Device { id: "tv-1".into(), name: "Living room".into() };
        Client::new(self.secrets.clone(), self.folder.path().display().to_string(), device).unwrap()
    }

    pub fn tokens(&self) -> Vec<String> {
        self.secrets.0.lock().unwrap().values().cloned().collect()
    }
}

/// A Jellyfin where alice's password is "correct"
pub struct Jellyfin(pub MockServer);

impl Jellyfin {
    /// A server of its own. `MockServer::start` would take a used one, which still gets the last requests of another test
    pub async fn start() -> Self {
        let jellyfin = Self(MockServer::builder().start().await);
        jellyfin.answer("GET", "/System/Info/Public", json(INFO)).await;
        jellyfin.answer("GET", "/QuickConnect/Enabled", json("true")).await;
        jellyfin.answer("GET", "/Users/Me", json(r#"{"Id":"a1","Name":"alice","PrimaryImageTag":"3f"}"#)).await;
        jellyfin.answer("POST", "/Sessions/Logout", ResponseTemplate::new(204)).await;
        jellyfin.answer("POST", "/Users/AuthenticateByName", ResponseTemplate::new(401)).await;

        let correct = serde_json::json!({ "Username": "alice", "Pw": "correct" });
        Mock::given(method("POST"))
            .and(path("/Users/AuthenticateByName"))
            .and(body_json(correct))
            .respond_with(json(&signed_in()))
            .with_priority(1)
            .mount(&jellyfin.0)
            .await;
        jellyfin
    }

    /// Gives out a code that is approved after `asked` questions about it
    pub async fn quick_connect(&self, asked: u64) {
        self.answer(
            "POST",
            "/QuickConnect/Initiate",
            json(r#"{"Code":"482913","Secret":"hush","Authenticated":false}"#),
        )
        .await;
        let state = || Mock::given(method("GET")).and(path("/QuickConnect/Connect")).and(query_param("secret", "hush"));
        let waiting = json(r#"{"Code":"482913","Secret":"hush","Authenticated":false}"#);
        let approved = json(r#"{"Code":"482913","Secret":"hush","Authenticated":true}"#);

        state().respond_with(approved).mount(&self.0).await;
        if asked > 0 {
            state().respond_with(waiting).up_to_n_times(asked).with_priority(1).mount(&self.0).await;
        }
        let secret = body_json(serde_json::json!({ "Secret": "hush" }));
        let sign_in = Mock::given(method("POST")).and(path("/Users/AuthenticateWithQuickConnect")).and(secret);
        sign_in.respond_with(json(&signed_in())).mount(&self.0).await;
    }

    pub async fn answer(&self, verb: &str, at: &str, answer: ResponseTemplate) {
        Mock::given(method(verb)).and(path(at)).respond_with(answer).mount(&self.0).await;
    }

    pub async fn add_to(&self, client: &Client) -> Server {
        client.servers().add(self.0.address().to_string()).await.unwrap()
    }

    /// Opens alice's session
    pub async fn open(&self, client: &Client) -> Arc<Session> {
        let server = self.add_to(client).await;
        let account = client.accounts().sign_in(server.id, "alice".into(), "correct".into()).await.unwrap();
        client.open_session(account.id)
    }

    pub async fn requests(&self, to: &str) -> Vec<Request> {
        let all = self.0.received_requests().await.unwrap();
        all.into_iter().filter(|request| request.url.path() == to).collect()
    }
}

pub fn json(body: &str) -> ResponseTemplate {
    ResponseTemplate::new(200).set_body_raw(body, "application/json")
}

fn signed_in() -> String {
    format!(
        r#"{{"User":{{"Id":"a1","Name":"alice","PrimaryImageTag":"3f","ServerId":"x"}},"AccessToken":"{TOKEN}","ServerId":"x"}}"#
    )
}

/// Waits until something is so, for work that nobody waits for
pub async fn eventually<F: Future<Output = bool>>(what: &str, is: impl Fn() -> F) {
    for _ in 0..200 {
        if is().await {
            return;
        }
        tokio::time::sleep(Duration::from_millis(10)).await;
    }
    panic!("never happened: {what}");
}

/// Stops a call at its first `.await`, then its second, and so on, and checks the state each time
pub async fn stop_everywhere<T, F: Future>(
    prepare: impl AsyncFn() -> T,
    call: impl Fn(&T) -> F,
    check: impl AsyncFn(T),
) {
    for stop in 1.. {
        let state = prepare().await;
        let finished = poll_times(call(&state), stop).await;
        check(state).await;
        if finished {
            return;
        }
    }
}

/// Polls a call at most this many times, then drops it. Says whether it finished
async fn poll_times<F: Future>(call: F, times: usize) -> bool {
    let mut call = pin!(call);
    let mut polls = 0;
    std::future::poll_fn(|context| {
        polls += 1;
        match call.as_mut().poll(context) {
            std::task::Poll::Ready(_) => std::task::Poll::Ready(true),
            std::task::Poll::Pending if polls >= times => std::task::Poll::Ready(false),
            std::task::Poll::Pending => std::task::Poll::Pending,
        }
    })
    .await
}
