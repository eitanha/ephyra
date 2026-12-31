//! Turns what went wrong with a request into the core's own errors.

use reqwest::StatusCode;

use super::api;
use crate::{
    Error,
    server::{Address, SendError},
};

/// What it means for the user
pub fn to_error(error: api::Error, address: &Address) -> Error {
    let detail = error.to_string();

    match error {
        api::Error::NotConnected(_) | api::Error::Interrupted(_) => Error::Unreachable { detail },
        api::Error::Untrusted(refused) => Error::UntrustedCertificate {
            address: address.to_string(),
            fingerprint: refused.fingerprint,
            changed: false,
            detail,
        },
        api::Error::Refused { status: StatusCode::UNAUTHORIZED, .. } => Error::Unauthorized { detail },
        api::Error::Refused { status: StatusCode::FORBIDDEN, .. } => Error::Forbidden { detail },
        api::Error::Refused { status: StatusCode::NOT_FOUND, .. } => Error::NotFound { detail },
        api::Error::Refused { .. } | api::Error::Unreadable(_) => Error::Server { detail },
    }
}

/// The server answered, but not with what we asked for
pub fn to_read_error(error: api::Error) -> Error {
    Error::Server { detail: error.to_string() }
}

/// What it means for the address
pub fn to_send_error(error: api::Error, address: &Address) -> SendError {
    let kind = match &error {
        api::Error::NotConnected(_) | api::Error::Untrusted(_) => SendError::Connect,
        api::Error::Interrupted(_) => SendError::Interrupted,
        api::Error::Refused { status, .. } if is_from_proxy(*status) => SendError::Interrupted,
        api::Error::Refused { .. } | api::Error::Unreadable(_) => SendError::Response,
    };
    kind(to_error(error, address))
}

/// Whether a program in front of the server answered, such as a proxy, because the server did not. Cloudflare has numbers
/// of its own for that, from 520 on
fn is_from_proxy(status: StatusCode) -> bool {
    matches!(status.as_u16(), 502..=504 | 520..=530)
}
