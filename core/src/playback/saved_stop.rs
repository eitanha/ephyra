use std::time::{Duration, SystemTime};

use async_trait::async_trait;
use serde::{Deserialize, Serialize};

use super::Report;
use crate::{
    Error,
    library::{Item, ItemId},
};

/// This close to its end, a video starts from the beginning
const END: Duration = Duration::from_secs(10);

/// Where the user left a video, kept until the server has it.
///
/// A new field in here, or in what it holds, needs a default for serde. Otherwise what an older version saved cannot be read
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct SavedStop {
    pub report: Report,
    /// By the clock of the server
    pub stopped_at: SystemTime,
    /// Where the server can still be when nobody has watched on elsewhere. Never 0, where it also is once somebody has
    /// watched the video to its end
    pub server_positions: Vec<Duration>,
    /// Whether the server gave the item a date: it had one before this playback, or has said that this one started
    pub is_dated: bool,
    pub series_id: Option<ItemId>,
    pub season_id: Option<ItemId>,
}

impl SavedStop {
    /// Where to go on. `item` is what the server says about it
    pub fn position(&self, item: &Item) -> Duration {
        if self.is_outdated(item) {
            return item.position;
        }
        let is_at_end = item.duration.is_some_and(|duration| duration.abs_diff(self.report.position) <= END);
        if is_at_end { Duration::ZERO } else { self.report.position }
    }

    /// Whether the user went on elsewhere since. The date alone does not say so: Jellyfin also sets it when it ends a
    /// playback that has gone silent, and then it is still at the last position that it got from here
    pub fn is_outdated(&self, item: &Item) -> bool {
        item.last_played.is_some_and(|date| date > self.stopped_at) && !self.server_positions.contains(&item.position)
    }

    /// Whether somebody set it to unwatched since. Only that takes the date away. `item` has to come from the server
    /// itself: a stored one can be from before it had a date
    pub fn was_set_to_unwatched(&self, item: &Item) -> bool {
        self.is_dated && item.last_played.is_none() && !self.server_positions.contains(&item.position)
    }

    /// Whether it is of this item, or of an episode in it
    pub fn is_in(&self, item_id: &ItemId) -> bool {
        [Some(&self.report.item_id), self.series_id.as_ref(), self.season_id.as_ref()].contains(&Some(item_id))
    }
}

/// Keeps the last stop of each item, for one account
#[async_trait]
pub trait StopStore: Send + Sync {
    async fn all(&self) -> Result<Vec<SavedStop>, Error>;

    /// Takes the place of an earlier one of the same item. Does nothing once the account is gone
    async fn save(&self, stop: &SavedStop) -> Result<(), Error>;

    /// Does nothing when a newer one has taken its place
    async fn delete(&self, stop: &SavedStop) -> Result<(), Error>;
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::playback::fakes::{item, stop};

    #[test]
    fn a_stop_is_outdated_when_somebody_got_further_later() {
        let stop = stop("m1", 650, 1000, &[600, 610]);
        let cases = [
            ("never played", 0, None, false),
            ("played before, by this device", 600, Some(960), false),
            ("ended by Jellyfin at the last report", 610, Some(1300), false),
            ("played before, by another device", 300, Some(900), false),
            ("played later, by another device", 620, Some(1300), true),
            ("watched to the end later", 0, Some(1300), true),
        ];
        for (what, position, last_played, is_outdated) in cases {
            let item = item("m1", position, last_played);
            assert_eq!(stop.is_outdated(&item), is_outdated, "{what}");
            assert_eq!(stop.position(&item).as_secs(), if is_outdated { position } else { 650 }, "{what}");
        }
    }

    #[test]
    fn only_a_date_that_is_gone_says_that_it_was_set_to_unwatched() {
        let cases = [
            ("the date is gone", true, 0, None, true),
            ("the server never heard that it started", false, 0, None, false),
            ("it still has its date", true, 0, Some(900), false),
            ("this device reported again after that", true, 600, None, false),
        ];
        for (what, is_dated, position, last_played, was_set) in cases {
            let stop = SavedStop { is_dated, ..stop("m1", 650, 1000, &[600]) };
            assert_eq!(stop.was_set_to_unwatched(&item("m1", position, last_played)), was_set, "{what}");
        }
    }

    #[test]
    fn only_the_last_10_seconds_start_from_the_beginning() {
        let stop = stop("m1", 650, 1000, &[]);
        let with_length = |seconds| Item { duration: Some(Duration::from_secs(seconds)), ..item("m1", 0, None) };

        assert_eq!(stop.position(&with_length(661)).as_secs(), 650);
        assert_eq!(stop.position(&with_length(660)).as_secs(), 0);
        assert_eq!(stop.position(&with_length(600)).as_secs(), 650, "another cut, which is longer");
    }
}
