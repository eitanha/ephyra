//! Where things are on a server. `server` is its address, such as `https://example.com/jellyfin`.

use url::Url;

/// The address of something on this server
pub fn on(server: &Url, path: &str) -> Url {
    let mut url = server.clone();
    url.set_path(&format!("{}{path}", server.path().trim_end_matches('/')));
    url
}

/// The server's address, from the address of something on it
pub fn server(url: &Url, path: &str) -> Option<Url> {
    let mut server = url.clone();
    server.set_path(url.path().strip_suffix(path)?);
    Some(server)
}

/// The original file of an item
pub fn file(server: &Url, item: &str, source: &str, play_session: &str) -> Url {
    let mut url = on(server, &format!("/Videos/{item}/stream"));
    url.query_pairs_mut()
        .append_pair("static", "true")
        .append_pair("mediaSourceId", source)
        .append_pair("playSessionId", play_session);
    url
}

/// One sheet of the small pictures of a video. The first is 0
pub fn trickplay(server: &Url, source: &str, width: u32, sheet: u32) -> Url {
    on(server, &format!("/Videos/{source}/Trickplay/{width}/{sheet}.jpg"))
}

/// A link that the server gave. It puts the user's token in there. That goes in a header instead, so it never shows up
/// in a log
pub fn without_token(server: &Url, link: &str) -> Url {
    let (path, query) = link.split_once('?').unwrap_or((link, ""));
    let is_token = |param: &&str| {
        let name = param.split('=').next().unwrap_or_default();
        ["api_key", "apikey"].iter().any(|token| name.eq_ignore_ascii_case(token))
    };
    let rest: Vec<_> = query.split('&').filter(|param| !param.is_empty() && !is_token(param)).collect();

    let mut url = on(server, path);
    url.set_query((!rest.is_empty()).then(|| rest.join("&")).as_deref());
    url
}

#[cfg(test)]
mod tests {
    use super::*;

    fn home() -> Url {
        "https://example.com/jellyfin".parse().unwrap()
    }

    #[test]
    fn finds_the_server_from_something_on_it() {
        let info = on(&home(), "/System/Info/Public");

        assert_eq!(info.as_str(), "https://example.com/jellyfin/System/Info/Public");
        assert_eq!(server(&info, "/System/Info/Public"), Some(home()));
        assert_eq!(server(&info, "/Users"), None);
    }

    #[test]
    fn a_link_loses_its_token_and_nothing_else() {
        let url = |link| without_token(&home(), link).to_string();

        let expected = "https://example.com/jellyfin/videos/a/master.m3u8?VideoCodec=h264&Reasons=A%2cB";
        assert_eq!(url("/videos/a/master.m3u8?VideoCodec=h264&api_key=secret&Reasons=A%2cB"), expected);
        assert_eq!(url("/videos/a/master.m3u8?ApiKey=secret&VideoCodec=h264&Reasons=A%2cB"), expected);
        assert_eq!(url("/Videos/a/Stream.vtt?api_key=secret"), "https://example.com/jellyfin/Videos/a/Stream.vtt");
    }
}
