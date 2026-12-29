//! Turns Jellyfin's items into ours.

use super::{details::airing, to_u32};
use crate::{
    image::Image,
    integrations::jellyfin::{
        api,
        images::{self, ImageKind},
    },
    library::{Airing, Item, ItemId, Kind},
};

/// Without what the app has no page for. A server can put it in a list where nobody asked for it.
///
/// Here and below, `server_id` is who sent it
pub fn items(list: api::Items, server_id: &str) -> Vec<Item> {
    let known = list.items.into_iter().filter_map(|json| item(json, server_id));
    known.filter(|item| item.kind != Kind::Extra).collect()
}

/// None for a kind that the core does not know, so that one such item does not make a whole answer unreadable
pub fn item(json: api::Item, server_id: &str) -> Option<Item> {
    let kind = kind(&json.kind)?;
    let (poster, backdrop, logo) =
        (poster(&json, kind, server_id), backdrop(&json, kind, server_id), logo(&json, server_id));
    let (season, episode) = match kind {
        Kind::Season => (json.index_number, None),
        Kind::Episode => (json.parent_index_number, json.index_number),
        Kind::Movie | Kind::Series | Kind::Extra => (None, None),
    };

    Some(Item {
        last_year: last_year(&json),
        season_count: if kind == Kind::Series { to_u32(json.child_count) } else { None },
        id: ItemId(json.id),
        kind,
        name: json.name.unwrap_or_default(),
        overview: json.overview,
        year: to_u32(json.production_year),
        rating: json.official_rating,
        genres: json.genres.unwrap_or_default(),
        duration: json.run_time.and_then(api::Ticks::duration),
        poster,
        backdrop,
        logo,
        series_name: json.series_name,
        series_id: json.series_id.map(ItemId),
        season_id: json.season_id.map(ItemId),
        season_number: to_u32(season),
        episode_number: to_u32(episode),
        watched: json.user_data.played,
        unwatched_count: to_u32(json.user_data.unplayed_item_count),
        favorite: json.user_data.is_favorite,
        position: json.user_data.playback_position.duration().unwrap_or_default(),
        last_played: json.user_data.last_played_date,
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

fn last_year(json: &api::Item) -> Option<u32> {
    match airing(json)? {
        Airing::Ended { date } => date?.get(..4)?.parse().ok(),
        Airing::Continuing => None,
    }
}

/// An episode's main picture is a wide one, so it shows its series' poster
fn poster(json: &api::Item, kind: Kind, server_id: &str) -> Option<Image> {
    let own = json.image_tags.primary.as_ref().filter(|_| kind != Kind::Episode);
    image(server_id, ImageKind::Poster, Some(&json.id), own).or_else(|| {
        image(server_id, ImageKind::Poster, json.series_id.as_ref(), json.series_primary_image_tag.as_ref())
    })
}

fn backdrop(json: &api::Item, kind: Kind, server_id: &str) -> Option<Image> {
    let own = match kind {
        Kind::Episode => image(server_id, ImageKind::Poster, Some(&json.id), json.image_tags.primary.as_ref()),
        _ => image(server_id, ImageKind::Backdrop, Some(&json.id), first_tag(json.backdrop_image_tags.as_ref())),
    };
    let parent = || {
        let tag = first_tag(json.parent_backdrop_image_tags.as_ref());
        image(server_id, ImageKind::Backdrop, json.parent_backdrop_item_id.as_ref(), tag)
    };
    own.or_else(parent)
}

fn logo(json: &api::Item, server_id: &str) -> Option<Image> {
    let parent = || {
        let (owner_id, tag) = (json.parent_logo_item_id.as_ref(), json.parent_logo_image_tag.as_ref());
        image(server_id, ImageKind::Logo, owner_id, tag)
    };
    image(server_id, ImageKind::Logo, Some(&json.id), json.image_tags.logo.as_ref()).or_else(parent)
}

/// None when the server has no such picture
pub fn image(server_id: &str, kind: ImageKind, owner_id: Option<&String>, tag: Option<&String>) -> Option<Image> {
    Some(images::Image { server_id: server_id.into(), owner_id: owner_id?.clone(), kind, tag: tag?.clone() }.into())
}

fn first_tag(tags: Option<&Vec<String>>) -> Option<&String> {
    tags?.first()
}
