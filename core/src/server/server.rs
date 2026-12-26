use super::Address;

/// A server, and every address it can be reached at
#[derive(Debug, Clone, PartialEq, Eq)]
#[cfg_attr(feature = "uniffi", derive(uniffi::Record))]
pub struct Server {
    pub id: String,
    pub name: String,
    pub addresses: Vec<Address>,
}
