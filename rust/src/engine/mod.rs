pub mod protocol;
pub mod renderer;
pub mod version;

pub fn status() -> String {
    format!(
        "Rust native library loaded. Engine: {}. Renderer: Rust + OpenGL ES 3.0. Targets: Java 1.8.8 and Eaglercraft 1.8.8 (protocol adapters in development).",
        version::ENGINE_NAME
    )
}
