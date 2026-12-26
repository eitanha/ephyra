//! Movies, series, seasons, episodes and what belongs to them.

use reqwest::Method;
use serde::Deserialize;

use super::{MediaSource, Params, Request, Trickplay};

pub fn find(params: Params) -> Request<Items> {
    Request::get("/Items").params(params)
}

/// The same question as [`find`]. It is only counted when `enableTotalRecordCount` is on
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

pub fn episodes(series: &str, params: Params) -> Request<Items> {
    Request::get(format!("/Shows/{series}/Episodes")).params(params)
}

pub fn similar(item: &str, params: Params) -> Request<Items> {
    Request::get(format!("/Items/{item}/Similar")).params(params)
}

pub fn genres(params: Params) -> Request<Genres> {
    Request::get("/Genres").params(params)
}

pub fn details(item: &str) -> Request<ItemDetails> {
    Request::get(format!("/Items/{item}"))
}

pub fn trailers(item: &str) -> Request<Vec<Extra>> {
    Request::get(format!("/Items/{item}/LocalTrailers"))
}

/// Every extra that is not a trailer
pub fn special_features(item: &str) -> Request<Vec<Extra>> {
    Request::get(format!("/Items/{item}/SpecialFeatures"))
}

/// Where the intro of a file is. A server older than 10.10 does not know the address
pub fn intros(source: &str) -> Request<Segments> {
    Request::get(format!("/MediaSegments/{source}")).params(vec![("includeSegmentTypes", "Intro".into())])
}

pub fn set_played(item: &str, on: bool) -> Request<()> {
    set(on, format!("/UserPlayedItems/{item}"))
}

pub fn set_favorite(item: &str, on: bool) -> Request<()> {
    set(on, format!("/UserFavoriteItems/{item}"))
}

fn set(on: bool, path: String) -> Request<()> {
    Request::command(if on { Method::POST } else { Method::DELETE }, path)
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
    pub start_ticks: i64,
    pub end_ticks: i64,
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
    pub run_time_ticks: Option<i64>,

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
    pub playback_position_ticks: i64,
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
    pub start_position_ticks: i64,
    pub image_tag: Option<String>,
}

#[derive(Deserialize)]
#[serde(rename_all = "PascalCase")]
pub struct Extra {
    pub id: String,
    pub name: Option<String>,
    pub extra_type: Option<String>,
    pub run_time_ticks: Option<i64>,
    #[serde(default)]
    pub image_tags: ImageTags,
}
