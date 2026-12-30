//! Movies, series, seasons, episodes and what belongs to them.

use std::time::SystemTime;

use reqwest::Method;
use serde::Deserialize;

use super::{MediaSource, Params, Request, Ticks, Trickplay, date};

pub fn items(params: Params) -> Request<Items> {
    Request::get("/Items").params(params)
}

/// The same question as [`items`]. It is only counted when `enableTotalRecordCount` is on
pub fn count(params: Params) -> Request<Count> {
    Request::get("/Items").params(params)
}

/// What the user started and did not finish
pub fn resume(params: Params) -> Request<Items> {
    Request::get("/UserItems/Resume").params(params)
}

pub fn next_up(params: Params) -> Request<Items> {
    Request::get("/Shows/NextUp").params(params)
}

pub fn episodes(series_id: &str, params: Params) -> Request<Items> {
    Request::get(format!("/Shows/{series_id}/Episodes")).params(params)
}

pub fn similar(item_id: &str, params: Params) -> Request<Items> {
    Request::get(format!("/Items/{item_id}/Similar")).params(params)
}

pub fn genres(params: Params) -> Request<Genres> {
    Request::get("/Genres").params(params)
}

pub fn details(item_id: &str) -> Request<ItemDetails> {
    Request::get(format!("/Items/{item_id}"))
}

pub fn trailers(item_id: &str) -> Request<Vec<Extra>> {
    Request::get(format!("/Items/{item_id}/LocalTrailers"))
}

/// Every extra that is not a trailer
pub fn special_features(item_id: &str) -> Request<Vec<Extra>> {
    Request::get(format!("/Items/{item_id}/SpecialFeatures"))
}

/// Where the intro of a file is. A server older than 10.10 does not know the address
pub fn intros(source_id: &str) -> Request<Segments> {
    Request::get(format!("/MediaSegments/{source_id}")).params(vec![("includeSegmentTypes", "Intro".into())])
}

/// `now` is by the clock of the server. Without it, something that was played before keeps its old date
pub fn set_played(item_id: &str, enabled: bool, now: SystemTime) -> Request<()> {
    let date_played = enabled.then(|| ("datePlayed", date::to_text(now)));
    set_flag(enabled, format!("/UserPlayedItems/{item_id}")).params(date_played.into_iter().collect())
}

pub fn set_favorite(item_id: &str, enabled: bool) -> Request<()> {
    set_flag(enabled, format!("/UserFavoriteItems/{item_id}"))
}

fn set_flag(enabled: bool, path: String) -> Request<()> {
    Request::command(if enabled { Method::POST } else { Method::DELETE }, path)
}

#[derive(Deserialize)]
#[serde(rename_all = "PascalCase")]
pub struct Items {
    pub items: Vec<Item>,
}

#[derive(Deserialize)]
#[serde(rename_all = "PascalCase")]
pub struct Count {
    pub total_record_count: u32,
}

#[derive(Deserialize)]
#[serde(rename_all = "PascalCase")]
pub struct Genres {
    pub items: Vec<Named>,
}

#[derive(Deserialize)]
#[serde(rename_all = "PascalCase")]
pub struct Named {
    pub name: String,
}

#[derive(Deserialize)]
#[serde(rename_all = "PascalCase")]
pub struct Segments {
    pub items: Vec<Segment>,
}

#[derive(Deserialize)]
#[serde(rename_all = "PascalCase")]
pub struct Segment {
    #[serde(rename = "StartTicks")]
    pub start: Ticks,
    #[serde(rename = "EndTicks")]
    pub end: Ticks,
}

#[derive(Deserialize)]
#[serde(rename_all = "PascalCase")]
pub struct Item {
    pub id: String,
    #[serde(rename = "Type")]
    pub kind: String,
    pub name: Option<String>,
    pub overview: Option<String>,
    pub production_year: Option<i64>,
    pub end_date: Option<String>,
    pub status: Option<String>,
    pub official_rating: Option<String>,
    pub genres: Option<Vec<String>>,
    pub child_count: Option<i64>,
    #[serde(rename = "RunTimeTicks")]
    pub run_time: Option<Ticks>,

    #[serde(default)]
    pub image_tags: ImageTags,
    pub backdrop_image_tags: Option<Vec<String>>,
    pub parent_backdrop_item_id: Option<String>,
    pub parent_backdrop_image_tags: Option<Vec<String>>,
    pub parent_logo_item_id: Option<String>,
    pub parent_logo_image_tag: Option<String>,

    pub series_id: Option<String>,
    pub season_id: Option<String>,
    pub series_name: Option<String>,
    pub series_primary_image_tag: Option<String>,
    pub index_number: Option<i64>,
    pub parent_index_number: Option<i64>,

    #[serde(default)]
    pub user_data: UserData,
}

#[derive(Clone, Default, Deserialize)]
#[serde(rename_all = "PascalCase")]
pub struct ImageTags {
    pub primary: Option<String>,
    pub logo: Option<String>,
}

#[derive(Default, Deserialize)]
#[serde(rename_all = "PascalCase", default)]
pub struct UserData {
    pub played: bool,
    pub is_favorite: bool,
    pub unplayed_item_count: Option<i64>,
    #[serde(rename = "PlaybackPositionTicks")]
    pub playback_position: Ticks,
    /// By the clock of the server
    #[serde(deserialize_with = "date::from_json")]
    pub last_played_date: Option<SystemTime>,
}

/// An item with everything that only its own page needs
#[derive(Deserialize)]
#[serde(rename_all = "PascalCase")]
pub struct ItemDetails {
    #[serde(flatten)]
    pub item: Item,
    pub community_rating: Option<f32>,
    pub critic_rating: Option<f32>,
    pub premiere_date: Option<String>,
    pub date_created: Option<String>,
    pub recursive_item_count: Option<i64>,
    pub studios: Option<Vec<Named>>,
    pub tags: Option<Vec<String>>,
    pub chapters: Option<Vec<Chapter>>,
    pub local_trailer_count: Option<i64>,
    pub special_feature_count: Option<i64>,
    pub people: Option<Vec<Person>>,
    pub media_sources: Option<Vec<MediaSource>>,
    pub trickplay: Option<Trickplay>,
}

#[derive(Deserialize)]
#[serde(rename_all = "PascalCase")]
pub struct Person {
    pub id: String,
    pub name: Option<String>,
    pub role: Option<String>,
    /// What they did, such as "Director"
    #[serde(rename = "Type")]
    pub kind: Option<String>,
    pub primary_image_tag: Option<String>,
}

#[derive(Deserialize)]
#[serde(rename_all = "PascalCase")]
pub struct Chapter {
    pub name: Option<String>,
    #[serde(rename = "StartPositionTicks")]
    pub start_position: Ticks,
    pub image_tag: Option<String>,
}

#[derive(Deserialize)]
#[serde(rename_all = "PascalCase")]
pub struct Extra {
    pub id: String,
    pub name: Option<String>,
    pub extra_type: Option<String>,
    #[serde(rename = "RunTimeTicks")]
    pub run_time: Option<Ticks>,
    #[serde(default)]
    pub image_tags: ImageTags,
}
