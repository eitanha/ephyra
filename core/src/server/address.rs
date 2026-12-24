use std::{fmt, str::FromStr};

use url::Url;

/// Where a server is, such as `http://192.168.1.10:8096` or `https://example.com/jellyfin`
#[derive(Debug, Clone, PartialEq, Eq, Hash)]
pub struct Address(Url);

const HTTP_PORT: u16 = 8096;
const HTTPS_PORT: u16 = 8920;

impl Address {
    /// The address of something on this server
    pub(crate) fn join(&self, path: &str) -> Url {
        let mut url = self.0.clone();
        url.set_path(&format!("{}{path}", self.0.path().trim_end_matches('/')));
        url
    }

    /// The server's address, from the address of something on it
    pub(crate) fn of(url: &Url, path: &str) -> Option<Self> {
        let mut address = clean(url.clone())?;
        let start = url.path().strip_suffix(path)?;
        address.0.set_path(start);
        Some(address)
    }

    /// Every address a user can mean, the best one first.
    ///
    /// Without a scheme, HTTPS comes before HTTP. Without a port, the ones Jellyfin uses by itself are tried too.
    pub(crate) fn meant_by(typed: &str) -> Vec<Self> {
        let typed = typed.trim();

        if typed.contains("://") {
            return typed.parse::<Self>().map(Self::with_usual_ports).unwrap_or_default();
        }
        let Ok(plain) = format!("http://{typed}").parse::<Self>() else {
            return Vec::new();
        };
        if let Some(port) = plain.0.port() {
            return vec![plain.at("https", Some(port)), plain];
        }
        vec![
            plain.at("https", None),
            plain.at("http", Some(HTTP_PORT)),
            plain.at("http", None),
            plain.at("https", Some(HTTPS_PORT)),
        ]
    }

    fn with_usual_ports(self) -> Vec<Self> {
        if self.0.port().is_some() {
            return vec![self];
        }
        let usual = if self.0.scheme() == "https" { HTTPS_PORT } else { HTTP_PORT };
        let other = self.at(self.0.scheme(), Some(usual));
        vec![self, other]
    }

    fn at(&self, scheme: &str, port: Option<u16>) -> Self {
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
        Url::parse(text).ok().and_then(clean).ok_or_else(|| format!("{text:?} is not an address"))
    }
}

impl fmt::Display for Address {
    fn fmt(&self, f: &mut fmt::Formatter) -> fmt::Result {
        f.write_str(self.0.as_str().trim_end_matches('/'))
    }
}

/// Keeps only what says where the server is, since people copy the address from their browser
fn clean(mut url: Url) -> Option<Address> {
    if !matches!(url.scheme(), "http" | "https") {
        return None;
    }
    url.set_username("").ok()?;
    url.set_password(None).ok()?;
    url.set_query(None);
    url.set_fragment(None);

    let path = url.path();
    let path = path.strip_suffix("/index.html").unwrap_or(path).trim_end_matches('/');
    let path = path.strip_suffix("/web").unwrap_or(path).to_owned();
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

    fn meant_by(typed: &str) -> Vec<String> {
        Address::meant_by(typed).iter().map(Address::to_string).collect()
    }

    #[test]
    fn a_name_alone_tries_every_usual_place() {
        assert_eq!(
            meant_by("jellyfin.lan"),
            ["https://jellyfin.lan", "http://jellyfin.lan:8096", "http://jellyfin.lan", "https://jellyfin.lan:8920"]
        );
    }

    #[test]
    fn a_port_is_kept() {
        assert_eq!(meant_by("192.168.1.10:8096"), ["https://192.168.1.10:8096", "http://192.168.1.10:8096"]);
        assert_eq!(meant_by("[fd00::1]:8096"), ["https://[fd00::1]:8096", "http://[fd00::1]:8096"]);
    }

    #[test]
    fn a_scheme_is_kept() {
        assert_eq!(meant_by("https://example.com"), ["https://example.com", "https://example.com:8920"]);
        assert_eq!(meant_by("http://example.com:80"), ["http://example.com", "http://example.com:8096"]);
        assert_eq!(meant_by("https://example.com:4000"), ["https://example.com:4000"]);
    }

    #[test]
    fn an_address_from_the_browser_works() {
        let expected = ["https://example.com:4000/jellyfin"];

        assert_eq!(meant_by(" https://example.com:4000/jellyfin/ "), expected);
        assert_eq!(meant_by("https://example.com:4000/jellyfin/web/"), expected);
        assert_eq!(meant_by("https://example.com:4000/jellyfin/web/index.html?a=1#/home.html"), expected);
        assert_eq!(meant_by("https://me:secret@example.com:4000/jellyfin"), expected);
    }

    #[test]
    fn what_is_not_an_address_means_nothing() {
        for typed in ["", "   ", "my server", "ftp://example.com", "http://"] {
            assert!(meant_by(typed).is_empty(), "{typed:?}");
        }
    }

    #[test]
    fn finds_the_server_from_something_on_it() {
        let address: Address = "https://example.com/jellyfin".parse().unwrap();
        let info = address.join("/System/Info/Public");

        assert_eq!(info.as_str(), "https://example.com/jellyfin/System/Info/Public");
        assert_eq!(Address::of(&info, "/System/Info/Public"), Some(address));
        assert_eq!(Address::of(&info, "/Users"), None);
    }
}
