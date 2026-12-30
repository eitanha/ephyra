use tokio::sync::watch;

use crate::library::ItemId;

/// What plays now
#[derive(Default)]
pub struct PlayingItems(watch::Sender<Vec<ItemId>>);

impl PlayingItems {
    /// The item plays until this is dropped
    pub fn start(&self, item_id: ItemId) -> Playing {
        self.0.send_modify(|items| items.push(item_id.clone()));
        Playing { items: self.0.clone(), item_id }
    }

    pub fn contains(&self, item_id: &ItemId) -> bool {
        self.0.borrow().contains(item_id)
    }

    pub async fn wait_until_over(&self, item_id: &ItemId) {
        // It cannot fail: this holds the sender
        let _ = self.0.subscribe().wait_for(|items| !items.contains(item_id)).await;
    }
}

/// An item plays for as long as this exists
pub struct Playing {
    items: watch::Sender<Vec<ItemId>>,
    item_id: ItemId,
}

impl Drop for Playing {
    fn drop(&mut self) {
        self.items.send_modify(|items| {
            // Only one of them: the same item can already play again
            if let Some(index) = items.iter().position(|item_id| *item_id == self.item_id) {
                items.swap_remove(index);
            }
        });
    }
}
