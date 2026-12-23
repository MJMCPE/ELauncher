# ELauncher — Minecraft Java 1.8.8 Rust Edition

ELauncher is an experimental native Android launcher and Rust game-client project targeting Java Edition 1.8.8 (protocol 47).

## Current status

- Android launcher UI and independently downloadable ARM64 Rust engine.
- Minecraft-style main menu with Singleplayer and Multiplayer entry points.
- Rust + OpenGL ES 3 renderer preview.
- 16×256×16 chunk-column block storage.
- Deterministic development terrain generator with grass, dirt and stone blocks.
- Exposed-face chunk mesh generation.
- External 64×16 RGBA texture atlas import (grass top, dirt, grass side, stone).
- Java 1.8.8 server status ping over TCP.

**This is not yet a playable Minecraft client.** The current terrain generator is a development test generator, not vanilla world generation. Multiplayer status ping is not a gameplay connection. Original Minecraft assets must be supplied by the user from a legitimate game installation; this repository does not distribute Mojang assets.

## Build

Run the GitHub Actions workflow **Build Eaglercraft Android** with engine version `0.3.2` and release creation enabled. It builds the Android APK and a separate `engine-android-arm64.zip`.

The APK contains the launcher. The Rust shared library is packaged separately in the engine ZIP and installed by the launcher.

## Development roadmap

1. Import the supplied 1.8.8 RGBA atlas; add PNG decoding and automatic atlas generation.
2. Add chunk meshing across chunk boundaries and expand block-face texture mappings.
3. Add first-person camera, touch controls, collision and block interaction.
4. Add world persistence and vanilla-compatible terrain generation.
5. Implement protocol-47 gameplay networking.
