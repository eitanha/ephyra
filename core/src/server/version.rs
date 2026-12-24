use std::{fmt, str::FromStr};

/// A Jellyfin version. Compared as numbers, so 10.9 is older than 10.10
#[derive(Debug, Clone, Copy, PartialEq, Eq, PartialOrd, Ord)]
pub struct Version {
    pub major: u32,
    pub minor: u32,
}

impl Version {
    /// The oldest server the core works with
    pub const OLDEST: Self = Self { major: 10, minor: 10 };
}

impl FromStr for Version {
    type Err = String;

    /// Reads "10.10.7". What comes after the second number makes no difference to the core
    fn from_str(text: &str) -> Result<Self, String> {
        let mut numbers = text.split('.').map(str::parse);

        match (numbers.next(), numbers.next()) {
            (Some(Ok(major)), Some(Ok(minor))) => Ok(Self { major, minor }),
            _ => Err(format!("{text:?} is not a version")),
        }
    }
}

impl fmt::Display for Version {
    fn fmt(&self, f: &mut fmt::Formatter) -> fmt::Result {
        write!(f, "{}.{}", self.major, self.minor)
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn compares_numbers_not_text() {
        let version = |text: &str| text.parse::<Version>().unwrap();

        assert!(version("10.9.11") < Version::OLDEST);
        assert!(version("10.10.0") >= Version::OLDEST);
        assert!(version("12.4.0") > Version::OLDEST);
    }

    #[test]
    fn refuses_what_is_not_a_version() {
        assert!("".parse::<Version>().is_err());
        assert!("10".parse::<Version>().is_err());
        assert!("ten.ten".parse::<Version>().is_err());
    }
}
