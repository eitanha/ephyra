//! The shapes in which Jellyfin sends items.

use serde::Deserialize;

use crate::{
    image::{self, Image},
    media::{Details, Item, ItemId, Kind, Person},
};

/// Jellyfin counts time in ticks of 100 nanoseconds
const TICKS_PER_MS: u64 = 10_000;

#[derive(Deserialize)]
#[serde(rename_all = "PascalCase")]
pub struct ListJson {
    pub items: Vec<ItemJson>,
}

#[derive(Deserialize)]
#[serde(rename_all = "PascalCase")]
pub struct DetailsJson {
    #[serde(flatten)]
    item: ItemJson,
    people: Option<Vec<PersonJson>>,
}

#[derive(Deserialize)]
#[serde(rename_all = "PascalCase")]
struct PersonJson {
    id: String,
    name: Option<String>,
    role: Option<String>,
    primary_image_tag: Option<String>,
}

#[derive(Deserialize)]
#[serde(rename_all = "PascalCase")]
pub struct ItemJson {
    id: String,
    #[serde(rename = "Type")]
    kind: Kind,
    name: Option<String>,
    overview: Option<String>,
    production_year: Option<i64>,
    end_date: Option<String>,
    status: Option<String>,
    official_rating: Option<String>,
    genres: Option<Vec<String>>,
    child_count: Option<i64>,
    run_time_ticks: Option<u64>,

    #[serde(default)]
    image_tags: TagsJson,
    backdrop_image_tags: Option<Vec<String>>,
    parent_backdrop_item_id: Option<String>,
    parent_backdrop_image_tags: Option<Vec<String>>,
    parent_logo_item_id: Option<String>,
    parent_logo_image_tag: Option<String>,

    series_id: Option<String>,
    series_name: Option<String>,
    series_primary_image_tag: Option<String>,
    index_number: Option<i64>,
    parent_index_number: Option<i64>,

    #[serde(default)]
    user_data: UserDataJson,
}

#[derive(Default, Deserialize)]
#[serde(rename_all = "PascalCase")]
struct TagsJson {
    primary: Option<String>,
    logo: Option<String>,
}

#[derive(Default, Deserialize)]
#[serde(rename_all = "PascalCase", default)]
struct UserDataJson {
    played: bool,
    is_favorite: bool,
    unplayed_item_count: Option<i64>,
    playback_position_ticks: u64,
}

impl ItemJson {
    /// As the core knows it. `server` is who sent it
    pub fn on(self, server: &str) -> Item {
        let (poster, backdrop, logo) = (self.poster(server), self.backdrop(server), self.logo(server));
        let (season, episode) = match self.kind {
            Kind::Season => (self.index_number, None),
            Kind::Episode => (self.parent_index_number, self.index_number),
            Kind::Movie | Kind::Series => (None, None),
        };

        Item {
            last_year: self.last_year(),
            seasons: if self.kind == Kind::Series { number(self.child_count) } else { None },
            id: ItemId(self.id),
            kind: self.kind,
            name: self.name.unwrap_or_default(),
            overview: self.overview,
            year: number(self.production_year),
            rating: self.official_rating,
            genres: self.genres.unwrap_or_default(),
            length_ms: self.run_time_ticks.map(|ticks| ticks / TICKS_PER_MS),
            poster,
            backdrop,
            logo,
            series: self.series_name,
            series_id: self.series_id.map(ItemId),
            season: number(season),
            episode: number(episode),
            watched: self.user_data.played,
            unwatched: number(self.user_data.unplayed_item_count),
            favorite: self.user_data.is_favorite,
            position_ms: self.user_data.playback_position_ticks / TICKS_PER_MS,
        }
    }

    /// Jellyfin also sends the end of a series that goes on: its newest episode
    fn last_year(&self) -> Option<u32> {
        let ended = self.status.as_deref() == Some("Ended");
        self.end_date.as_ref().filter(|_| ended)?.get(..4)?.parse().ok()
    }

    /// An episode's main picture is a wide one, so it shows its series' poster
    fn poster(&self, server: &str) -> Option<Image> {
        let own = self.image_tags.primary.as_ref().filter(|_| self.kind != Kind::Episode);
        picture(server, image::Kind::Poster, Some(&self.id), own).or_else(|| {
            picture(server, image::Kind::Poster, self.series_id.as_ref(), self.series_primary_image_tag.as_ref())
        })
    }

    fn backdrop(&self, server: &str) -> Option<Image> {
        let own = match self.kind {
            Kind::Episode => picture(server, image::Kind::Poster, Some(&self.id), self.image_tags.primary.as_ref()),
            _ => picture(server, image::Kind::Backdrop, Some(&self.id), first(self.backdrop_image_tags.as_ref())),
        };
        let parent = || {
            let tag = first(self.parent_backdrop_image_tags.as_ref());
            picture(server, image::Kind::Backdrop, self.parent_backdrop_item_id.as_ref(), tag)
        };
        own.or_else(parent)
    }

    fn logo(&self, server: &str) -> Option<Image> {
        let parent = || {
            let (of, tag) = (self.parent_logo_item_id.as_ref(), self.parent_logo_image_tag.as_ref());
            picture(server, image::Kind::Logo, of, tag)
        };
        picture(server, image::Kind::Logo, Some(&self.id), self.image_tags.logo.as_ref()).or_else(parent)
    }
}

impl DetailsJson {
    pub fn on(self, server: &str) -> Details {
        let people = self.people.unwrap_or_default().into_iter().map(|person| person.on(server)).collect();
        Details { item: self.item.on(server), people }
    }
}

impl PersonJson {
    fn on(self, server: &str) -> Person {
        Person {
            picture: picture(server, image::Kind::Poster, Some(&self.id), self.primary_image_tag.as_ref()),
            name: self.name.unwrap_or_default(),
            role: self.role.filter(|role| !role.is_empty()),
        }
    }
}

fn picture(server: &str, kind: image::Kind, of: Option<&String>, tag: Option<&String>) -> Option<Image> {
    Some(Image { server: server.into(), of: of?.clone(), kind, tag: tag?.clone() })
}

fn first(tags: Option<&Vec<String>>) -> Option<&String> {
    tags?.first()
}

/// A number that makes no sense, such as a year below zero, is one the server does not have
fn number(json: Option<i64>) -> Option<u32> {
    json?.try_into().ok()
}
