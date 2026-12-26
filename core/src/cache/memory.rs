use std::{collections::VecDeque, sync::Mutex};

use async_trait::async_trait;

use super::Store;

/// How many answers to keep. Provisional
const MAX_ENTRIES: usize = 64;

/// Keeps answers until the app closes, and at most 64 of them
#[derive(Default)]
pub struct MemoryStore {
    /// Each with its name, the oldest first
    answers: Mutex<VecDeque<(String, String)>>,
}

#[async_trait]
impl Store for MemoryStore {
    async fn get(&self, key: &str) -> Option<String> {
        let answers = self.answers.lock().unwrap();
        answers.iter().find(|(name, _)| name == key).map(|(_, value)| value.clone())
    }

    async fn put(&self, key: &str, value: &str) {
        let mut answers = self.answers.lock().unwrap();
        answers.retain(|(name, _)| name != key);
        answers.push_back((key.into(), value.into()));

        if answers.len() > MAX_ENTRIES {
            answers.pop_front();
        }
    }

    async fn clear(&self) {
        self.answers.lock().unwrap().clear();
    }
}

#[cfg(test)]
mod tests {
    use futures_util::FutureExt;

    use super::*;

    #[test]
    fn the_oldest_answer_makes_room() {
        let store = MemoryStore::default();
        for number in 0..=MAX_ENTRIES {
            store.put(&number.to_string(), "answer").now_or_never().unwrap();
        }

        assert_eq!(store.get("0").now_or_never().unwrap(), None);
        assert_eq!(store.get("1").now_or_never().unwrap().as_deref(), Some("answer"));
    }
}
