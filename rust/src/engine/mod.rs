pub mod block;\npub mod player;\npub mod world;\npub mod protocol;
pub mod renderer;
pub mod version;

pub fn status() -> String {
    format!(
        "Rust native library loaded. Engine: {}. Renderer: Rust + OpenGL ES 3.0. Target: standard Java Edition 1.8.8 (protocol 47 over TCP; multiplayer implementation in development).",
        version::ENGINE_NAME
    )
}
