# Minecraft 1.8.8 Rust Edition — engine architecture

## Goal

Build a native Android Minecraft Java Edition 1.8.8 client, with the shared engine primarily written in Rust. Multiplayer targets ordinary Java Edition servers using protocol 47 over TCP. Eaglercraft and WebSocket gateway support are out of scope.

The target is approximately 80% Rust. Kotlin remains responsible for Android activity lifecycle, permissions, input/surface integration, and launcher UI.

## Shared Rust systems

- Rendering, camera, and graphics resources
- Blocks, items, and registries
- Chunk storage, meshing, and world data
- Player movement, collision, and entity simulation
- Inventory and gameplay state
- Java protocol packet and game-state models
- Save data and resource management

## Rendering and shader architecture

The Android renderer currently creates its own GLES 3.0 shader program to draw a development preview. This is built-in renderer code, not shader-pack support. External shader packs require a versioned interface, pack discovery/import, validation, world render passes, lighting inputs, compilation and GPU testing. Do not claim OptiFine/Iris compatibility until implemented and tested.

## Java Edition 1.8.8 multiplayer

- Target version: Minecraft Java Edition 1.8.8
- Protocol number: 47
- Transport: ordinary TCP sockets
- Address format: host or host:port; default port is 25565.
- IPv6 addresses use brackets, for example [::1]:25565.

The Java adapter parses and validates server addresses. The status module now opens a TCP socket with read/write timeouts, sends the protocol-47 status handshake and request, and reads the raw JSON status response. This is server-list status only; it does not log a player in.

Implementation sequence:
1. [Implemented] TCP connection lifecycle and timeout handling for status ping.
2. [Implemented] Minecraft VarInt and packet framing primitives.
3. [Implemented] Protocol-47 handshake and server status response.
4. Login state, encryption/authentication, and compression handling.
5. Play-state packets and keep-alive.
6. World/chunk decoding, player state, and gameplay integration.

## Current status

The native renderer draws a 3D development preview, not Minecraft terrain. Java address parsing, VarInt/framing primitives, and unauthenticated TCP status ping are implemented. Multiplayer is not yet playable: authenticated login, play-state packets, world loading and gameplay remain unimplemented. Resource packs and external shader packs are also not implemented.

## Initial game-state foundation

The Rust engine now defines a small protocol-47-era legacy block ID registry, 16×256×16 chunk-column storage, and a first-person player state with yaw/pitch and basic gravity/horizontal movement integration. These are data/model foundations only: there is not yet a chunk decoder, collision solver, terrain generator, persistence layer, texture loader for authentic 1.8.8 assets, or playable world.

The Android client now routes Play to a Minecraft-style game menu with Singleplayer, Multiplayer, Minecraft Realms (disabled), Options, Renderer Preview, and Quit Game. Singleplayer and Options are clearly marked as in development; the renderer preview is not represented as gameplay.
