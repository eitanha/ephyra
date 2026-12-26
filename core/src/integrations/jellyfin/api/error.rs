use std::{error::Error as StdError, io};

use reqwest::{Response, StatusCode, header::CONTENT_TYPE};

use super::tls::Refused;

/// How much of a server's own message is kept
const MESSAGE: usize = 200;

/// Why a request failed. The texts never hold its link, which can have a secret in it
#[derive(Debug, thiserror::Error)]
pub enum Error {
    /// There was no connection, so the server never saw the request
    #[error("{0}")]
    NotConnected(String),
    /// The operating system does not trust the server's certificate. The server never saw the request
    #[error(transparent)]
    Untrusted(Refused),
    /// The server may have seen the request, but its answer did not come through
    #[error("{0}")]
    Interrupted(String),
    /// The server said no. `message` is empty when it does not say why
    #[error("{}", format!("{status} {message}").trim_end())]
    Refused { status: StatusCode, message: String },
    /// It answered something else than we asked for
    #[error("an answer we do not understand: {0}")]
    Unreadable(String),
}

impl Error {
    /// The request got no answer, or only a part of it
    pub(super) fn sending(error: reqwest::Error) -> Self {
        if let Some(refused) = refused(&error) {
            return Self::Untrusted(refused.clone());
        }
        if error.is_connect() { Self::NotConnected(causes(error)) } else { Self::Interrupted(causes(error)) }
    }

    /// The answer was cut off, or is not what we asked for
    pub(super) fn reading(error: reqwest::Error) -> Self {
        if error.is_decode() { Self::Unreadable(causes(error)) } else { Self::Interrupted(causes(error)) }
    }

    /// The server answered that it failed
    pub(super) async fn answered(response: Response) -> Self {
        Self::Refused { status: response.status(), message: message(response).await }
    }
}

/// What the server says about it. A web page is not a message, and comes from something in front of the server
async fn message(response: Response) -> String {
    let kind = response.headers().get(CONTENT_TYPE).and_then(|kind| kind.to_str().ok()).unwrap_or_default();
    if kind.starts_with("text/html") {
        return String::new();
    }
    let text = response.text().await.unwrap_or_default();
    text.trim().chars().take(MESSAGE).collect()
}

/// The whole chain of causes, since the last one says what really happened. The link is left out: it can hold a secret
fn causes(error: reqwest::Error) -> String {
    let error = error.without_url();
    let mut text = error.to_string();

    let mut next = error.source();
    while let Some(cause) = next {
        text.push_str(": ");
        text.push_str(&cause.to_string());
        next = cause.source();
    }
    text
}

fn refused<'a>(error: &'a (dyn StdError + 'static)) -> Option<&'a Refused> {
    if let Some(rustls::Error::InvalidCertificate(rustls::CertificateError::Other(other))) = error.downcast_ref() {
        return other.0.downcast_ref();
    }
    // An io::Error holds the TLS error, but leaves it out of its list of causes
    if let Some(inner) = error.downcast_ref::<io::Error>().and_then(io::Error::get_ref) {
        return refused(inner);
    }
    refused(error.source()?)
}
