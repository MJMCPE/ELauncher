# ELauncher engine architecture

## Goal

Build one shared, mostly-Rust Minecraft 1.8.8-compatible game engine with two
separate connection targets:

1. Standard Minecraft Java Edition 1.8.8 servers (protocol 47 over TCP).
2. Eaglercraft 1.8.8-compatible gateways (gateway transport and handshake
   handled by a separate adapter).

The target is approximately 80% Rust. Kotlin remains responsible for Android
activity lifecycle, permissions, input/surface integration, and launcher UI.

## Shared Rust systems

- Rendering, camera, and graphics resources
- Blocks, items, and registries
- Chunk storage, meshing, and world data
- Player movement, collision, and entity simulation
- Inventory and gameplay state
- Shared packet/game-state models where compatible
- Save data and resource management

## Rendering and shader architecture

The Android renderer currently creates its own GLES 3.0 shader program to draw
a development preview. This is built-in renderer code, not shader-pack support.

External shader packs need a separate, versioned interface. The planned work is:

1. Define the supported shader-pack format and versioned manifest.
2. Add pack discovery, import, validation, enable/disable, and fallback handling.
3. Build the world render pipeline required by packs: terrain passes, depth and
   color targets, lighting inputs, uniforms, and post-processing hooks.
4. Compile and validate pack shaders for the selected graphics backend.
5. Add per-pack options, reload support, and clear error reporting.
6. Test on multiple Android GPU families and provide a safe no-pack fallback.

The first backend is OpenGL ES 3.0. Shader syntax and supported features must be
documented for that backend. Do not claim compatibility with OptiFine,
Iris, GLSL shader packs, or another engine's shader format until each feature
has been implemented and tested. Vulkan can be evaluated after the GLES path.

## Separate connection adapters

The two targets must not be treated as identical just because both target
Minecraft 1.8.8 concepts and protocol 47.

The Java adapter will implement the standard Java TCP connection lifecycle,
packet framing, handshake, status, login, encryption/compression where
required, and play-state packets.

The Eaglercraft adapter will implement the specific gateway transport and
Eaglercraft handshake/authentication behavior. Its exact requirements must be
verified against legitimate protocol documentation and compatible test
servers. It must not silently route through the Java TCP adapter.

## Current status

The protocol module currently defines adapter interfaces and target metadata
only. It does not connect to servers, encode packets, authenticate users, or
provide multiplayer compatibility.

The renderer currently draws a native 3D development preview. It does not
render Minecraft terrain, load resource packs, or load external shader packs.

## Implementation order

1. Shared math, camera, and 3D block renderer.
2. Block registry and chunk data model.
3. Chunk meshing, textures, and lighting.
4. Render targets, lighting passes, and shader-pack interface.
5. Player physics and input.
6. Java 1.8.8 protocol implementation and test harness.
7. Eaglercraft gateway transport and handshake implementation.
8. World, inventory, entities, and multiplayer integration.
9. Android ARM64 compatibility, shader validation, and performance testing.
