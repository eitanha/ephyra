//! What a person can mean by the address they type for a Jellyfin server.

use url::Url;

use crate::server::Address;

const HTTP_PORT: u16 = 8096;
const HTTPS_PORT: u16 = 8920;

/// Every address they can mean, the best one first.
///
/// Without a scheme, HTTPS comes before HTTP. Without a port, the ones Jellyfin uses by itself are tried too.
pub fn candidates(input: &str) -> Vec<Address> {
    let input = input.trim();

    if input.contains("://") {
        return parse(input).map(with_default_port).unwrap_or_default();
    }
    let Some(plain) = parse(&format!("http://{input}")) else {
        return Vec::new();
    };
    if let Some(port) = plain.url().port() {
        return vec![plain.with_origin("https", Some(port)), plain];
    }
    vec![
        plain.with_origin("https", None),
        plain.with_origin("http", Some(HTTP_PORT)),
        plain.with_origin("http", None),
        plain.with_origin("https", Some(HTTPS_PORT)),
    ]
}

/// Leaves out Jellyfin's own web page, since people copy the address from their browser
fn parse(input: &str) -> Option<Address> {
    let mut url = Url::parse(input).ok()?;

    let path = url.path();
    let path = path.strip_suffix("/index.html").unwrap_or(path).trim_end_matches('/');
    let path = path.strip_suffix("/web").unwrap_or(path).to_owned();
    url.set_path(&path);
    url.try_into().ok()
}

fn with_default_port(address: Address) -> Vec<Address> {
    let url = address.url();
    if url.port().is_some() {
        return vec![address];
    }
    let default_port = if url.scheme() == "https" { HTTPS_PORT } else { HTTP_PORT };
    let other = address.with_origin(url.scheme(), Some(default_port));
    vec![address, other]
}

#[cfg(test)]
mod tests {
    use super::*;

    fn candidates(input: &str) -> Vec<String> {
        super::candidates(input).iter().map(Address::to_string).collect()
    }

    #[test]
    fn a_name_alone_tries_every_usual_place() {
        assert_eq!(
            candidates("jellyfin.lan"),
            ["https://jellyfin.lan", "http://jellyfin.lan:8096", "http://jellyfin.lan", "https://jellyfin.lan:8920"]
        );
    }

    #[test]
    fn a_port_is_kept() {
        assert_eq!(candidates("192.168.1.10:8096"), ["https://192.168.1.10:8096", "http://192.168.1.10:8096"]);
        assert_eq!(candidates("[fd00::1]:8096"), ["https://[fd00::1]:8096", "http://[fd00::1]:8096"]);
    }

    #[test]
    fn a_scheme_is_kept() {
        assert_eq!(candidates("https://example.com"), ["https://example.com", "https://example.com:8920"]);
        assert_eq!(candidates("http://example.com:80"), ["http://example.com", "http://example.com:8096"]);
        assert_eq!(candidates("https://example.com:4000"), ["https://example.com:4000"]);
    }

    #[test]
    fn an_address_from_the_browser_works() {
        let expected = ["https://example.com:4000/jellyfin"];

        assert_eq!(candidates(" https://example.com:4000/jellyfin/ "), expected);
        assert_eq!(candidates("https://example.com:4000/jellyfin/web/"), expected);
        assert_eq!(candidates("https://example.com:4000/jellyfin/web/index.html?a=1#/home.html"), expected);
        assert_eq!(candidates("https://me:secret@example.com:4000/jellyfin"), expected);
    }

    #[test]
    fn what_is_not_an_address_means_nothing() {
        for input in ["", "   ", "my server", "ftp://example.com", "http://"] {
            assert!(candidates(input).is_empty(), "{input:?}");
        }
    }
}
