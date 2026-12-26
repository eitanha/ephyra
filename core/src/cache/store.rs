use std::sync::Arc;

use async_trait::async_trait;

/// Keeps text under a name. One that fails acts as if it were empty
#[async_trait]
pub trait Store: Send + Sync {
    async fn get(&self, key: &str) -> Option<String>;
    async fn put(&self, key: &str, value: &str);
    async fn clear(&self);
}

/// Gives the store of one account
pub type StoreFactory = Arc<dyn Fn(&str) -> Arc<dyn Store> + Send + Sync>;
