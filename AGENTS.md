# AGENTS.md

Regional Resources is a Fabric mod for Minecraft 1.21.1 (Java 21) that locks configured ores and wild
crops to seeded chunk regions. It answers https://peon.gg/requests/129.

## Commands

```sh
./gradlew spotlessApply                       # format (google-java-format)
./gradlew --no-daemon spotlessCheck build runGameTest   # gate: format, -Xlint:all -Werror compile, JUnit tests, jar, headless game tests
./gradlew runClient                           # the game with the mod loaded (use Xvfb with a repo-local run directory)
scripts/capture.sh                            # recapture docs/screenshots in a fresh world (REGIONAL_SCREENSHOT=1, Xvfb)
```

Release: set `version` in `gradle.properties`, move `## [Unreleased]` notes under a dated `## [x.y.z]`
heading in `CHANGELOG.md`, merge to `main`, then push a signed tag `vX.Y.Z`. `release.yml` checks the tag
against `gradle.properties` and `fabric.mod.json`, builds the jar, publishes the GitHub release with notes
from `CHANGELOG.md`, and uploads to CurseForge when `CURSEFORGE_TOKEN` is set.

## Conventions

- Common code (`src/main`) never imports client classes.
- Region assignment, cluster placement math, nearest-region search and compass bearings live in
  `RegionMath` free of Minecraft types so JUnit covers them. `RegionSearch` wraps the nearest-region
  lookup for the find command and the prospector's compass.
- A resource's `dimension` decides whether it carries weight in a level: `weightedResources` gives
  other dimensions' resources weight 0 but keeps their index, so the Overworld map never shifts.
- Every tunable value lives in `config/regional-resources.json` with a default; the mod works with no
  config file present.
- Command text lives in `assets/regionalresources/lang/en_us.json` with matching fallback strings, so
  clients without the mod still read English.
- Every user-facing change adds a bullet under `## [Unreleased]` in CHANGELOG.md.

## Standards

- `repo-standards`: RS-* requirements for cjber repositories; `audit.py` checks this repo. Settings RS-15
  to RS-18 are managed outside the repo.
- `game-mod`: MOD-* requirements for cjber game mods.
- `minecraft-mod`: Fabric commands, tests, CI and release layout.
