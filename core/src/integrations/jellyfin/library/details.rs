//! Turns what only the page of an item needs into ours.

use super::{
    item::{item, picture},
    ms, number,
    version::version,
};
use crate::{
    integrations::jellyfin::{api, images::ImageKind},
    library::{Airing, Chapter, Details, Extra, ExtraKind, ItemId, Job, Kind, Person},
};

/// None for a kind of item that the core does not know. Here and below, `server` is who sent it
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

/// Jellyfin also sends the end of a series that goes on: its newest episode
pub fn airing(json: &api::Item) -> Option<Airing> {
    match json.status.as_deref()? {
        "Continuing" => Some(Airing::Continuing),
        "Ended" => Some(Airing::Ended { on: day(json.end_date.as_ref()) }),
        _ => None,
    }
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
