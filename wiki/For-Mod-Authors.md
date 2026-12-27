# For mod authors

TechnicalCore is **not published yet**, so build it from source. The full reference is
[docs/api.md](https://github.com/OFA-Tech/TechnicalCore-HytaleMod/blob/feat/technicalcore-base/docs/api.md), and
[exampleaddon/](https://github.com/OFA-Tech/TechnicalCore-HytaleMod/tree/feat/technicalcore-base/exampleaddon) is a
complete addon.

## Quick start

1. Run `./gradlew publishToMavenLocal` in TechnicalCore.
2. In your mod: `compileOnly("net.ofatech:technicalcore:0.1.0")` from `mavenLocal()`.
3. Add an entry in your plugin's `setup()`, and close it in `shutdown()`:

```java
TechnicalCoreApi.get().machines().add("mymod", "mymod:crusher", 0, () -> MachineType.of(...));
```

4. Add the block's asset file and texts. Copy the ones in the example addon.

## The lists you can add to

| List | For |
|---|---|
| `machines()` | Machines that work on items, liquids and gases |
| `sources()` | Blocks that give power |
| `stores()` | Blocks that store power |
| `lines()` | Cables and other carriers of power |
| `users()` | Blocks that use power |
| `converters()` | Blocks that turn one kind of power into another |
| `diggers()` | Breakers and placers |
| `signals()` | Blocks that give a signal a machine can run by |
| `recipes()` | Recipes a Hytale bench cannot hold |
| `fuels()` | What burns, and for how long |
| `upgrades()` | Items machines take as upgrades |
| `pipes()` | Pipes |
| `tanks()` | Tanks |
| `powerKinds()` | Your own kinds of power |
| `contentKinds()` | Your own kinds of pipe content |
| `contentEnergies()` | How much energy a liquid or gas carries |
| `sunStrengths()` | How strong the sun is in a world |

An electric machine can also ask to be driven by a shaft with `MachineType.rotation(joulesPerTurn)`, the force its
shaft line must give. The shaft sits on both ends of the block's axis. If the line cannot carry the machine, it stops and
says why. Its draw per second is capped, so a shaft and a cable together never give it more than one machine's worth of
output.

A machine can use a ControlCore frequency as its switch. Use `frequencySwitches(player, at)` to list choices,
`linkFrequency(player, at, id)` to link a machine, and `setSwitchFrequency(player, at, id)` to bind a signal block.
Pass `null` to clear either link. The player and block owner must both be allowed to use the frequency; admin rights
do not reveal someone else's private name. `signalSetting(at)` reports the run setting and either a block position
or a frequency id.

## Warning: recipes that make free energy

TechnicalCore refuses a recipe that pours out more energy than it takes, in liquids, gases, power and heat. **Items
carry no energy in that check.** A recipe that turns power, heat or a liquid into a **fuel item or a charged
battery** can loop and make energy for free. Avoiding that is your job as the recipe's author.
