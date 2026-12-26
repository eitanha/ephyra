//! Turns Jellyfin's items into ours.

use super::{details::airing, ms, number};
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
/// Here and below, `server` is who sent it
pub fn items(list: api::Items, server: &str) -> Vec<Item> {
    let known = list.items.into_iter().filter_map(|json| item(json, server));
    known.filter(|item| item.kind != Kind::Extra).collect()
}

/// None for a kind that the core does not know, so that one such item does not make a whole answer unreadable
pub fn item(json: api::Item, server: &str) -> Option<Item> {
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

/// None when the server has no such picture
pub fn picture(server: &str, kind: ImageKind, of: Option<&String>, tag: Option<&String>) -> Option<Image> {
    Some(images::Image { server: server.into(), of: of?.clone(), kind, tag: tag?.clone() }.into())
}

fn first(tags: Option<&Vec<String>>) -> Option<&String> {
    tags?.first()
}
