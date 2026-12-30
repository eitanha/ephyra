//! The core's own threads. Only the edges, commands and what has a time limit are given them.

use std::{sync::Arc, time::Duration};

use tokio::{
    runtime::{Builder, Handle, Runtime as Tokio},
    task::JoinHandle,
    time::timeout,
};
use tokio_util::task::AbortOnDropHandle;

use crate::Error;

/// Two workers, so reading a large answer never delays a button press
const WORKER_THREADS: usize = 2;

/// For what cannot wait without holding a thread, such as SQLite
const BLOCKING_THREADS: usize = 2;

/// For the names of servers. Android can take half a minute to give up on one, and nothing can stop it earlier
const LOOKUP_THREADS: usize = 4;

/// A share of the core's threads. They stop when the last share is dropped.
///
/// A `Handle` would not keep them: Android can collect the `Client` while a page still uses what it handed out.
#[derive(Clone)]
pub struct Runtime(Arc<Threads>);

impl Runtime {
    pub fn start() -> Result<Self, Error> {
        // The HTTP library looks names up on the blocking threads of the runtime that it runs on
        let workers =
            Pool::new(Builder::new_multi_thread().worker_threads(WORKER_THREADS).max_blocking_threads(LOOKUP_THREADS))?;
        // It runs nothing but blocking work, so it needs no worker
        let blocking = Pool::new(Builder::new_current_thread().max_blocking_threads(BLOCKING_THREADS))?;
        Ok(Self(Arc::new(Threads { workers, blocking })))
    }

    pub fn spawn<T: Send + 'static>(&self, work: impl Future<Output = T> + Send + 'static) -> JoinHandle<T> {
        self.handle().spawn(work)
    }

    /// For what holds its thread while it waits
    pub async fn run_blocking<T: Send + 'static>(
        &self,
        work: impl FnOnce() -> Result<T, Error> + Send + 'static,
    ) -> Result<T, Error> {
        self.0.blocking.handle.spawn_blocking(work).await.map_err(Error::internal)?
    }

    /// For what the user asked for: it finishes, even if the caller stops waiting
    pub async fn run_command<T: Send + 'static>(
        &self,
        work: impl Future<Output = Result<T, Error>> + Send + 'static,
    ) -> Result<T, Error> {
        self.spawn(work).await.map_err(Error::internal)?
    }

    /// For what is not worth a long wait. It stops when the time is up, and when the caller stops waiting
    pub async fn run_with_timeout<T: Send + 'static>(
        &self,
        limit: Duration,
        work: impl Future<Output = Result<T, Error>> + Send + 'static,
    ) -> Result<T, Error> {
        // tokio's timers only work on its own threads
        let work = AbortOnDropHandle::new(self.spawn(async move { timeout(limit, work).await }));
        let late = |_| Error::Unreachable { detail: format!("no answer within {limit:?}") };
        work.await.map_err(Error::internal)?.map_err(late)?
    }

    pub fn handle(&self) -> &Handle {
        &self.0.workers.handle
    }
}

/// Apart, so that a name server which does not answer never keeps a page from what is stored
struct Threads {
    workers: Pool,
    blocking: Pool,
}

struct Pool {
    handle: Handle,
    tokio: Option<Tokio>,
}

impl Pool {
    fn new(builder: &mut Builder) -> Result<Self, Error> {
        let tokio = builder.thread_name("ephyra").enable_all().build().map_err(Error::internal)?;
        Ok(Self { handle: tokio.handle().clone(), tokio: Some(tokio) })
    }
}

impl Drop for Pool {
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

    #[test]
    fn stored_data_does_not_wait_for_the_names_of_servers() {
        let runtime = Runtime::start().unwrap();
        let (answer, no_answer) = std::sync::mpsc::channel::<()>();
        let no_answer = Arc::new(std::sync::Mutex::new(no_answer));
        for _ in 0..LOOKUP_THREADS {
            let no_answer = no_answer.clone();
            runtime.handle().spawn_blocking(move || no_answer.lock().unwrap().recv());
        }

        let stored = runtime.handle().block_on(runtime.run_blocking(|| Ok("stored")));

        assert_eq!(stored, Ok("stored"));
        drop(answer);
    }
}
