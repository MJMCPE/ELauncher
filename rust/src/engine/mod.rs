pub mod renderer;
pub mod version;

pub fn status() -> String {
    format!(
        "Rust native library loaded. Engine: {}. Renderer: Rust + OpenGL ES 3.0.",
        version::ENGINE_NAME
    )
}
