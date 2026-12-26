use std::time::Duration;

use serde::{Deserialize, Serialize};

use super::{Item, ItemId, Version};
use crate::image::Image;

/// What an item's own page shows
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[cfg_attr(feature = "uniffi", derive(uniffi::Record))]
pub struct Details {
    pub item: Item,
    /// What viewers think of it, out of 10
    pub score: Option<f32>,
    /// What critics think of it, in percent
    pub critic_score: Option<f32>,
    /// The day, such as "2013-08-11"
    pub release_date: Option<String>,
    /// The day it came to the server
    pub added_date: Option<String>,
    /// Only for a series
    pub airing: Option<Airing>,
    /// How many a series has
    pub episode_count: Option<u32>,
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
    /// `date` is the day, when the server knows it
    Ended {
        date: Option<String>,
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
    pub image: Option<Image>,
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
    pub start: Duration,
    pub image: Option<Image>,
}

/// Something besides the item itself. Its id plays like that of any item
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[cfg_attr(feature = "uniffi", derive(uniffi::Record))]
pub struct Extra {
    pub id: ItemId,
    pub name: String,
    pub kind: ExtraKind,
    pub duration: Option<Duration>,
    pub image: Option<Image>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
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
    Other,
}
