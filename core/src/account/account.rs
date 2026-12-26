use crate::{image::Image, server::Server};

/// A user who signed in on this device. The same person on two servers has two
#[derive(Debug, Clone, PartialEq, Eq)]
#[cfg_attr(feature = "uniffi", derive(uniffi::Record))]
pub struct Account {
    pub id: String,
    pub name: String,
    pub picture: Option<Image>,
    pub server: Server,
}
