use std::{
    collections::HashMap,
    sync::Mutex,
    time::{Duration, SystemTime},
};

/// Servers leave out the fraction of a second. Rather a moment ahead: what the server wrote down before then stays in the past
const MAX_FRACTION: Duration = Duration::from_secs(1);

/// What time it is on each server. A TV can be hours off when somebody set its clock by hand
#[derive(Default)]
pub struct Clocks(Mutex<HashMap<String, Reading>>);

/// One moment, by both clocks
#[derive(Clone, Copy)]
struct Reading {
    server: SystemTime,
    device: SystemTime,
}

impl Clocks {
    /// The server just answered that it is `server` there, and it is `device` here
    pub fn set(&self, server_id: &str, server: SystemTime, device: SystemTime) {
        self.0.lock().unwrap().insert(server_id.into(), Reading { server: server + MAX_FRACTION, device });
    }

    /// What `device` is there. The same, as long as the server has not said it
    pub fn get(&self, server_id: &str, device: SystemTime) -> SystemTime {
        let Some(reading) = self.0.lock().unwrap().get(server_id).copied() else {
            return device;
        };
        let time = match device.duration_since(reading.device) {
            Ok(later) => reading.server.checked_add(later),
            Err(earlier) => reading.server.checked_sub(earlier.duration()),
        };
        time.unwrap_or(device)
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn at(seconds: u64) -> SystemTime {
        SystemTime::UNIX_EPOCH + Duration::from_secs(seconds)
    }

    #[test]
    fn each_server_has_its_own_time() {
        let clocks = Clocks::default();
        clocks.set("ahead", at(13_600), at(10_000));
        clocks.set("behind", at(6_400), at(10_000));

        assert_eq!(clocks.get("ahead", at(10_060)), at(13_661));
        assert_eq!(clocks.get("ahead", at(9_940)), at(13_541), "somebody set the clock of the device back");
        assert_eq!(clocks.get("behind", at(10_060)), at(6_461));
        assert_eq!(clocks.get("unknown", at(10_060)), at(10_060));
    }
}
