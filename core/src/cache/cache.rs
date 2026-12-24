use std::{
    collections::HashMap,
    sync::{Arc, Mutex},
    time::{Duration, Instant},
};

use tokio::sync::watch;

use super::{Key, Storage};

/// How long an answer counts as new. Provisional
const FRESH: Duration = Duration::from_secs(30);

/// Stored answers, and one count of everything that changed. An answer is out of date once the count has moved on
pub struct Cache {
    storage: Arc<dyn Storage>,
    changes: watch::Sender<u64>,
    /// Only in memory, so everything is out of date after a restart
    asked: Mutex<HashMap<String, Asked>>,
}

/// When the server gave an answer
#[derive(Clone, Copy)]
struct Asked {
    version: u64,
    at: Instant,
}

impl Cache {
    pub fn new(storage: Arc<dyn Storage>) -> Self {
        Self { storage, changes: watch::Sender::new(0), asked: Mutex::default() }
    }

    /// The stored answer, however old
    pub async fn stored<K: Key>(&self, key: &K) -> Option<K::Value> {
        let name = key.name();
        let text = self.storage.get(&name).await?;
        serde_json::from_str(&text).inspect_err(|error| tracing::warn!("cannot read a stored answer: {error}")).ok()
    }

    /// The stored answer, if asking the server again would be too soon
    pub async fn fresh<K: Key>(&self, key: &K) -> Option<K::Value> {
        let asked = self.asked.lock().unwrap().get(&key.name()).copied()?;
        if asked.version != self.version() || asked.at.elapsed() > FRESH {
            return None;
        }
        self.stored(key).await
    }

    /// `version` is the count from before the server was asked
    pub async fn put<K: Key>(&self, key: &K, value: &K::Value, version: u64) {
        let name = key.name();
        match serde_json::to_string(value) {
            Ok(text) => self.storage.put(&name, &text).await,
            Err(error) => return tracing::error!("cannot store an answer: {error}"),
        }
        self.asked.lock().unwrap().insert(name, Asked { version, at: Instant::now() });
    }

    pub fn version(&self) -> u64 {
        *self.changes.borrow()
    }

    /// Something changed: every stored answer is out of date, and the open pages ask again
    pub fn invalidate(&self) {
        self.changes.send_modify(|count| *count += 1);
    }

    pub async fn wait_for_change(&self, since: u64) {
        // It cannot fail: this cache holds the sender
        let _ = self.changes.subscribe().wait_for(|count| *count > since).await;
    }
}

#[cfg(test)]
mod tests {
    use futures_util::FutureExt;

    use super::*;
    use crate::cache::Memory;

    struct Name(&'static str);

    impl Key for Name {
        type Value = u32;

        fn name(&self) -> String {
            self.0.into()
        }
    }

    fn cache() -> Cache {
        Cache::new(Arc::new(Memory::default()))
    }

    #[test]
    fn a_change_makes_everything_out_of_date_but_deletes_nothing() {
        let cache = cache();
        cache.put(&Name("a"), &1, cache.version()).now_or_never().unwrap();
        assert_eq!(cache.fresh(&Name("a")).now_or_never().unwrap(), Some(1));

        cache.invalidate();
        assert_eq!(cache.fresh(&Name("a")).now_or_never().unwrap(), None);
        assert_eq!(cache.stored(&Name("a")).now_or_never().unwrap(), Some(1));
    }

    #[test]
    fn a_change_while_asking_is_not_missed() {
        let cache = cache();
        let before = cache.version();
        cache.invalidate();

        cache.put(&Name("a"), &1, before).now_or_never().unwrap();
        assert_eq!(cache.fresh(&Name("a")).now_or_never().unwrap(), None);
        assert_eq!(cache.wait_for_change(before).now_or_never(), Some(()));
    }

    #[test]
    fn storing_an_answer_wakes_nobody() {
        let cache = cache();
        let version = cache.version();
        cache.put(&Name("a"), &1, version).now_or_never().unwrap();

        assert_eq!(cache.wait_for_change(version).now_or_never(), None);
    }

    #[test]
    fn a_copy_it_cannot_read_acts_as_missing() {
        let storage = Arc::new(Memory::default());
        storage.put("a", "not a number").now_or_never().unwrap();

        assert_eq!(Cache::new(storage).stored(&Name("a")).now_or_never().unwrap(), None);
    }
}
