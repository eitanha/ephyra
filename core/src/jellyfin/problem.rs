//! Turns what went wrong with a request into the core's own errors.

use std::{error::Error as StdError, io};

use reqwest::{Response, StatusCode, header::CONTENT_TYPE};

use super::tls::Refused;
use crate::{Error, server::Address};

/// How much of a server's own message is kept
const MESSAGE: usize = 200;

/// The request got no answer
pub fn sending(error: reqwest::Error, address: &Address) -> Error {
    if let Some(refused) = refused(&error) {
        return Error::UntrustedCertificate {
            address: address.to_string(),
            fingerprint: refused.fingerprint.clone(),
            changed: false,
            detail: refused.to_string(),
        };
    }
    Error::Unreachable { detail: causes(error) }
}

/// The answer was cut off, or is not what we asked for
pub fn reading(error: reqwest::Error, wrong: impl Fn(&str) -> Error) -> Error {
    if error.is_decode() {
        return wrong(&causes(error));
    }
    Error::Unreachable { detail: causes(error) }
}

/// The server answered that it failed
pub async fn answered(response: Response) -> Error {
    let status = response.status();
    let detail = format!("{status} {}", message(response).await).trim_end().to_owned();

    match status {
        StatusCode::UNAUTHORIZED => Error::Unauthorized { detail },
        StatusCode::FORBIDDEN => Error::Forbidden { detail },
        StatusCode::NOT_FOUND => Error::NotFound { detail },
        _ => Error::Server { detail },
    }
}

/// Whether a program in front of the server answered, such as a proxy, because the server did not. Cloudflare has numbers
/// of its own for that, from 520 on
pub fn is_in_front(status: StatusCode) -> bool {
    matches!(status.as_u16(), 502..=504 | 520..=530)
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
