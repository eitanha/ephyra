use tokio::sync::watch;

use crate::library::{Item, ItemId};

/// What plays now
#[derive(Default)]
pub struct PlayingItems(watch::Sender<Vec<Item>>);

impl PlayingItems {
    /// The item plays until this is dropped
    pub fn start(&self, item: &Item) -> Playing {
        self.0.send_modify(|items| items.push(item.clone()));
        Playing { items: self.0.clone(), item_id: item.id.clone() }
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

fn is_in(items: &[Item], item_id: &ItemId) -> bool {
    items.iter().any(|item| [Some(&item.id), item.series_id.as_ref(), item.season_id.as_ref()].contains(&Some(item_id)))
}

/// An item plays for as long as this exists
pub struct Playing {
    items: watch::Sender<Vec<Item>>,
    item_id: ItemId,
}

impl Drop for Playing {
    fn drop(&mut self) {
        self.items.send_modify(|items| {
            // Only one of them: the same item can already play again
            if let Some(index) = items.iter().position(|item| item.id == self.item_id) {
                items.swap_remove(index);
            }
        });
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::playback::fakes::item;

    #[test]
    fn an_item_that_plays_again_still_plays_when_the_older_playback_is_over() {
        let (items, item) = (PlayingItems::default(), item("m1", 0, None));
        let (older, newer) = (items.start(&item), items.start(&item));

        drop(older);
        assert!(items.contains(&item.id));
        drop(newer);
        assert!(!items.contains(&item.id));
    }
}
