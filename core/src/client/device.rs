/// Who we are to a server, which lists it on its Devices page
#[derive(Debug, Clone)]
#[cfg_attr(feature = "uniffi", derive(uniffi::Record))]
pub struct Device {
    pub id: String,
    pub name: String,
}
