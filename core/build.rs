//! Builds the core again when a migration is added. Cargo does not see a new file in a folder that is built in.

fn main() {
    println!("cargo::rerun-if-changed=migrations");
}
