# Architecture

> **First beta: no feature has been tried in the game.** What is described here is built and covered
> by automated tests only.

Goal: your features never import Hytale or another mod. Everything external is reached through an
interface (a *port*) in `domain`, implemented by a *translation module* in
`infrastructure/platforms/<system>/`. A Hytale update means fixing `platforms/hytale/`; a change in
another mod means fixing `platforms/<thatmod>/`. Features, the API and their tests stay untouched.

## Layers

```
api             what other mods call       interfaces, implemented directly by application classes
application     our features               commands, handlers, modules, tasks; the runtime
domain          our vocabulary             models, Result/Error, events, ports
infrastructure  implementations of ports
  ├── system          JDK
  ├── persistence     storage
  └── platforms/
      ├── hytale/     Hytale (required host)
      └── <mod>/      another mod (optional)
```

| Package | May depend on |
|---|---|
| `domain` | JDK only |
| `api` | `domain`, ControlCore's `api` and `domain` |
| `application` | `domain`, `api`, ControlCore's `api` and `domain`, ScienceCore's `domain.science`, AutoService annotations |
| `infrastructure.system`, `.persistence` | `domain`, Gson |
| `infrastructure.platforms.hytale` | everything, `com.hypixel..` |
| `infrastructure.platforms.<mod>` | everything, `com.hypixel..`, that mod's packages |
| `Main` | `JavaPlugin`, `ModRuntime`, `HytalePlatform` |

## Package map

```
net/ofatech/technicalcore/
├── Main.java                     plugin entry point (manifest "Main"), delegates to ModRuntime
├── api/                          TechnicalCoreApi, BlocksApi, AddonList, events
├── domain/
│   ├── machine/                  machines, generators, batteries, recipes, upgrades, diggers, saved formats
│   ├── energy/                   power lines of electricity, heat and addon kinds
│   ├── rotation/                 shafts, gears, engines, converters
│   ├── pipe/, liquid/            pipes, filters, tanks, buckets
│   ├── rule/                     what an addon's own code may answer (MachineRule and the others)
│   ├── signal/, structure/       signals of switches; shapes of many-block machines
│   ├── line/, save/, event/      block positions and lines, saved data, events
│   ├── result/, guard/, model/   Result and Error, checks, player types
│   └── ports/                    everything external: platform, game, command, event, mods, capability, system
├── application/
│   ├── machine/                  PlacedBlocks (our loaded blocks of one world), MachineActions, OwnBlocks
│   ├── addon/                    what other mods added, and pipe permission rules
│   ├── medicine/                 drinking the radiation medicine
│   ├── player/                   leaving players
│   ├── component/, runtime/      components, injection, lifecycle
│   └── event/, persistence/      event bus, player data flush
└── infrastructure/
    ├── system/                   SystemClock
    ├── persistence/              JsonPlayerDataStore
    └── platforms/hytale/         HytalePlatform + block/ command/ event/ log/ mapping/ medicine/ mods/ player/ world/
```

Tests mirror this under `src/test/java/...`, plus `architecture/` (ArchUnit) and `fakes/` (in-memory
ports and `FakePlatform`). `exampleaddon/` shows an addon that uses only the public API; `testplugin/` is a probe for
checks in the game.

## Changing blocks

Only `platforms/hytale/block/HytaleBlockChanger` places or breaks blocks, through ControlCore's `blockChanges()`, so
claims and other mods are asked. `ShaftVisuals` only changes how our own shafts look. A test holds this.

## Rules

Checked by `src/test/java/.../architecture/ArchitectureTest.java` on every `./gradlew build`. One
source set holds all code, so these tests are the only thing that stops a stray import. Keep them
green and run CI on every pull request.

1. `domain` depends on nothing but the JDK.
2. `api` depends only on `domain` and ControlCore's `api` and `domain`.
3. `application` depends only on `domain`, `api`, ControlCore's `api` and `domain`, and ScienceCore's `domain.science` (units, constants and formulas).
4. `infrastructure.system` and `.persistence` depend only on `domain` (and Gson).
5. `com.hypixel..` is used only in `infrastructure.platforms..` and `Main`.
6. A mod's packages are used only in its own `infrastructure.platforms.<mod>` folder.
7. Nothing outside `platforms` depends on `platforms`, except `Main`.
8. `ModPlatform` descriptors use only the JDK and our classes, so they load even when the mod is
   absent. Foreign code is reached through a bridge class after the presence check; linkage errors
   are caught and logged and only that integration stays off.
9. `Main` only extends `JavaPlugin` and delegates to `ModRuntime`.
10. Every concrete `ModCommand`, `ModEventHandler`, `FeatureModule`, `ModTask` and `ModPlatform` has
    `@AutoService(<interface>)` and exactly one public constructor. Without the annotation a class
    would silently never register.
11. Expected failures are returned as `Result`, never thrown. Errors carry a stable code such as
    `Machine.NotFound`.
12. Classes are `final` (or records/enums/interfaces); no mutable static state. The single exception
    is the `TechnicalCoreApiProvider` holder, which uses a `final AtomicReference`.

The Gradle build also fails when the jar holds a class outside our package or lacks the LICENSE.

**Allowed exception.** Code that must run every tick on the world thread (ECS systems, packet
handlers) may live in `platforms/hytale/` and call our services. List each one here:

- `block/BlockSystems`: loads, saves, ticks and removes our blocks through `PlacedBlocks`.
- `block/GuardSystems`: refuses breaking a private block and using a private switch, and learns who places one.
- `block/WorldBlocks`: hands the breaker's and placer's block changes to their world, after the tick.

## Lifecycle

```
Main(init)  → new ModRuntime(new HytalePlatform(this), classLoader)
setup()     → platform binds ports; event bus created
              → every ModCommand registered, every ModEventHandler subscribed
              → every enabled FeatureModule.setup(ctx)
              → Hytale events connected; TechnicalCoreApi published
start()     → each ModPlatform whose mod is loaded binds its capabilities (isolated)
              → FeatureModule.start(ctx)
              → every ModTask scheduled
shutdown()  → API withdrawn, tasks cancelled (runOnShutdown tasks run once), modules shut down,
              mod platforms released, subscriptions closed
```

If any component cannot be built, `setup()` logs every failure with its dependency path and fails,
so Hytale marks the plugin as failed instead of running half-configured.

## Discovery and injection

- `@AutoService` (Google AutoService) writes `META-INF/services/<interface>` at compile time.
- `ComponentIndex` reads those files and loads the listed classes without instantiating them. It
  ignores entries from other mods sharing the class path, by checking that the class was defined by
  our class loader. It reads the files itself rather than using `ServiceLoader`, because
  `ServiceLoader` insists on a public no-arg constructor.
- `Injector` builds classes through their single public constructor:
  - ports bound by the platform are returned as is;
  - an interface with exactly one `@AutoService` provider resolves to that provider (that is how
    `TechnicalCoreApi` resolves to `TechnicalCoreApiService`);
  - our concrete classes are created once (singletons).
- `ModRuntimeTest` builds every discovered component against fake ports, so a missing dependency
  fails `./gradlew build`, not the server.

## Errors

`Result<T>` is either `Success(value)` or `Failure(Error)`. `Error(code, description, type)` uses
`ErrorType` (`VALIDATION`, `NOT_FOUND`, `CONFLICT`, `FORBIDDEN`, `UNAVAILABLE`, `FAILURE`). The Hytale
command bridge turns a failure into a red chat message with the description. Exceptions are for
programmer errors (`Guard`, `DomainException`).

## Data folder in development

`runServer` links `run/mods/<Group>_<Name>`, which is also the plugin's data folder, to
`src/main/resources`. Runtime files (`players.json`) therefore appear there while
developing. They are git-ignored and excluded from the jar (`build.gradle.kts`).
