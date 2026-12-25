//! Pictures: which one it is, and where to get it.

use std::{collections::HashMap, fmt, sync::Arc};

use async_trait::async_trait;
use serde::{Deserialize, Serialize};

use crate::{Error, media::Previews, server::Addresses};

/// One picture on a server. `tag` changes when the picture does, so a copy of it stays right for as long as it is kept
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[cfg_attr(feature = "uniffi", derive(uniffi::Record))]
pub struct Image {
    pub server: String,
    /// The id of the item or the user it is of
    pub of: String,
    pub kind: Kind,
    pub tag: String,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[cfg_attr(feature = "uniffi", derive(uniffi::Enum), uniffi(name = "ImageKind"))]
pub enum Kind {
    /// An item's main picture. Tall, but an episode's is wide
    Poster,
    Backdrop,
    Logo,
    /// A picture from the video, where a chapter starts
    Chapter {
        index: u32,
    },
    User,
}

/// Where to download one sheet of previews. Only a signed-in user may, unlike with other pictures
#[derive(Clone, PartialEq, Eq)]
#[cfg_attr(feature = "uniffi", derive(uniffi::Record), uniffi(name = "PreviewSheet"))]
pub struct Sheet {
    pub url: String,
    /// They hold the user's token, so they must never reach a log
    pub headers: HashMap<String, String>,
}

impl fmt::Debug for Sheet {
    fn fmt(&self, f: &mut fmt::Formatter) -> fmt::Result {
        f.debug_struct("Sheet").field("url", &self.url).finish_non_exhaustive()
    }
}

/// Says where the sheets of previews are, for one user
#[async_trait]
pub trait Sheets: Send + Sync {
    /// The first is 0
    async fn sheet(&self, previews: &Previews, number: u32) -> Result<Sheet, Error>;
}

/// Says where pictures are, at the address their server has now. It works signed out
#[cfg_attr(feature = "uniffi", derive(uniffi::Object), uniffi(name = "CoreImages"))]
pub struct Images {
    addresses: Arc<dyn Addresses>,
}

impl Images {
    pub(crate) fn new(addresses: Arc<dyn Addresses>) -> Self {
        Self { addresses }
    }
}

#[cfg_attr(feature = "uniffi", uniffi::export(name = "CoreImages"))]
impl Images {
    /// `width` is how many pixels wide it is drawn. Waits while there is no address yet
    pub async fn url(&self, image: Image, width: u32) -> Result<String, Error> {
        let address = self.addresses.current(&image.server).await?;
        let mut url = address.join(&path(&image));

        if image.kind == Kind::User {
            url.query_pairs_mut().append_pair("userId", &image.of);
        }
        url.query_pairs_mut()
            .append_pair("tag", &image.tag)
            .append_pair("format", "webp")
            .append_pair("maxWidth", &width.to_string());
        Ok(url.into())
    }
}

fn path(image: &Image) -> String {
    let kind = match image.kind {
        Kind::Poster => "Primary",
        Kind::Backdrop => "Backdrop",
        Kind::Logo => "Logo",
        Kind::Chapter { index } => return format!("/Items/{}/Images/Chapter/{index}", image.of),
        Kind::User => return "/UserImage".into(),
    };
    format!("/Items/{}/Images/{kind}", image.of)
}

#[cfg(test)]
mod tests {
    use async_trait::async_trait;
    use futures_util::FutureExt;

    use super::*;
    use crate::server::Address;

    struct Home;

    #[async_trait]
    impl Addresses for Home {
        async fn current(&self, _: &str) -> Result<Address, Error> {
            Ok("https://example.com/jellyfin".parse().unwrap())
        }

        fn lost(&self, _: &str, _: &Address) {}

        fn forget(&self, _: &str) {}
    }

    fn url(kind: Kind) -> String {
        let image = Image { server: "1".into(), of: "a7".into(), kind, tag: "3f".into() };
        Images::new(Arc::new(Home)).url(image, 672).now_or_never().unwrap().unwrap()
    }

    #[test]
    fn asks_for_the_size_it_is_drawn_at() {
        assert_eq!(
            url(Kind::Backdrop),
            "https://example.com/jellyfin/Items/a7/Images/Backdrop?tag=3f&format=webp&maxWidth=672"
        );
    }

    #[test]
    fn a_user_has_another_address() {
        assert_eq!(url(Kind::User), "https://example.com/jellyfin/UserImage?userId=a7&tag=3f&format=webp&maxWidth=672");
    }
}
