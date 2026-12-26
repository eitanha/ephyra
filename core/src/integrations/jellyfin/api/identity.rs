use percent_encoding::{NON_ALPHANUMERIC, utf8_percent_encode};
use reqwest::header::HeaderValue;
use secrecy::{ExposeSecret, SecretString};

/// The app and the device that ask. A server lists them on its Devices page
#[derive(Clone)]
pub struct Identity {
    pub app: &'static str,
    pub version: &'static str,
    pub device_id: String,
    pub device_name: String,
}

impl Identity {
    /// Introduces them, and the user if there is a token
    pub(super) fn header(&self, token: Option<&SecretString>) -> HeaderValue {
        let Self { app, version, .. } = self;
        // Jellyfin decodes them, so a name can hold a quote or any letter
        let [id, name] = [&self.device_id, &self.device_name].map(|text| utf8_percent_encode(text, NON_ALPHANUMERIC));

        let mut text = format!(r#"MediaBrowser Client="{app}", Version="{version}", DeviceId="{id}", Device="{name}""#);
        if let Some(token) = token {
            text += &format!(r#", Token="{}""#, utf8_percent_encode(token.expose_secret(), NON_ALPHANUMERIC));
        }
        let mut header = HeaderValue::from_str(&text).expect("everything unusual is encoded");
        header.set_sensitive(true);
        header
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn any_device_name_fits_in_the_header() {
        let (device_id, device_name) = ("ab12".into(), "סלון \"TV\"".into());
        let identity = Identity { app: "Ephyra", version: "1.0", device_id, device_name };

        let header = identity.header(Some(&"secret".into()));

        assert_eq!(
            header.to_str().unwrap(),
            r#"MediaBrowser Client="Ephyra", Version="1.0", DeviceId="ab12", Device="%D7%A1%D7%9C%D7%95%D7%9F%20%22TV%22", Token="secret""#
        );
        assert!(!format!("{header:?}").contains("secret"), "the token must not reach a log");
    }
}
