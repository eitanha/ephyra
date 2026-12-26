use std::sync::Arc;

use async_trait::async_trait;

use super::api::{self, links};
use crate::{
    Error,
    account::Credentials,
    image::{self, Previews, Sheet},
    server::Addresses,
};

/// A picture, as Jellyfin knows it. The rest of the core knows it as an [`image::Image`]
pub struct Image {
    pub server_id: String,
    /// The id of the item or the user it is of
    pub owner_id: String,
    pub kind: ImageKind,
    /// Changes when the picture does
    pub tag: String,
}

pub enum ImageKind {
    /// An item's main picture. Tall, but an episode's is wide
    Poster,
    Backdrop,
    Logo,
    /// A picture from the video, where a chapter starts
    Chapter {
        index: usize,
    },
    User,
}

impl From<Image> for image::Image {
    /// Its id is where it is on the server. Stored pictures are found by it, also by later versions of the app
    fn from(Image { server_id, owner_id, kind, tag }: Image) -> Self {
        let id = match kind {
            ImageKind::Poster => format!("Items/{owner_id}/Images/Primary?tag={tag}"),
            ImageKind::Backdrop => format!("Items/{owner_id}/Images/Backdrop?tag={tag}"),
            ImageKind::Logo => format!("Items/{owner_id}/Images/Logo?tag={tag}"),
            ImageKind::Chapter { index } => format!("Items/{owner_id}/Images/Chapter/{index}?tag={tag}"),
            ImageKind::User => format!("UserImage?userId={owner_id}&tag={tag}"),
        };
        Self { server_id, id }
    }
}

/// Finds pictures at the address that their server has now
pub struct ImageFinder {
    addresses: Arc<dyn Addresses>,
}

impl ImageFinder {
    pub fn new(addresses: Arc<dyn Addresses>) -> Self {
        Self { addresses }
    }
}

#[async_trait]
impl image::Finder for ImageFinder {
    async fn url(&self, image: &image::Image, width: u32) -> Result<String, Error> {
        let address = self.addresses.current(&image.server_id).await?;
        Ok(links::image(address.url(), &image.id, width).into())
    }
}

/// Finds the sheets of previews, which only a user may download
pub struct SheetFinder {
    pub api: api::Client,
    pub credentials: Arc<dyn Credentials>,
    pub addresses: Arc<dyn Addresses>,
}

#[async_trait]
impl image::SheetFinder for SheetFinder {
    async fn sheet(&self, previews: &Previews, index: u32) -> Result<Sheet, Error> {
        let (_, token) = self.credentials.get().await?;
        let address = self.addresses.current(&previews.server_id).await?;
        let url = links::trickplay(address.url(), &previews.version_id, previews.width, index);

        Ok(Sheet { url: url.into(), headers: self.api.headers(&token) })
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn id(kind: ImageKind) -> String {
        let image = Image { server_id: "1".into(), owner_id: "a7".into(), kind, tag: "3f".into() };
        image::Image::from(image).id
    }

    /// Another id downloads every stored picture again
    #[test]
    fn a_stored_picture_is_found_again() {
        assert_eq!(id(ImageKind::Poster), "Items/a7/Images/Primary?tag=3f");
        assert_eq!(id(ImageKind::Backdrop), "Items/a7/Images/Backdrop?tag=3f");
        assert_eq!(id(ImageKind::Logo), "Items/a7/Images/Logo?tag=3f");
        assert_eq!(id(ImageKind::Chapter { index: 3 }), "Items/a7/Images/Chapter/3?tag=3f");
        assert_eq!(id(ImageKind::User), "UserImage?userId=a7&tag=3f");
    }
}
