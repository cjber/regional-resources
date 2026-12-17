<p align="center"><img src="media/icon-400.png" width="128" height="128" alt="Regional Resources icon: the prospector's compass sprite"></p>

# Regional Resources

Regional Resources groups the world into square regions of chunks and locks each configured ore or wild crop to the regions that roll it. A region might hold only iron, only diamonds or only pumpkins, so a good deposit is worth remembering and a trip to the right region is worth planning. The Nether works the same way for quartz, nether gold and ancient debris.

[![CI](https://github.com/cjber/regional-resources/actions/workflows/ci.yml/badge.svg)](https://github.com/cjber/regional-resources/actions/workflows/ci.yml)
[![Latest release](https://img.shields.io/github/v/release/cjber/regional-resources)](https://github.com/cjber/regional-resources/releases)

![An iron cluster exposed in a cut-away cavern](docs/screenshots/iron-cluster.png)

*An iron cluster exposed in a cut-away cavern. Every other region nearby has no iron at all.*

## How to use it

Craft a prospector's compass from a compass and four copper ingots, then:

- Sneak and use it to pick a resource. Each press moves to the next resource configured for the current dimension, and the tooltip shows which one it is tuned to.
- Use it to read the direction and distance to the nearest region of that resource. The answer appears above the hotbar.
- Hold it to see the edges of the region you are standing in, drawn as amber dust.

![The edge of a region drawn as amber dust while holding the compass](docs/screenshots/region-border.png)

*The edge of the current region, drawn as dust while the compass is held.*

![The compass action bar message pointing to the nearest diamond region](docs/screenshots/compass-reading.png)

*A compass tuned to diamond reports the nearest diamond region, its direction and its distance.*

The commands do the same without the item:

- `/regional_resources info` shows the region for your chunk and the resource locked to it. It says so when the resource is restricted to other biomes and does not generate there.
- `/regional_resources find <resource> [radius]` reports the nearest region locked to a resource, with its region coordinates, block position and distance. The radius is in regions and defaults to 32.
- `/regional_resources reload` (operators) reloads `config/regional-resources.json`.

![The find command in chat naming the nearest pumpkin region, with the pumpkin patch in view](docs/screenshots/find-pumpkin.png)

*The find command naming the nearest pumpkin region, with a pumpkin patch in view.*

![The info command in chat reporting a melon region, with the melon patch in view](docs/screenshots/region-info.png)

*The info command reporting a melon region.*

## What spawns

Chunks are grouped into regions of 8 by 8 chunks by default. A seeded weighted roll gives each region one resource, or leaves it empty. The same world seed always produces the same map.

- Ores spawn as veins only in regions locked to them, with deepslate variants where they replace deepslate. Defaults cover iron, copper, coal, gold, diamond, redstone, lapis and emerald in the Overworld.
- Nether ores replace netherrack and basalt in the Nether. Defaults cover nether quartz, nether gold and ancient debris.
- Wild crops grow on grass or dirt in regions locked to them. Defaults cover pumpkins, melons and sweet berries.

![Nether quartz ore exposed in a cut-away cave in the Nether](docs/screenshots/nether-quartz.png)

*A nether quartz region in the Nether.*

![A wild sweet berry patch growing in its locked region in a taiga](docs/screenshots/sweet-berry-patch.png)

*A wild sweet berry patch in its locked region.*

Vanilla placed features listed in a resource's `replace` list are removed, so those ores and crops only spawn through their regions. Anything not listed keeps its vanilla generation.

## Install

You need Minecraft 1.21.1 with [Fabric Loader](https://fabricmc.net/use/) and [Fabric API](https://modrinth.com/mod/fabric-api). Put the jar in the `mods` folder of the game and of the server: the compass is an item, so clients need the mod too. Removing the mod later leaves worlds loadable, but compasses already in inventories are lost.

## Configure

The mod writes `config/regional-resources.json` on first start and works without editing it. Restart after editing. On a server, `/regional_resources reload` applies placement settings to newly generated chunks, while changes to `replace` lists take effect after a restart. Existing chunks keep what they generated. A config written by an earlier version has no Nether resources; copy them from a fresh default file to add them.

- `regionChunks`: region side length in chunks (default 8).
- `salt`: changes the region map without changing the world seed.
- `emptyWeight`: weight of regions with no resource; 0 means every region gets a resource.
- `maxFindRadius`: largest search radius, in regions, that `find` and the compass accept (default 256, at most 512). Lower it on a server to keep searches cheap.
- `resources`: one entry per resource:
  - `id`: unique name used in the region seed and in commands.
  - `type`: `ore` or `crop`.
  - `dimension`: `minecraft:overworld` (default) or `minecraft:the_nether`.
  - `block`: block id to place, for example `minecraft:iron_ore`. Any registered block works, so modded ores can be added here.
  - `deepslateBlock`: optional block id used where an ore replaces deepslate.
  - `weight`: relative chance a region picks this resource.
  - `minY`, `maxY`: ore height range.
  - `clusterSize`: blocks in one vein or crop patch.
  - `clustersPerChunk`: veins or patches per chunk in a locked region.
  - `replace`: vanilla placed feature ids removed from the dimension's biomes.
  - `biomes`: optional biome ids or `#tags`; empty means every biome in the dimension.

Ores replace blocks in the `minecraft:stone_ore_replaceables` and `minecraft:deepslate_ore_replaceables` block tags, and `minecraft:base_stone_nether` in the Nether, so modded stone types can join by tagging themselves. Crops grow on blocks in `minecraft:dirt`. Adding a Nether resource never changes the Overworld region map.

## Build from source

Java 21 and the Gradle wrapper are required.

```sh
./gradlew spotlessCheck build runGameTest   # jar in build/libs, unit tests and game tests
./gradlew runClient                         # the game with the mod loaded
scripts/capture.sh                          # recapture docs/screenshots
```

[Contributing](https://github.com/cjber/.github/blob/main/CONTRIBUTING.md) ·
[Security](https://github.com/cjber/.github/blob/main/SECURITY.md) · [MIT licence](LICENSE)
