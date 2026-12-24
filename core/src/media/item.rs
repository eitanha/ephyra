use std::fmt;

use serde::{Deserialize, Serialize};

use super::Version;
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
    #[serde(alias = "Video", alias = "Trailer", alias = "MusicVideo")]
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
    pub season_id: Option<ItemId>,
    pub season: Option<u32>,
    pub episode: Option<u32>,

    pub watched: bool,
    /// How many episodes are left in a series or season
    pub unwatched: Option<u32>,
    pub favorite: bool,
    pub position_ms: u64,
}

/// What an item's own page shows
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[cfg_attr(feature = "uniffi", derive(uniffi::Record))]
pub struct Details {
    pub item: Item,
    /// What viewers think of it, out of 10
    pub score: Option<f32>,
    /// What critics think of it, in percent
    pub critics: Option<f32>,
    /// The day, such as "2013-08-11"
    pub released: Option<String>,
    /// The day it came to the server
    pub added: Option<String>,
    /// Only for a series
    pub airing: Option<Airing>,
    /// How many a series has
    pub episodes: Option<u32>,
    /// Who made it. For a series, its network
    pub studios: Vec<String>,
    pub tags: Vec<String>,
    /// Each once, with everything they did
    pub people: Vec<Person>,
    pub chapters: Vec<Chapter>,
    pub extras: Vec<Extra>,
    /// None for a series or a season
    pub versions: Vec<Version>,
}

/// Whether more of a series is coming
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[cfg_attr(feature = "uniffi", derive(uniffi::Enum))]
pub enum Airing {
    Continuing,
    /// `on` is the day, when the server knows it
    Ended {
        on: Option<String>,
    },
}

/// Someone who worked on an item
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[cfg_attr(feature = "uniffi", derive(uniffi::Record))]
pub struct Person {
    pub name: String,
    /// Who they play
    pub role: Option<String>,
    pub jobs: Vec<Job>,
    pub picture: Option<Image>,
}

/// What someone did for an item, of what the app has a word for
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[cfg_attr(feature = "uniffi", derive(uniffi::Enum), uniffi(name = "PersonJob"))]
pub enum Job {
    Creator,
    Director,
    Writer,
    Producer,
    Composer,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[cfg_attr(feature = "uniffi", derive(uniffi::Record))]
pub struct Chapter {
    pub name: String,
    pub start_ms: u64,
    pub picture: Option<Image>,
}

/// The part of a video with the opening titles
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
#[cfg_attr(feature = "uniffi", derive(uniffi::Record))]
pub struct Intro {
    pub start_ms: u64,
    pub end_ms: u64,
}

/// Something besides the item itself. Its id plays like that of any item
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[cfg_attr(feature = "uniffi", derive(uniffi::Record))]
pub struct Extra {
    pub id: ItemId,
    pub name: String,
    pub kind: ExtraKind,
    pub length_ms: Option<u64>,
    pub picture: Option<Image>,
}

#[derive(Debug, Clone, Copy, Default, PartialEq, Eq, Serialize, Deserialize)]
#[cfg_attr(feature = "uniffi", derive(uniffi::Enum))]
pub enum ExtraKind {
    Trailer,
    BehindTheScenes,
    DeletedScene,
    Interview,
    Scene,
    Clip,
    Featurette,
    Short,
    /// What the server does not say, or the app has no word for
    #[default]
    #[serde(other)]
    Other,
}

/// What a user can say about an item
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
#[cfg_attr(feature = "uniffi", derive(uniffi::Enum))]
pub enum Mark {
    Watched(bool),
    Favorite(bool),
}
