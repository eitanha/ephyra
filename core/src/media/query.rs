use super::{ItemId, Kind};

/// What a page wants to list
#[derive(Debug, Clone, PartialEq, Eq)]
#[cfg_attr(feature = "uniffi", derive(uniffi::Enum))]
pub enum Query {
    Items(Filter),
    /// Movies and episodes that were started, the last one first
    ContinueWatching,
    /// The next episode of every series that was started
    NextUp,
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
    pub parent: Option<ItemId>,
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
    /// The newest first. A series is as new as its newest episode
    Added,
}
