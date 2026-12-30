use std::{
    sync::Arc,
    time::{Duration, SystemTime},
};

use async_trait::async_trait;

use super::{Clock, Reports, SavedStop};
use crate::{
    Error,
    library::{Filter, Item, Query, Source},
};

/// How soon after the user left nobody can have watched on elsewhere. A TV that goes to sleep can send much later. Provisional
const MAX_UNCHECKED_AGE: Duration = Duration::from_secs(10);

/// Brings a stop to the server
#[async_trait]
pub trait StopSender: Send + Sync {
    /// `Ok` also when it does not count any more, since the user has watched on elsewhere
    async fn send(&self, stop: &SavedStop, is_first_attempt: bool) -> Result<(), Error>;
}

/// Asks the server first whether a stop still counts, unless the user has only just left
pub struct CheckedStopSender {
    /// The server itself, since a stored answer does not say what happened elsewhere
    pub server: Arc<dyn Source>,
    pub reports: Arc<dyn Reports>,
    pub clock: Arc<dyn Clock>,
}

#[async_trait]
impl StopSender for CheckedStopSender {
    async fn send(&self, stop: &SavedStop, is_first_attempt: bool) -> Result<(), Error> {
        let has_just_left = is_first_attempt && is_new(stop, self.clock.now().await);
        if !has_just_left && !self.is_wanted(stop).await? {
            return Ok(());
        }
        self.reports.stop(&stop.report).await
    }
}

impl CheckedStopSender {
    async fn is_wanted(&self, stop: &SavedStop) -> Result<bool, Error> {
        let is_wanted = |item: &Item| !stop.is_outdated(item) && !stop.was_set_to_unwatched(item);
        let item_id = &stop.report.item_id;
        let filter = Filter { ids: vec![item_id.clone()], ..Filter::default() };
        if let Some(item) = self.server.items(&Query::Items(filter), 1).await?.first() {
            return Ok(is_wanted(item));
        }
        // A list leaves out trailers and the other versions of a film
        match self.server.details(item_id).await {
            Ok(details) => Ok(is_wanted(&details.item)),
            // The server has just answered, so this does not come from a proxy in front of one that is off
            Err(Error::NotFound { .. }) => Ok(false),
            Err(error) => Err(error),
        }
    }
}

/// The clock of the server is read again with each answer, so it can also be a moment before the stop
fn is_new(stop: &SavedStop, now: SystemTime) -> bool {
    let age = now.duration_since(stop.stopped_at).unwrap_or_else(|earlier| earlier.duration());
    age <= MAX_UNCHECKED_AGE
}

#[cfg(test)]
mod tests {
    use std::sync::atomic::Ordering;

    use tokio::time::sleep;

    use super::*;
    use crate::playback::fakes::{Tv, item, leave, leave_at, stop, unreachable};

    /// The progress of the pause brought the server to the same position
    #[tokio::test(start_paused = true)]
    async fn being_at_its_position_does_not_mean_that_it_arrived() {
        let tv = Tv::new();
        tv.server.lost_stops.store(1, Ordering::Relaxed);
        let (playback, reporting) = tv.play("m1", 100).await;
        sleep(Duration::from_millis(100)).await;
        playback.send_modify(|report| report.paused = true);
        sleep(Duration::from_secs(4)).await;
        *tv.server.listed.lock().unwrap() = Ok(Some(item("m1", 100, Some(60))));

        drop(playback);

        assert_eq!(reporting.await.unwrap(), Ok(()));
        assert_eq!(tv.server.heard_in_order()[2..], [("stop", 100), ("question", 0), ("stop", 100)]);
    }

    #[tokio::test(start_paused = true)]
    async fn after_the_tv_slept_it_undoes_nothing() {
        // While it slept, the user went on elsewhere, or Jellyfin ended the playback where this device had left it
        for (position, is_sent) in [(900, false), (5, true)] {
            for lost_stops in [0, 1] {
                let tv = Tv::new();
                tv.server.lost_stops.store(lost_stops, Ordering::Relaxed);
                *tv.server.listed.lock().unwrap() = Ok(Some(item("m1", position, Some(1800))));
                let (playback, reporting) = tv.play("m1", 5).await;
                sleep(Duration::from_millis(100)).await;
                if lost_stops == 0 {
                    // The stop has to wait for this one, and then the TV sleeps
                    playback.send_modify(|report| report.paused = true);
                    sleep(Duration::from_millis(100)).await;
                }
                leave_at(playback, 12);
                sleep(Duration::from_millis(100)).await;
                *tv.server.slept.lock().unwrap() = Duration::from_secs(3600);

                assert_eq!(reporting.await.unwrap(), Ok(()));
                let last = if is_sent { ("stop", 12) } else { ("question", 0) };
                assert_eq!(tv.server.heard_in_order().last(), Some(&last), "{position} {lost_stops}");
                assert_eq!(tv.stored(), [0; 0]);
            }
        }
    }

    #[tokio::test(start_paused = true)]
    async fn a_mark_made_elsewhere_is_not_undone() {
        // As watched, which gives a new date, and as unwatched, which takes it away
        for last_played in [Some(1800), None] {
            let tv = Tv::new();
            tv.server.lost_stops.store(5, Ordering::Relaxed);
            assert_eq!(leave(&tv, 7).await, Err(unreachable()));
            *tv.server.listed.lock().unwrap() = Ok(Some(item("m1", 0, last_played)));

            tv.stops.send_all().await;

            assert_eq!(tv.server.heard().last(), Some(&(86, "question", 0)), "{last_played:?}");
            assert_eq!(tv.stored(), [0; 0]);
        }
    }

    #[tokio::test(start_paused = true)]
    async fn only_an_item_that_is_gone_is_given_up() {
        let not_found = || Error::NotFound { detail: "404 page not found".into() };
        let cases = [
            ("another version of a film, which no list has", Ok(None), Ok(item("m1", 0, None)), true, vec![]),
            ("deleted on the server", Ok(None), Err(not_found()), false, vec![]),
            ("a proxy in front of a server that is off", Err(not_found()), Err(not_found()), false, vec![100]),
            ("gone again while it was asked", Ok(None), Err(unreachable()), false, vec![100]),
        ];
        for (what, listed, page, is_sent, stored) in cases {
            let tv = Tv::new();
            *tv.server.listed.lock().unwrap() = listed;
            *tv.server.page.lock().unwrap() = page;
            tv.stops.save(&stop("m1", 100, 0, &[])).await;

            tv.stops.send_all().await;

            assert_eq!(tv.server.heard_in_order().contains(&("stop", 100)), is_sent, "{what}");
            assert_eq!(tv.stored(), stored, "{what}");
        }
    }
}
