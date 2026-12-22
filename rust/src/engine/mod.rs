pub mod version;

pub fn status() -> String {
    format!(
        "Rust native library loaded. Engine: {}. Gameplay is not implemented yet.",
        version::ENGINE_NAME
    )
}
