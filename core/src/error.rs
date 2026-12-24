/// What went wrong. A kind exists only if the screen shows something different for it.
///
/// `detail` is the technical cause, shown as is behind "More details". It never holds a secret.
#[derive(Debug, Clone, PartialEq, Eq, thiserror::Error)]
#[cfg_attr(feature = "uniffi", derive(uniffi::Error), uniffi(name = "CoreError"))]
pub enum Error {
    #[error("server unreachable: {detail}")]
    Unreachable { detail: String },
    #[error("not signed in: {detail}")]
    Unauthorized { detail: String },
    #[error("certificate not trusted: {detail}")]
    UntrustedCertificate {
        address: String,
        fingerprint: String,
        /// Another certificate was accepted for this address before
        changed: bool,
        detail: String,
    },
    #[error("not found: {detail}")]
    NotFound { detail: String },
    #[error("cannot be played: {detail}")]
    Unplayable { detail: String },
    #[error("server too old: {detail}")]
    OutdatedServer { detail: String },
    #[error("not allowed: {detail}")]
    Forbidden { detail: String },
    #[error("server error: {detail}")]
    Server { detail: String },
    #[error("internal error: {detail}")]
    Internal { detail: String },
}

impl Error {
    /// Any kind's detail, without matching
    pub fn detail(&self) -> &str {
        match self {
            Self::Unreachable { detail }
            | Self::Unauthorized { detail }
            | Self::UntrustedCertificate { detail, .. }
            | Self::NotFound { detail }
            | Self::Unplayable { detail }
            | Self::OutdatedServer { detail }
            | Self::Forbidden { detail }
            | Self::Server { detail }
            | Self::Internal { detail } => detail,
        }
    }

    /// For a failure inside the app itself
    pub(crate) fn internal(cause: impl std::fmt::Display) -> Self {
        Self::Internal { detail: cause.to_string() }
    }
}

/// Kotlin threw something that is not a `CoreException`, which is a bug there
#[cfg(feature = "uniffi")]
impl From<uniffi::UnexpectedUniFFICallbackError> for Error {
    fn from(error: uniffi::UnexpectedUniFFICallbackError) -> Self {
        Self::internal(error.reason)
    }
}
