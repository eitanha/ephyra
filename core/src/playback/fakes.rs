//! What the tests of this folder share.

use std::{
    sync::{
        Arc, Mutex,
        atomic::{AtomicBool, AtomicUsize, Ordering},
    },
    time::{Duration, SystemTime},
};

use async_trait::async_trait;
use serde_json::json;
use tokio::{
    sync::watch,
    task::JoinHandle,
    time::{Instant, sleep},
};

use super::{
    CheckedStopSender, Clock, Method, Report, Reports, SavedStop, SavedStops, StopStore, Tracks, WithForgottenStops,
    WithSavedStops, reporter::Reporter,
};
use crate::{
    Error,
    cache::{Cache, MemoryStore},
    library::{Details, Filter, Item, ItemId, Kind, Mark, MarkStore, Query, Source, WithCaching},
    runtime::Runtime,
};

#[derive(Default)]
pub struct MemoryStopStore {
    pub stops: Mutex<Vec<SavedStop>>,
    pub writes: AtomicUsize,
    /// As when the disk is full
    pub fails: AtomicBool,
}

impl MemoryStopStore {
    fn check(&self) -> Result<(), Error> {
        if self.fails.load(Ordering::Relaxed) { Err(Error::Internal { detail: "disk full".into() }) } else { Ok(()) }
    }
}

#[async_trait]
impl StopStore for MemoryStopStore {
    async fn all(&self) -> Result<Vec<SavedStop>, Error> {
        self.check()?;
        Ok(self.stops.lock().unwrap().clone())
    }

    async fn save(&self, stop: &SavedStop) -> Result<(), Error> {
        self.check()?;
        self.writes.fetch_add(1, Ordering::Relaxed);
        let mut stops = self.stops.lock().unwrap();
        stops.retain(|other| other.report.item_id != stop.report.item_id);
        stops.push(stop.clone());
        Ok(())
    }

    async fn delete(&self, stop: &SavedStop) -> Result<(), Error> {
        self.check()?;
        self.stops.lock().unwrap().retain(|other| other != stop);
        Ok(())
    }
}

/// Writes down what it is told, after how many seconds and at which second of the video. Its clock starts at 0
pub struct Server {
    start: Instant,
    heard: Mutex<Vec<(u64, &'static str, u64)>>,
    /// How many stops get no answer
    pub lost_stops: AtomicUsize,
    /// Whether the report of the start gets none
    pub loses_start: AtomicBool,
    /// Whether reports of the progress get none
    pub loses_progress: AtomicBool,
    /// How long the TV slept, while nothing in the app moved
    pub slept: Mutex<Duration>,
    /// What it says when somebody asks for an item in a list, or for its page
    pub listed: Mutex<Result<Option<Item>, Error>>,
    pub page: Mutex<Result<Item, Error>>,
}

impl Server {
    fn hear(&self, what: &'static str, position: Duration) {
        self.heard.lock().unwrap().push((self.start.elapsed().as_secs(), what, position.as_secs()));
    }

    pub fn heard(&self) -> Vec<(u64, &'static str, u64)> {
        self.heard.lock().unwrap().clone()
    }

    /// Without when
    pub fn heard_in_order(&self) -> Vec<(&'static str, u64)> {
        self.heard().into_iter().map(|(_, what, position)| (what, position)).collect()
    }
}

#[async_trait]
impl Reports for Server {
    async fn start(&self, report: &Report) -> Result<(), Error> {
        self.hear("start", report.position);
        if self.loses_start.load(Ordering::Relaxed) { Err(unreachable()) } else { Ok(()) }
    }

    async fn progress(&self, report: &Report) -> Result<(), Error> {
        self.hear("progress", report.position);
        sleep(Duration::from_secs(2)).await; // A slow server
        if self.loses_progress.load(Ordering::Relaxed) { Err(unreachable()) } else { Ok(()) }
    }

    async fn stop(&self, report: &Report) -> Result<(), Error> {
        self.hear("stop", report.position);
        let lost = self.lost_stops.load(Ordering::Relaxed);
        self.lost_stops.store(lost.saturating_sub(1), Ordering::Relaxed);
        if lost > 0 { Err(unreachable()) } else { Ok(()) }
    }
}

#[async_trait]
impl Clock for Server {
    async fn now(&self) -> SystemTime {
        SystemTime::UNIX_EPOCH + self.start.elapsed() + *self.slept.lock().unwrap()
    }
}

#[async_trait]
impl Source for Server {
    async fn items(&self, _: &Query, _: u32) -> Result<Vec<Item>, Error> {
        self.hear("question", Duration::ZERO);
        self.listed.lock().unwrap().clone().map(|item| item.into_iter().collect())
    }

    async fn details(&self, _: &ItemId) -> Result<Details, Error> {
        let item = self.page.lock().unwrap().clone()?;
        Ok(serde_json::from_value(json!({
            "item": item, "studios": [], "tags": [], "people": [], "chapters": [], "extras": [], "versions": []
        }))
        .unwrap())
    }

    async fn count(&self, _: &Filter) -> Result<u32, Error> {
        unreachable!()
    }

    async fn genres(&self, _: Kind) -> Result<Vec<String>, Error> {
        unreachable!()
    }
}

#[async_trait]
impl MarkStore for Server {
    async fn save(&self, _: &ItemId, _: Mark) -> Result<(), Error> {
        self.hear("mark", Duration::ZERO);
        sleep(Duration::from_secs(2)).await;
        Ok(())
    }
}

/// A TV and its server
pub struct Tv {
    pub server: Arc<Server>,
    pub store: Arc<MemoryStopStore>,
    pub stops: Arc<SavedStops>,
    /// What its pages use
    pub library: WithSavedStops,
    pub marks: WithForgottenStops,
    /// How often the pages had to ask again
    pub changes: Arc<AtomicUsize>,
}

impl Tv {
    pub fn new() -> Self {
        let server = Arc::new(Server {
            start: Instant::now(),
            heard: Mutex::default(),
            lost_stops: AtomicUsize::new(0),
            loses_start: AtomicBool::new(false),
            loses_progress: AtomicBool::new(false),
            slept: Mutex::default(),
            listed: Mutex::new(Ok(Some(item("m1", 0, Some(0))))),
            page: Mutex::new(Err(Error::NotFound { detail: "gone".into() })),
        });
        let (store, changes) = (Arc::<MemoryStopStore>::default(), Arc::<AtomicUsize>::default());
        let cache = Arc::new(Cache::new(Arc::new(MemoryStore::default())));
        let cached = Arc::new(WithCaching::new(server.clone(), cache.clone()));
        let count = changes.clone();
        let on_change = Arc::new(move || {
            count.fetch_add(1, Ordering::Relaxed);
            cache.invalidate();
        });
        let sender = CheckedStopSender { server: server.clone(), reports: server.clone(), clock: server.clone() };
        let stops = Arc::new(SavedStops::new(store.clone(), Arc::new(sender), on_change));
        let library = WithSavedStops { library: cached, stops: stops.clone(), runtime: Runtime::start().unwrap() };
        let marks = WithForgottenStops { store: server.clone(), stops: stops.clone() };
        Self { server, store, stops, library, marks, changes }
    }

    /// Opens a film at this second. Dropping the first is leaving it
    pub async fn play(&self, item_id: &str, position: u64) -> (watch::Sender<Report>, JoinHandle<Result<(), Error>>) {
        self.play_item(item(item_id, 0, None), position).await
    }

    pub async fn play_item(&self, item: Item, position: u64) -> (watch::Sender<Report>, JoinHandle<Result<(), Error>>) {
        let report = report(&item.id.0, position);
        let reporter = Reporter {
            reports: self.server.clone(),
            stops: self.stops.clone(),
            clock: self.server.clone(),
            saved: self.stops.find(&report.item_id).await,
            item: Item { series_id: Some(ItemId("series".into())), ..item },
        };
        let (playback, latest) = watch::channel(report);
        (playback, tokio::spawn(reporter.run(latest)))
    }

    /// Where it would go on, for each that is saved
    pub fn stored(&self) -> Vec<u64> {
        self.store.stops.lock().unwrap().iter().map(|stop| stop.report.position.as_secs()).collect()
    }
}

/// The film goes on, one second after the other
pub async fn play_for(playback: &watch::Sender<Report>, duration: Duration) {
    for _ in 0..duration.as_secs() {
        sleep(Duration::from_secs(1)).await;
        playback.send_modify(|report| report.position += Duration::from_secs(1));
    }
}

/// Opens a film at 0:05 and leaves it a moment later, at this second. The server is told once it is ready
pub async fn leave(tv: &Tv, position: u64) -> Result<(), Error> {
    let (playback, reporting) = tv.play("m1", 5).await;
    sleep(Duration::from_millis(100)).await;
    leave_at(playback, position);
    reporting.await.unwrap()
}

/// Jumps there, and leaves
pub fn leave_at(playback: watch::Sender<Report>, position: u64) {
    playback.send_modify(|report| report.position = Duration::from_secs(position));
}

pub fn unreachable() -> Error {
    Error::Unreachable { detail: "off".into() }
}

pub fn at(seconds: u64) -> SystemTime {
    SystemTime::UNIX_EPOCH + Duration::from_secs(seconds)
}

/// As the server has it, by its own clock
pub fn item(id: &str, position: u64, last_played: Option<u64>) -> Item {
    let item: Item = serde_json::from_value(json!({
        "id": id, "kind": "Movie", "name": "", "genres": [], "watched": false, "favorite": false,
        "position": Duration::from_secs(position), "last_played": last_played.map(at)
    }))
    .unwrap();
    item
}

pub fn report(item_id: &str, position: u64) -> Report {
    Report {
        item_id: ItemId(item_id.into()),
        version_id: "v1".into(),
        tracks: Tracks::default(),
        stream_id: "s1".into(),
        method: Method::Direct,
        position: Duration::from_secs(position),
        paused: false,
    }
}

/// Of a video that was left at this second, after the server got these
pub fn stop(item_id: &str, position: u64, stopped_at: u64, server_positions: &[u64]) -> SavedStop {
    SavedStop {
        report: report(item_id, position),
        stopped_at: at(stopped_at),
        server_positions: server_positions.iter().copied().map(Duration::from_secs).collect(),
        is_dated: false,
        series_id: Some(ItemId("series".into())),
        season_id: None,
    }
}
