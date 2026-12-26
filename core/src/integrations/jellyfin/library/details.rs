//! Turns what only the page of an item needs into ours.

use super::{
    item::{image, item},
    ticks_to_ms, to_u32,
    version::version,
};
use crate::{
    integrations::jellyfin::{api, images::ImageKind},
    library::{Airing, Chapter, Details, Extra, ExtraKind, ItemId, Job, Kind, Person},
};

/// None for a kind of item that the core does not know. Here and below, `server_id` is who sent it
pub fn details(json: api::ItemDetails, extras: Vec<api::Extra>, server_id: &str) -> Option<Details> {
    let id = json.item.id.clone();
    let chapters = json.chapters.unwrap_or_default().into_iter().enumerate();
    let versions = json.media_sources.unwrap_or_default().into_iter();
    let trickplay = json.trickplay.unwrap_or_default();
    let airing = airing(&json.item);
    let item = item(json.item, server_id)?;

    Some(Details {
        airing,
        episode_count: to_u32(json.recursive_item_count).filter(|_| item.kind == Kind::Series),
        item,
        score: json.community_rating,
        critic_score: json.critic_rating,
        release_date: to_date(json.premiere_date.as_ref()),
        added_date: to_date(json.date_created.as_ref()),
        studios: json.studios.unwrap_or_default().into_iter().map(|studio| studio.name).collect(),
        tags: json.tags.unwrap_or_default(),
        people: people(json.people.unwrap_or_default(), server_id),
        chapters: chapters.map(|(index, json)| chapter(json, server_id, &id, index)).collect(),
        extras: extras.into_iter().map(|json| extra(json, server_id)).collect(),
        versions: versions.map(|source| version(source, server_id, &trickplay)).collect(),
    })
}

/// Jellyfin also sends the end of a series that goes on: its newest episode
pub fn airing(json: &api::Item) -> Option<Airing> {
    match json.status.as_deref()? {
        "Continuing" => Some(Airing::Continuing),
        "Ended" => Some(Airing::Ended { date: to_date(json.end_date.as_ref()) }),
        _ => None,
    }
}

fn chapter(json: api::Chapter, server_id: &str, owner_id: &String, index: usize) -> Chapter {
    let kind = ImageKind::Chapter { index };
    Chapter {
        name: json.name.unwrap_or_default(),
        start_ms: ticks_to_ms(Some(json.start_position_ticks)).unwrap_or_default(),
        image: image(server_id, kind, Some(owner_id), json.image_tag.as_ref()),
    }
}

fn extra(json: api::Extra, server_id: &str) -> Extra {
    Extra {
        image: image(server_id, ImageKind::Poster, Some(&json.id), json.image_tags.primary.as_ref()),
        id: ItemId(json.id),
        name: json.name.unwrap_or_default(),
        kind: extra_kind(json.extra_type.as_deref().unwrap_or_default()),
        duration_ms: ticks_to_ms(json.run_time_ticks),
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
fn people(all: Vec<api::Person>, server_id: &str) -> Vec<Person> {
    let mut people: Vec<(String, Person)> = Vec::new();
    for json in all {
        let id = json.id.clone();
        let person = person(json, server_id);

        match people.iter_mut().find(|(known, _)| *known == id) {
            Some((_, known)) => merge_person(known, person),
            None => people.push((id, person)),
        }
    }
    people.into_iter().map(|(_, person)| person).collect()
}

fn person(json: api::Person, server_id: &str) -> Person {
    Person {
        image: image(server_id, ImageKind::Poster, Some(&json.id), json.primary_image_tag.as_ref()),
        name: json.name.unwrap_or_default(),
        jobs: json.kind.as_deref().and_then(job).into_iter().collect(),
        role: json.role.filter(|role| !role.is_empty() && is_acting(json.kind.as_deref())),
    }
}

fn merge_person(known: &mut Person, other: Person) {
    let new = other.jobs.into_iter().filter(|job| !known.jobs.contains(job)).collect::<Vec<_>>();
    known.jobs.extend(new);
    known.role = known.role.take().or(other.role);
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
fn to_date(date: Option<&String>) -> Option<String> {
    date?.get(..10).map(Into::into)
}
