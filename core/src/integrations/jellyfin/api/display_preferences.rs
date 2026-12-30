//! What an app keeps on the server for one user and one item.

use std::collections::HashMap;

use reqwest::Method;
use serde::{Deserialize, Serialize};
use serde_json::{Map, Value, json};

use super::Request;

#[derive(Serialize, Deserialize)]
#[serde(rename_all = "PascalCase")]
pub struct DisplayPreferences {
    /// The app's own values. The server also puts some of its own in here
    #[serde(default)]
    pub custom_prefs: HashMap<String, Option<String>>,
    /// Sent back as they came, since a save replaces everything
    #[serde(flatten)]
    pub others: Map<String, Value>,
}

/// Each `app` has its own. When nothing was saved yet, the server answers with its defaults
pub fn get(item_id: &str, app: &str) -> Request<DisplayPreferences> {
    Request::get(path(item_id)).params(vec![("client", app.into())])
}

pub fn save(item_id: &str, app: &str, preferences: &DisplayPreferences) -> Request<()> {
    Request::command(Method::POST, path(item_id)).params(vec![("client", app.into())]).body(json!(preferences))
}

fn path(item_id: &str) -> String {
    format!("/DisplayPreferences/{item_id}")
}
