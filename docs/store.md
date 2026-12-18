Regional Resources locks ores and wild crops to seeded chunks called regions. Each region is known for one resource, so a vein of iron is worth remembering and a trip to a diamond region is worth planning.

## What it does

Regions. Chunks are grouped into square regions of 8 by 8 chunks by default. A seeded weighted roll gives each region one resource or leaves it empty. The same world seed always gives the same map, so you can learn where resources are.

Ores. Each ore spawns as veins only inside regions locked to it, with deepslate variants where it replaces deepslate. Defaults cover iron, copper, coal, gold, diamond, redstone, lapis and emerald. Vanilla ore features listed in the config are removed so they do not ignore the regions. An ore with a biome filter checks the biome at the surface of its column by default, so a cave biome under other land does not move it there; set `surfaceBiome` to `false` to check the biome at the ore block.

Wild crops. Pumpkin, melon and sweet berry patches grow on grass or dirt only inside regions locked to them. The vanilla patches are removed.

Find and inspect. `/regional_resources info` shows the region for your chunk and its resource, and tells you when a resource is restricted to other biomes. `/regional_resources find <resource> [radius]` points to the nearest region locked to a configured resource, with tab completion for resource ids. Operators can run `/regional_resources reload` after editing the config; new chunks use the new settings and existing chunks keep what they generated.

## Configure

The mod writes `config/regional-resources.json` on first start and works without editing it. Restart after editing it. On a server, `/regional_resources reload` reloads placement settings for newly generated chunks, but changes to `replace` lists need a restart.

- `regionChunks`: side length of a region in chunks.
- `salt`: changes the seeded region map without changing the world seed.
- `emptyWeight`: weight of regions with no resource; 0 means every region gets a resource.
- `resources`: each entry has:
  - `id`: unique name, used for the region seed and slash commands.
  - `type`: `ore` or `crop`.
  - `block`: block id to place, such as `minecraft:iron_ore` or `minecraft:pumpkin`.
  - `deepslateBlock`: optional block used when an ore replaces deepslate.
  - `weight`: relative chance the region picks this resource.
  - `minY`, `maxY`: ore height range.
  - `clusterSize`: blocks in one vein or crop patch.
  - `clustersPerChunk`: veins or patches per chunk in a locked region.
  - `replace`: vanilla placed feature ids to remove from Overworld biomes, such as `minecraft:ore_iron_small`. Leave empty to keep vanilla generation for that block.
  - `biomes`: optional list of biome ids or `#tags`; empty means all Overworld biomes.
  - `surfaceBiome`: for an ore with `biomes`, `true` (default) checks the biome at the top of the ore's column; `false` checks the 3D biome at the ore block.

Requires Minecraft 26.1.2, Java 25, Fabric Loader and Fabric API. Works in singleplayer and on servers; world generation and config run on the server. The mod adds no blocks or items, so removing it leaves existing worlds loadable.

## Screenshots

![Pumpkins across a grassy hillside in a locked pumpkin region, with a river, trees and sky behind](screenshots/pumpkin-region.png)

![A large iron ore cluster exposed in a sunlit cliff face above a grassy rock shelf](screenshots/iron-cluster.png)

![The find command in chat naming the nearest pumpkin region, with the pumpkin patch in view](screenshots/find-pumpkin.png)

![A wild sweet berry patch growing in its locked region in a taiga](screenshots/sweet-berry-patch.png)

![The info command in chat reporting a melon region, with the melon patch in view](screenshots/region-info.png)
