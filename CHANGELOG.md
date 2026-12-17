# Changelog

All notable changes to this project are documented here, in [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) form.

## [Unreleased]

### Added

- Prospector's compass, crafted from a compass and four copper ingots: sneak and use it to pick a resource, use it to read the direction and distance to the nearest region of that resource, and hold it to see the edges of the current region as dust. Clients now need the mod too.
- Nether regions: nether quartz, nether gold and ancient debris are default resources locked to Nether regions. Resources have a `dimension` setting, and adding Nether resources does not change the Overworld region map. Existing config files keep their resources and need the Nether entries copied from a fresh default file.
- `maxFindRadius` in the config caps the search radius of `/regional_resources find` and the compass, so servers can keep searches cheap.
- `/regional_resources find` says when a resource does not generate in the current dimension.

### Changed

- The icon is the compass sprite drawn at its native resolution on a flat background.

## [0.2.0] - 2026-12-17

### Added

- `scripts/capture.sh` recaptures the documentation screenshots in a fresh world with a client-side screenshot mode.
- `/regional_resources find <resource> [radius]` reports the nearest region locked to a configured resource, with its region, block position and distance.
- Wild sweet berries are a default crop resource, and vanilla sweet berry patches are removed so they only grow in locked regions.

### Changed

- `/regional_resources info` says when a locked resource is restricted to other biomes and does not generate in the current chunk.
- Command replies are localised with English fallbacks, so clients without the mod still read them.

## [0.1.0] - 2026-12-15

### Added

- Regional ore and wild crop spawning for Minecraft 1.21.1: chunks are grouped into seeded regions, each locked to one weighted resource or left empty.
- Ores generate as chunk-local veins with optional deepslate variants; wild crops generate as surface patches on dirt and grass.
- `config/regional-resources.json` configures region size, salt, empty weight, resource blocks, y range, cluster size, clusters per chunk, weights, biome filters and replaced vanilla placed features. Defaults cover vanilla ores, pumpkins and melons.
- `/regional_resources info` shows the current chunk's region and locked resource; `/regional_resources reload` reloads the config.
