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

The Java adapter now parses and validates server addresses. It does not yet open a socket, perform a status ping, complete the login handshake, authenticate a player, or exchange play-state packets. Those are separate milestones.

Implementation sequence:
1. TCP connection lifecycle and timeout handling.
2. Minecraft VarInt and packet framing.
3. Handshake and server status ping/list response.
4. Login state, encryption/authentication, and compression handling.
5. Play-state packets and keep-alive.
6. World/chunk decoding, player state, and gameplay integration.

## Current status

The native renderer draws a 3D development preview, not Minecraft terrain. Java server address parsing is implemented with unit tests. Multiplayer is not yet playable: TCP connection, packet encoding, login, world loading and gameplay remain unimplemented. Resource packs and external shader packs are also not implemented.
