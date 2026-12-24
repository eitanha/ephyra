//! The core's own threads. Only the edges and commands are given them.

use std::sync::Arc;

use tokio::{
    runtime::{Builder, Handle, Runtime as Tokio},
    task::JoinHandle,
};

use crate::Error;

/// Two workers, so reading a large answer never delays a button press
const WORKERS: usize = 2;

/// For what cannot wait without holding a thread, such as SQLite
const BLOCKING: usize = 2;

/// A share of the core's threads. They stop when the last share is dropped.
///
/// A `Handle` would not keep them: Android can collect the `Client` while a page still uses what it handed out.
#[derive(Clone)]
pub struct Runtime(Arc<Threads>);

impl Runtime {
    pub fn start() -> Result<Self, Error> {
        let tokio = Builder::new_multi_thread()
            .worker_threads(WORKERS)
            .max_blocking_threads(BLOCKING)
            .thread_name("ephyra")
            .enable_all()
            .build()
            .map_err(Error::internal)?;

        Ok(Self(Arc::new(Threads { handle: tokio.handle().clone(), tokio: Some(tokio) })))
    }

    pub fn spawn<T: Send + 'static>(&self, work: impl Future<Output = T> + Send + 'static) -> JoinHandle<T> {
        self.handle().spawn(work)
    }

    /// For what holds its thread while it waits
    pub async fn blocking<T: Send + 'static>(
        &self,
        work: impl FnOnce() -> Result<T, Error> + Send + 'static,
    ) -> Result<T, Error> {
        self.handle().spawn_blocking(work).await.map_err(Error::internal)?
    }

    /// For what the user asked for: it finishes, even if the caller stops waiting
    pub async fn command<T: Send + 'static>(
        &self,
        work: impl Future<Output = Result<T, Error>> + Send + 'static,
    ) -> Result<T, Error> {
        self.spawn(work).await.map_err(Error::internal)?
    }

    pub fn handle(&self) -> &Handle {
        &self.0.handle
    }
}

struct Threads {
    handle: Handle,
    tokio: Option<Tokio>,
}

impl Drop for Threads {
    /// Without waiting: the last share can be dropped on one of these threads, where tokio panics if asked to wait
    fn drop(&mut self) {
        if let Some(tokio) = self.tokio.take() {
            tokio.shutdown_background();
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn the_last_share_can_be_dropped_on_its_own_threads() {
        let runtime = Runtime::start().unwrap();
        let handle = runtime.handle().clone();
        let (dropped, wait) = std::sync::mpsc::channel();

        handle.spawn(async move {
            drop(runtime);
            dropped.send(()).unwrap();
        });

        assert_eq!(wait.recv(), Ok(()));
    }
}
