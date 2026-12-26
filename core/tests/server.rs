//! Adding a server, over real connections to a stand-in for Jellyfin.

mod common;

use std::sync::Arc;

use common::{INFO, Tv, json};
use ephyra_core::{Error, server::Server};
use tokio::{
    io::{AsyncReadExt, AsyncWriteExt},
    net::TcpListener,
};
use tokio_rustls::{
    TlsAcceptor,
    rustls::{ServerConfig, crypto::aws_lc_rs, pki_types::PrivateKeyDer},
};
use wiremock::{Mock, MockServer, ResponseTemplate, matchers::path};

/// The app's own thread waits here, as it does on a phone or a TV: it has no tokio
fn add(address: String) -> Result<Server, Error> {
    let tv = Tv::new();
    let client = tv.start();
    client.runtime().block_on(client.servers().add(address))
}

async fn add_from_test(address: String) -> Result<Server, Error> {
    tokio::task::spawn_blocking(|| add(address)).await.unwrap()
}

async fn serve(at: &str, answer: ResponseTemplate) -> MockServer {
    let server = MockServer::start().await;
    Mock::given(path(at)).respond_with(answer).mount(&server).await;
    server
}

/// Android's garbage collector can take the `Client` while a page still uses what it handed out
#[tokio::test]
async fn works_after_the_client_is_gone() {
    let jellyfin = serve("/System/Info/Public", json(INFO)).await;
    let address = jellyfin.address().to_string();

    let tv = Tv::new();
    let servers = tv.start().servers();

    assert_eq!(servers.add(address).await.unwrap().name, "Home");
}

#[tokio::test]
async fn reads_who_the_server_is() {
    let jellyfin = serve("/System/Info/Public", json(INFO)).await;

    let server = add_from_test(jellyfin.address().to_string()).await.unwrap();

    assert_eq!(server.id, "f0b3381645f04afb9a0e392e74b6a1b0");
    assert_eq!(server.name, "Home");
    assert_eq!(server.addresses, [jellyfin.uri().parse().unwrap()]);
}

#[tokio::test]
async fn follows_a_server_that_moved() {
    let jellyfin = serve("/jellyfin/System/Info/Public", json(INFO)).await;
    let there = format!("{}/jellyfin/System/Info/Public", jellyfin.uri());
    let moved =
        serve("/System/Info/Public", ResponseTemplate::new(302).insert_header("location", there.as_str())).await;

    let server = add_from_test(moved.uri()).await.unwrap();

    assert_eq!(server.addresses, [format!("{}/jellyfin", jellyfin.uri()).parse().unwrap()]);
}

#[tokio::test]
async fn something_else_is_not_a_server() {
    let other = r#"{"ServerName":"Home","Version":"4.8.0","Id":"1"}"#;
    let page = ResponseTemplate::new(404).set_body_raw("<html>Nothing here</html>", "text/html");

    for answer in [json(other), json("not json"), page, ResponseTemplate::new(401)] {
        let site = serve("/System/Info/Public", answer).await;
        let error = add_from_test(site.uri()).await.unwrap_err();

        assert!(matches!(error, Error::NotFound { .. }), "{error}");
        assert!(!error.detail().contains("<html>"), "{error}");
    }
}

#[tokio::test]
async fn refuses_a_server_that_is_too_old() {
    let old = INFO.replace("12.4.0", "10.9.11");
    let jellyfin = serve("/System/Info/Public", json(&old)).await;

    let error = add_from_test(jellyfin.uri()).await.unwrap_err();

    let detail = "the server has version 10.9, and 10.10 or newer is needed".into();
    assert_eq!(error, Error::OutdatedServer { detail });
}

/// The user is away from home, where another Jellyfin has the same address
#[tokio::test]
async fn another_server_that_is_too_old_is_not_ours() {
    let answer_as = |server: MockServer, id: &'static str, version: &'static str| async move {
        let info = INFO.replace("f0b3381645f04afb9a0e392e74b6a1b0", id).replace("12.4.0", version);
        server.reset().await;
        Mock::given(path("/System/Info/Public")).respond_with(json(&info)).mount(&server).await;
        server
    };
    let jellyfin = answer_as(MockServer::start().await, "ours", "12.4.0").await;
    let tv = Tv::new();
    let servers = tv.start().servers();
    servers.add(jellyfin.uri()).await.unwrap();

    let jellyfin = answer_as(jellyfin, "another", "10.9.11").await;
    let error = servers.check_connection("ours".into()).await.unwrap_err();
    assert!(matches!(error, Error::Unreachable { .. }), "{error}");

    let _jellyfin = answer_as(jellyfin, "ours", "10.9.11").await;
    let error = servers.check_connection("ours".into()).await.unwrap_err();
    assert!(matches!(error, Error::OutdatedServer { .. }), "{error}");
}

#[tokio::test]
async fn an_address_from_the_browser_finds_the_server() {
    let jellyfin = serve("/jellyfin/System/Info/Public", json(INFO)).await;

    let server = add_from_test(format!("{}/jellyfin/web/index.html#/home", jellyfin.uri())).await.unwrap();

    assert_eq!(server.addresses, [format!("{}/jellyfin", jellyfin.uri()).parse().unwrap()]);
}

#[tokio::test]
async fn a_server_that_is_starting_gives_an_error() {
    let starting = ResponseTemplate::new(503).set_body_raw("Server is still starting", "text/plain");
    let jellyfin = serve("/System/Info/Public", starting).await;

    let error = add_from_test(jellyfin.uri()).await.unwrap_err();

    assert_eq!(error, Error::Server { detail: "503 Service Unavailable Server is still starting".into() });
}

#[tokio::test]
async fn nothing_there_is_unreachable() {
    let free = TcpListener::bind("127.0.0.1:0").await.unwrap().local_addr().unwrap();

    let error = add_from_test(format!("http://{free}")).await.unwrap_err();

    assert!(matches!(error, Error::Unreachable { .. }), "{error}");
}

#[tokio::test]
async fn says_which_certificate_is_not_trusted() {
    let made = rcgen::generate_simple_self_signed(["localhost".into()]).unwrap();
    let key = PrivateKeyDer::try_from(made.signing_key.serialize_der()).unwrap();
    let config = ServerConfig::builder_with_provider(Arc::new(aws_lc_rs::default_provider()))
        .with_safe_default_protocol_versions()
        .unwrap()
        .with_no_client_auth()
        .with_single_cert(vec![made.cert.der().clone()], key)
        .unwrap();
    let port = serve_tls(config).await;

    let error = add_from_test(format!("https://localhost:{port}")).await.unwrap_err();

    let Error::UntrustedCertificate { address, fingerprint, changed, .. } = error else { panic!("{error}") };
    assert_eq!(address, format!("https://localhost:{port}"));
    assert_eq!(fingerprint.split(':').count(), 32);
    assert!(!changed);
}

async fn serve_tls(config: ServerConfig) -> u16 {
    let listener = TcpListener::bind("127.0.0.1:0").await.unwrap();
    let port = listener.local_addr().unwrap().port();
    let acceptor = TlsAcceptor::from(Arc::new(config));

    tokio::spawn(async move {
        while let Ok((connection, _)) = listener.accept().await {
            let Ok(mut secure) = acceptor.accept(connection).await else { continue };
            let _ = secure.read(&mut [0; 1024]).await;
            let answer = format!("HTTP/1.1 200 OK\r\ncontent-length: {}\r\n\r\n{INFO}", INFO.len());
            let _ = secure.write_all(answer.as_bytes()).await;
        }
    });
    port
}
