use serde::{Serialize, de::DeserializeOwned};

/// Says what is stored, and under which name
pub trait Key: Send + Sync {
    type Value: Serialize + DeserializeOwned + Send + Sync;

    fn name(&self) -> String;
}
