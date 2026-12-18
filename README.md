<p align="center"><img src="media/icon-400.png" width="128" height="128" alt="Regional Resources icon"></p>

# Regional Resources

A Fabric mod for Minecraft 26.1.2 that locks ores and wild crops to seeded regions of chunks. Each region is known for one resource, so finding the region you need is worth the trip.

[![CI](https://github.com/cjber/regional-resources/actions/workflows/ci.yml/badge.svg)](https://github.com/cjber/regional-resources/actions/workflows/ci.yml)
[![Latest release](https://img.shields.io/github/v/release/cjber/regional-resources)](https://github.com/cjber/regional-resources/releases)

![Pumpkins across a grassy hillside in a locked pumpkin region, with a river, trees and sky behind](docs/screenshots/pumpkin-region.png)

![A large iron ore cluster exposed in a sunlit cliff face above a grassy rock shelf](docs/screenshots/iron-cluster.png)

![The find command in chat naming the nearest pumpkin region, with the pumpkin patch in view](docs/screenshots/find-pumpkin.png)

![A wild sweet berry patch growing in its locked region in a taiga](docs/screenshots/sweet-berry-patch.png)

![The info command in chat reporting a melon region, with the melon patch in view](docs/screenshots/region-info.png)

`/regional_resources info` shows the region for your chunk and the resource locked to it. `/regional_resources find <resource>` points to the nearest region for a resource.

## Install

You need Minecraft 26.1.2, Java 25, [Fabric Loader](https://fabricmc.net/use/) and [Fabric API](https://modrinth.com/mod/fabric-api). Put the jar in your `mods` folder.

World generation, config and commands run on the server. In singleplayer the mod runs with the integrated server; on a server, only the server needs the mod. The mod adds no blocks or items, so removing it leaves existing worlds loadable.

## How it works

Chunks are grouped into square regions (8 by 8 chunks by default). A seeded weighted roll gives each region one resource, or leaves it empty. The same world seed always produces the same region map.

| Resource type | What spawns |
|---|---|
| **Ores** | One ore type per locked region as chunk-local veins, with optional deepslate variants. Defaults cover iron, copper, coal, gold, diamond, redstone, lapis and emerald. |
| **Wild crops** | One crop type per locked region as surface patches on grass, dirt or farmland. Defaults cover pumpkins, melons and sweet berries. |

Vanilla placed features listed in a resource's `replace` list are removed from the Overworld so those ores and crops only spawn through their locked regions.

When an ore has a biome filter, `resources[].surfaceBiome` (default `true`) checks the biome at the top of each ore column, so a cave biome under other land does not move an ore into it. Set it to `false` to check the 3D biome at the ore block itself.

## Commands

- `/regional_resources info` shows the current chunk's region and locked resource. It notes when the resource is restricted to other biomes and does not generate here.
- `/regional_resources find <resource> [radius]` reports the nearest region locked to a configured resource, with its region coordinates, block position and distance. The radius is in regions and defaults to 32, up to 256.
- `/regional_resources reload` (operators) reloads `config/regional-resources.json`.

## Configure

The mod writes `config/regional-resources.json` on first start and works without editing it. Restart the game or server after editing. On a server, `/regional_resources reload` applies placement settings to newly generated chunks, while changes to `replace` lists take effect after a restart. Existing chunks keep what they generated.

| Field | Meaning |
|---|---|
| `regionChunks` | Region side length in chunks (default 8). |
| `salt` | Changes the region map without changing the world seed. |
| `emptyWeight` | Weight of regions with no resource; 0 means every region gets a resource. |
| `resources[].id` | Unique name used in the region seed and in slash commands. |
| `resources[].type` | `ore` or `crop`. |
| `resources[].block` | Block id to place, for example `minecraft:iron_ore` or `minecraft:pumpkin`. |
| `resources[].deepslateBlock` | Optional block id used when an ore replaces deepslate. |
| `resources[].weight` | Relative chance a region picks this resource. |
| `resources[].minY`, `maxY` | Ore height range. |
| `resources[].clusterSize` | Blocks in one vein or crop patch. |
| `resources[].clustersPerChunk` | Veins or patches per chunk in a locked region. |
| `resources[].replace` | Vanilla placed feature ids removed from Overworld biomes. |
| `resources[].biomes` | Optional biome ids or `#tags`; empty means all Overworld biomes. |
| `resources[].surfaceBiome` | For ores with a biome filter, `true` (default) checks the biome at the top of each ore column; `false` checks the 3D biome at the ore block. |

## Compatibility

Minecraft 26.1.2, Java 25, Fabric Loader and Fabric API. Multiplayer is supported with the config and commands on the server. Config changes affect new chunks only; existing chunks keep their generated resources.

## Build from source

Java 25 and the Gradle wrapper are required.

```sh
./gradlew spotlessCheck build runGameTest   # jar in build/libs, unit tests and game tests
./gradlew runClient                         # the game with the mod loaded
```

[Contributing](https://github.com/cjber/.github/blob/main/CONTRIBUTING.md) ·
[Security](https://github.com/cjber/.github/blob/main/SECURITY.md) · [MIT licence](LICENSE)
