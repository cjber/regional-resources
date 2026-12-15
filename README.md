<p align="center"><img src="media/icon-400.png" width="128" height="128" alt="Regional Resources icon"></p>

# Regional Resources

A Fabric mod for Minecraft 1.21.1 that locks ores and wild crops to seeded regions of chunks, so each
region is known for one resource and larger clusters of it. For players who want resource generation
to make the map worth learning instead of scattering every ore evenly.

[![CI](https://github.com/cjber/regional-resources/actions/workflows/ci.yml/badge.svg)](https://github.com/cjber/regional-resources/actions/workflows/ci.yml)

![The regional resources info command in chat showing the current chunk's region and resource](docs/screenshots/region-info.png)

## How it works

Chunks are grouped into square regions (8 by 8 chunks by default). A seeded weighted roll gives each
region one resource, or leaves it empty. The same world seed always produces the same region map.

| Resource type | What spawns |
|---|---|
| **Ores** | One ore type per locked region as chunk-local veins, with optional deepslate variants. Defaults cover iron, copper, coal, gold, diamond, redstone, lapis and emerald. |
| **Wild crops** | One crop type per locked region as surface patches on grass or dirt. Defaults cover pumpkins and melons. |

Vanilla placed features listed in a resource's `replace` list are removed from the Overworld so those
ores and crops only spawn through their locked regions.

## Configure

The mod writes `config/regional-resources.json` on first start and works without editing it. Restart
the game or server after editing; on a server, `/regional_resources reload` reloads placement settings
for newly generated chunks, while changes to `replace` lists take effect after a restart.

| Field | Meaning |
|---|---|
| `regionChunks` | Region side length in chunks (default 8). |
| `salt` | Changes the region map without changing the world seed. |
| `emptyWeight` | Weight of regions with no resource; 0 means every region gets a resource. |
| `resources[].id` | Unique name used in the region seed. |
| `resources[].type` | `ore` or `crop`. |
| `resources[].block` | Block id to place, for example `minecraft:iron_ore` or `minecraft:pumpkin`. |
| `resources[].deepslateBlock` | Optional block id used when an ore replaces deepslate. |
| `resources[].weight` | Relative chance a region picks this resource. |
| `resources[].minY`, `maxY` | Ore height range. |
| `resources[].clusterSize` | Blocks in one vein or crop patch. |
| `resources[].clustersPerChunk` | Veins or patches per chunk in a locked region. |
| `resources[].replace` | Vanilla placed feature ids removed from Overworld biomes. |
| `resources[].biomes` | Optional biome ids or `#tags`; empty means all Overworld biomes. |

## Commands

- `/regional_resources info` shows the current chunk's region and locked resource.
- `/regional_resources reload` (operators) reloads `config/regional-resources.json`.

## Install

Needs Minecraft 1.21.1 with [Fabric Loader](https://fabricmc.net/use/) and [Fabric API](https://modrinth.com/mod/fabric-api).
Put the jar in your `mods` folder.

## Build from source

```sh
./gradlew spotlessCheck build -x runGameTest   # jar in build/libs
./gradlew runGameTest                          # headless Fabric game tests
```

[Contributing](https://github.com/cjber/.github/blob/main/CONTRIBUTING.md) ·
[Security](https://github.com/cjber/.github/blob/main/SECURITY.md) · [MIT licence](LICENSE)
