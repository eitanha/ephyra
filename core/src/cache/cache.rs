use std::{
    collections::HashMap,
    sync::{Arc, Mutex},
    time::{Duration, Instant},
};

use tokio::sync::watch;

use super::{Key, Store};

/// How long an answer counts as new. Provisional
const MAX_AGE: Duration = Duration::from_secs(30);

/// Stored answers, and one count of everything that changed. An answer is out of date once the count has moved on
pub struct Cache {
    store: Arc<dyn Store>,
    changes: watch::Sender<u64>,
    /// Only in memory, so everything is out of date after a restart
    stamps: Mutex<HashMap<String, Stamp>>,
}

/// When the server gave an answer
#[derive(Clone, Copy)]
struct Stamp {
    version: u64,
    received_at: Instant,
}

impl Cache {
    pub fn new(store: Arc<dyn Store>) -> Self {
        Self { store, changes: watch::Sender::new(0), stamps: Mutex::default() }
    }

    /// The stored answer, however old
    pub async fn get<K: Key>(&self, key: &K) -> Option<K::Value> {
        let name = key.name();
        let text = self.store.get(&name).await?;
        serde_json::from_str(&text).inspect_err(|error| tracing::warn!("cannot read a stored answer: {error}")).ok()
    }

    /// The stored answer, if asking the server again would be too soon
    pub async fn get_fresh<K: Key>(&self, key: &K) -> Option<K::Value> {
        let stamp = self.stamps.lock().unwrap().get(&key.name()).copied()?;
        if stamp.version != self.version() || stamp.received_at.elapsed() > MAX_AGE {
            return None;
        }
        self.get(key).await
    }

    /// `version` is the count from before the server was asked
    pub async fn put<K: Key>(&self, key: &K, value: &K::Value, version: u64) {
        let name = key.name();
        match serde_json::to_string(value) {
            Ok(text) => self.store.put(&name, &text).await,
            Err(error) => return tracing::error!("cannot store an answer: {error}"),
        }
        self.stamps.lock().unwrap().insert(name, Stamp { version, received_at: Instant::now() });
    }

    pub fn version(&self) -> u64 {
        *self.changes.borrow()
    }

    /// Something changed: every stored answer is out of date, and the open pages ask again
    pub fn invalidate(&self) {
        self.changes.send_modify(|count| *count += 1);
    }

    pub async fn wait_for_change(&self, since_version: u64) {
        // It cannot fail: this cache holds the sender
        let _ = self.changes.subscribe().wait_for(|count| *count > since_version).await;
    }
}

#[cfg(test)]
mod tests {
    use futures_util::FutureExt;

    use super::*;
    use crate::cache::MemoryStore;

    struct Name(&'static str);

    impl Key for Name {
        type Value = u32;

        fn name(&self) -> String {
            self.0.into()
        }
    }

    fn cache() -> Cache {
        Cache::new(Arc::new(MemoryStore::default()))
    }

    #[test]
    fn a_change_makes_everything_out_of_date_but_deletes_nothing() {
        let cache = cache();
        cache.put(&Name("a"), &1, cache.version()).now_or_never().unwrap();
        assert_eq!(cache.get_fresh(&Name("a")).now_or_never().unwrap(), Some(1));

        cache.invalidate();
        assert_eq!(cache.get_fresh(&Name("a")).now_or_never().unwrap(), None);
        assert_eq!(cache.get(&Name("a")).now_or_never().unwrap(), Some(1));
    }

    #[test]
    fn a_change_while_asking_is_not_missed() {
        let cache = cache();
        let before = cache.version();
        cache.invalidate();

        cache.put(&Name("a"), &1, before).now_or_never().unwrap();
        assert_eq!(cache.get_fresh(&Name("a")).now_or_never().unwrap(), None);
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
        let store = Arc::new(MemoryStore::default());
        store.put("a", "not a number").now_or_never().unwrap();

        assert_eq!(Cache::new(store).get(&Name("a")).now_or_never().unwrap(), None);
    }
}
