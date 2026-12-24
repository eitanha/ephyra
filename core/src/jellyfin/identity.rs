use std::collections::HashMap;

use percent_encoding::{NON_ALPHANUMERIC, utf8_percent_encode};
use reqwest::header::{AUTHORIZATION, HeaderValue};
use secrecy::{ExposeSecret, SecretString};

/// Who we are to a server, which lists it on its Devices page
#[derive(Debug, Clone)]
#[cfg_attr(feature = "uniffi", derive(uniffi::Record), uniffi(name = "Device"))]
pub struct Device {
    pub id: String,
    pub name: String,
}

/// Introduces this app and device, and the user if there is one
#[derive(Clone)]
pub struct Identity {
    device: String,
    introduction: String,
}

impl Identity {
    pub fn new(device: &Device) -> Self {
        // Jellyfin decodes them, so a name can hold a quote or any letter
        let [id, name] = [&device.id, &device.name].map(|text| utf8_percent_encode(text, NON_ALPHANUMERIC));
        let version = env!("CARGO_PKG_VERSION");
        let introduction =
            format!(r#"MediaBrowser Client="Ephyra", Version="{version}", DeviceId="{id}", Device="{name}""#);
        Self { device: device.id.clone(), introduction }
    }

    /// This device's id, which the server gives to what it converts for us
    pub fn device(&self) -> &str {
        &self.device
    }

    pub fn header(&self, token: Option<&str>) -> HeaderValue {
        let text = match token {
            Some(token) => {
                format!(r#"{}, Token="{}""#, self.introduction, utf8_percent_encode(token, NON_ALPHANUMERIC))
            }
            None => self.introduction.clone(),
        };
        let mut header = HeaderValue::from_str(&text).expect("everything unusual is encoded");
        header.set_sensitive(true);
        header
    }

    /// For what the platform asks the server for by itself. They hold the token, so they must never reach a log
    pub fn headers(&self, token: &SecretString) -> HashMap<String, String> {
        let header = self.header(Some(token.expose_secret()));
        let text = header.to_str().unwrap_or_default();
        HashMap::from([(AUTHORIZATION.to_string(), text.into())])
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn any_device_name_fits_in_the_header() {
        let identity = Identity::new(&Device { id: "ab12".into(), name: "סלון \"TV\"".into() });

        let header = identity.header(Some("secret"));

        let text = header.to_str().unwrap();
        assert!(
            text.contains(r#"DeviceId="ab12", Device="%D7%A1%D7%9C%D7%95%D7%9F%20%22TV%22", Token="secret""#),
            "{text}"
        );
        assert!(!format!("{header:?}").contains("secret"), "the token must not reach a log");
    }
}
