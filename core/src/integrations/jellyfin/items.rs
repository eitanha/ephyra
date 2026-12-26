//! Turns Jellyfin's items into ours.

use super::{
    api,
    images::{self, ImageKind},
    ms, number,
    versions::version,
};
use crate::{
    image::Image,
    media::{Airing, Chapter, Details, Extra, ExtraKind, Intro, Item, ItemId, Job, Kind, Person},
};

/// Without what the app has no page for. A server can put it in a list where nobody asked for it.
///
/// Here and below, `server` is who sent it
pub fn list(list: api::Items, server: &str) -> Vec<Item> {
    let known = list.items.into_iter().filter_map(|json| item(json, server));
    known.filter(|item| item.kind != Kind::Extra).collect()
}

/// None for a kind of item that the core does not know
pub fn details(json: api::ItemDetails, extras: Vec<api::Extra>, server: &str) -> Option<Details> {
    let id = json.item.id.clone();
    let chapters = json.chapters.unwrap_or_default().into_iter().enumerate();
    let versions = json.media_sources.unwrap_or_default().into_iter();
    let trickplay = json.trickplay.unwrap_or_default();
    let airing = airing(&json.item);
    let item = item(json.item, server)?;

    Some(Details {
        airing,
        episodes: number(json.recursive_item_count).filter(|_| item.kind == Kind::Series),
        item,
        score: json.community_rating,
        critics: json.critic_rating,
        released: day(json.premiere_date.as_ref()),
        added: day(json.date_created.as_ref()),
        studios: json.studios.unwrap_or_default().into_iter().map(|studio| studio.name).collect(),
        tags: json.tags.unwrap_or_default(),
        people: people(json.people.unwrap_or_default(), server),
        chapters: chapters.map(|(index, json)| chapter(json, server, &id, index)).collect(),
        extras: extras.into_iter().map(|json| extra(json, server)).collect(),
        versions: versions.map(|source| version(source, server, &trickplay)).collect(),
    })
}

pub fn intro(segment: &api::Segment) -> Option<Intro> {
    Some(Intro { start_ms: ms(Some(segment.start_ticks))?, end_ms: ms(Some(segment.end_ticks))? })
}

/// None for a kind that the core does not know, so that one such item does not make a whole answer unreadable
fn item(json: api::Item, server: &str) -> Option<Item> {
    let kind = kind(&json.kind)?;
    let (poster, backdrop, logo) = (poster(&json, kind, server), backdrop(&json, kind, server), logo(&json, server));
    let (season, episode) = match kind {
        Kind::Season => (json.index_number, None),
        Kind::Episode => (json.parent_index_number, json.index_number),
        Kind::Movie | Kind::Series | Kind::Extra => (None, None),
    };

    Some(Item {
        last_year: last_year(&json),
        seasons: if kind == Kind::Series { number(json.child_count) } else { None },
        id: ItemId(json.id),
        kind,
        name: json.name.unwrap_or_default(),
        overview: json.overview,
        year: number(json.production_year),
        rating: json.official_rating,
        genres: json.genres.unwrap_or_default(),
        length_ms: ms(json.run_time_ticks),
        poster,
        backdrop,
        logo,
        series: json.series_name,
        series_id: json.series_id.map(ItemId),
        season_id: json.season_id.map(ItemId),
        season: number(season),
        episode: number(episode),
        watched: json.user_data.played,
        unwatched: number(json.user_data.unplayed_item_count),
        favorite: json.user_data.is_favorite,
        position_ms: ms(Some(json.user_data.playback_position_ticks)).unwrap_or_default(),
    })
}

fn kind(name: &str) -> Option<Kind> {
    match name {
        "Movie" => Some(Kind::Movie),
        "Series" => Some(Kind::Series),
        "Season" => Some(Kind::Season),
        "Episode" => Some(Kind::Episode),
        "Video" | "Trailer" | "MusicVideo" => Some(Kind::Extra),
        _ => None,
    }
}

/// Jellyfin also sends the end of a series that goes on: its newest episode
fn airing(json: &api::Item) -> Option<Airing> {
    match json.status.as_deref()? {
        "Continuing" => Some(Airing::Continuing),
        "Ended" => Some(Airing::Ended { on: day(json.end_date.as_ref()) }),
        _ => None,
    }
}

fn last_year(json: &api::Item) -> Option<u32> {
    match airing(json)? {
        Airing::Ended { on } => on?.get(..4)?.parse().ok(),
        Airing::Continuing => None,
    }
}

/// An episode's main picture is a wide one, so it shows its series' poster
fn poster(json: &api::Item, kind: Kind, server: &str) -> Option<Image> {
    let own = json.image_tags.primary.as_ref().filter(|_| kind != Kind::Episode);
    picture(server, ImageKind::Poster, Some(&json.id), own)
        .or_else(|| picture(server, ImageKind::Poster, json.series_id.as_ref(), json.series_primary_image_tag.as_ref()))
}

fn backdrop(json: &api::Item, kind: Kind, server: &str) -> Option<Image> {
    let own = match kind {
        Kind::Episode => picture(server, ImageKind::Poster, Some(&json.id), json.image_tags.primary.as_ref()),
        _ => picture(server, ImageKind::Backdrop, Some(&json.id), first(json.backdrop_image_tags.as_ref())),
    };
    let parent = || {
        let tag = first(json.parent_backdrop_image_tags.as_ref());
        picture(server, ImageKind::Backdrop, json.parent_backdrop_item_id.as_ref(), tag)
    };
    own.or_else(parent)
}

fn logo(json: &api::Item, server: &str) -> Option<Image> {
    let parent = || {
        let (of, tag) = (json.parent_logo_item_id.as_ref(), json.parent_logo_image_tag.as_ref());
        picture(server, ImageKind::Logo, of, tag)
    };
    picture(server, ImageKind::Logo, Some(&json.id), json.image_tags.logo.as_ref()).or_else(parent)
}

fn chapter(json: api::Chapter, server: &str, of: &String, index: usize) -> Chapter {
    let kind = ImageKind::Chapter { index };
    Chapter {
        name: json.name.unwrap_or_default(),
        start_ms: ms(Some(json.start_position_ticks)).unwrap_or_default(),
        picture: picture(server, kind, Some(of), json.image_tag.as_ref()),
    }
}

fn extra(json: api::Extra, server: &str) -> Extra {
    Extra {
        picture: picture(server, ImageKind::Poster, Some(&json.id), json.image_tags.primary.as_ref()),
        id: ItemId(json.id),
        name: json.name.unwrap_or_default(),
        kind: extra_kind(json.extra_type.as_deref().unwrap_or_default()),
        length_ms: ms(json.run_time_ticks),
    }
}

fn extra_kind(name: &str) -> ExtraKind {
    match name {
        "Trailer" => ExtraKind::Trailer,
        "BehindTheScenes" => ExtraKind::BehindTheScenes,
        "DeletedScene" => ExtraKind::DeletedScene,
        "Interview" => ExtraKind::Interview,
        "Scene" => ExtraKind::Scene,
        "Clip" => ExtraKind::Clip,
        "Featurette" => ExtraKind::Featurette,
        "Short" => ExtraKind::Short,
        _ => ExtraKind::Other,
    }
}

/// Jellyfin names someone once for each thing they did
fn people(all: Vec<api::Person>, server: &str) -> Vec<Person> {
    let mut people: Vec<(String, Person)> = Vec::new();
    for json in all {
        let id = json.id.clone();
        let person = person(json, server);

        match people.iter_mut().find(|(known, _)| *known == id) {
            Some((_, known)) => join(known, person),
            None => people.push((id, person)),
        }
    }
    people.into_iter().map(|(_, person)| person).collect()
}

fn person(json: api::Person, server: &str) -> Person {
    Person {
        picture: picture(server, ImageKind::Poster, Some(&json.id), json.primary_image_tag.as_ref()),
        name: json.name.unwrap_or_default(),
        jobs: json.kind.as_deref().and_then(job).into_iter().collect(),
        role: json.role.filter(|role| !role.is_empty() && is_acting(json.kind.as_deref())),
    }
}

fn join(known: &mut Person, also: Person) {
    let new = also.jobs.into_iter().filter(|job| !known.jobs.contains(job)).collect::<Vec<_>>();
    known.jobs.extend(new);
    known.role = known.role.take().or(also.role);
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

fn picture(server: &str, kind: ImageKind, of: Option<&String>, tag: Option<&String>) -> Option<Image> {
    Some(images::Image { server: server.into(), of: of?.clone(), kind, tag: tag?.clone() }.into())
}

fn first(tags: Option<&Vec<String>>) -> Option<&String> {
    tags?.first()
}
