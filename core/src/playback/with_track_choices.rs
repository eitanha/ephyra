use std::sync::Arc;

use async_trait::async_trait;

use super::TrackMemory;
use crate::{
    Error,
    library::{Details, Filter, Intro, Item, ItemId, Kind, Mark, Query, Source},
};

/// Makes what the user chose for a series the defaults of its episodes
pub struct WithTrackChoices {
    pub source: Arc<dyn Source>,
    pub memory: TrackMemory,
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
        let choices = self.memory.choices(&details.item).await;
        details.versions.iter_mut().for_each(|version| choices.apply(version));
        Ok(details)
    }

    async fn intro(&self, version_id: &str) -> Result<Option<Intro>, Error> {
        self.source.intro(version_id).await
    }

    async fn mark(&self, item_id: &ItemId, mark: Mark) -> Result<(), Error> {
        self.source.mark(item_id, mark).await
    }
}
