//! Where things are on a server. `server_url` is its address, such as `https://example.com/jellyfin`.

use url::Url;

/// The address of something on this server
pub fn resolve(server_url: &Url, path: &str) -> Url {
    let mut url = server_url.clone();
    url.set_path(&format!("{}{path}", server_url.path().trim_end_matches('/')));
    url
}

/// The server's address, from the address of something on it
pub fn strip_path(url: &Url, path: &str) -> Option<Url> {
    let mut server_url = url.clone();
    server_url.set_path(url.path().strip_suffix(path)?);
    Some(server_url)
}

/// The original file of an item
pub fn file(server_url: &Url, item_id: &str, source_id: &str, play_session_id: &str) -> Url {
    let mut url = resolve(server_url, &format!("/Videos/{item_id}/stream"));
    url.query_pairs_mut()
        .append_pair("static", "true")
        .append_pair("mediaSourceId", source_id)
        .append_pair("playSessionId", play_session_id);
    url
}

/// A picture as wide as it is drawn. `image_id` is its place on the server with its tag, such as
/// `Items/a7/Images/Primary?tag=3f`
pub fn image(server_url: &Url, image_id: &str, width: u32) -> Url {
    let (path, query) = image_id.split_once('?').unwrap_or((image_id, ""));
    let mut url = resolve(server_url, &format!("/{path}"));
    url.set_query(Some(query));
    url.query_pairs_mut().append_pair("format", "webp").append_pair("maxWidth", &width.to_string());
    url
}

/// One sheet of the small pictures of a video. The first is 0
pub fn trickplay(server_url: &Url, source_id: &str, width: u32, index: u32) -> Url {
    resolve(server_url, &format!("/Videos/{source_id}/Trickplay/{width}/{index}.jpg"))
}

/// A link that the server gave. It puts the user's token in there. That goes in a header instead, so it never shows up
/// in a log
pub fn without_token(server_url: &Url, link: &str) -> Url {
    let (path, query) = link.split_once('?').unwrap_or((link, ""));
    let is_token = |param: &&str| {
        let name = param.split('=').next().unwrap_or_default();
        ["api_key", "apikey"].iter().any(|token| name.eq_ignore_ascii_case(token))
    };
    let params: Vec<_> = query.split('&').filter(|param| !param.is_empty() && !is_token(param)).collect();

    let mut url = resolve(server_url, path);
    url.set_query((!params.is_empty()).then(|| params.join("&")).as_deref());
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
        let info = resolve(&home(), "/System/Info/Public");

        assert_eq!(info.as_str(), "https://example.com/jellyfin/System/Info/Public");
        assert_eq!(strip_path(&info, "/System/Info/Public"), Some(home()));
        assert_eq!(strip_path(&info, "/Users"), None);
    }

    #[test]
    fn a_picture_has_the_size_it_is_drawn_at() {
        assert_eq!(
            image(&home(), "Items/a7/Images/Backdrop?tag=3f", 672).as_str(),
            "https://example.com/jellyfin/Items/a7/Images/Backdrop?tag=3f&format=webp&maxWidth=672"
        );
        assert_eq!(
            image(&home(), "UserImage?userId=a7&tag=3f", 672).as_str(),
            "https://example.com/jellyfin/UserImage?userId=a7&tag=3f&format=webp&maxWidth=672"
        );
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
