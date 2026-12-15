# AGENTS.md

Regional Resources is a Fabric mod for Minecraft 1.21.1 (Java 21) that locks configured ores and wild
crops to seeded chunk regions. It answers https://peon.gg/requests/129.

## Commands

```sh
./gradlew spotlessApply   # format (google-java-format)
./gradlew spotlessCheck build -x runGameTest   # the gate: format, compile with -Xlint:all -Werror, JUnit tests, jar in build/libs
./gradlew runGameTest     # headless server game tests covering regional ore and crop generation
./gradlew runClient       # the game with the mod loaded
```

## Conventions

- Common code (`src/main`) never imports client classes.
- Region assignment and cluster placement math stay free of Minecraft types where possible, so JUnit
  covers them without a game.
- Every tunable value lives in `config/regional-resources.json` with a default; the mod works with no
  config file present.
- Every user-facing change adds a bullet under `## [Unreleased]` in CHANGELOG.md.

## Release

Set `version` in `gradle.properties`, move the `## [Unreleased]` notes under a dated `## [x.y.z]`
heading in CHANGELOG.md, merge, then push a signed tag: `git tag -s vx.y.z -m vx.y.z && git push origin vx.y.z`.
`release.yml` builds the jar and publishes to GitHub and CurseForge with `mc-publish` using the
`CURSEFORGE_TOKEN` secret and the project id at the TODO in the workflow.

## Standards

- `repo-standards`: the RS-* requirements every cjber repo meets; its `audit.py` checks this repo.
