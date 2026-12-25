use std::sync::Arc;

use async_trait::async_trait;
use reqwest::Method;

use super::{
    Call, Exchange,
    items::{CountJson, DetailsJson, ExtraJson, GenresJson, ListJson, SegmentJson, SegmentsJson},
    read,
};
use crate::{
    Error,
    account::Credentials,
    media::{Details, Filter, Intro, Item, ItemId, Kind, Library, Mark, Query, Sort},
};

type Params = Vec<(&'static str, String)>;

/// Without it, a server can be set up to answer with a collection in place of the movies in it
fn apart() -> (&'static str, String) {
    ("collapseBoxSetItems", "false".into())
}

/// One user's library, as the server has it
pub struct ServerLibrary {
    pub exchange: Arc<dyn Exchange>,
    pub credentials: Arc<dyn Credentials>,
}

impl ServerLibrary {
    /// Also says which server answered, since pictures have to know
    async fn send(&self, method: Method, path: &str, params: Params) -> Result<(String, Vec<u8>), Error> {
        let (server, token) = self.credentials.get().await?;
        let call = Call { token: Some(token), params, ..Call::new(method, &server, path) };
        let answer = self.exchange.send(call).await?;
        Ok((server, answer))
    }

    /// Jellyfin keeps trailers apart from the other extras
    async fn extras(&self, id: &ItemId, of: &DetailsJson) -> Result<Vec<ExtraJson>, Error> {
        let trailers = self.extras_in(of.has_trailers(), format!("/Items/{id}/LocalTrailers"));
        let features = self.extras_in(of.has_features(), format!("/Items/{id}/SpecialFeatures"));
        let (trailers, features) = tokio::try_join!(trailers, features)?;
        Ok([trailers, features].concat())
    }

    async fn extras_in(&self, any: bool, path: String) -> Result<Vec<ExtraJson>, Error> {
        if !any {
            return Ok(Vec::new());
        }
        read(&self.send(Method::GET, &path, Vec::new()).await?.1)
    }
}

#[async_trait]
impl Library for ServerLibrary {
    async fn find(&self, query: &Query, limit: u32) -> Result<Vec<Item>, Error> {
        let (path, params) = request(query, limit);
        let (server, answer) = self.send(Method::GET, &path, params).await?;

        let list: ListJson = read(&answer)?;
        Ok(list.on(&server))
    }

    async fn count(&self, filter: &Filter) -> Result<u32, Error> {
        let none = [("limit", "0".into()), ("enableTotalRecordCount", "true".into())];
        let params = items(filter).into_iter().chain(none).collect();
        let count: CountJson = read(&self.send(Method::GET, "/Items", params).await?.1)?;
        Ok(count.total_record_count)
    }

    async fn genres(&self, kind: Kind) -> Result<Vec<String>, Error> {
        let params = vec![
            ("includeItemTypes", kinds(&[kind])),
            ("sortBy", "SortName".into()),
            ("enableTotalRecordCount", "false".into()),
        ];
        let genres: GenresJson = read(&self.send(Method::GET, "/Genres", params).await?.1)?;
        Ok(genres.items.into_iter().map(|genre| genre.name).collect())
    }

    async fn details(&self, id: &ItemId) -> Result<Details, Error> {
        let (server, answer) = self.send(Method::GET, &format!("/Items/{id}"), Vec::new()).await?;
        let details: DetailsJson = read(&answer)?;
        let extras = self.extras(id, &details).await?;
        let unknown = || Error::Server { detail: format!("{id} is of a kind we do not know") };
        details.on(&server, extras).ok_or_else(unknown)
    }

    async fn intro(&self, version: &str) -> Result<Option<Intro>, Error> {
        let params = vec![("includeSegmentTypes", "Intro".into())];
        let answer = self.send(Method::GET, &format!("/MediaSegments/{version}"), params).await?.1;
        let segments: SegmentsJson = read(&answer)?;
        Ok(segments.items.first().and_then(SegmentJson::intro))
    }

    async fn mark(&self, id: &ItemId, mark: Mark) -> Result<(), Error> {
        let (path, on) = match mark {
            Mark::Watched(on) => ("/UserPlayedItems", on),
            Mark::Favorite(on) => ("/UserFavoriteItems", on),
        };
        let method = if on { Method::POST } else { Method::DELETE };

        self.send(method, &format!("{path}/{id}"), Vec::new()).await?;
        Ok(())
    }
}

/// Where a list comes from, and what to say after the `?`
fn request(query: &Query, limit: u32) -> (String, Params) {
    let (path, own) = match query {
        Query::Items(filter) => ("/Items".into(), items(filter)),
        // Without the kinds, Jellyfin 12 also sends whole series and seasons
        Query::ContinueWatching => ("/UserItems/Resume".into(), vec![("includeItemTypes", "Movie,Episode".into())]),
        Query::History => (
            "/Items".into(),
            vec![
                ("recursive", "true".into()),
                ("includeItemTypes", kinds(&[Kind::Movie, Kind::Episode])),
                ("sortBy", "DatePlayed".into()),
                ("sortOrder", "Descending".into()),
                apart(),
            ],
        ),
        Query::NextUp { series } => {
            ("/Shows/NextUp".into(), series.iter().map(|series| ("seriesId", series.to_string())).collect())
        }
        Query::EpisodesAround { series, episode } => (
            format!("/Shows/{series}/Episodes"),
            vec![("adjacentTo", episode.to_string()), ("isMissing", "false".into())],
        ),
        Query::Similar { to } => (format!("/Items/{to}/Similar"), Vec::new()),
    };
    let every = [
        ("limit", limit.to_string()),
        ("fields", "Overview,Genres,ChildCount".into()),
        ("enableImageTypes", "Primary,Backdrop,Logo".into()),
        ("imageTypeLimit", "1".into()),
        ("enableTotalRecordCount", "false".into()),
    ];
    (path, own.into_iter().chain(every).collect())
}

fn items(filter: &Filter) -> Params {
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
