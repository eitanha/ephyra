//! Signing in and out, against a stand-in for Jellyfin.

mod common;

use common::{Jellyfin, TOKEN, Tv, eventually, json, stop_everywhere};
use ephyra_core::Error;
use wiremock::ResponseTemplate;

#[tokio::test]
async fn a_password_signs_in_and_is_never_kept() {
    let (jellyfin, tv) = (Jellyfin::start().await, Tv::new());
    let client = tv.start();
    let server = jellyfin.add_to(&client).await;

    let account = client.accounts().sign_in(server.id.clone(), "alice".into(), "correct".into()).await.unwrap();

    assert_eq!((account.name.as_str(), account.server.name.as_str()), ("alice", "Home"));
    assert_eq!(client.accounts().remembered().await.unwrap(), [account]);
    assert_eq!(tv.tokens(), [TOKEN]);

    let asked = &jellyfin.requests("/Users/AuthenticateByName").await[0];
    let device = asked.headers["authorization"].to_str().unwrap();
    assert!(device.contains(r#"DeviceId="tv%2D1", Device="Living%20room""#), "{device}");
}

#[tokio::test]
async fn a_wrong_password_leaves_nothing_behind() {
    let (jellyfin, tv) = (Jellyfin::start().await, Tv::new());
    let client = tv.start();
    let server = jellyfin.add_to(&client).await;

    let problem = client.accounts().sign_in(server.id, "alice".into(), "wrong".into()).await.unwrap_err();

    assert!(matches!(problem, Error::Unauthorized { .. }), "{problem}");
    assert_eq!(client.accounts().remembered().await.unwrap(), []);
    assert_eq!(tv.tokens(), [] as [&str; 0]);
}

#[tokio::test]
async fn quick_connect_waits_for_the_approval() {
    let (jellyfin, tv) = (Jellyfin::start().await, Tv::new());
    jellyfin.quick_connect(1).await;
    let client = tv.start();
    let server = jellyfin.add_to(&client).await;
    assert!(client.accounts().sign_in_options(server.id.clone()).await.unwrap().quick_connect);

    let request = client.accounts().quick_connect(server.id).await.unwrap();
    assert_eq!(request.code(), "482913");
    let account = request.approved().await.unwrap();

    assert_eq!(account.name, "alice");
    assert_eq!(tv.tokens(), [TOKEN]);
    assert_eq!(jellyfin.requests("/QuickConnect/Connect").await.len(), 2);
}

#[tokio::test]
async fn a_code_the_server_forgot_needs_a_new_one() {
    let (jellyfin, tv) = (Jellyfin::start().await, Tv::new());
    let code = r#"{"Code":"482913","Secret":"hush","Authenticated":false}"#;
    jellyfin.answer("POST", "/QuickConnect/Initiate", json(code)).await;
    jellyfin.answer("GET", "/QuickConnect/Connect", ResponseTemplate::new(404)).await;
    let client = tv.start();
    let server = jellyfin.add_to(&client).await;

    let request = client.accounts().quick_connect(server.id).await.unwrap();

    assert!(matches!(request.approved().await, Err(Error::NotFound { .. })));
}

#[tokio::test]
async fn the_app_can_start_again_without_signing_in() {
    let (jellyfin, tv) = (Jellyfin::start().await, Tv::new());
    let client = tv.start();
    let server = jellyfin.add_to(&client).await;
    client.accounts().sign_in(server.id, "alice".into(), "correct".into()).await.unwrap();
    drop(client);

    let client = tv.start();
    let account = client.accounts().remembered().await.unwrap().remove(0);
    let now = client.open(account.id.clone()).account().await.unwrap();

    assert_eq!(now, account);
    let asked = &jellyfin.requests("/Users/Me").await[0];
    assert!(asked.headers["authorization"].to_str().unwrap().ends_with(&format!(r#"Token="{TOKEN}""#)));
}

#[tokio::test]
async fn a_new_name_and_picture_on_the_server_are_remembered() {
    let (jellyfin, tv) = (Jellyfin::start().await, Tv::new());
    let client = tv.start();
    let server = jellyfin.add_to(&client).await;
    let account = client.accounts().sign_in(server.id, "alice".into(), "correct".into()).await.unwrap();

    jellyfin.0.reset().await;
    jellyfin.answer("GET", "/Users/Me", json(r#"{"Id":"a1","Name":"Alice B","PrimaryImageTag":"4d"}"#)).await;
    client.open(account.id.clone()).account().await.unwrap();
    drop(client);

    let session = tv.start().open(account.id);
    let remembered = session.remembered_account().await.unwrap();
    assert_eq!(
        (remembered.name.as_str(), remembered.picture.unwrap().id.as_str()),
        ("Alice B", "UserImage?userId=a1&tag=4d")
    );
}

#[tokio::test]
async fn an_ended_sign_in_asks_to_sign_in_again() {
    let (jellyfin, tv) = (Jellyfin::start().await, Tv::new());
    let client = tv.start();
    let server = jellyfin.add_to(&client).await;
    let account = client.accounts().sign_in(server.id, "alice".into(), "correct".into()).await.unwrap();

    jellyfin.0.reset().await;
    jellyfin.answer("GET", "/Users/Me", ResponseTemplate::new(401)).await;
    assert!(matches!(client.open(account.id.clone()).account().await, Err(Error::Unauthorized { .. })));

    tv.secrets.0.lock().unwrap().clear();
    assert!(matches!(client.open(account.id).account().await, Err(Error::Unauthorized { .. })));
}

#[tokio::test]
async fn signing_out_forgets_the_account_and_tells_the_server() {
    let (jellyfin, tv) = (Jellyfin::start().await, Tv::new());
    let client = tv.start();
    let server = jellyfin.add_to(&client).await;
    let account = client.accounts().sign_in(server.id, "alice".into(), "correct".into()).await.unwrap();

    client.accounts().sign_out(account.id).await.unwrap();

    assert_eq!(client.accounts().remembered().await.unwrap(), []);
    assert_eq!(tv.tokens(), [] as [&str; 0]);
    eventually("the server is told", || async { jellyfin.requests("/Sessions/Logout").await.len() == 1 }).await;
}

#[tokio::test]
async fn signing_out_works_without_the_server() {
    let (jellyfin, tv) = (Jellyfin::start().await, Tv::new());
    let client = tv.start();
    let server = jellyfin.add_to(&client).await;
    let account = client.accounts().sign_in(server.id, "alice".into(), "correct".into()).await.unwrap();

    drop(jellyfin);
    client.accounts().sign_out(account.id).await.unwrap();

    assert_eq!(client.accounts().remembered().await.unwrap(), []);
}

/// The server says late that the user has another name now
#[tokio::test]
async fn an_answer_after_signing_out_does_not_bring_the_account_back() {
    let (jellyfin, tv) = (Jellyfin::start().await, Tv::new());
    let client = tv.start();
    let server = jellyfin.add_to(&client).await;
    let account = client.accounts().sign_in(server.id, "alice".into(), "correct".into()).await.unwrap();
    let late = json(r#"{"Id":"a1","Name":"Alice B"}"#).set_delay(std::time::Duration::from_millis(300));
    jellyfin.0.reset().await;
    jellyfin.answer("GET", "/Users/Me", late).await;

    let session = client.open(account.id.clone());
    let sign_out = async {
        eventually("the server is asked", || async { jellyfin.requests("/Users/Me").await.len() == 1 }).await;
        client.accounts().sign_out(account.id).await.unwrap();
    };
    let (renamed, ()) = tokio::join!(session.account(), sign_out);

    assert_eq!(renamed.unwrap().name, "Alice B");
    assert_eq!(client.accounts().remembered().await.unwrap(), []);
}

/// Leaving the page right after pressing "Sign in" either signs in completely, or not at all
#[tokio::test]
async fn sign_in_can_be_left_at_any_moment() {
    let jellyfin = Jellyfin::start().await;
    let prepare = async || {
        let tv = Tv::new();
        let client = tv.start();
        let server = jellyfin.add_to(&client).await;
        (tv, client.accounts(), server.id)
    };

    stop_everywhere(
        prepare,
        |(_, accounts, server)| {
            let (accounts, server) = (accounts.clone(), server.clone());
            async move { accounts.sign_in(server, "alice".into(), "correct".into()).await }
        },
        async |(tv, accounts, _)| {
            tokio::time::sleep(std::time::Duration::from_millis(100)).await;
            assert_eq!(accounts.remembered().await.unwrap().len(), tv.tokens().len());
        },
    )
    .await;
}

/// The same for a code that was approved
#[tokio::test]
async fn quick_connect_can_be_left_at_any_moment() {
    let jellyfin = Jellyfin::start().await;
    jellyfin.quick_connect(0).await;
    let prepare = async || {
        let tv = Tv::new();
        let client = tv.start();
        let server = jellyfin.add_to(&client).await;
        let request = client.accounts().quick_connect(server.id).await.unwrap();
        (tv, client.accounts(), request)
    };

    stop_everywhere(
        prepare,
        |(_, _, request)| {
            let request = request.clone();
            async move { request.approved().await }
        },
        async |(tv, accounts, _)| {
            tokio::time::sleep(std::time::Duration::from_millis(100)).await;
            assert_eq!(accounts.remembered().await.unwrap().len(), tv.tokens().len());
        },
    )
    .await;
}

/// The same for signing out, which has no "not at all" once it began
#[tokio::test]
async fn signing_out_can_be_left_at_any_moment() {
    let jellyfin = Jellyfin::start().await;
    let prepare = async || {
        let tv = Tv::new();
        let client = tv.start();
        let server = jellyfin.add_to(&client).await;
        let account = client.accounts().sign_in(server.id, "alice".into(), "correct".into()).await.unwrap();
        (tv, client.accounts(), account.id)
    };

    stop_everywhere(
        prepare,
        |(_, accounts, id)| {
            let (accounts, id) = (accounts.clone(), id.clone());
            async move { accounts.sign_out(id).await }
        },
        async |(tv, accounts, _)| {
            eventually("signed out", || async { accounts.remembered().await.unwrap().is_empty() }).await;
            assert_eq!(tv.tokens(), [] as [&str; 0]);
        },
    )
    .await;
}

/// Started again first, so that nothing remembers where the server is but what is about to be deleted
#[tokio::test]
async fn forgetting_a_server_signs_everyone_out_and_tells_it() {
    let (jellyfin, tv) = (Jellyfin::start().await, Tv::new());
    let client = tv.start();
    let server = jellyfin.add_to(&client).await;
    client.accounts().sign_in(server.id.clone(), "alice".into(), "correct".into()).await.unwrap();
    drop(client);

    let client = tv.start();
    client.accounts().forget_server(server.id).await.unwrap();

    assert_eq!(client.servers().remembered().await.unwrap(), []);
    assert_eq!(client.accounts().remembered().await.unwrap(), []);
    assert_eq!(tv.tokens(), [] as [&str; 0]);
    assert_eq!(jellyfin.requests("/Sessions/Logout").await.len(), 1);
}

/// The same server, at two addresses
#[tokio::test]
async fn a_server_that_was_forgotten_is_never_used_at_its_old_address() {
    let (old, new, tv) = (Jellyfin::start().await, Jellyfin::start().await, Tv::new());
    let client = tv.start();
    old.open(&client).await;
    let server = client.servers().remembered().await.unwrap().remove(0);
    client.accounts().forget_server(server.id).await.unwrap();

    new.open(&client).await;

    assert_eq!(old.requests("/Users/AuthenticateByName").await.len(), 1);
    assert_eq!(new.requests("/Users/AuthenticateByName").await.len(), 1);
}

#[tokio::test]
async fn forgetting_a_server_works_without_it() {
    let (jellyfin, tv) = (Jellyfin::start().await, Tv::new());
    let client = tv.start();
    let server = jellyfin.add_to(&client).await;
    client.accounts().sign_in(server.id.clone(), "alice".into(), "correct".into()).await.unwrap();
    let slow = json("true").set_delay(std::time::Duration::from_secs(60));
    jellyfin.0.reset().await;
    jellyfin.answer("POST", "/Sessions/Logout", slow).await;

    let started = std::time::Instant::now();
    client.accounts().forget_server(server.id).await.unwrap();

    assert!(started.elapsed() < std::time::Duration::from_secs(5), "it waited for a server that does not answer");
    assert_eq!(client.servers().remembered().await.unwrap(), []);
    assert_eq!(tv.tokens(), [] as [&str; 0]);
}

/// The same for forgetting a server
#[tokio::test]
async fn forgetting_a_server_can_be_left_at_any_moment() {
    let jellyfin = Jellyfin::start().await;
    let prepare = async || {
        let tv = Tv::new();
        let client = tv.start();
        let server = jellyfin.add_to(&client).await;
        client.accounts().sign_in(server.id.clone(), "alice".into(), "correct".into()).await.unwrap();
        (tv, client, server.id)
    };

    stop_everywhere(
        prepare,
        |(_, client, id)| {
            let (accounts, id) = (client.accounts(), id.clone());
            async move { accounts.forget_server(id).await }
        },
        async |(tv, client, _)| {
            eventually("forgotten", || async { client.servers().remembered().await.unwrap().is_empty() }).await;
            assert_eq!(tv.tokens(), [] as [&str; 0]);
        },
    )
    .await;
}
