# TechnicalCore

A Hytale framework for energy, machines, transport and moving builds: shared engines, so machines from different mods
can work together. Built on [ControlCore](https://github.com/OFA-Tech/ControlCore-HytaleMod) and following its
architecture.

**Status: in development. Nothing is released, and no feature has been tried in the game.** Built and covered by
automated tests: electric, turning, heat and steam power; item, liquid and gas pipes with filters, and a liquid tank;
machines with sides, upgrades and recipes from other mods; a switch that starts and stops machines; a block breaker
and placer; radiation medicine; and an API for other mods, which also lets them build machines of many blocks. Moving
builds, storage networks and automatic crafting are not built. The [wiki](https://github.com/OFA-Tech/TechnicalCore-HytaleMod/wiki) says more.

- Hytale server **0.8.3** (`>=0.8.0 <0.9.0`), Java 25, Gradle 9.8.1 and
  [`com.azuredoom.hytale-tools`](https://github.com/AzureDoom/Hytale-Gradle-Plugin)
- Needs ControlCore 0.27.0 or newer and ScienceCore 0.2.0 or newer on the server

## Building

The build takes ControlCore and ScienceCore from sibling checkouts at `../ControlCore-HytaleMod` (0.27.0 or later)
and `../ScienceCore-HytaleMod` (0.2.0 or later). Where the folders `../ControlCore-HytaleMod-api-0.27` or
`../ScienceCore-HytaleMod-api-0.2` exist (fixed copies on the owner's PC), they are taken instead. CI checks out the
tags `v0.27.0` and `v0.2.0`, and neither exists yet.

```bash
./gradlew build -Pstrict         # what CI runs: compile, test, architecture rules, warnings as errors
./gradlew runServer              # local dev server with ControlCore, ScienceCore and TechnicalCore
./gradlew setupHytaleDev         # decompiled server sources and assets for your IDE
./gradlew updatePluginManifest   # regenerate src/main/resources/manifest.json from gradle.properties
./gradlew spotlessApply          # format the code
```

First run:

1. `runServer` asks you to sign in to Hytale (device code in the console) to download the server
   assets once; they are cached in `~/.gradle/caches/hytale-assets/`. To use the assets of your
   installed game instead, pass `-PhytaleHomeOverride=<path to Assets.zip>` (on Windows:
   `%APPDATA%\Hytale\install\release\package\game\latest\Assets.zip`).
2. In the server console, run `/auth login browser` so game clients can join. Credentials are saved.
3. Join `localhost` with the game client.

## Layout

```
src/main/java/net/ofatech/technicalcore/
├── Main.java            entry point Hytale loads; only delegates to ModRuntime
├── api/                 what other mods use (interfaces)
├── domain/              models, Result/Error, events and ports (interfaces for everything external)
├── application/         features: commands, event handlers, modules, tasks; the runtime
└── infrastructure/
    ├── system/          JDK implementations (clock)
    ├── persistence/     storage (player data as JSON)
    └── platforms/
        └── hytale/      Hytale ↔ our ports (the only place that knows Hytale)
```

## Documentation

| Document | Contents |
|---|---|
| [docs/architecture.md](docs/architecture.md) | Layers, rules, lifecycle, why |
| [docs/components.md](docs/components.md) | Commands, event handlers, modules, tasks, injection |
| [docs/platforms.md](docs/platforms.md) | Translating new Hytale features; integrating another mod |
| [docs/api.md](docs/api.md) | Using TechnicalCore's API from another mod; publishing |
| [docs/commands.md](docs/commands.md) | Every command and the screen that does the same |
| [docs/in-game-checks.md](docs/in-game-checks.md) | What still has to be checked in the game |

## Releasing

1. Set `version` in `gradle.properties` and run `./gradlew updatePluginManifest`.
2. Rename `## Unreleased` in `CHANGELOG.md` to `## X.Y.Z - <date>`; it becomes the release notes.
3. First published version only: from then on the example saves (`src/test/resources/saves/blocks.json`) must load for
   ever, so they are never written anew.
4. Check that the ControlCore and ScienceCore versions we require are tagged: CI builds against those tags.
5. Push the tag `vX.Y.Z`.

`.github/workflows/release.yml` checks that the tag matches the version, builds with `-Pstrict`,
publishes the jar, sources and javadoc to GitHub Packages, and attaches the mod jar to a GitHub
Release. Versions below 1.0.0 are marked as pre-releases.

## License

MIT, see [LICENSE](LICENSE).
