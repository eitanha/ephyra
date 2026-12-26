use std::{fmt, str::FromStr};

use url::Url;

/// Where a server is, such as `http://192.168.1.10:8096` or `https://example.com/jellyfin`
#[derive(Debug, Clone, PartialEq, Eq, Hash)]
pub struct Address(Url);

impl Address {
    pub(crate) fn url(&self) -> &Url {
        &self.0
    }

    /// The same place with another scheme and port. Without a port, it is the usual one of the scheme
    pub(crate) fn with_origin(&self, scheme: &str, port: Option<u16>) -> Self {
        let mut url = self.0.clone();
        // Neither can fail: the address has a host, and both schemes are for the web
        let _ = url.set_scheme(scheme);
        let _ = url.set_port(port);
        Self(url)
    }
}

impl FromStr for Address {
    type Err = String;

    fn from_str(text: &str) -> Result<Self, String> {
        Url::parse(text).ok().and_then(normalize).ok_or_else(|| format!("{text:?} is not an address"))
    }
}

impl TryFrom<Url> for Address {
    type Error = String;

    fn try_from(url: Url) -> Result<Self, String> {
        normalize(url).ok_or_else(|| "not the address of a server".into())
    }
}

impl fmt::Display for Address {
    fn fmt(&self, f: &mut fmt::Formatter) -> fmt::Result {
        f.write_str(self.0.as_str().trim_end_matches('/'))
    }
}

/// Keeps only what says where the server is
fn normalize(mut url: Url) -> Option<Address> {
    if !matches!(url.scheme(), "http" | "https") {
        return None;
    }
    url.set_username("").ok()?;
    url.set_password(None).ok()?;
    url.set_query(None);
    url.set_fragment(None);

    let path = url.path().trim_end_matches('/').to_owned();
    url.set_path(&path);
    Some(Address(url))
}

#[cfg(feature = "uniffi")]
uniffi::custom_type!(Address, String, {
    lower: |address| address.to_string(),
    try_lift: |text| text.parse::<Address>().map_err(uniffi::deps::anyhow::Error::msg),
});

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn keeps_only_where_the_server_is() {
        for text in ["https://example.com/jellyfin/", "https://me:secret@example.com/jellyfin?a=1#/home"] {
            assert_eq!(text.parse::<Address>().unwrap().to_string(), "https://example.com/jellyfin");
        }
    }

    #[test]
    fn has_another_scheme_and_port_at_the_same_place() {
        let address: Address = "http://example.com:4000/jellyfin".parse().unwrap();

        assert_eq!(address.with_origin("https", Some(5000)).to_string(), "https://example.com:5000/jellyfin");
        assert_eq!(address.with_origin("https", None).to_string(), "https://example.com/jellyfin");
    }

    #[test]
    fn refuses_what_is_not_on_the_web() {
        for text in ["", "my server", "example.com", "ftp://example.com", "http://"] {
            assert!(text.parse::<Address>().is_err(), "{text:?}");
        }
    }
}
