use serde::{Deserialize, Serialize};

/// One picture on a server
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[cfg_attr(feature = "uniffi", derive(uniffi::Record))]
pub struct Image {
    #[serde(rename = "server")]
    pub server_id: String,
    /// Only the integration that made it knows what it means. It changes when the picture does, so a copy of the picture
    /// stays right for as long as it is kept
    pub id: String,
}
