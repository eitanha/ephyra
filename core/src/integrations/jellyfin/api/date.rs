//! Dates, all by the clock of the server.

use std::time::SystemTime;

use reqwest::header::{DATE, HeaderMap};
use serde::{Deserialize, Deserializer};
use time::{
    OffsetDateTime,
    format_description::well_known::{Rfc2822, Rfc3339},
};

/// None for one that makes no sense, such as the year 1, which stands for never
pub fn from_json<'de, D: Deserializer<'de>>(json: D) -> Result<Option<SystemTime>, D::Error> {
    let text = Option::<String>::deserialize(json)?;
    let date = text.and_then(|text| OffsetDateTime::parse(&text, &Rfc3339).ok());
    Ok(date.map(SystemTime::from).filter(|date| *date > SystemTime::UNIX_EPOCH))
}

pub fn to_text(date: SystemTime) -> String {
    // It only fails for a year that has more than 4 digits
    OffsetDateTime::from(date).format(&Rfc3339).unwrap_or_default()
}

/// When the server sent an answer, without the fraction of the second
pub fn sent_at(headers: &HeaderMap) -> Option<SystemTime> {
    let text = headers.get(DATE)?.to_str().ok()?;
    Some(OffsetDateTime::parse(text, &Rfc2822).ok()?.into())
}

#[cfg(test)]
mod tests {
    use std::time::Duration;

    use super::*;

    fn at(seconds: u64) -> SystemTime {
        SystemTime::UNIX_EPOCH + Duration::from_secs(seconds)
    }

    #[test]
    fn a_date_without_sense_is_none() {
        let read = |json: &str| from_json(&mut serde_json::Deserializer::from_str(json)).unwrap();
        assert_eq!(read(r#""1970-01-12T13:46:40.5000000Z""#), Some(at(1_000_000) + Duration::from_millis(500)));
        assert_eq!(to_text(at(1_000_000)), "1970-01-12T13:46:40Z");
        assert_eq!(read(r#""0001-01-01T00:00:00.0000000Z""#), None);
        assert_eq!(read(r#""yesterday""#), None);
        assert_eq!(read("null"), None);
    }

    #[test]
    fn an_answer_says_when_it_was_sent() {
        let headers = |date: &str| HeaderMap::from_iter([(DATE, date.parse().unwrap())]);
        assert_eq!(sent_at(&headers("Mon, 12 Jan 1970 13:46:40 GMT")), Some(at(1_000_000)));
        assert_eq!(sent_at(&headers("yesterday")), None);
        assert_eq!(sent_at(&HeaderMap::new()), None);
    }
}
