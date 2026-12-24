# TechnicalCore

A Hytale framework for energy, machines, transport and moving builds: shared engines, so machines from different mods
can work together. Built on [ControlCore](https://github.com/OFA-Tech/ControlCore-HytaleMod) and following its
architecture.

**Status: early development.** Only the base exists: the runtime, the API entry point and the build. There is nothing to
play yet.

- Hytale server **0.8.3** (`>=0.8.0 <0.9.0`), Java 25, Gradle 9.8.1 and
  [`com.azuredoom.hytale-tools`](https://github.com/AzureDoom/Hytale-Gradle-Plugin)
- Needs ControlCore 0.22.2 or newer on the server

## Building

The build takes ControlCore from a sibling checkout at `../ControlCore-HytaleMod` (tag `v0.22.2` or later).

```bash
./gradlew build -Pstrict         # what CI runs: compile, test, architecture rules, warnings as errors
./gradlew runServer              # local dev server with ControlCore and TechnicalCore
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

## Releasing

1. Set `version` in `gradle.properties` and run `./gradlew updatePluginManifest`.
2. Rename `## Unreleased` in `CHANGELOG.md` to `## X.Y.Z - <date>`; it becomes the release notes.
3. First published version only: save one example of every block as a test file. From then on those files must load for ever.
4. Raise ControlCore to 0.26.0 in all four places: `manifest_dependencies` and `controlcore_version` in
   `gradle.properties` (then `./gradlew updatePluginManifest` for `manifest.json`), this file and `CHANGELOG.md`.
   The code already needs it.
5. Push the tag `vX.Y.Z`.

`.github/workflows/release.yml` checks that the tag matches the version, builds with `-Pstrict`,
publishes the jar, sources and javadoc to GitHub Packages, and attaches the mod jar to a GitHub
Release. Versions below 1.0.0 are marked as pre-releases.

## License

MIT, see [LICENSE](LICENSE).
