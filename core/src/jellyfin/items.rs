//! The shapes in which Jellyfin sends items.

use serde::{Deserialize, Deserializer, de::IntoDeserializer};

use super::{
    ms, number,
    versions::{TrickplayJson, VersionJson},
};
use crate::{
    image::{self, Image},
    media::{Airing, Chapter, Details, Extra, ExtraKind, Intro, Item, ItemId, Job, Kind, Person},
};

#[derive(Deserialize)]
#[serde(rename_all = "PascalCase")]
pub struct ListJson {
    items: Vec<ItemJson>,
}

impl ListJson {
    /// Without what the app has no page for. A server can put it in a list where nobody asked for it
    pub fn on(self, server: &str) -> Vec<Item> {
        let known = self.items.into_iter().filter_map(|item| item.on(server));
        known.filter(|item| item.kind != Kind::Extra).collect()
    }
}

#[derive(Deserialize)]
#[serde(rename_all = "PascalCase")]
pub struct CountJson {
    pub total_record_count: u32,
}

#[derive(Deserialize)]
#[serde(rename_all = "PascalCase")]
pub struct GenresJson {
    pub items: Vec<GenreJson>,
}

#[derive(Deserialize)]
#[serde(rename_all = "PascalCase")]
pub struct GenreJson {
    pub name: String,
}

#[derive(Deserialize)]
#[serde(rename_all = "PascalCase")]
pub struct SegmentsJson {
    pub items: Vec<SegmentJson>,
}

#[derive(Deserialize)]
#[serde(rename_all = "PascalCase")]
pub struct SegmentJson {
    start_ticks: i64,
    end_ticks: i64,
}

impl SegmentJson {
    pub fn intro(&self) -> Option<Intro> {
        Some(Intro { start_ms: ms(Some(self.start_ticks))?, end_ms: ms(Some(self.end_ticks))? })
    }
}

#[derive(Deserialize)]
#[serde(rename_all = "PascalCase")]
pub struct DetailsJson {
    #[serde(flatten)]
    item: ItemJson,
    community_rating: Option<f32>,
    critic_rating: Option<f32>,
    premiere_date: Option<String>,
    date_created: Option<String>,
    recursive_item_count: Option<i64>,
    studios: Option<Vec<NameJson>>,
    tags: Option<Vec<String>>,
    chapters: Option<Vec<ChapterJson>>,
    local_trailer_count: Option<i64>,
    special_feature_count: Option<i64>,
    people: Option<Vec<PersonJson>>,
    media_sources: Option<Vec<VersionJson>>,
    trickplay: Option<TrickplayJson>,
}

#[derive(Deserialize)]
#[serde(rename_all = "PascalCase")]
struct PersonJson {
    id: String,
    name: Option<String>,
    role: Option<String>,
    #[serde(rename = "Type")]
    job: Option<String>,
    primary_image_tag: Option<String>,
}

#[derive(Deserialize)]
#[serde(rename_all = "PascalCase")]
struct NameJson {
    name: String,
}

#[derive(Deserialize)]
#[serde(rename_all = "PascalCase")]
struct ChapterJson {
    name: Option<String>,
    start_position_ticks: i64,
    image_tag: Option<String>,
}

#[derive(Clone, Deserialize)]
#[serde(rename_all = "PascalCase")]
pub struct ExtraJson {
    id: String,
    name: Option<String>,
    #[serde(default)]
    extra_type: ExtraKind,
    run_time_ticks: Option<i64>,
    #[serde(default)]
    image_tags: TagsJson,
}

#[derive(Deserialize)]
#[serde(rename_all = "PascalCase")]
pub struct ItemJson {
    id: String,
    #[serde(rename = "Type", deserialize_with = "kind")]
    kind: Option<Kind>,
    name: Option<String>,
    overview: Option<String>,
    production_year: Option<i64>,
    end_date: Option<String>,
    status: Option<String>,
    official_rating: Option<String>,
    genres: Option<Vec<String>>,
    child_count: Option<i64>,
    run_time_ticks: Option<i64>,

    #[serde(default)]
    image_tags: TagsJson,
    backdrop_image_tags: Option<Vec<String>>,
    parent_backdrop_item_id: Option<String>,
    parent_backdrop_image_tags: Option<Vec<String>>,
    parent_logo_item_id: Option<String>,
    parent_logo_image_tag: Option<String>,

    series_id: Option<String>,
    season_id: Option<String>,
    series_name: Option<String>,
    series_primary_image_tag: Option<String>,
    index_number: Option<i64>,
    parent_index_number: Option<i64>,

    #[serde(default)]
    user_data: UserDataJson,
}

#[derive(Clone, Default, Deserialize)]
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
    playback_position_ticks: i64,
}

impl ItemJson {
    /// As the core knows it. `server` is who sent it. None for a kind that the core does not know
    fn on(self, server: &str) -> Option<Item> {
        let kind = self.kind?;
        let (poster, backdrop, logo) = (self.poster(server), self.backdrop(server), self.logo(server));
        let (season, episode) = match kind {
            Kind::Season => (self.index_number, None),
            Kind::Episode => (self.parent_index_number, self.index_number),
            Kind::Movie | Kind::Series | Kind::Extra => (None, None),
        };

        Some(Item {
            last_year: self.last_year(),
            seasons: if kind == Kind::Series { number(self.child_count) } else { None },
            id: ItemId(self.id),
            kind,
            name: self.name.unwrap_or_default(),
            overview: self.overview,
            year: number(self.production_year),
            rating: self.official_rating,
            genres: self.genres.unwrap_or_default(),
            length_ms: ms(self.run_time_ticks),
            poster,
            backdrop,
            logo,
            series: self.series_name,
            series_id: self.series_id.map(ItemId),
            season_id: self.season_id.map(ItemId),
            season: number(season),
            episode: number(episode),
            watched: self.user_data.played,
            unwatched: number(self.user_data.unplayed_item_count),
            favorite: self.user_data.is_favorite,
            position_ms: ms(Some(self.user_data.playback_position_ticks)).unwrap_or_default(),
        })
    }

    /// Jellyfin also sends the end of a series that goes on: its newest episode
    fn airing(&self) -> Option<Airing> {
        match self.status.as_deref()? {
            "Continuing" => Some(Airing::Continuing),
            "Ended" => Some(Airing::Ended { on: day(self.end_date.as_ref()) }),
            _ => None,
        }
    }

    fn last_year(&self) -> Option<u32> {
        match self.airing()? {
            Airing::Ended { on } => on?.get(..4)?.parse().ok(),
            Airing::Continuing => None,
        }
    }

    /// An episode's main picture is a wide one, so it shows its series' poster
    fn poster(&self, server: &str) -> Option<Image> {
        let own = self.image_tags.primary.as_ref().filter(|_| self.kind != Some(Kind::Episode));
        picture(server, image::Kind::Poster, Some(&self.id), own).or_else(|| {
            picture(server, image::Kind::Poster, self.series_id.as_ref(), self.series_primary_image_tag.as_ref())
        })
    }

    fn backdrop(&self, server: &str) -> Option<Image> {
        let own = match self.kind {
            Some(Kind::Episode) => {
                picture(server, image::Kind::Poster, Some(&self.id), self.image_tags.primary.as_ref())
            }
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
    pub fn has_trailers(&self) -> bool {
        self.local_trailer_count.is_some_and(|count| count > 0)
    }

    pub fn has_features(&self) -> bool {
        self.special_feature_count.is_some_and(|count| count > 0)
    }

    /// None for a kind of item that the core does not know
    pub fn on(self, server: &str, extras: Vec<ExtraJson>) -> Option<Details> {
        let id = self.item.id.clone();
        let chapters = self.chapters.unwrap_or_default().into_iter().enumerate();
        let versions = self.media_sources.unwrap_or_default().into_iter();
        let trickplay = self.trickplay.unwrap_or_default();

        Some(Details {
            airing: self.item.airing(),
            episodes: number(self.recursive_item_count).filter(|_| self.item.kind == Some(Kind::Series)),
            item: self.item.on(server)?,
            score: self.community_rating,
            critics: self.critic_rating,
            released: day(self.premiere_date.as_ref()),
            added: day(self.date_created.as_ref()),
            studios: self.studios.unwrap_or_default().into_iter().map(|studio| studio.name).collect(),
            tags: self.tags.unwrap_or_default(),
            people: people(self.people.unwrap_or_default(), server),
            chapters: chapters.map(|(index, chapter)| chapter.on(server, &id, index)).collect(),
            extras: extras.into_iter().map(|extra| extra.on(server)).collect(),
            versions: versions.map(|version| version.on(server, &trickplay)).collect(),
        })
    }
}

impl PersonJson {
    fn on(self, server: &str) -> Person {
        Person {
            picture: picture(server, image::Kind::Poster, Some(&self.id), self.primary_image_tag.as_ref()),
            name: self.name.unwrap_or_default(),
            jobs: self.job.as_deref().and_then(job).into_iter().collect(),
            role: self.role.filter(|role| !role.is_empty() && is_acting(self.job.as_deref())),
        }
    }
}

impl ChapterJson {
    fn on(self, server: &str, of: &String, index: usize) -> Chapter {
        let kind = image::Kind::Chapter { index: index as u32 };
        Chapter {
            name: self.name.unwrap_or_default(),
            start_ms: ms(Some(self.start_position_ticks)).unwrap_or_default(),
            picture: picture(server, kind, Some(of), self.image_tag.as_ref()),
        }
    }
}

impl ExtraJson {
    fn on(self, server: &str) -> Extra {
        Extra {
            picture: picture(server, image::Kind::Poster, Some(&self.id), self.image_tags.primary.as_ref()),
            id: ItemId(self.id),
            name: self.name.unwrap_or_default(),
            kind: self.extra_type,
            length_ms: ms(self.run_time_ticks),
        }
    }
}

/// Jellyfin names someone once for each thing they did
fn people(all: Vec<PersonJson>, server: &str) -> Vec<Person> {
    let mut people: Vec<(String, Person)> = Vec::new();
    for json in all {
        let id = json.id.clone();
        let person = json.on(server);

        match people.iter_mut().find(|(known, _)| *known == id) {
            Some((_, known)) => join(known, person),
            None => people.push((id, person)),
        }
    }
    people.into_iter().map(|(_, person)| person).collect()
}

fn join(known: &mut Person, also: Person) {
    let new = also.jobs.into_iter().filter(|job| !known.jobs.contains(job)).collect::<Vec<_>>();
    known.jobs.extend(new);
    known.role = known.role.take().or(also.role);
}

/// None for a kind that the core does not know, so that one such item does not make a whole answer unreadable
fn kind<'de, D: Deserializer<'de>>(json: D) -> Result<Option<Kind>, D::Error> {
    let name = String::deserialize(json)?;
    let known: Result<Kind, serde::de::value::Error> = Kind::deserialize(name.into_deserializer());
    Ok(known.ok())
}

fn job(name: &str) -> Option<Job> {
    match name {
        "Creator" => Some(Job::Creator),
        "Director" => Some(Job::Director),
        "Writer" => Some(Job::Writer),
        "Producer" => Some(Job::Producer),
        "Composer" => Some(Job::Composer),
        _ => None,
    }
}

/// For others the role only repeats their job, in the words of whoever wrote it
fn is_acting(job: Option<&str>) -> bool {
    matches!(job, None | Some("Actor" | "GuestStar"))
}

/// Jellyfin also sends the time, which is midnight wherever the server is
fn day(date: Option<&String>) -> Option<String> {
    date?.get(..10).map(Into::into)
}

fn picture(server: &str, kind: image::Kind, of: Option<&String>, tag: Option<&String>) -> Option<Image> {
    Some(Image { server: server.into(), of: of?.clone(), kind, tag: tag?.clone() })
}

fn first(tags: Option<&Vec<String>>) -> Option<&String> {
    tags?.first()
}
