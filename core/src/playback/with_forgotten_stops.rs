use std::sync::Arc;

use async_trait::async_trait;

use super::{SavedStops, StopSender};
use crate::{
    Error,
    library::{ItemId, Mark, MarkStore},
};

/// Once something is marked as watched or not, it does not matter any more where the user left it. So its stops are
/// forgotten, and none arrives after the mark and undoes it
pub struct WithForgottenStops {
    pub store: Arc<dyn MarkStore>,
    pub stops: Arc<SavedStops>,
    pub sender: Arc<StopSender>,
}

#[async_trait]
impl MarkStore for WithForgottenStops {
    async fn save(&self, item_id: &ItemId, mark: Mark) -> Result<(), Error> {
        if let Mark::Favorite(_) = mark {
            return self.store.save(item_id, mark).await;
        }
        self.stops.wait_until_saved(item_id).await;
        let _paused = self.sender.pause().await;
        self.store.save(item_id, mark).await?;
        self.stops.forget_in(item_id).await;
        Ok(())
    }
}

#[cfg(test)]
mod tests {
    use std::sync::atomic::Ordering;

    use tokio::time::{Duration, sleep};

    use super::*;
    use crate::playback::fakes::{Tv, leave_at};

    #[tokio::test(start_paused = true)]
    async fn no_stop_follows_a_mark() {
        for marked in ["m1", "series"] {
            for is_closing in [false, true] {
                let tv = Tv::new();
                let (playback, reporting) = tv.play("m1", 100).await;
                sleep(Duration::from_millis(100)).await;
                playback.send_modify(|report| report.paused = true);
                sleep(Duration::from_millis(100)).await;
                tokio::spawn(async move {
                    // The page of the player can go away slowly. Then its stop waits for the report of the pause
                    sleep(Duration::from_millis(if is_closing { 500 } else { 0 })).await;
                    leave_at(playback, 700);
                });
                sleep(Duration::from_millis(100)).await;
                assert_eq!(tv.stored().is_empty(), is_closing);

                tv.marks.save(&ItemId(marked.into()), Mark::Watched(true)).await.unwrap();

                assert_eq!(reporting.await.unwrap(), Ok(()));
                assert_eq!(tv.server.heard_in_order(), [("start", 100), ("progress", 100), ("mark", 0)]);
                assert_eq!(tv.stored(), [0; 0]);
            }
        }
    }

    #[tokio::test(start_paused = true)]
    async fn no_stop_is_sent_while_the_server_works_on_a_mark() {
        let tv = Tv::new();
        tv.server.lost_stops.store(1, Ordering::Relaxed);
        let (playback, reporting) = tv.play("m1", 100).await;
        sleep(Duration::from_millis(100)).await;
        leave_at(playback, 700);
        sleep(Duration::from_millis(900)).await; // The next attempt is a second after the first

        tv.marks.save(&ItemId("m1".into()), Mark::Watched(true)).await.unwrap();

        assert_eq!(reporting.await.unwrap(), Ok(()));
        assert_eq!(tv.server.heard_in_order(), [("start", 100), ("stop", 700), ("mark", 0)]);
    }
}
