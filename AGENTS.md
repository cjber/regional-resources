# AGENTS.md

Regional Resources is a Fabric mod for Minecraft 1.21.1 (Java 21) that locks configured ores and wild
crops to seeded chunk regions. It answers https://peon.gg/requests/129.

## Commands

```sh
./gradlew spotlessApply                       # format (google-java-format)
./gradlew --no-daemon spotlessCheck build runGameTest   # gate: format, -Xlint:all -Werror compile, JUnit tests, jar, headless game tests
./gradlew runClient                           # the game with the mod loaded (use Xvfb with a repo-local run directory)
```

Release: set `version` in `gradle.properties`, move `## [Unreleased]` notes under a dated `## [x.y.z]`
heading in `CHANGELOG.md`, merge to `main`, then push a signed tag `vX.Y.Z`. `release.yml` checks the tag
against `gradle.properties` and `fabric.mod.json`, builds the jar, publishes the GitHub release with notes
from `CHANGELOG.md`, and uploads to CurseForge when `CURSEFORGE_TOKEN` is set.

## Conventions

- Common code (`src/main`) never imports client classes.
- Region assignment, cluster placement math and nearest-region search live in `RegionMath` free of
  Minecraft types so JUnit covers them.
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

## Waivers

- MOD-11: the existing screenshot is a real in-game capture, but recapture is not scripted yet; a
  `scripts/capture.sh` scene needs client automation that is not in place.
