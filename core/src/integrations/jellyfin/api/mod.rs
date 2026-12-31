//! A small SDK for the Jellyfin API: the requests we use, and what a server answers. It knows nothing about Ephyra.
//!
//! A function makes a [`Request`], such as `items::details(id)`. A [`Client`] sends it to an address.

mod client;
mod date;
pub mod display_preferences;
mod error;
mod identity;
pub mod items;
pub mod links;
pub mod playback;
pub mod quick_connect;
mod request;
mod sources;
mod ticks;
mod tls;
pub mod users;

pub use client::{Client, RawAnswer};
pub use display_preferences::DisplayPreferences;
pub use error::Error;
pub use identity::Identity;
pub use items::{Chapter, Extra, Item, ItemDetails, Items, Person, Segment};
pub use playback::{PlayMethod, PlaybackInfo};
pub use request::{Params, RawRequest, Request};
pub use sources::{MediaAttachment, MediaSource, MediaStream, Trickplay, TrickplayInfo};
pub use ticks::Ticks;
pub use users::User;
