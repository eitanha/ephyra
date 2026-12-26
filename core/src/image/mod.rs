//! Pictures: which one something has, and where it is. The apps download them.

mod finder;
#[expect(clippy::module_inception, reason = "the picture itself, beside what finds it")]
mod image;
mod previews;

pub use finder::{Finder, SheetFinder};
pub use image::Image;
pub use previews::{Previews, Sheet};
