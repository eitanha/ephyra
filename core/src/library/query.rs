use super::{ItemId, Kind};

/// What a page wants to list
#[derive(Debug, Clone, PartialEq, Eq)]
#[cfg_attr(feature = "uniffi", derive(uniffi::Enum))]
pub enum Query {
    Items(Filter),
    /// Movies and episodes that were started, the last one first
    ContinueWatching,
    /// Movies and episodes that were watched or started, the last one first
    History,
    /// The episode to go on with, of every series that was started or only of this one
    NextUp {
        #[cfg_attr(feature = "uniffi", uniffi(default))]
        series_id: Option<ItemId>,
    },
    /// The episode before this one, this one, and the one after it, also of other seasons
    EpisodesAround {
        series_id: ItemId,
        episode_id: ItemId,
    },
    Similar {
        item_id: ItemId,
    },
}

/// Which items to list. What is not set leaves nothing out
#[derive(Debug, Clone, Default, PartialEq, Eq)]
#[cfg_attr(feature = "uniffi", derive(uniffi::Record))]
pub struct Filter {
    #[cfg_attr(feature = "uniffi", uniffi(default))]
    pub ids: Vec<ItemId>,
    #[cfg_attr(feature = "uniffi", uniffi(default))]
    pub kinds: Vec<Kind>,
    /// Only what is inside this series, season or library
    #[cfg_attr(feature = "uniffi", uniffi(default))]
    pub parent_id: Option<ItemId>,
    #[cfg_attr(feature = "uniffi", uniffi(default))]
    pub genre: Option<String>,
    #[cfg_attr(feature = "uniffi", uniffi(default))]
    pub favorite: Option<bool>,
    #[cfg_attr(feature = "uniffi", uniffi(default))]
    pub watched: Option<bool>,
    #[cfg_attr(feature = "uniffi", uniffi(default))]
    pub search: Option<String>,
    pub sort: Sort,
}

#[derive(Debug, Clone, Copy, Default, PartialEq, Eq)]
#[cfg_attr(feature = "uniffi", derive(uniffi::Enum))]
pub enum Sort {
    #[default]
    Name,
    /// The newest year first, and by name within a year
    Year,
    /// The newest first. A series is as new as its newest episode
    Added,
}
