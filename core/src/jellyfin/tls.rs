use std::{fmt, sync::Arc};

use aws_lc_rs::digest::{SHA256, digest};
use rustls::{
    CertificateError, ClientConfig, DigitallySignedStruct, OtherError, SignatureScheme,
    client::danger::{HandshakeSignatureValid, ServerCertVerified, ServerCertVerifier},
    crypto::{CryptoProvider, aws_lc_rs as crypto},
    pki_types::{CertificateDer, ServerName, UnixTime},
};

use crate::Error;

/// HTTPS with the certificates that the operating system trusts
pub fn config() -> Result<ClientConfig, Error> {
    let provider = Arc::new(crypto::default_provider());
    let verifier = Verifier::new(provider.clone())?;

    let config = ClientConfig::builder_with_provider(provider)
        .with_safe_default_protocol_versions()
        .map_err(Error::internal)?
        .dangerous() // Only the name of the method: the operating system still checks every certificate
        .with_custom_certificate_verifier(Arc::new(verifier))
        .with_no_client_auth();
    Ok(config)
}

/// A certificate that was not trusted, and why
#[derive(Debug)]
pub struct Refused {
    pub fingerprint: String,
    cause: CertificateError,
}

impl fmt::Display for Refused {
    fn fmt(&self, f: &mut fmt::Formatter) -> fmt::Result {
        write!(f, "{}", rustls::Error::InvalidCertificate(self.cause.clone()))
    }
}

impl std::error::Error for Refused {}

/// Lets the operating system check a certificate, and says which one it refused
#[derive(Debug)]
struct Verifier {
    system: rustls_platform_verifier::Verifier,
}

impl Verifier {
    fn new(provider: Arc<CryptoProvider>) -> Result<Self, Error> {
        let system = rustls_platform_verifier::Verifier::new(provider).map_err(Error::internal)?;
        Ok(Self { system })
    }
}

impl ServerCertVerifier for Verifier {
    fn verify_server_cert(
        &self,
        certificate: &CertificateDer,
        chain: &[CertificateDer],
        name: &ServerName,
        ocsp: &[u8],
        now: UnixTime,
    ) -> Result<ServerCertVerified, rustls::Error> {
        self.system.verify_server_cert(certificate, chain, name, ocsp, now).map_err(|error| match error {
            rustls::Error::InvalidCertificate(cause) => {
                let refused = Refused { fingerprint: fingerprint(certificate), cause };
                CertificateError::Other(OtherError(Arc::new(refused))).into()
            }
            other => other,
        })
    }

    fn verify_tls12_signature(
        &self,
        message: &[u8],
        certificate: &CertificateDer,
        signature: &DigitallySignedStruct,
    ) -> Result<HandshakeSignatureValid, rustls::Error> {
        self.system.verify_tls12_signature(message, certificate, signature)
    }

    fn verify_tls13_signature(
        &self,
        message: &[u8],
        certificate: &CertificateDer,
        signature: &DigitallySignedStruct,
    ) -> Result<HandshakeSignatureValid, rustls::Error> {
        self.system.verify_tls13_signature(message, certificate, signature)
    }

    fn supported_verify_schemes(&self) -> Vec<SignatureScheme> {
        self.system.supported_verify_schemes()
    }
}

/// SHA-256 as people compare it: "3F:09:..."
fn fingerprint(certificate: &CertificateDer) -> String {
    let bytes = digest(&SHA256, certificate);
    bytes.as_ref().iter().map(|byte| format!("{byte:02X}")).collect::<Vec<_>>().join(":")
}
