use tokio::sync::watch;

use crate::library::{Item, ItemId};

/// What plays now: each with its season and its series
#[derive(Default)]
pub struct PlayingItems(watch::Sender<Vec<Vec<ItemId>>>);

impl PlayingItems {
    /// The item plays until this is dropped
    pub fn start(&self, item: &Item) -> Playing {
        let ids: Vec<_> =
            [Some(&item.id), item.season_id.as_ref(), item.series_id.as_ref()].into_iter().flatten().cloned().collect();
        self.0.send_modify(|items| items.push(ids.clone()));
        Playing { items: self.0.clone(), ids }
    }

    /// Whether this plays, or an episode of it
    pub fn contains(&self, item_id: &ItemId) -> bool {
        is_in(&self.0.borrow(), item_id)
    }

    /// Also waits for the episodes of a season or a series
    pub async fn wait_until_over(&self, item_id: &ItemId) {
        // It cannot fail: this holds the sender
        let _ = self.0.subscribe().wait_for(|items| !is_in(items, item_id)).await;
    }
}

fn is_in(items: &[Vec<ItemId>], item_id: &ItemId) -> bool {
    items.iter().any(|ids| ids.contains(item_id))
}

/// An item plays for as long as this exists
pub struct Playing {
    items: watch::Sender<Vec<Vec<ItemId>>>,
    ids: Vec<ItemId>,
}

impl Drop for Playing {
    fn drop(&mut self) {
        self.items.send_modify(|items| {
            // Only one of them: the same item can already play again
            if let Some(index) = items.iter().position(|ids| *ids == self.ids) {
                items.swap_remove(index);
            }
        });
    }
}
