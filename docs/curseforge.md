Regional Resources makes ores and wild crops belong to places. It splits the Overworld into square regions of chunks, and each region is locked to one resource: a single ore, a wild crop, or nothing at all. When you find a region rich in iron, its neighbours are something else. Veins and crop patches are larger than vanilla, so a good region is worth remembering and a locked region tells you what to look for.

## What it does

- **Regions.** Chunks are grouped into regions of 8 by 8 chunks by default. A seeded weighted roll picks one resource for each region, so the same world seed always gives the same map. Some regions stay empty.
- **Ores.** Each ore spawns as big veins inside its own regions only. Iron, copper, coal, gold, diamond, redstone, lapis and emerald are included by default with deepslate variants. The vanilla ore features listed in the config are removed so those ores do not ignore the regions.
- **Wild crops.** Pumpkin and melon patches spawn on grass or dirt only inside regions locked to them. Vanilla pumpkin and melon patches are replaced.
- **Inspect and reload.** Run `/regional_resources info` to see the current chunk's region and locked resource. Operators can run `/regional_resources reload` after editing the config; new chunks use the new settings, existing chunks keep what they generated.

## Configure

The mod writes `config/regional-resources.json` on first start. Restart after editing it. On a server, `/regional_resources reload` reloads placement settings for newly generated chunks, but changes to `replace` lists need a restart.

- `regionChunks`: side length of a region in chunks.
- `salt`: changes the seeded region map without changing the world seed.
- `emptyWeight`: weight of regions with no resource; 0 means every region gets a resource.
- `resources`: each entry has:
  - `id`: unique name, used for the region seed.
  - `type`: `ore` or `crop`.
  - `block`: block id to place, such as `minecraft:iron_ore` or `minecraft:pumpkin`.
  - `deepslateBlock`: optional block used when an ore replaces deepslate.
  - `weight`: relative chance the region picks this resource.
  - `minY`, `maxY`: ore height range.
  - `clusterSize`: blocks in one vein or crop patch.
  - `clustersPerChunk`: veins or patches per chunk in a locked region.
  - `replace`: vanilla placed feature ids to remove from overworld biomes, such as `minecraft:ore_iron_small`. Leave empty to keep vanilla generation for that block.
  - `biomes`: optional list of biome ids or `#tags`; empty means all Overworld biomes.

Requires Minecraft 1.21.1, Fabric Loader and Fabric API.

## Screenshots

![The regional resources info command in chat showing the current chunk region and resource](screenshots/region-info.png)
