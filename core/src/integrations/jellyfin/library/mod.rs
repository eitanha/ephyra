mod details;
mod item;
mod version;

use std::sync::Arc;

use async_trait::async_trait;

use super::{
    Requests,
    api::{self, Params, Request},
};
use crate::{
    Error,
    account::Credentials,
    library::{Details, Filter, Intro, Item, ItemId, Kind, Mark, Query, Sort, Source},
};

/// Without it, a server can be set up to answer with a collection in place of the movies in it
fn apart() -> (&'static str, String) {
    ("collapseBoxSetItems", "false".into())
}

/// One user's library, as the server has it
pub struct Library {
    pub requests: Arc<Requests>,
    pub credentials: Arc<dyn Credentials>,
}

impl Library {
    async fn send<T: Send + 'static>(&self, request: Request<T>) -> Result<T, Error> {
        Ok(self.send_to_server(request).await?.1)
    }

    /// Also says which server answered, since pictures have to know
    async fn send_to_server<T: Send + 'static>(&self, request: Request<T>) -> Result<(String, T), Error> {
        let (server, token) = self.credentials.get().await?;
        let answer = self.requests.send(&server, Some(&token), request).await?;
        Ok((server, answer))
    }

    /// Jellyfin keeps trailers apart from the other extras
    async fn extras(&self, id: &ItemId, of: &api::ItemDetails) -> Result<Vec<api::Extra>, Error> {
        let trailers = self.extras_if(of.local_trailer_count, api::items::trailers(&id.0));
        let others = self.extras_if(of.special_feature_count, api::items::special_features(&id.0));
        let (mut extras, others) = tokio::try_join!(trailers, others)?;
        extras.extend(others);
        Ok(extras)
    }

    /// Asks only when there are any
    async fn extras_if(&self, count: Option<i64>, request: Request<Vec<api::Extra>>) -> Result<Vec<api::Extra>, Error> {
        if count.is_none_or(|count| count <= 0) {
            return Ok(Vec::new());
        }
        self.send(request).await
    }
}

#[async_trait]
impl Source for Library {
    async fn find(&self, query: &Query, limit: u32) -> Result<Vec<Item>, Error> {
        let (server, list) = self.send_to_server(list(query, limit)).await?;
        Ok(item::items(list, &server))
    }

    async fn count(&self, filter: &Filter) -> Result<u32, Error> {
        let none = [("limit", "0".into()), ("enableTotalRecordCount", "true".into())];
        let params = matching(filter).into_iter().chain(none).collect();
        Ok(self.send(api::items::count(params)).await?.total_record_count)
    }

    async fn genres(&self, kind: Kind) -> Result<Vec<String>, Error> {
        let params = vec![
            ("includeItemTypes", kinds(&[kind])),
            ("sortBy", "SortName".into()),
            ("enableTotalRecordCount", "false".into()),
        ];
        let genres = self.send(api::items::genres(params)).await?;
        Ok(genres.items.into_iter().map(|genre| genre.name).collect())
    }

    async fn details(&self, id: &ItemId) -> Result<Details, Error> {
        let (server, details) = self.send_to_server(api::items::details(&id.0)).await?;
        let extras = self.extras(id, &details).await?;
        let unknown = || Error::Server { detail: format!("{id} is of a kind we do not know") };
        details::details(details, extras, &server).ok_or_else(unknown)
    }

    async fn intro(&self, version: &str) -> Result<Option<Intro>, Error> {
        let intros = self.send(api::items::intros(version)).await?;
        Ok(intros.items.first().and_then(version::intro))
    }

    async fn mark(&self, id: &ItemId, mark: Mark) -> Result<(), Error> {
        let request = match mark {
            Mark::Watched(on) => api::items::set_played(&id.0, on),
            Mark::Favorite(on) => api::items::set_favorite(&id.0, on),
        };
        self.send(request).await
    }
}

/// Where a list comes from, and what to say after the `?`
fn list(query: &Query, limit: u32) -> Request<api::Items> {
    let every = [
        ("limit", limit.to_string()),
        ("fields", "Overview,Genres,ChildCount".into()),
        ("enableImageTypes", "Primary,Backdrop,Logo".into()),
        ("imageTypeLimit", "1".into()),
        ("enableTotalRecordCount", "false".into()),
    ];
    let with = |own: Params| own.into_iter().chain(every).collect();

    match query {
        Query::Items(filter) => api::items::find(with(matching(filter))),
        // Without the kinds, Jellyfin 12 also sends whole series and seasons
        Query::ContinueWatching => api::items::resume(with(vec![("includeItemTypes", "Movie,Episode".into())])),
        Query::History => api::items::find(with(vec![
            ("recursive", "true".into()),
            ("includeItemTypes", kinds(&[Kind::Movie, Kind::Episode])),
            ("sortBy", "DatePlayed".into()),
            ("sortOrder", "Descending".into()),
            apart(),
        ])),
        Query::NextUp { series } => {
            api::items::next_up(with(series.iter().map(|series| ("seriesId", series.to_string())).collect()))
        }
        Query::EpisodesAround { series, episode } => {
            let around = vec![("adjacentTo", episode.to_string()), ("isMissing", "false".into())];
            api::items::episodes(&series.0, with(around))
        }
        Query::Similar { to } => api::items::similar(&to.0, with(Vec::new())),
    }
}

fn matching(filter: &Filter) -> Params {
    let (by, order) = match filter.sort {
        Sort::Name => ("SortName", "Ascending"),
        Sort::Year => ("ProductionYear,SortName", "Descending,Ascending"),
        Sort::Added => ("DateLastContentAdded,DateCreated", "Descending"),
    };
    let ids = filter.ids.iter().map(ItemId::to_string).collect::<Vec<_>>();

    let mut params = vec![
        ("recursive", "true".into()),
        ("includeItemTypes", kinds(&filter.kinds)),
        ("sortBy", by.into()),
        ("sortOrder", order.into()),
        apart(),
    ];
    let optional = [
        ("ids", (!ids.is_empty()).then(|| ids.join(","))),
        ("parentId", filter.parent.as_ref().map(ItemId::to_string)),
        ("genres", filter.genre.clone()),
        ("isFavorite", filter.favorite.map(|on| on.to_string())),
        ("isPlayed", filter.watched.map(|on| on.to_string())),
        ("searchTerm", filter.search.clone()),
        ("excludeLocationTypes", only_files(&filter.kinds).then(|| "Virtual".into())),
    ];
    params.extend(optional.into_iter().filter_map(|(name, value)| Some((name, value?))));
    params
}

/// A server can list episodes that it only knows about. Seasons are not left out: one without a folder counts as such too,
/// although its episodes have files
fn only_files(kinds: &[Kind]) -> bool {
    kinds.contains(&Kind::Episode) && !kinds.contains(&Kind::Season)
}

/// Always sent, since a server also has kinds that the app has no page for
fn kinds(kinds: &[Kind]) -> String {
    let all = [Kind::Movie, Kind::Series, Kind::Season, Kind::Episode];
    let kinds = if kinds.is_empty() { &all } else { kinds };
    kinds.iter().copied().map(kind_name).collect::<Vec<_>>().join(",")
}

/// As Jellyfin calls it. These are the names that the app reads as this kind
fn kind_name(kind: Kind) -> &'static str {
    match kind {
        Kind::Movie => "Movie",
        Kind::Series => "Series",
        Kind::Season => "Season",
        Kind::Episode => "Episode",
        Kind::Extra => "Video,Trailer,MusicVideo",
    }
}

/// Milliseconds. A time below zero is one the server does not have
fn ms(ticks: Option<i64>) -> Option<u64> {
    let ticks = u64::try_from(ticks?).ok()?;
    Some(ticks / api::TICKS_PER_MS)
}

/// A number that makes no sense, such as a year below zero, is one the server does not have
fn number(json: Option<i64>) -> Option<u32> {
    json?.try_into().ok()
}
