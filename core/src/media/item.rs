use std::fmt;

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
    pub seasons: Option<u32>,
    pub length_ms: Option<u64>,

    /// Tall. An episode shows its series'
    pub poster: Option<Image>,
    /// Wide. An episode shows its own picture, or its series' backdrop
    pub backdrop: Option<Image>,
    /// The name as a picture. An episode shows its series'
    pub logo: Option<Image>,

    pub series: Option<String>,
    pub series_id: Option<ItemId>,
    pub season: Option<u32>,
    pub episode: Option<u32>,

    pub watched: bool,
    /// How many episodes are left in a series or season
    pub unwatched: Option<u32>,
    pub favorite: bool,
    pub position_ms: u64,
}

/// What an item's own page shows
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[cfg_attr(feature = "uniffi", derive(uniffi::Record))]
pub struct Details {
    pub item: Item,
    pub people: Vec<Person>,
}

/// Someone who worked on an item
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[cfg_attr(feature = "uniffi", derive(uniffi::Record))]
pub struct Person {
    pub name: String,
    /// Who they play, or what they did
    pub role: Option<String>,
    pub picture: Option<Image>,
}

/// What a user can say about an item
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
#[cfg_attr(feature = "uniffi", derive(uniffi::Enum))]
pub enum Mark {
    Watched(bool),
    Favorite(bool),
}
