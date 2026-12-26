use std::time::Duration;

use serde::{Deserialize, Serialize};

const TICKS_PER_MILLISECOND: u64 = 10_000;

/// A time as Jellyfin counts it, in steps of 100 nanoseconds
#[derive(Debug, Clone, Copy, Default, PartialEq, Eq, Serialize, Deserialize)]
#[serde(transparent)]
pub struct Ticks(i64);

impl Ticks {
    /// In whole milliseconds, as players count, so that a player that goes to this time is not just before it. None for a time below
    /// zero, which is one the server does not have
    pub fn duration(self) -> Option<Duration> {
        let ticks = u64::try_from(self.0).ok()?;
        Some(Duration::from_millis(ticks / TICKS_PER_MILLISECOND))
    }
}

impl From<Duration> for Ticks {
    fn from(duration: Duration) -> Self {
        Self(i64::try_from(duration.as_millis() * u128::from(TICKS_PER_MILLISECOND)).unwrap_or(i64::MAX))
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn a_time_stays_the_same_there_and_back() {
        let ticks = Ticks::from(Duration::from_millis(90_500));
        assert_eq!(ticks, Ticks(905_000_000));
        assert_eq!(ticks.duration(), Some(Duration::from_millis(90_500)));
    }

    #[test]
    fn a_part_of_a_millisecond_is_left_out() {
        assert_eq!(Ticks(905_009_999).duration(), Some(Duration::from_millis(90_500)));
    }

    #[test]
    fn a_time_that_makes_no_sense_does_no_harm() {
        assert_eq!(Ticks(-1).duration(), None);
        assert_eq!(Ticks::from(Duration::MAX), Ticks(i64::MAX));
    }
}
