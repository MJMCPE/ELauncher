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

## Implementation order

1. Shared math, camera, and 3D block renderer.
2. Block registry and chunk data model.
3. Chunk meshing, textures, and lighting.
4. Player physics and input.
5. Java 1.8.8 protocol implementation and test harness.
6. Eaglercraft gateway transport and handshake implementation.
7. World, inventory, entities, and multiplayer integration.
8. Compatibility and performance testing on Android ARM64.
