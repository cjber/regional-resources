# Changelog

All notable changes to this project are documented here, in [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) form.

## [Unreleased]

## [0.1.0] - 2026-12-15

### Added

- Regional ore and wild crop spawning for Minecraft 1.21.1: chunks are grouped into seeded regions, each locked to one weighted resource or left empty.
- Ores generate as chunk-local veins with optional deepslate variants; wild crops generate as surface patches on dirt and grass.
- `config/regional-resources.json` configures region size, salt, empty weight, resource blocks, y range, cluster size, clusters per chunk, weights, biome filters and replaced vanilla placed features. Defaults cover vanilla ores, pumpkins and melons.
- `/regional_resources info` shows the current chunk's region and locked resource; `/regional_resources reload` reloads the config.
