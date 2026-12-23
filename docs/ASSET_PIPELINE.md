# ELauncher asset pipeline

## Target version

ELauncher targets Minecraft Java Edition 1.8.8 (protocol 47). Asset names, block models, item models, GUI layouts, and block-state mappings must be selected from the 1.8.8 dataset. Do not silently mix files from newer versions.

## Reference dataset

The PrismarineJS minecraft-assets repository includes a dedicated `data/1.8.8/` directory:

- Repository: https://github.com/PrismarineJS/minecraft-assets
- 1.8.8 dataset: https://github.com/PrismarineJS/minecraft-assets/tree/master/data/1.8.8
- Texture names and block mappings: `blocks_textures.json`, `items_textures.json`, and `texture_content.json`
- Block models and states: `blocks_models.json`, `blocks_states.json`, and the `blocks/` directory
- GUI, font, entity, environment, and other resources are grouped in their matching directories.

This repository is a useful versioned reference and metadata source. It is not a substitute for checking asset licensing or obtaining Mojang-owned artwork through a legitimate copy of the game.

## Uploaded client archive inspection

The uploaded `client.jar (1).zip` contains a large Minecraft asset tree, including:

- `assets/minecraft/textures/blocks/`
- `assets/minecraft/textures/items/`
- `assets/minecraft/textures/gui/title/minecraft.png`
- `assets/minecraft/textures/gui/title/background/panorama_0.png` through `panorama_5.png`

However, this archive also contains newer content such as `textures/items/fish_cod_raw.png`. It must not be assumed to be the exact 1.8.8 client archive. Do not use it as the canonical 1.8.8 asset source until its exact game version is verified. The uploaded server JAR is not a client texture source.

## Runtime asset layout

The Android app should keep user-provided game assets in private app storage, separate from the APK and native engine:

```text
files/
  assets/
    1.8.8/
      textures/
      models/
      gui/
      sounds/
      manifest.json
```

Asset packages should be versioned independently from the APK and engine ZIP. The launcher should validate the expected version and required files, extract safely into a temporary directory, and only then replace the active asset directory. Reject path traversal, oversized archives, and incomplete packages.

## Rendering milestones

1. Load the six 1.8.8 title panorama faces and display the rotating/blurring main-menu background.
2. Load the 1.8.8 title logo and GUI widgets.
3. Decode block textures and build a texture atlas with a stable block-ID-to-texture mapping.
4. Parse 1.8.8 block models and face UVs.
5. Replace the procedural preview atlas in the Rust renderer with uploaded texture data.
6. Add mipmaps, alpha cutout/transparency handling, biome tinting, and resource-pack overrides.

## Important current limitation

The Rust renderer has a four-tile placeholder atlas for fallback, and can load an imported 1.8.8 RGBA atlas from app-private storage. The importer accepts the exact 64×16 RGBA format documented below; it does not yet decode PNGs or parse complete resource packs. The 16×256×16 chunk storage, a deterministic development terrain generator, and exposed-face mesh generation are implemented. This is not vanilla terrain generation and is not playable singleplayer yet.


## First native atlas upload interface

The Rust renderer accepts a 64x16 RGBA atlas through JNI. Android looks for `files/assets/1.8.8/terrain-atlas.rgba`. The file must contain exactly 4,096 bytes: four 16x16 RGBA tiles arranged horizontally in this order: grass top, dirt, grass side, stone. Pixels are row-major RGBA bytes, with no PNG header or padding. If the file is absent or invalid, the renderer keeps its development placeholder. The launcher has an Import 1.8.8 Texture Atlas button that opens Android's document picker and copies a validated atlas into app-private storage. The upload runs on the OpenGL renderer thread after context initialization. PNG-to-atlas conversion and full resource-pack parsing remain future work.
