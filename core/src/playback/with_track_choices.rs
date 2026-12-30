use std::sync::Arc;

use async_trait::async_trait;

use super::SavedTracks;
use crate::{
    Error,
    library::{Details, Filter, Item, ItemId, Kind, Query, Source},
};

/// Makes what the user chose for a series the defaults of its episodes
pub struct WithTrackChoices {
    pub source: Arc<dyn Source>,
    pub saved: Arc<SavedTracks>,
}

#[async_trait]
impl Source for WithTrackChoices {
    async fn items(&self, query: &Query, limit: u32) -> Result<Vec<Item>, Error> {
        self.source.items(query, limit).await
    }

    async fn count(&self, filter: &Filter) -> Result<u32, Error> {
        self.source.count(filter).await
    }

    async fn genres(&self, kind: Kind) -> Result<Vec<String>, Error> {
        self.source.genres(kind).await
    }

    async fn details(&self, item_id: &ItemId) -> Result<Details, Error> {
        let mut details = self.source.details(item_id).await?;
        let choices = self.saved.choices(&details.item).await;
        details.versions.iter_mut().for_each(|version| choices.apply(version));
        Ok(details)
    }
}
