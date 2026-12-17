Regional Resources groups the world into square regions of chunks and locks each configured ore or wild crop to the regions that roll it. A region might hold only iron, only diamonds or only pumpkins, so a good deposit is worth remembering and a trip to the right region is worth planning. The Nether works the same way for quartz, nether gold and ancient debris.

## Finding regions

Craft a prospector's compass from a compass and four copper ingots. Sneak and use it to pick a resource, use it to read the direction and distance to the nearest region of that resource, and hold it to see the edges of the region you are standing in as amber dust.

Without the item, `/regional_resources info` shows the region for your chunk and its resource, and `/regional_resources find <resource> [radius]` points to the nearest region locked to a resource.

## What spawns

Chunks are grouped into regions of 8 by 8 chunks by default. A seeded weighted roll gives each region one resource or leaves it empty, and the same world seed always gives the same map.

- Ores spawn as veins in regions locked to them, with deepslate variants. Defaults cover iron, copper, coal, gold, diamond, redstone, lapis and emerald, plus nether quartz, nether gold and ancient debris in the Nether.
- Wild pumpkins, melons and sweet berries grow on grass or dirt in regions locked to them.
- Vanilla features listed in a resource's `replace` list are removed so those ores and crops only spawn through their regions.

## Configure

`config/regional-resources.json` is written on first start and the mod works without editing it. It sets the region size, a salt that changes the map, the weight of empty regions, the largest search radius for servers, and each resource's block, dimension, weight, height range, vein size, veins per chunk, replaced vanilla features and biome filter. Any registered block can be a resource, so modded ores can be added. `/regional_resources reload` applies placement changes to newly generated chunks.

## Requirements

Minecraft 1.21.1, Fabric Loader and Fabric API. Install the mod on the server and on every client, because the compass is an item.

## Gallery

- `docs/screenshots/iron-cluster.png`, Iron region: An iron cluster exposed in a cut-away cavern. Every other region nearby has no iron.
- `docs/screenshots/region-border.png`, Region border: The edge of the current region drawn as dust while the compass is held.
- `docs/screenshots/compass-reading.png`, Prospector's compass: A compass tuned to diamond reports the nearest diamond region, its direction and its distance.
- `docs/screenshots/find-pumpkin.png`, Find command: The find command naming the nearest pumpkin region, with a pumpkin patch in view.
- `docs/screenshots/region-info.png`, Info command: The info command reporting a melon region.
- `docs/screenshots/nether-quartz.png`, Nether quartz region: Nether quartz ore exposed in a cut-away cave in the Nether.
- `docs/screenshots/sweet-berry-patch.png`, Sweet berries: A wild sweet berry patch in its locked region in a taiga.
