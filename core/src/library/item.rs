use std::{fmt, time::Duration};

use serde::{Deserialize, Serialize};

use crate::image::Image;

/// An item's id on its server
#[derive(Debug, Clone, PartialEq, Eq, Hash, Serialize, Deserialize)]
#[serde(transparent)]
pub struct ItemId(pub String);

#[cfg(feature = "uniffi")]
uniffi::custom_newtype!(ItemId, String);

impl fmt::Display for ItemId {
    fn fmt(&self, f: &mut fmt::Formatter) -> fmt::Result {
        f.write_str(&self.0)
    }
}

/// What the app has pages for
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[cfg_attr(feature = "uniffi", derive(uniffi::Enum))]
pub enum Kind {
    Movie,
    Series,
    Season,
    Episode,
    /// A trailer, an interview or the like. It plays, but has no page and is in no list
    Extra,
}

/// What a list shows
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[cfg_attr(feature = "uniffi", derive(uniffi::Record))]
pub struct Item {
    pub id: ItemId,
    pub kind: Kind,
    pub name: String,
    pub overview: Option<String>,
    pub year: Option<u32>,
    /// Of a series that has ended
    pub last_year: Option<u32>,
    /// For whom it is, such as "TV-MA"
    pub rating: Option<String>,
    /// An episode often has none of its own
    pub genres: Vec<String>,
    /// How many a series has, with its specials
    pub season_count: Option<u32>,
    pub duration: Option<Duration>,

    /// Tall. An episode shows its series'
    pub poster: Option<Image>,
    /// Wide. An episode shows its own picture, or its series' backdrop
    pub backdrop: Option<Image>,
    /// The name as a picture. An episode shows its series'
    pub logo: Option<Image>,

    pub series_name: Option<String>,
    pub series_id: Option<ItemId>,
    pub season_id: Option<ItemId>,
    pub season_number: Option<u32>,
    pub episode_number: Option<u32>,

    pub watched: bool,
    /// How many episodes are left in a series or season
    pub unwatched_count: Option<u32>,
    pub favorite: bool,
    /// Where the user stopped
    pub position: Duration,
}

/// What a user can say about an item
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
#[cfg_attr(feature = "uniffi", derive(uniffi::Enum))]
pub enum Mark {
    Watched(bool),
    Favorite(bool),
}
