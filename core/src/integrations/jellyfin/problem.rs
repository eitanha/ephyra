//! Turns what went wrong with a request into the core's own errors.

use reqwest::StatusCode;

use super::api;
use crate::{
    Error,
    server::{Address, Failed},
};

/// What it means for the user
pub fn error(error: api::Error, address: &Address) -> Error {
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

/// What it means for the address
pub fn failed(problem: api::Error, address: &Address) -> Failed {
    let kind = match &problem {
        api::Error::NotConnected(_) | api::Error::Untrusted(_) => Failed::ToConnect,
        api::Error::Interrupted(_) => Failed::Halfway,
        api::Error::Refused { status, .. } if is_in_front(*status) => Failed::Halfway,
        api::Error::Refused { .. } | api::Error::Unreadable(_) => Failed::Answered,
    };
    kind(error(problem, address))
}

/// Whether a program in front of the server answered, such as a proxy, because the server did not. Cloudflare has numbers
/// of its own for that, from 520 on
fn is_in_front(status: StatusCode) -> bool {
    matches!(status.as_u16(), 502..=504 | 520..=530)
}
