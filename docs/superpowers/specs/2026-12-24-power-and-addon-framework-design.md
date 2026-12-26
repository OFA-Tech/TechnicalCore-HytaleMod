# Power and addon framework

Date: 2026-12-24. Status: **approved by the lead with six changes**, all included below. Nothing here was run in Hytale.

**[call]** marks my own choice where the approved plan is silent. **[game rule]** marks a number I chose for play, not from a source. Section 16 lists the decisions.

## 1. The problem

The owner wants TechnicalCore to be a full technical engine that other mods can use, extend and rebuild others with (decisions 24 and 25 of the plan). **Today an addon can only add numbers.** I checked this in our code:

| An addon wants | Today | Why |
|---|---|---|
| A stronger generator, a new cable tier, a new fuel | Works | The ten lists take plain records |
| A generator that runs on sunlight | Not possible | `GeneratorType` is two numbers, and burning fuel is the only behaviour |
| A machine that decides itself when to run and what to make | Not possible | `MachineType` names a Hytale bench and nothing else |
| A converter with another loss or other kinds | Not possible | The loss of 10% is fixed in `Converter` |
| Recipes with liquids or heat, chance results | Not possible | `Recipe` holds items and joules |
| A new thing for pipes to carry | Not possible | `PipeType` has two fixed fields, `Cargo` two values |
| A new kind of power | Not possible | `BlockKind` is a fixed list, and the block behaviours are private |

One more gap, which the coverage file does not list: a placed block keeps the entry it loaded with. If an addon is unloaded while the server runs, its blocks keep running the old entry. With plain numbers that is harmless. With code it is not, so section 5 fixes it.

**It would be a failure if:**

- any loop of blocks, addon blocks included, gives more energy than went in,
- an addon's mistake stops more than its own block, or its own line for a kind of power,
- removing an addon destroys what its blocks had saved,
- our own blocks need a back door that addons do not have.

**Not in this design:** reactors, liquid fuels of our own, wear, radiation, wireless power, moving machines. Section 11 decides only the shape of eight later systems.

## 2. Two sorts of kinds

Everything fits one of two sorts. An addon can add to both.

| | Power kind | Content kind |
|---|---|---|
| What it is | Flows, and a line shares it | Is counted, and rests in a container |
| Moves through | Lines of its own: cables, heat pipes | Our pipes, which hold nothing |
| We ship | Electricity, heat | Items, liquids, gases |
| Addon examples | Mana, pressure | Souls, data, a chemical that must not mix with liquids |
| Unit | Always joules inside, shown as the kind wants | Whole units of its own |

**Rotation** stays a system of its own, because a shaft has a speed and stores nothing. Addons add engines, machines and converters to our shafts, but no second sort of shaft [call].

**Heat is one more power kind, not a system of its own.** It needs the same finding, joining, cutting, saving and pausing of lines. Only the rule that shares it out differs, and section 4 makes that rule replaceable anyway.

- The temperature is 20 °C plus the stored joules divided by what the line needs per degree.
- A source gives heat only while the line is colder than the source's top temperature. A user takes heat only above the temperature it needs. So heat never flows from cold to hot.
- Each pipe loses heat to the air in proportion to how much warmer it is. The remainder of each division is carried.
- **A broken heat pipe takes its share of the heat into the air**, and the rest of the line keeps its temperature. No building, breaking, splitting, joining, unloading or loading leaves a pipe hotter than the hottest one was before. A saved pipe whose block now takes less heat per degree comes back no hotter. Electricity is different: a broken cable gives its energy to its neighbours.
- The air is always 20 °C at first [call]. Real temperatures can come later through a link to MultiversalTale.
- Nothing melts or explodes. A line at its limit takes no more.

**Steam is a gas that carries energy.** It moves through the pipes we have, so cutting a pipe loses nothing. Pressure is only how full a container is [call]. Other chemicals are entries in ScienceCore's materials list and use the liquid or the gas kind.

**Units.** Liquids are counted in litres today. That is too coarse for recipes, and one litre of water would be 1,000 grams of steam at once. I propose **millilitres for liquids and grams for gases**, shown as litres and kilograms. One millilitre of water counts as one gram [game rule], because ControlCore has no density for water yet.

`PipeType(itemsPerSecond, litresPerSecond)` becomes a table from kind to rate. A kind that is not in the table does not move through that pipe.

## 3. Conversions

| From | To | Kept | Block |
|---|---|---|---|
| Rotation | Electricity | 90% | Converter, built |
| Electricity | Rotation | 90% | Converter, built |
| Electricity | Heat | 100% | Electric heater |
| Heat and water | Steam | 86% | Boiler |
| Steam | Rotation | 40% [game rule] | Steam engine: slow, much force |
| Steam | Rotation | 50% [game rule] | Steam turbine: fast, little force |

Making one gram of steam costs 2,613 J: heating water from 15 to 100 °C (85 x 4.184 J) plus turning it into steam (2,257 J). It gives back at most 2,257 J, which is the 86%.

**How no loop can make energy, addons included:**

1. A converter entry states what share it keeps, from 1 to 1,000 thousandths. More is refused when it is added.
2. **The addon never handles amounts of energy.** TechnicalCore takes from one side, multiplies and gives to the other. The addon's code can only slow it down.
3. The remainder of each division stays in the block and is saved.
4. A content that carries energy, such as steam, has **one** value in joules per unit, in a list of its own. Every converter uses that value on both sides, so two addons cannot buy steam at one price and sell it at another. The value cannot change while the server runs, see below.
5. A machine recipe never gives more energy than goes in, and neither does addon code that adds results. Section 6 has the rule.

**The energy value of a content is fixed for the whole server run.** The first value that counts for a content stays until the server stops, or until TechnicalCore itself is loaded again. Closing the entry, replacing it, outranking it or an admin's change is accepted, but works after the next restart, and the admin page says so.

**When the value differs after a restart:** everything that stores such a content also saves the value it was stored with: tanks, tank items, machines and unfinished jobs. On loading:

| New value | What happens to 1,000 g stored at 2,257 J |
|---|---|
| Higher, for example 4,514 J | The amount shrinks so that the energy stays the same or drops by rounding: 500 g |
| Lower | The amount stays, and its energy is lower. It never grows, because it might not fit |
| No entry any more | Kept untouched with its old value until the entry is back |

**What this cannot stop:**

- A source makes energy by definition, so an addon can add one that is really a cheat. The admin page lists every source type with its addon and its highest power.
- Fuel items are outside the proof. A recipe that makes more fuel than it burns is a free loop, and so is a recipe that makes a charged battery.
- An addon can give players items with its own code, without asking us.

Because of rule 1, a heat pump that gives more heat than it uses is not possible. It would need heat taken from the air as a source [call].

## 4. What an addon can add

### Level 1: only data

A record and no code. New here: converters between any two kinds, heat pipes, tanks for any content, recipes with liquids, and machines that run on another kind of power.

### Level 2: own code for a block

One small interface for each role. Each has ready-made versions, and our own blocks use those.

```java
public interface SourceRule {
    /** How much of its highest power it gives now, 0 to 1,000 thousandths, or why it gives none. */
    Share share(BlockView view);

    /** What to use up next and how many joules that makes. Only for sources that burn something. */
    default Optional<Fuel> nextFuel(BlockView view) { return Optional.empty(); }
}

public interface ConverterRule {
    /** How much of its highest power it converts now. It cannot change the share it keeps. */
    Share share(BlockView view);
}

public interface MachineRule {
    /** The next job, or why there is none. */
    Next next(MachineView view);

    /** Whether a started job may go on. */
    default Share share(MachineView view) { return Share.FULL; }

    /** The work is done. Gives the results, adds some, or waits with a reason. */
    default Finish finish(MachineView view, Job job) { return Finish.giveResults(); }
}

public interface UserRule {   // a lamp, a gate, a charger
    long wants(BlockView view);
    void got(long joules, BlockView view);
}
```

A solar panel is then:

```java
api.sources().add("mymod", "mymod:panel", 0, () -> SourceType.of("technicalcore:electricity", 200)
        .rule(view -> view.around().openSky() ? Share.of(view.around().daylight()) : Share.none(NO_SKY)));
```

- **The addon answers, we act.** Its code never gets the real slots, tanks or energy, only a picture of them. We check the answer and carry it out, all of it or nothing. So an error in the middle cannot lose or double anything.
- `BlockView` shows position, owner, tier, upgrades and `around()`: daylight, free sky, height, and the blocks and liquids beside it. It never loads an area. What is not loaded counts as not there.
- **Memory:** a block may remember something of its own. It is saved with a version number next to our data, through `SaveFormat`, the class our blocks use.
- **A reason is a text**, so the screen can say "no free sky" for a block we never heard of.

### Level 3: a new kind of power

```java
api.powerKinds().add("mymod", "mymod:mana", 0, () -> PowerKind.of(MANA, "J").rule(LineRule.likeElectricity()));
```

A kind has a name, a unit and a `LineRule`. We do the rest: connecting, joining, cutting, saving, pausing, the admin page. The rule sees a picture of the line and answers who gives how much, who gets how much, and what is lost. "Like electricity" and "like heat" are ready-made.

**We check every answer before anything moves.** Nobody gives more than it has or gets more than it has room for, and what goes in equals what comes out, plus loss, plus what stays. Otherwise nothing moves and that line pauses.

A new content kind is only data: a name, a unit and how it is shown.

## 5. When and how addon code is called

I read MultiversalTale's `AirMaker` first.

| | AirMaker | Here |
|---|---|---|
| Shape | One small interface | Same |
| No answer | The machine counts as off | Same, and the screen says why |
| Who is asked | Every mod that offers the service, for every machine | Only the addon whose type the block names |
| After errors | Five failures in a row stop the addon's whole link | Only the one block stops |

So I take the shape but **not** the way through ControlCore's links: the code is part of the list entry [call]. An addon that only wants to work with us optionally can still add its entries from inside a link, and close them when the link stops.

| Question | Answer |
|---|---|
| Which thread? | The thread of the block's world, inside our step. One entry can be called by several worlds at once, so it must keep nothing outside `Memory` |
| How often is `share` asked? | Sources: at most once every 5 seconds, the approved limit for engines. A hand crank has no rule, and its line reads the start and the end of a press at once. Converters and machines: once a second |
| How often is `next` asked? | When a slot, tank or upgrade changed, and otherwise once a second while idle |
| How often is `finish` asked? | Once for each job. If it waits, once a second |
| How often are `wants`, `got` and a `LineRule` asked? | Every step |
| What if it throws? | That block stops, keeps everything, and shows on the admin page, where it can be resumed. For a `LineRule` that line pauses. **Both get a new try by themselves** after a server restart and when the addon's entry is registered again, so an admin does not have to resume each one after the addon was fixed. The log names the addon once for each type and error, not once for each block |
| What if it is slow? | We measure each call. Five calls in a row over 10 ms [game rule] stop the block the same way. One slow call does not, because the server itself can pause |
| What if it never returns? | **We cannot stop that.** Java has no safe way to end a call, so an endless loop freezes that world. `docs/api.md` must say it plainly |

**When an addon goes away.** The block stays, does nothing, says "addon missing", and keeps what it saved untouched until the addon is back. That rule exists for loading. New: closing or replacing an entry while the server runs does the same to the placed blocks at once. Blocks of a missing kind of power connect to nothing, and each keeps its own share of the line's energy.

## 6. Machines and recipes

A new list, `recipes()`, holds recipes that Hytale's benches cannot: `Recipe` gets these parts, all optional.

| Part | Rule |
|---|---|
| Items and contents in | Taken together when the job starts, or not at all. An item can be named in four ways, see below |
| Power in, by kind | Heat can also ask for a lowest temperature |
| Items and contents out | A job starts only if everything it **could** make fits |
| Chance of a result, in thousandths | Rolled when the work is done, then saved. Breaking the machine earlier gives the ingredients back, so nobody can try again for a better roll |
| Heat or steam given off | Never more than went in, see the energy check |

**Four ways to name an ingredient**, so that any mod's iron bar works:

| From most to least exact | Example | Asked of |
|---|---|---|
| Item id | `Ingredient_Bar_Iron` | The item |
| ScienceCore material with its form | `sciencecore:iron` as `bar` | ScienceCore's `materials().ofItem`, not the Hytale tag ScienceCore puts on such items |
| Hytale tag | `Family=Seeds` | The tags on the item itself |
| Hytale resource type | `Metal_Bars` | The item. Hytale's own recipes use it |

- **An item that fits two ingredients** goes to the more exact one. Between equals, the ingredient listed first gets it. If that leaves another ingredient short although a different division would work, that division is used. So a recipe never fails just because of the order.
- **A result can name a material too.** ScienceCore's `preferredItem` says which item that is. It is asked when the job starts and kept with the job. If no item is linked, the job does not start and the screen says why.
- **Several recipes that fit:** the one with more ingredients wins, as now, then the one with more exact ingredients, then the id.
- **Fuels** can be named in the same four ways. The more exact entry wins, then the usual clash rule, and all of them win over Hytale's own burn time.
- Pipes use the same match, so they bring exactly what a machine can use.

**Recipes with heat (settled by the lead session, 2026-12-25):**

- A machine type can run on heat, fed by the heat pipes beside it. Rotation stays refused. One energy check for all: such a machine puts no more energy into its tanks and into fuel it makes than it takes.
- A recipe can name the lowest temperature it needs. The job pays joules of heat only while the line is above it, read and paid in one step on the same line. Below it the job keeps its progress and the screen says "too cold" with the temperature needed.
- Given-off heat goes into the heat pipes beside the machine, only when the job finishes. The finished job and the heat still to give are saved together, so it is given once.
- The recipe states how hot that heat is: at most 600 °C, and for a recipe that takes heat not hotter than its lowest temperature. Anything else is refused when the recipe is added.
- With no heat pipe, or no room on the line, the rest is lost and the screen says so. This is the only exception to "everything must fit", and it is for heat only. The recipe view shows the most a job gives off.

**The energy check of a job:**

- **In:** the energy of all contents that go in, plus all power paid, of every kind.
- **Out:** the energy of all contents and heat that come out in the **best possible** outcome: every chance succeeds, with all upgrades counted.
- Out may not be more than in. It is checked when the job starts, and the job keeps the costs, chances and results it started with, so changing upgrades later cannot beat the check.
- What `MachineRule.finish` adds is checked the same way: together with the results of the job it may not hold more than went in. If it does, nothing is given, the job is kept, and that block stops with the addon's name in the log.
- Jobs that `MachineRule.next` makes up go through the same check.

- **A machine takes recipes** from a Hytale bench, as now, from our list, or from its own `MachineRule`.
- **Several tanks:** a machine type lists its tanks, each for input or output, with a kind and a size. A pipe fills only input tanks and takes only from output tanks. Two input tanks never start with the same liquid, the rule we have for slots.
- **Several jobs at once:** a tier says how many. All jobs share the slots, tanks and buffer, and are served in turn. Each job is taken and paid on its own.
- **Breaking it** gives back the ingredients of every unfinished job. Liquid in tanks and jobs is lost with a normal machine and stays only in the item of a tank, a boiler or a steam engine [call]. The boiler and the steam engines keep their water, steam and stored heat like a tank; the energy in an engine's buffer is lost, as with a converter.

## 7. Upgrades

`UpgradeType(item, speedPercent)` becomes an item with a table from value to change:

| Value | Changes |
|---|---|
| `technicalcore:speed` | Work per second, and power with it, as now |
| `technicalcore:energy` | Joules for each job |
| `technicalcore:capacity` | Buffer and tanks |
| `technicalcore:jobs` | Jobs at once, as a number |
| `technicalcore:chance` | Chance results |
| `mymod:anything` | Read by the addon's own code |

- Changes add up. A percentage ends between 10% and 1,000% [game rule].
- An upgrade that would change nothing in this machine is refused with a reason.
- The energy value cannot push a job below what the energy check of section 6 allows.
- No upgrade changes what a converter keeps.
- Taking an upgrade out never destroys anything: too much energy or liquid stays until it is used, and running jobs finish.

## 8. Every source of power

**Default** ships with us. **Later** needs its own design. **Addon** is possible with this framework but not ours to ship.

| Source | Gives | Where | How |
|---|---|---|---|
| Solid fuel: generator, engine | Electricity, rotation | Default, built | Ready-made fuel rule |
| Solid fuel: firebox | Heat | **Default** | Same rule, other kind |
| Sun | Electricity | **Default** | Daylight, only with free sky |
| Wind | Rotation | **Default** | Free sky, and more with height |
| Flowing water | Rotation | **Default** | Turns while water beside it flows |
| Hand crank | Rotation | **Default** | One press turns it for 2 seconds. Pressing faster gives no more |
| Lava | Heat | **Default** | Touches lava. The lava is not used up |
| Steam engine, steam turbine | Rotation | **Default** | Converters, not sources: two entries of the same type |
| Sun as heat, magnets, creatures, slow crystals | All | Addon | A `SourceRule` or a converter entry |
| Liquid and gas fuels | All | Later | `nextFuel` already allows them. We need sourced values |
| Reactor | Heat | Last | Needs structures of many blocks. It will be a heat source, so boiler and turbine already fit |

Starting values, which admins can change. All [game rule] unless a source is named:

| Block | Start value | From |
|---|---|---|
| Solar panel | 200 W in full daylight | Full sun gives about 1,000 W per square metre; 20% is my choice |
| Windmill | 1,000 J per turn, up to 30 turns a minute: 500 W | |
| Water wheel | 1,000 J per turn, up to 15 turns: 250 W | |
| Hand crank | 200 J per turn, 30 turns: 100 W | A fit adult averages 50 to 150 W in an hour of hard work |
| Firebox | 3,000 W, up to 600 °C | |
| Lava collector | 500 W, up to 700 °C | |
| Electric heater | 2,000 W, up to 600 °C | |
| Heat pipe | 200 J per degree, loses 0.1 W per degree, carries 10,000 W | |
| Boiler | From 120 °C, takes 3,000 W, holds 1,000 litres of water and 2,000 g of steam | |
| Steam engine | 6,000 J per turn, up to 10 turns: 1,000 W | |
| Steam turbine | 1,500 J per turn, up to 60 turns: 1,500 W | |

A piece of fuel burns equally long in the generator and in the firebox. The generator makes 1,000 W from it, the firebox 3,000 W of heat [game rule]. Through boiler and converter that heat gives about 1,170 W of electricity with the turbine (39%), and 900 W with one steam engine, which is then at its limit. Heat lost in pipes comes off that. Real power stations reach about 36 to 40%, so the turbine is close to them.

Used steam gives no water back [call]. The boiler needs one bucket in about 10 days of running, so returning it would add a block and no play.

Windmill and water wheel are single blocks at first [call]. They always turn the way they face. A direction that changes by itself would break the approved rule for opposing engines.

**Sources opened, all on Wikipedia:** "Specific heat capacity" (water 4,184 J per kg and degree), "Enthalpy of vaporization" (water 2,257 kJ per kg), "Solar irradiance", "Human power", "Thermal power station". When ControlCore has sourced values for water, we use those instead.

## 9. Our blocks use the same door

Our generator, engine, battery, cable, converter, furnace and every new block are added through the same lists and interfaces. Two things keep it so:

- A test: the block code may not name one of our own block types.
- **The example addon adds, in its own jar:** mana as a new kind of power with a line; a crystal that makes mana at night, as a source with its own code; and a press that runs on mana and water, works only at night, and gives a bonus on every tenth job, as a machine with its own code and memory.

Internal stay: shafts and gears, how pipes choose their targets, and carrying out jobs. Addons add types to them but cannot replace how they work.

## 10. Changing blocks in the world

Machines that mine, farm or place blocks need one function that asks protection mods first.

**ControlCore should own it.** MultiversalTale needs it too: the plan already sends its weather damage through land claims. A protection mod should have to answer one mod, not four.

ControlCore has built it as `api.blockChanges()` (API 2.10.0, its `docs/api.md`, "Changing blocks"):

```java
var blocks = api.blockChanges();
if (blocks.prepareBreak(actor, at) instanceof Result.Success<BlockBreak> ready
        && output.fits(ready.value().preview())
        && ready.value().finish() instanceof Result.Success<List<BlockDrop>> drops) {
    output.add(drops.value());
}
```

- Call it on the world's thread and **outside tick systems** (`world.execute`). `prepareBreak`, the check and `finish` happen in the same tick. Only what `finish` returns is ours.
- `Blocks.Busy`: try again in the next tick. After any other refusal, wait at least a second.
- Block-changing machines are not being built yet, and farming machines also wait until ControlCore lets machines touch crops.
- **If the owner is offline**, a machine changes blocks only inside land the owner has claimed in ControlCore, and the guards are asked too. An admin setting has three values: only in the owner's claims (the default), everywhere, nowhere. **Until ControlCore has claims, machines change blocks only while the owner is online.** The reason: in the 0.8.3 source a break without a player sends `EnvironmentBreakBlockEvent`, which cannot be cancelled, so a protection mod that does not know our guard could not refuse.
- It breaks our own private blocks only for their owner or an admin, through the check we have.
- The drops are returned and not thrown on the ground. A machine asks what would drop, checks that it fits, saves the drops in its job, and only then removes the block.

`guardPipes` stays until ControlCore has this, then pipes ask the same guard. `MachineRule.finish` gets the function in its last step, so nothing else here waits for it.

## 11. Only the shape, for later systems

The question for each: what must be right now, because it is expensive to change once addons and worlds exist?

| System | Saved data now | Public API now |
|---|---|---|
| Structures of many blocks | Nothing. The main block will hold everything, and the others only point to it | Reasons as texts (section 4), so "structure incomplete" needs no new state |
| Signals and sensors | Nothing | Nothing. A signal can later be one more line, and `BlockView` can grow |
| Shared frequencies | Nothing | Nothing here. **ControlCore should own the list**, because teleporters, signals and storage all need the same one |
| Trusted players per block | Nothing. A missing list means nobody | **`Access` gets the list now**, empty. It is public, and every check goes through it |
| Filters by tag, amount, priority | Nothing. A tag can be written as `#name` in today's list of ids, and missing values get defaults | **`Filter` and `PipeFace` are made by builders now** |
| Copying settings | Nothing | Nothing. `Readout` has all settings, and pasting uses the checked calls we have |
| Lines from ship to dock | Nothing | **`BlockAddress` gets the grid now**, empty for the world itself. Today a position on a ship looks like one in the world |
| Storage network | Nothing | Nothing. Open content kinds are what it needs |

**Lines never cross from a ship to a dock.** Two connectors will hand things over, as a battery does between two lines. So a line stays in one grid, and undocking cuts nothing.

## 12. What changes in the API

Nothing is published, so breaking it is allowed now. The version stays 1.0.0.

| Now | Then |
|---|---|
| `cables()` | `lines()`, each entry names its kind |
| `batteries()` | `stores()`, each entry names its kind |
| `generators()`, `engines()` | `sources()` |
| `converters()` | Same name, any two kinds, own loss |
| `machines()`, `upgrades()`, `pipes()`, `tanks()` | Same names, wider entries |
| `fuels()`, `guardPipes()`, `blocks()`, `events()` | Same |
| | New: `powerKinds()`, `contentKinds()`, `carriers()`, `recipes()`, `users()` |
| `Readout` with one energy value | One value for each kind, a list of jobs and tanks, and a reason as text |

`carriers()` is not built: a pipe's rate for each content kind (`PipeType`) covers it. The lead session left it out.

**Three rules so that it can grow without breaking addons:**

1. Every entry is made by a builder, never by a constructor. A new field then has a default.
2. Interfaces that addons implement only ever get methods with a default.
3. Kinds, values and reasons are ids or texts, not fixed lists in our code.

## 13. Saved worlds

- **No upgrade path yet.** No version was ever published, so there are no worlds to keep. The new names replace `CABLE`, `BATTERY`, `GENERATOR` and `ENGINE`, and all formats stay at version 1. Test worlds from before are not readable.
- `SaveFormat` with its version numbers and upgrades stays, with its own tests.
- **From the first published version on,** one example save of every block must load for ever. That is in the release list in the README.
- Heat lines save like cables, and an addon's memory has its own version number. A block whose data cannot be read is kept untouched, as now.

## 14. What this rests on in Hytale

Found in the 0.8.3 source, not run. The riskiest is first. Each sits in one adapter and gets a row in `docs/in-game-checks.md`.

| # | Guess | Found | If it is wrong |
|---|---|---|---|
| 1 | A machine can change a block while its owner is offline | `BlockHarvestUtils` accepts no player. `BlockPlaceUtils` uses the player, so placing needs the plain `setBlock` | Machines work only while their owner is online |
| 2 | Free sky is known | `HeightmapColumn.getHeight`, or `ChunkLightData.getSkyLight` | Look at the blocks above, up to a limit |
| 3 | Flowing water is known | `FluidSection` gives liquid and level, but I found no direction | The wheel turns beside any water that is not a full source |
| 4 | Daylight is known | `WorldTimeResource.getSunlightFactor()`, 0 to 1 from the time of day | Our own curve from the time of day |
| 5 | Lava can be recognised | The game's files have `Lava` and `Lava_Source` | Correct the names |
| 6 | One page can show several tanks and jobs | Our pages already draw lists | One page for each tank |

I found no wind in the server code, in a short search, so wind is height and free sky only. On ships, sources give nothing until that is checked.

## 15. Build order and tests

No server runs until the owner allows them. So "riskiest first" means: the adapter and its probe command are written first, ready for the first run.

| Step | What works after it |
|---|---|
| 1 | The adapter for daylight, sky, water and lava, with a probe in `testplugin/` |
| 2 | Our blocks behind the new lists, with builders, and entries that can go away and come back. Nothing changes for players |
| 3 | Code for sources and converters: sun, wind, water, hand crank. The test against free energy |
| 4 | Heat: line, firebox, lava, electric heater |
| 5 | Content kinds and new units. Steam: boiler, engine, turbine |
| 6 | Machines: recipes, chance, tanks, several jobs, upgrades, own code |
| 7 | New kinds of power from addons, and the example addon |
| 8 | Block changes in the world, once ControlCore has the function |

**Which step builds the parts of section 4 that steps 1 to 3 left out:**

| Part | Step |
|---|---|
| `SourceRule.nextFuel` | 4, with the firebox, which is the first new block that burns something |
| Converters between any two kinds | 4 for electricity to heat, 5 for steam |
| Tier and upgrades in `BlockView` | 6, with the new upgrades |
| Neighbouring blocks in `around()` | 6, with machines that have their own code |
| A block's own `Memory`, also for sources and converters | 6 |
| `UserRule` and `users()` | 7, with the kinds of power that addons add |

After each step: strict build, local commit, then the deliberate breaks. I report after steps 3 and 7, or earlier if something does not fit this design.

**Tests:**

- **No free energy:** random chains and loops of converters, addon ones and steam included, never hold more than was put in. The seed is printed on failure.
- **Every kind of line:** the cut, join, unload and restart test runs for electricity, heat and an addon kind.
- **Bad addons:** code that throws, is slow, answers too much or creates energy stops only its own block or line, with one line in the log.
- **Energy value of steam:** closing, replacing, outranking or changing the entry while steam is stored changes nothing until the restart. After a restart with another value the stored energy is never higher than before.
- **Energy check:** recipes with contents that go in, chances, upgrades and results added by `finish` never give more than went in, also for addon code that tries.
- **New try:** a stopped block works again after a restart and after its addon registers the entry again.
- **Ingredients:** all four ways, an item that fits two of them, and a case where only one division works.
- **Removed addon:** saved data is the same before and after, on loading and while running.
- **Jobs:** with several jobs, tanks and chance results, every item and millilitre adds up, also when the machine breaks at any moment.
- **Heat:** never flows from cold to hot, and a line without a source cools to 20 °C and stays there.
- **Step 2:** all tests of today's blocks keep their expected numbers. If one has to change, I report it.

## 16. Decisions

The lead approved all of them as recommended, except 7.

| # | Question | Decision |
|---|---|---|
| 1 | Two sorts of kinds, power and content, both open to addons? | Yes |
| 2 | Is heat one more power kind instead of its own system? | Yes. Only the rule for sharing it differs |
| 3 | Addon code as part of the list entry, not as a service through links? | Yes. Only then does an error cost one block |
| 4 | Millilitres and grams instead of litres? | Yes, now. Later it would change every world and addon |
| 5 | Rename the lists (section 12) and make all entries by builders? | Yes. Nothing is published yet |
| 6 | ControlCore owns the block changes and the frequencies? | Yes, both. More than one mod needs them |
| 7 | May machines change blocks while their owner is offline? | **Decided by the lead:** only inside the owner's own claim, with an admin setting |
| 8 | Can heat or pressure destroy blocks? | No. Everything pauses at its limit |
| 9 | Is steam better than the plain generator? | Yes, about 17% with the turbine, because it takes four more blocks |
| 10 | The eleven new blocks of section 8? | Yes. They show every kind, and all else is for addons |
| 11 | Is liquid in a broken machine lost? | Yes, and the screen says so. Tanks, boilers and steam engines keep theirs |

## 17. Ideas from the other mods, and what I did not read

Ideas only. No code, names, numbers or art are taken.

| Mod | Idea | What we do |
|---|---|---|
| Create | The scarcest input limits the output | Boiler: heat, water and room |
| Create | Surroundings are read slowly | The 5-second limit |
| Mekanism | Highest power times a share from the surroundings | `SourceRule` |
| Mekanism | Heat is stored as energy, and temperature follows from it | Heat lines |
| Mekanism | Several jobs at once in one machine | Jobs per tier |
| Ender IO | Each resource has its own line on one shared base | Power kinds |
| AE2 | One pool for the whole network | Our shared store already |
| AE2 | A limited number of channels per cable | Not used. It belongs to the storage network |

**Read:** `research/coverage/tech.md`, its introduction and sections 5 to 7. The rows I rely on about our own code I checked in the code. For the other mods, Mekanism Generators in full, which leaves out fusion and the meltdown. For Create the notes on power sources. For Mekanism's heat, Ender IO, AE2, Extreme Reactors, Create New Age, Diesel Generators and Create Nuclear only the passages about power. Create Aeronautics only as far as the coverage file quotes its public pages.

**Not checked:** whether Hytale's own bench recipes can hold liquids, and the coverage file's single rows about the other mods.

## 18. Step 8 plan: machines that break and place blocks

Plan only. Read in ControlCore 0.26's source and docs, not run. Where section 10 differs, this section counts: ControlCore 0.26 has claims, and a machine without a player is asked through an event that can be cancelled.

### What ships

Two electric blocks. The **block breaker** breaks the block it faces and keeps the drops in its output slots. The **block placer** puts a block from its input slot into the empty space it faces. Range 1, no filter, no hand tools.

### Rights

- The actor is always `BlockActor.machine(modId, owner of the block, position of the block)`. Trusted players of the machine do not count. A block without an owner changes nothing.
- ControlCore asks in this order: its switch, its limit, the claims, the guards of other mods, the world's rules and the game's block events.
- **Owner online and in the same world:** the machine may do what the owner may do by hand: unclaimed land, own claims, claims with build trust. Other protection mods hear the game's break or place event in the owner's name. ControlCore counts an admin's admin mode here, so their machine could dig in others' claims. We do not want that (see the readings below).
- **Owner offline or in another world:** only in claims the owner owns. Build trust in another claim is not enough, and nobody owns a server claim. Other mods can refuse through `blockChanges().guard`; a break also sends a damage event they can cancel. **A place sends no event**, so a protection mod without a guard cannot refuse it inside the owner's own claim.
- **Claim's edge:** claims are whole chunks (32 by 32, all heights). Every cell of a large block must be allowed. The claims are asked again after the other mods.
- A claim does not cover flowing liquids or falling blocks.

### Never broken, never replaced

- Any block with state: containers (also empty ones), our own blocks, cables and pipes, other mods' machines (`Blocks.HasContent`).
- Blocks without gathering data, blocks of gather type `Unbreakable`, and worlds that forbid breaking or placing.
- A target that another block may be resting on (see the readings below).
- Growing crops. ControlCore would allow them; we refuse, because farming is not part of this.
- The placer only fills empty space and never replaces anything.
- The placer refuses items with their own data (a filled tank would lose its contents) and blocks that have state (a chest or machine placed by nobody would have no owner).
- **Not protected:** plain blocks a player or another mod built without state. Nothing tells them from natural ones. Only claims protect a building.

### Thread and time

- The machine step runs inside a tick system, where ControlCore answers `Blocks.WrongThread`. The step only notes that a machine is ready.
- After the step, `world.execute` runs one method of one class, `BlockWork`, the only caller of `blockChanges()`. It checks that the machine is still the same block, loaded and on, and then works.
- The port the domain sees has no Hytale types. The test fake refuses with `Blocks.WrongThread` while a step runs, and has the refusals of the real one.
- Exception (lead session): `ShaftVisuals` keeps calling `setBlockInteractionState` itself. It only changes the look of our own block and never places, breaks or replaces one, so there is nothing for protection to refuse.

### Items and crashes

Each change is one task on the world thread.

- **Break:** pay the energy and save the machine. `prepareBreak`. Check that the preview fits the output. `finish`. Put the returned drops in the output slots. Only what `finish` returned is ours.
- **Place:** take one item, pay the energy and save the machine. `place`. Refused: put the item back, because ControlCore refuses only what it did not place. An error: every target cell was empty just before, so look again. All still empty: put the item back. Any cell filled: it counts as placed. The second look fails or finds the chunk not loaded: the outcome is unclear (below).
- **Full output:** the breaker asks only while at least 3 output slots are empty. Without that rule it would roll the drops again each second until a rare one fits.
- **Unloaded chunk:** `Blocks.NotLoaded`; the machine waits. It never loads a chunk.
- **Crash:** nothing of ours orders when Hytale writes chunks. If the machine and the target are written apart, a crash can lose or double what changed between the two writes. The plan limits the target to the machine's own chunk (question 1). That does not close it: see the readings below.
- **What a player can lose:** nothing is ever doubled, so an unclear outcome is settled against the player. A place that threw and cannot be looked at again loses that one item and the energy of one try, and one log line names the machine and the cell: returning the item could leave a copy of it beside the block that was placed. A break that throws while it is made gives no drops and takes the energy of one try, because the drops exist only if ControlCore returns them and giving the rolled preview could double a block that still stands.

### Energy and limits

- Breaker: 1,000 J a block, at most 1,000 W, so 1 block a second. Placer: 200 J, at most 1 a second. Upgrades: energy only in this step.
- A refused change keeps the paid work and does not charge it again.
- Per machine: 1 change a second. Per world and tick: 8 tries, taken in turn so no machine starves. Whole server: 100 tries a second (setting). ControlCore's limits (64 per world and tick, 16 per owner) come on top and are shared with other mods.
- `Blocks.Busy`: next tick. Any other refusal: wait 1, 2, 4, 8 and then up to 60 seconds; one log line until it works again.

### Addons and History

- A new list `diggers()` in the style of the others: an entry is a breaker or a placer with a power kind, watts, joules per change and an optional rule.
- The rule gets the `BlockView` and answers "this offset" (at most 5 blocks each way, inside the own chunk) or "nothing, because". It never gets a handle to change blocks. The actor carries the addon's mod id, taken on trust.
- Other mods refuse changes through ControlCore's guard. We add no guard of our own. A higher priority replaces our two entries as with every list.
- **History: nothing per block.** ControlCore 0.26 has no way to record, and 0.27 allows 2,000 entries a day per mod. ControlCore records changes of its switches. Failures go to the server log.

### What player and admin see

- The machine screen says why it stands still: claimed land, owner away, turned off by an admin, another mod or the world refuses, the block holds something, output needs room, no energy, nothing to break, no room to place, busy. No claim names, three languages.
- Switch: ControlCore's `controlcore:machines-change-blocks`, **on** by default, and `controlcore:machines-of-absent-players` = `own-claims`. We add only the server limit above.

### Tests and order

1. Port, fake and `BlockWork`: thread, refusals, items (no loss or doubling in a random run with refusals, throws, unloads and restarts).
2. Breaker and placer with screens. 3. The addon list and rule. 4. Adapter and in-game rows: thread, offline owner, claim edge, another protection mod, blocks that fall or break when their support goes (possibly outside the claim), chunk writing, unbreakable blocks, crops.

### Questions for the owner

| # | Question | Recommendation |
|---|---|---|
| 1 | May a machine reach into another chunk? | No. One claim and one loaded chunk to check. It does not close the crash case |
| 2 | Ship exactly a breaker and a placer, range 1, no filter? | Yes |
| 3 | An own on/off switch besides ControlCore's? | No. Add it if admins ask |
| 4 | May machines break growing crops? | No, until farming machines are designed |
| 5 | May the breaker take everything a hand can, ores included, without a tool tier? | Yes, at 1,000 J a block; claims protect buildings |
| 6 | Should History show block changes? | No |
| 7 | May addon rules pick blocks up to 5 away? | Yes, inside the own chunk |
| 8 | Is a place without an event, for an absent owner in the own claim, acceptable? | Yes; it is ControlCore's default and only touches the owner's land |
| 9 | May the breaker take a block that others may rest on? | No. It costs most tree trunks and branches; yes would let a break drop blocks, a chest with its contents included, maybe outside the claim |
| 10 | May an admin's machine use their admin mode? | Never |

### What reading the code showed

Hytale 0.8.3 decompiled source, game assets, ControlCore 0.26 and 0.27. **Read, not run.**

**Chunk writing: not one piece.** A new world uses RocksDb chunk storage (`Priority.DEFAULT` in `Universe`; one local server world's config says the same). Its saver is `IChunkSaver.Cubic`, and `SectionSavingSystem` saves a section's blocks (`saveSection`) and its block components, where a machine's state lives (`saveBlockComponentSection`), as separate asynchronous writes with separate dirty flags. So a crash can keep one and not the other, also inside one chunk: a broken block's items can be lost, or doubled. The same-chunk rule only means both are usually queued by the same saving pass. Our save order cannot fix this, and the screen and docs must not promise "never doubled" across a crash. The older `IndexedStorage` writes a whole column as one blob (`IndexedStorageFile.writeBlob`), without forcing it to disk unless `FlushOnWrite` is on.

**Support: a break can take neighbours with it.** ControlCore removes a block with `PERFORM_BLOCK_UPDATE` (`HytaleWorldBlocks.set`), which marks the blocks around it as ticking (`BlockOperations.updateBlockArea`), across chunk edges too. A later world tick (`BlockPhysicsUtil.applyBlockPhysics`) then breaks, destroys or drops as a falling block whatever lost its support. That is not a ControlCore change, so claims and guards are never asked, and it can chain (support distances of 4 to 8 exist) and cross a claim edge. Chests, benches and doors can have support rules. Connected blocks next to the target are also reshaped (`ConnectedBlocksUtil`).

So the breaker refuses a target when any block touching any of its cells, diagonals included, has a support rule (`BlockType.hasSupport()`). Nothing then loses support through it. About 1,300 block types have a rule, including 212 of 443 `Wood_` blocks, so this limits what a breaker can take (question 9). Reshaping of connected neighbours stays.

**Unbreakable blocks: gathering data does not cover them.** `Rock_Bedrock` has none, but 12 blocks of gather type `Unbreakable` (mostly portals) have it, so ControlCore's check passes them; only the two with state are refused. We refuse the gather type ourselves. ControlCore should too.

**Admin mode: a machine gets it today.** `ClaimService.lets` answers yes for an admin in admin mode, and `BlockChangeService` uses it for machines, in 0.26 and in 0.27. It applies while the owner is in the same world. There is no option to leave it out. Two ways:
1. ControlCore counts admin mode only for a player's own actions, not for `BlockActor.Kind.MACHINE`. Preferred: one rule for every mod.
2. `BlockWork` also asks `claims().at(...)` and goes on only in unclaimed land, the owner's claim, or a claim that trusts the owner to build. It misses trust that other mods give through `ClaimFriends`, so it refuses more than it should. Whether that reader gets the trust list is not checked.

**0.27 against the plan's other statements:** nothing changes them. In the block code, 0.27 refuses on any error while asking other mods, not only runtime ones, and its text says a placement without a player body is not put to them through game events. Claims gain a limit on trusted players and a check on names. History is as written above.

### Built, 2026-12-25

The owner's answers are built as given: no reach into the next chunk, one breaker and one placer with no filter, no switch
of our own, no History entry, no crops, containers, machines or blocks something may rest on. The machine itself asks
whether its owner holds the claim of every cell before it asks ControlCore, so admin mode cannot widen where it works
and ControlCore needs no change for this. Read and tested with fakes, not run in Hytale (in-game checks 52 and 53).
