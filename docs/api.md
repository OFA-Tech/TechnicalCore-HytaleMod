# Public API

Other mods use this mod through the interfaces in `net.ofatech.technicalcore.api`. The services
implement them directly; there are no copies or adapters. Signatures use plain Java and `domain`
types (`Result`, `Error`, `PlayerId`, `PlayerInfo`, events), never Hytale types, so the
API survives Hytale updates.

| Type | Purpose |
|---|---|
| `TechnicalCoreApi` | entry point: `get()`, `find()`, `apiVersion()`, `events()`, `blocks()`, `guardPipes()` and the lists `machines()`, `sources()`, `stores()`, `lines()`, `fuels()`, `upgrades()`, `recipes()`, `converters()`, `pipes()`, `tanks()`, `contentKinds()`, `contentEnergies()`, `powerKinds()`, `users()`, `diggers()`, `signals()`, `sunStrengths()` |
| `TechnicalCoreEvents` | `subscribe(eventType, listener)` returning a closable `Subscription` |
| `AddonList<T>` | a list other mods add entries to; a broken entry is skipped and named in the log |
| `BlocksApi` | read a placed block, or change it for a player |

## Events

| Event | When |
|---|---|
| `JobStarted` | a machine took its ingredients and began to work |
| `JobFinished` | a machine put its results into its output slots |
| `MachineStopped` | an error stopped a machine or generator until an admin resumes it |
| `LinePaused` | an error paused a line until it is resumed or changed |
| `PlayerJoined`, `PlayerLeft` | translated game events. `PlayerLeft` can come twice for one leave, and is not sent for a connection that a newer one of the same player has replaced (read in Hytale's code, not seen in the game) |

The first four are `BlockEvent`s, so subscribing to `BlockEvent` hears them all. They name the block as
`world:x,y,z` and its type. Listeners run on the thread that published the event, for blocks the world's
own thread, so keep them short.

## Adding a machine

`exampleaddon/` is a complete addon: mana as a kind of power of its own, with a line, a crystal and a press. It is its own build and never part of our jar.
Build it with `./gradlew -p exampleaddon build`. An addon machine needs three things:

1. **An entry**, added in your plugin's `setup()`, so that it is known before a world loads its blocks:
   `TechnicalCoreApi.get().machines().add("mymod", "mymod:crusher", 0, () -> MachineType.of(...))`. `bench`
   is the id of a Hytale processing bench, and the machine makes that bench's recipes. Energy is in joules
   and power in watts. Close the returned `Subscription` in `shutdown()`.
2. **An asset file** for the block. Copy the one in `exampleaddon/` and change the names. These parts matter:
   - `TechnicalCoreBlock` with `Kind`, the same `Type` as the entry, and `Inputs`, the number of input slots.
   - `ItemContainerBlock` with a `Capacity` above `Inputs`; the slots after the inputs are for results.
   - `"DropList": "Empty"`, because we drop the item ourselves. Without it the block drops twice.
   - The `OpenCustomUI` interaction with the page `TechnicalCore_Machine`, which opens our screen.
   - Never let the block be carried (`CarryBlock`). Hytale empties a carried block before anyone can refuse
     it, so a stranger could take the contents of a private machine.
3. **Texts** for its name and description in every language you support.

The other blocks work the same way with their own list and `Kind`:

| List | `Kind` | For example |
|---|---|---|
| `sources()` | `Source` | `SourceType.of(PowerKind.ELECTRICITY, watts)`, a generator, or `SourceType.turning(force, topSpeed)`, an engine |
| `stores()` | `Store` | `StoreType.of(PowerKind.ELECTRICITY, capacity, watts)`, a battery |
| `lines()` | `Line` | `LineType.of(PowerKind.ELECTRICITY, capacity, watts)`, a cable |
| `converters()`, `pipes()`, `tanks()`, `contentKinds()` | `Converter`, `Pipe`, `Tank` | |

Every entry is made with `of(...)`, so a later version can add a value without breaking your code. Sources, stores and
lines name their kind of power: one of ours in `PowerKind`, or one that a mod added (see "A kind of power of your own").
A block of a kind that nobody added stays off. A
pipe opens the page `TechnicalCore_Pipe` instead. A pipe puts each item into only one input slot of a machine, so one
ingredient never takes the room of another, and it starts a new input slot only while some recipe would still fit
(see Recipes). A recipe that needs more of one item than a slot holds must be filled by hand. Fuels
and upgrades need only an entry that names an item. 
When an entry is added, replaced or taken out while the server runs, the placed blocks of that type follow at once.
When it is gone, because your mod was removed or the entry closed, the blocks stay, do nothing, say "addon missing" and
keep what they saved.

Two mods that add the same id clash: the higher priority wins, then the mod id, and admins see it in ControlCore's
clash list. This also holds for our machines, pipes, tanks and other entries under `technicalcore:` ids, so another mod
can replace them on purpose. Only our kinds of content are kept for us. The mod id is the one you pass: we take it on
trust.

## Upgrades

`upgrades()` names the items a machine takes as upgrades. `UpgradeType.of(item, speedPercent)` is a speed upgrade;
`UpgradeType.of(item).change(value, by)` changes these values, and one upgrade may change several:

| Value | What it changes | `by` |
| --- | --- | --- |
| `UpgradeType.SPEED` | work per second, and the power used with it | percent |
| `UpgradeType.ENERGY` | joules for each job, set when the job starts | percent |
| `UpgradeType.CAPACITY` | what the buffer holds | percent |
| `UpgradeType.CHANCE` | how likely the results by chance are | percent |
| `UpgradeType.JOBS` | jobs at once | a number |

- `by` is from -1000 to 1000 and adds up over all upgrades in a machine. A percentage ends up between 10 and 1000 %.
- A tier says how many jobs it works on at once, `Tier.of(capacity, watts, price).jobs(2)`, 1 to 64. Upgrades keep
  the sum between 1 and 64.
- Each running job takes up to the machine's watts, and the screen shows what all of them take together.
- Jobs that are already running finish when a `JOBS` upgrade is taken out. No new one starts until there is room.
- `MachineType.tanks(...)` declares tanks. Pipes fill the input tanks and empty the output tanks (see Liquids and
  gases in recipes).
  Breaking such a machine gives back its items, those of running jobs included. Only the liquids and gases in its
  tanks and running jobs are lost, and its screen says so. It also shows each tank: input or output, content, amount and
  size. A content no installed mod lists is shown as unknown, with its id. Tanks, boilers and steam engines keep theirs.
  A `CAPACITY` upgrade makes them larger. A block whose entry loses the tank of something saved stays off and keeps it.

## Recipes with chance results

`recipes()` holds what a Hytale bench cannot: results that only come sometimes.

```java
api.recipes().add("mymod", "mymod:sifting", 0, () -> RecipeType.of(
        "Furnace",                                              // the bench of the machines that make it
        500,                                                    // joules for one job
        List.of(new RecipeType.Ingredient("Rock_Stone", 1)),
        List.of(new RecipeType.Result("Soil_Sand", 1, 1_000),   // always
                new RecipeType.Result("Rock_Gem_Ruby", 1, 50)))); // 50 in 1,000
```

- The chances are rolled once, when the work is done, and saved. Breaking the machine before that gives the
  ingredients back, after it the results.
- A job starts only if the results slots have room for everything all running jobs could make.
- A running job keeps its ingredients, results, chances and price, so changing or removing the recipe does not
  change it.
- When several recipes fit, the one with more ingredients is made, then the one that names more exact items (a
  bench recipe may not), then the lower id.
- A recipe has at most 16 ingredients.
- While the results of the best recipe have no room, the next one starts instead, but only if it takes none of the same
  items and none of the same contents. This holds for bench recipes too. When none can start, the screen says the
  output is full. Once something is taken out of the outputs, nothing starts instead for a minute of loaded time, so the
  room is kept for the best recipe, and the screen says so when that holds another one back. An output emptied less often
  than that may never make room for it. A recipe that would not fit even into empty output slots gets no room kept, and
  the screen says so when nothing else can start.
- Pipes give each item one input slot. A pipe starts a new one only if the recipe could then be made from one full
  stack of each item known there: the offered one, those in the slots and the items the recipe names (an ingredient by
  item, or by material with its linked item). So 40 gold and 40 of any metal at 64 to a stack take gold only once a
  second metal is known, and two bars that serve the same ingredient never block each other. An ingredient that no
  known item serves (some tags and resource types) is given a slot of its own. A stack that already lies there is
  always filled up. Bench recipes and listed ones follow the same rule.
- One ingredient may be made up from several items in several slots, such as 80 of any metal from 64 gold and 64
  iron. Each item still gets only one slot from pipes, so 80 of any metal does not start while only iron is on offer,
  and a recipe that needs more than one stack of one item is filled by hand. Pipes bring nothing while no such choice of items exists.
  The search for that choice is cut off after 2,000 steps and then answers no, which only a recipe with very many
  overlapping ingredients reaches; the log names such a recipe. One question of a
  pipe takes at most 10,000 steps over all recipes; those left out are asked first the next time. A player can still fill such a recipe by hand if it
  fits. Pipes also bring nothing for a recipe with a result that has no item.
- A pipe asks each such question once a tick and keeps the answer until the next one, also a search that was cut off. A
  change of an addon list or of the machine's upgrades or tier is asked about at once.
- A container or tank of another mod that throws is left out alone and logged; the rest of the line goes on. A tank that
  throws while it takes counts as having taken all it was offered, so that nothing is doubled, and it is left alone for
  1, 2, 4 and then 8 seconds. A container that throws halfway through a move keeps nothing back from us: what had already
  arrived stays where it is.
- The log names a listed recipe, once for each machine type, only when it can never run through pipes there: it names
  more different items by id than the machine has input slots, or more of one of them than its stack holds.
- With several recipes, a pipe can start a slot for one whose other ingredient never comes. The machine then waits
  until a player empties the slot; pipes never take anything back out of an input. The machine's screen and
  `Readout.missing` name what it waits for. A filter on the pipe face that feeds the machine prevents this, if it lets through
  only what one recipe needs.
- A recipe or fuel that causes an error is skipped, and logged once for each kind of error; the others go on. A machine
  type whose recipes cannot be listed gets nothing from pipes.
- A recipe with a result the game does not know is left out.
- The upgrade value `technicalcore:chance` raises every chance that is not certain, in percent of the chance.

## Recipes with heat

`recipe.needsHeat(celsius)` asks for a lowest temperature and `recipe.givesHeat(joules, celsius)` gives heat off when
the results are delivered. Rotation stays refused.

- A machine takes heat only with `MachineType.power(PowerKind.HEAT)`: the joules of the job come from the heat pipes
  beside it, and only from a line hotter than the temperature of the job. Below it the job waits and keeps its progress.
  Such a machine has no buffer. A recipe with a temperature does not start on a machine that runs on anything else.
- Heat given off goes into the heat pipes beside the machine, on any machine. A line that only takes part keeps the rest
  waiting in the machine. Heat that no line can take at all is lost, and the screen says so. This is the one result that
  does not have to fit: items and contents still all have to.
- A recipe gives heat above 20 and at most 600 °C. With a temperature of its own it gives none hotter than it needs; on a
  machine that runs on heat, a recipe without one gives none.
- The one energy check counts it: what a job pours out and the heat it gives are no more than the contents it uses and
  the power it pays.
- **Items carry no energy in that check, in heat recipes too.** A recipe that turns heat into a fuel item or a charged
  battery can be a loop that makes energy for free: burn the item, pay the heat again. Avoiding that is the job of
  whoever writes the recipe.

## Liquids and gases in recipes

A `RecipeType` can also take contents from a machine's input tanks (`used`) and pour contents into its output
tanks (`made`), with the long constructor:

```java
new RecipeType("Furnace", 500,
        List.of(new RecipeType.Ingredient("Rock_Stone", 1)),
        List.of(new RecipeType.Result("Soil_Sand", 1, 1_000)),
        List.of(new ContentAmount(ContentKind.LIQUIDS, "mymod:oil", 100)),  // used
        List.of());                                                          // made
```

- Add such a recipe through `api.recipes().add(...)` like any other. One put straight into ControlCore's table
  `technicalcore:recipes` is skipped by machines and pipes, with one warning. This guards against mistakes and
  shortcuts, not against hostile code in the same server. TechnicalCore ships no such recipe yet.
- A recipe needs tanks of the right kind, one for each content, large enough as they are with the upgrades in that
  machine. Otherwise the machine does not pick it, and says that a tank is too small when nothing else can run.
- A recipe that would pour out more energy than it takes, counting the power the job pays, is not picked either. The
  machine says why on its screen, and the log names the recipe once.
- **Items carry no energy in this check.** A recipe that turns liquids, gases or power into a fuel item or a charged
  battery can be a loop that makes energy for free. Avoiding that is the job of whoever writes the recipe.
- A pipe puts a liquid or gas into an input tank only if a recipe the machine would run uses it, one tank for each
  content, and never into a tank too small for one job. It takes only from output tanks.
- Pipes bring the items of a recipe that takes contents only while the contents for one job are in the tanks.
- A finished job waits while its output tanks have no room. If an upgrade was taken out and its contents would not fit
  even in empty tanks, they are poured over the size into empty tanks of their kind. No other job starts on top of them.
- A job that pours starts only if everything all running jobs pour fits in the order the jobs are listed. If they
  finish in another order, one may wait for room in an output tank.
- A kind of contents nobody added is named once in the log.

## Ways to name an item

A recipe ingredient and a fuel can name items in four ways, so any mod's iron bar fits:

| From most to least exact | Written as | Fits |
|---|---|---|
| Item id | `"Ingredient_Bar_Iron"` or `ItemMatch.item(…)` | that item |
| Material with its form | `ItemMatch.material("sciencecore:iron", "bar")` | what ScienceCore's `materials().ofItem` says is that |
| Hytale tag | `ItemMatch.tag("Family=Seeds")` | an item with that tag of its own |
| Resource type | `ItemMatch.resourceType("Metal_Bars")` | an item of that type, as in Hytale's recipes |

- An item with data of its own, such as a charged battery, fits none of them.
- An item that fits two ingredients goes to the more exact one, between equals to the one listed first. If that
  leaves another ingredient short and a different division works, that one is used.
- A result can name an item or a material: `new RecipeType.Result(ItemMatch.material(…), 1, 1_000)`. ScienceCore's
  `preferredItem` is asked when the job starts and kept with it. With no item linked the job does not start and the
  screen says so; another recipe that fits may run instead.
- Fuels: `FuelType.of(ItemMatch.resourceType("Fuel_Wood"), 8_000)`. The more exact entry wins, then the higher
  priority and the mod id, and all of them win over Hytale's own burn time. A burner's `fuelItems` are item ids.

## A source with your own code

A source burns fuel unless you give it a rule. Then your code decides how much of its highest power it gives:

```java
api.sources().add("mymod", "mymod:panel", 0, () -> SourceType.of(PowerKind.ELECTRICITY, 200)
        .rule(view -> view.around().openSky()
                ? Share.of(view.around().sunlight())
                : Share.none("mymod.no_sky")));
```

- `Share.of` takes thousandths, 0 to 1,000. `Share.none` takes the key of a text in your language files, and the
  block's screen shows that text.
- `view` holds the position, the owner (null if nobody knows) and what is around the block. Use it only during the call: `around()` throws afterwards and from another thread.
- We ask at most once every 5 seconds, on the thread of the block's world. Several worlds may call the same object at
  once, so keep nothing in it.
- If your code throws or answers null, that block stops at once; if it takes more than 10 ms, it stops after five
  such calls in a row. It keeps
  everything. Admins see it in the Mod Hub card "Lines and machines with a problem" (or `/tc-lines`) and can resume it. It also gets a new try after a restart and when you add
  the entry again. The log names each error once, not once for each block.
- **We cannot stop code that never returns.** An endless loop or a wait freezes the whole world. Never wait for a file,
  a website or another thread in a rule.

`SourceType.turnedByHand(force, topSpeed, pressMillis)` turns a shaft for a while after a player presses the button on its
screen, or after `api.blocks().press(player, at)`. Pressing again before that starts the time again and adds nothing. The
shaft reacts to a press at once, not only every 5 seconds. It takes no rule.

## How strong the sun is

A mod that knows its planets can say it, and solar panels follow:

```java
api.sunStrengths().add("mymod", "mymod:planets", 0, () -> world -> world.equals("mars") ? 0.43 : 1);
```

- 1 is Earth, and every world is 1 while no mod says otherwise. The first entry by priority, then mod id, is asked.
- For open space or a space station where the sun never sets, register a `SunStrength` that overrides
  `alwaysDay(String world)` as well as `of(String world)`. `alwaysDay` defaults to false, so the lambda above still works.
- Both answers come from the same entry and are cached together per world for one second or until the lists change.
  An error or a call longer than 10 ms falls back to 1 for `of` and false for `alwaysDay`, with a warning. An `of`
  answer outside 0 to 100 also falls back to 1. The other answer is still used; `alwaysDay` failures are logged once
  per entry until it changes.
- `around().daylight()` is 1,000 in an always-day world and otherwise follows the time of day. `around().sunlight()`
  is that daylight times the strength, capped at 1,000. A strength of 0 gives no sunlight even in an always-day
  world. `around().openSky()` is unchanged: our panels still need clear sky above them.

## A converter with your own code

```java
api.converters().add("mymod", "mymod:converter", 0, () -> ConverterType.of(1_000, 1_000, 120)
        .kept(800)
        .rule(view -> view.around().openSky() ? Share.FULL : Share.of(500)));
```

- `kept` says how many thousandths of the energy are left after converting, 1 to 1,000. Without it a converter keeps
  900. More than 1,000 is refused, so no converter can make energy.
- The rule is optional and can only slow the converter down. It never handles energy: we take, multiply and give.
- It is asked at most once a second. Everything else is as for a source: the thread, the time limit, and what happens
  when your code fails. A converter that is stopped takes in nothing and keeps what it holds.

An electric heater is a converter too: `ConverterType.heating(watts, celsius)`. It takes at most `watts` from its cables,
keeps all of it, and warms its heat pipes only while they are colder than `celsius`. It has no way to switch around.
`kept` and `rule` work as above.

A boiler and a steam engine are converters too:

- `ConverterType.boiling(water, steam, watts, celsius, waterAmount, steamAmount)` takes heat from a heat pipe hotter
  than `celsius`, and makes one gram of steam from each millilitre of water. It takes no heat without water, without
  room for steam, or for a gas that has no energy value. `kept` says how much of the steam's energy the heat pays for.
- `ConverterType.expanding(steam, steamAmount, force, topSpeed)` turns a shaft with the energy of its gas. It keeps
  900 thousandths unless `kept` says otherwise. A boiler keeps all of the heat unless `kept` says otherwise. Ours keep
  864 (boiler), 400 (steam engine) and 500 (turbine).
- Both take only their own content. A boiler with another liquid or gas inside, or an engine with another gas, does
  nothing and says so.
- If your entry stays under its id but can no longer hold what a placed block has inside, such as a boiler that becomes
  a plain converter, the block is off and keeps everything until an entry that fits is back.

## A machine with your own code

`MachineType.rule(...)` gives a machine a `MachineRule`. `exampleaddon/` has a full one: every tenth job of its press
gives one more, counted in the block's memory, and an upgrade with a value of its own changes how often.

```java
api.machines().add("mymod", "mymod:kiln", 0, () -> MachineType.of("Furnace", tiers, 2)
        .rule(new MachineRule() {
            @Override
            public Next next(MachineView view) {
                return view.block().around().openSky() ? Next.usual() : Next.none("mymod.needs_sky");
            }

            @Override
            public Finish finish(MachineView view, JobView job) {
                return Finish.giveResults();
            }
        }));
```

- `next` answers `Next.usual()` (bench and listed recipes, as without a rule), `Next.job(recipe)` (a job you make up;
  its bench is not looked at, and its ingredients must be in the input slots) or `Next.none(textKey)`. It is asked while
  the machine has room for another job, when its slots, tanks or upgrades changed, and otherwise once a second.
- `share` works as for a source, and says whether started jobs go on and how fast.
- `finish` is asked once when the work of a job is done: `Finish.giveResults()`, `Finish.add(items, contents)` or
  `Finish.waiting(textKey)`, which asks again after a second.
- A job you make up passes the same checks as a listed recipe. Contents that `finish` adds count against what went
  into that job beyond what it already pours; more than that stops the block. So does adding more than the output
  slots or tanks could ever hold. As for recipes, **items carry no energy in this check**: never turn contents or power
  into a fuel item or a charged battery.
- You cannot take results away, and a job or an addition has at most 16 results.
- Pipes know only bench and listed recipes. They bring nothing for a job you make up.
- The thread, the time limit of five slow calls and what happens when your code fails are as for a source.
- `view.block()` has the position, owner, surroundings, item ids in the input slots, tier, the sum of each upgrade
  value and the memory. `view.tanks()` is what the screen shows of the tanks.
- A machine takes an upgrade that changes only values of your own if it has a rule. Name them with your mod id.

## A machine driven by a shaft

`MachineType.rotation(long joulesPerTurn)` lets an electric machine also run on rotation force from a shaft. A
machine of heat or of an addon's power is refused. What an addon can use, our crusher uses too: `technicalcore:crusher` can be driven by a
water wheel, engine or other shaft, with no converter or generator in between. Its draw per second is capped at its
rating, so a shaft and a cable together never give it more than one machine's worth of output: it never runs on both at
once for double output.

- The shaft line must provide enough force to carry the machine (`joulesPerTurn` per turn); too little force stops it
  and the screen says so.
- The shaft sits on both ends of the block's axis, so the machine can be driven from two sides.
- The screen shows its speed, load and force while it is on a shaft, and says why when the line does not turn.
- A gear-driven machine keeps its saved jobs and progress across a restart, and loses nothing when it is broken except
  what its tanks and running jobs hold (as any machine).

**Memory** is what one block remembers, also for rules of sources and converters:
`view.block().memory().read()` and `.write(new SavedData(version, values))`, with maps, lists, texts, numbers and
booleans. Read a whole number as a `Number`: Hytale can give a small long back as an int. Its size is at most 4096: each key and text counts its length, and each value 8 more; writing more stops the
block. It is saved with the block, kept while your mod is missing, and gone when the block is broken. A write is dropped
if the call throws or `finish` adds more than it may. A job you make up that is then refused still keeps it. A rule
that writes a changing value on every call makes the block be saved every time, so write only when something counts.
A job you make up whose results would not fit even into empty outputs is not started.

## A machine of many blocks

`MachineType.shape(...)` gives a machine a shape: what has to stand around its main block. The machine works only while
all of it is there. `exampleaddon/`'s kiln has one, a brick floor of three by three and a brick at each side:

```java
var casing = new Part(new Offset(-1, 0, 0), Set.of("Rock_Stone_Brick"));
var shape = new Pattern(List.of(casing));
api.machines().add("mymod", "mymod:kiln", 0, () -> MachineType.of("Furnace", tiers, 2).shape(shape));
```

- An `Offset` is `(right, up, back)`, seen by somebody who stands in front of the main block and looks at it. The shape
  turns with the block. A main block that lies down or hangs upside down is not complete.
- A `Part` names whole block type ids, any of which may stand there. `Pattern.AIR` means nothing may.
- A pattern has at most 125 parts, each at most 8 blocks from the main block on every axis. The main block is not
  listed. A large block is listed once, at its main cell.
- Only the main block holds anything, and pipes and cables connect to it alone. Breaking a part pauses the machine and
  loses nothing.
- Two machines cannot use the same place. The one that was complete first keeps it.
- Every place must be on land nobody claimed, or in a claim the main block's owner owns or is trusted to build in.
  **A friend who is trusted only through ControlCore's `ClaimFriends` is refused** for now.
- Other protection mods are not asked about parts, because a structure changes no blocks.
- On something that moves, a structure always answers that it cannot tell, so the machine waits.

To look without a machine, ask at any block. It takes no place and changes nothing:

```java
api.blocks().checkShape(at, ownerOrNull, shape).thenAccept(answer -> answer.onSuccess(check -> {
    // check.state(): COMPLETE, NOT_COMPLETE or CANNOT_TELL; check.wrong() and check.unread() say where
}));
```

`CANNOT_TELL` means something could not be read, such as an unloaded area. Do not treat it as not complete.

## A kind of power of your own

```java
api.powerKinds().add("mymod", "mymod:mana", 0, () -> PowerKind.of("Mana", "J"));
```

- Lines, sources, stores, converters, machines and users name it by its id. It is shared as electricity is, unless you
  give it a `LineRule`. We check every answer of the rule; one that makes energy moves nothing and pauses that line.
- `ConverterType.between(from, to, kept)` turns one kind into another and never gives more than it took.
  `ConverterType.heating(..).kind(..)` and `ConverterType.of(..).kind(..)` run a heater or a shaft converter on your kind.
- `MachineType.power(id)` runs a machine on it. **That power pays for items only:** such a machine pours no more energy
  into its tanks than it took from them, so your kind never turns into steam without a converter you declared.
- Two mods that use one id share that power on purpose: the entry with the higher priority, then the mod id, gives the
  rule. A mod id is only a string, so this guards against mistakes, not against a hostile mod. Our ids
  `technicalcore:electricity`, `technicalcore:heat` and `technicalcore:rotation` mean what we say they mean, whatever is
  added under them.
- While your mod is missing, its blocks are off and keep what they stored.
- Stored power is saved with its kind. If an entry later names another kind, its placed blocks that hold power stay off,
  say why and keep their data; they work again when the old kind is back. A save from before this names no kind and is
  read as electricity (a heated cable as heat).

## A block that uses power

A lamp, a gate or a charger:

```java
api.users().add("mymod", "mymod:lamp", 0, () -> UserType.of(PowerKind.ELECTRICITY, 50, new UserRule() {
    @Override
    public long wants(BlockView view) {
        return view.around().daylight() == 0 ? 50 : 0;
    }

    @Override
    public void got(long joules, BlockView view) {}
}));
```

Its `Kind` is `User`. `wants` is asked at most once a second, and answers 0 to what its watts give in one second.
`got` tells what it took since the last time; those joules are used up, also if the call throws.

## A block that breaks or places blocks

```java
api.diggers().add("mymod", "mymod:quarry", 0, () -> DiggerType.of(
        DiggerType.Action.BREAK, PowerKind.ELECTRICITY, 500, 2_000)
        .rule(view -> Dig.at(0, -1, 0)));
```

Its `Kind` is `Digger`. Without a rule it works on the block its top points at. A `DiggerRule` chooses another place, at
most 5 blocks away and in the same chunk, or says why it waits (`Dig.wait`).

The change itself is ours, and goes through ControlCore as the block's owner: claims and other mods can refuse it.
While the owner is away (not in that world), the game has no event to ask other mods about a placement, so only claims
and ControlCore's block guards are asked then; a break still raises the game's block damage event. Your
rule cannot act as anybody else. It never breaks containers, machines, crops, unbreakable blocks or a block something may
rest on, never places an item with data of its own, and works only in land its owner has claimed.

## A block that collects dropped items

A collector (`technicalcore:collector`) pulls dropped items lying within 4 blocks into its own item slots, like a chest
that gathers what players drop nearby. It uses no power.

- A collector without an owner takes nothing.
- It takes only items lying at a place where its owner may build: it asks land claims about where the item lies, not
  where the collector stands. An error in a claim question means it takes nothing.
- Two collectors never take the same item twice.
- It looks at most twice a second.
- It takes only what fits in its slots and leaves the rest lying with the right count.

The collector is built into TechnicalCore. There is no list for it, so an addon cannot add its own. Pipes can take items
out of it but cannot put any in.

## Wireless power

`technicalcore:power_sender` and `technicalcore:power_receiver` are built into TechnicalCore as entries of the store list;
their behaviour is built in, so an addon cannot add its own sender or receiver. `BlocksApi.setSignalFrequency` chooses their
frequency and `sendingFrequency` reads it. A readout with the reason `technicalcore.wireless.*` says why nothing crosses.

## Sorter

A sorter (`technicalcore:sorter`) moves items from plain chests touching it to plain chests within 8 blocks that already
hold the same item. It needs no power. A chest touching any sorter is never a destination. It takes nothing without an
owner, uses only chests where the owner may build, and never loads a chunk or rolls a chest's loot. It is built into
TechnicalCore: an addon cannot add its own.

## A block that gives a signal

```java
api.signals().add("mymod", "mymod:daylight", 0, () -> SignalType.of()
        .rule(view -> view.sun() > 0 ? Signal.ON : Signal.OFF));
```

Its `Kind` is `Signal`. Without a rule the block is on while its state is `On`, as our switch. A rule runs on the world's
thread about every 10 seconds for each listening machine, so it keeps and changes nothing; if it throws, answers nothing
or is slow five times in a row, the answer is `Signal.UNKNOWN` and the machine waits. A machine reaches a signal block
only as far as the server's `signal-reach` setting, and a private one only for its owner and whom they trust.

`api.blocks().signal(at)` reads what a signal block says, from any thread. It checks no claim and no privacy: it is for
mods, not for players.

## A source that burns your own things

```java
api.sources().add("mymod", "mymod:burner", 0, () -> SourceType.of("technicalcore:electricity", 1_000)
        .burner(new SourceRule() {
            public Share share(BlockView view) {
                return Share.FULL;
            }

            public Optional<Fuel> nextFuel(BlockView view) {
                return view.items().contains("mymod_rod")
                        ? Optional.of(Fuel.item("mymod_rod", 60_000))
                        : Optional.empty();
            }
        }));
```

- `burner` burns what `nextFuel` names instead of Hytale's fuel. `heating` and `turning` sources can use it too.
- We take one of that item out of the input slots and make exactly those joules from it. `view.items()` has the ids of
  what is in the input slots.
- A fuel must burn for at least a second at the source's power, or the block stops.
- Name what it burns with `.burner(rule).fuelItems("mymod_rod")`, so that pipes bring those. Without this a pipe
  brings a burner nothing.
- A new fuel may be asked for as soon as the last one is burnt, at least 1 second apart. The 5 seconds between
  calls hold for `share` and for a `nextFuel` that had nothing.
- A fuel's container, such as a bucket, is not given back yet.
- The item is matched by its id only, so a damaged or charged one burns like any other.
- A share below 1,000 makes the fire burn slower. Nothing is wasted.

**Liquid fuels.** A liquid is a fuel when ScienceCore knows its `sciencecore:higher-heating-value-volume`: add the
material with that value there. Its material id is the liquid's id in pipes and tanks. TechnicalCore reads the value each time it burns some,
and counts the liquid as worth at least that in the recipe energy check. `SourceType.fuelTank(millilitres)` gives
your own source the tank our engine, generator and firebox have: pipes fill it and never drain it, and it burns
before the fuel slot. Only a source without a `rule` or `burner` that is not turned by hand can have one. The
tank and what is in it show in `Readout.tanks()`.

`SourceType.faster(times)` makes a source that burns Hytale's fuel, and turns no shaft, burn it that many times as fast
for that many times the power. Its buffer grows with it and a fuel still gives the same energy.

## Heat lines

A heat pipe is a line: `LineType.of(PowerKind.HEAT, joulesPerDegree, watts).loses(milliwatts)`, where `loses` is what one
pipe gives the air each second for each degree it is warmer than the air. A heat source is
`SourceType.heating(watts, celsius)`: it burns fuel unless you give it a rule, and gives only while its line is colder
than `celsius`. A boiler takes heat out of a line. The readout of a block that makes heat
has the highest it reaches in `topCelsius()` (for a boiler, the temperature it needs more than), and in
`celsius()` the temperature of the hottest line connected to it, or null without one. The readout of a heat pipe has
the temperature in `celsius()`, the line's
joules in `energy()` and a `capacity()` of 0, because a warm pipe is never full. Temperatures are whole degrees. Saved
heat is whole joules, so sharing it out can leave one pipe warmer than the line by at most 1 degree divided by its
joules per degree.

A broken heat pipe takes its share of the line's heat into the air, and the other pipes keep their temperature. Joining lines evens the temperature out at once,
and nothing a player does to a line makes a pipe hotter than the hottest one was. Electricity differs: a broken cable
gives its energy to its neighbours.

Our lava collector is a source that is asked at most every 5 seconds, so it may give heat for up to 5 seconds after the
lava is gone, and then what is left in its buffer.

## Tanks, pipes and kinds of content

Items, liquids and gases are kinds of content. Add your own to `contentKinds()` with
`ContentKind.of(nameKey, unit, perUnit)`: `L` and 1,000 shows millilitres as litres.

```java
api.tanks().add("mymod", "mymod:gas_tank", 0, () -> TankType.of(ContentKind.GASES, 8_000_000));
api.pipes().add("mymod", "mymod:gas_pipe", 0, () -> PipeType.carrying(ContentKind.GASES, 500_000));
```

- A tank holds one content of one kind. Liquids are counted in millilitres and gases in grams. A tank cannot be of
  `ContentKind.ITEMS`.
- Ids of kinds that start with `technicalcore:` are ours: another mod's entry under one is skipped.
- A pipe moves a kind at the rate it names for it, and moves no kind it does not name. It never moves one kind into a
  container of another. Ours moves items, liquids and gases.
- Buckets work only with liquid tanks.

### Big Tank

`technicalcore:big_tank` (`TechnicalCore_Big_Tank`) stores one liquid in its main block. It takes seven
`technicalcore:big_tank_casing` (`TechnicalCore_Big_Tank_Casing`) blocks placed by the main's owner. The fixed
2×2×2 pattern turns with the main; it checks the owner's build rights and does not load chunks. Filling requires
a complete shape. Pipes and buckets can drain through the loaded main even when the shape is incomplete, subject
to the usual tank use rights. All main faces share a single store, set to eight ordinary tank capacities up to
`TankData.MOST`. Casings have no inventory, screen or port. Ordinary tank saves and items are unchanged.

Supported break, damage and placement guards refuse to change the main or a casing needed by a possible tank
with liquid. An unreadable possible main also causes refusal, including for admins. This is checked against live
amounts regardless of the shape's current state or which positions it holds. Hytale 0.8.3's actorless damage
(including the explosion path) and metadata-sensitive recipe matching were read in code and checked against the
installed jar where applicable; they have not been seen in game. Direct block writes can bypass the guards.
ControlCore asks before a break is prepared and does not ask again at finish, as read in ControlCore 0.27.
ControlCore 0.27 also refuses machine breaks of stateful blocks before calling guards, even if the tank is empty.
An admin can open a main with unreadable data or an unregistered liquid and choose **Discard invalid contents**
then **Confirm emptying**. The action checks the live block and eligibility again and records the actor, world,
coordinates and discarded data in ControlCore History. An unreadable save is copied as BSON Extended JSON to
`technicalcore-big-tank-backups/` under the world's save folder before any change. If the copy or history entry
fails, the tank stays as it was. Unreadable contents and old access settings cannot be inferred; after emptying
such a save the tank remains private with no owner and an admin can remove it.

Observed forced removal of a main hands off one tank item. Its data carries the liquid, or carries unreadable data
unchanged, and a casing never carries the main's liquid. Chunk unload does not drop an item. A removal Hytale does
not report cannot hand anything off; this includes removal to air of a stored, non-ticking holder in the Hytale
0.8.3 source, not seen in game. There is no extra guarantee across a hard crash. A filled item restores the same
liquid with unchanged prices; the normal load rule below still applies if its energy value changed. Neither Big
Tank recipe takes a filled main, and Hytale keeps differently tagged items in separate stacks (matching and stacking
read in Hytale 0.8.3 code, not seen in game).

### Energy in a content

A content that carries energy, such as steam, has one value in joules for each counted unit:
`api.contentEnergies().add("mymod", "mymod:plasma", 0, () -> ContentEnergy.of(5_000))`. The list's entry id is the
content id. Every block of ours uses that one value on both sides.

- The first value read for a content stays until the server stops. Closing, replacing or outranking the entry works
  after the next restart.
- A tank saves the value its content was stored with. After a restart with a higher value the amount shrinks, so the
  energy does not grow. With a lower value the amount stays. Without an entry the content keeps its old value.
- Content that was stored without a value carries no energy and never gets any, also when a mod that prices it is loaded
  later. Mixed with priced content, the whole tank loses its value. An engine uses such a gas up and gets nothing; a
  boiler holding it waits until it is emptied.
- A bucket keeps no value, so it cannot fill from, or empty, a liquid that carries energy.
- What pipes move is saved every 5 seconds, one area apart from another. A crash can lose or double what moved since
  then, the same limit as for energy.

## Saved fields of note

| Field | Where | Holds |
|---|---|---|
| `Heat` | a boiler's data | joules of heat taken in, not used yet |
| `Opened` | a steam engine's data | joules taken out of its steam, not used yet |
| `Tanks` | a machine's data | what each of its tanks holds |
| `Chances` | a job in a machine's data | the chance of each result, in thousandths; gone once rolled |

Older data has one `Joules` field instead of `Heat` and `Opened`. With water saved beside it, it is read as a boiler's
heat, and with a buffer and no water as an engine's. With neither it cannot be told apart: the block stays off with its
data kept, and only admins can touch it.

## Renaming your entries

A placed block or item saved under a type that no entry has any more is taken over by the block it is in, with its
owner and access, if it has everything that kind of block saves; anything else in it is dropped at the next save.
Otherwise it stays unreadable. While the old type still has an entry of the same kind, data saved under it stays
unreadable too, and only admins may use the block, its owner included. So when you rename a type, take the old id
out: if a mod adds the old and the new id together, renamed blocks stay off. A block that takes over data without a place for fuel already burning loses that fuel.

A machine's run setting and switch can be read and set, as on its screen:

```java
api.blocks().switches(player.id(), at).thenAccept(found -> found.onSuccess(list -> offer(list)));
api.blocks().setSwitch(player.id(), at, chosen.at());   // null for no switch
api.blocks().setRun(player.id(), at, Run.WITH_SIGNAL);
api.blocks().signalSetting(at);                         // the setting and where the switch stands
```

- With a player, the checks are those of the screen: the player may change the machine and may use the switch.
- Without one (`setRun(at, run)`, `setSwitch(at, place)`, `switches(at)`) your mod acts for itself: no right to change
  the machine is asked, so ask yourself whether you should. The switch must still be a signal block within
  `signal-reach` that the machine's owner may use. A machine without an owner gets no switch.
- Use `frequencySwitches(player.id(), at)` to list frequencies, `linkFrequency(player.id(), at, id)` to link a
  machine, and `setSwitchFrequency(player.id(), at, id)` to bind a switch, stock sensor or addon signal. Pass `null`
  to clear either; the sender also accepts an empty string. Each operation has a variant without a player for mods
  acting on their own. Do not expose private names from that listing to players.
- A link is heard at any distance on the same world grid. The machine needs an owner; a sender without an owner can
  use public frequencies. A private frequency works only for sender and machine blocks owned by its owner. The
  player variant also checks the viewer's frequency rights, including for admins. An unavailable frequency or
  a frequency without a readable, loaded sender pauses machines set to run with or without signal. If any sender
  is on, the signal is on; otherwise a readable off sender makes it off. A failed lookup never clears the saved id.
- `signalSetting(at).frequency()` gives the listening id or `null`. The wrench copies a machine's listening id,
  which is checked again on paste. A picked-up machine keeps the id among its settings and placement checks the
  new owner's rights. Switch and stock sensor sender bindings are carried by their dropped item, and placement
  checks the frequency again for the new owner. One that ControlCore cannot find keeps its saved id and sends
  nothing until it is found again; only one that is found and that the new owner may not use is cleared and the
  placer is told; the private name is never shown. If the frequency list cannot be read when the block is placed,
  the saved id is kept and never erased. The Hytale placement and chunk unload paths were read in source, not
  tested in game.
- `signalSetting` checks nothing about who asks, like `read`.

A stock sensor is a `Signal` block (`technicalcore:stock_sensor`) and uses the same machine link as a switch.
Addons can register their own with `api.signals().add("mymod", "mymod:stock_sensor", 0, SignalType::stockSensor)`.
Use the machine page and give the block an `On` state to show when its signal is on.
Mods can use the sensor's screen operations on behalf of a player:

```java
api.blocks().stockSensor(player.id(), at);                  // Result<StockReading>
api.blocks().setStockThresholds(player.id(), at, 10, 40);   // Result<Void>
```

Both calls return futures and use the player's current reach, claim, protection and private-block access. Setting
thresholds also requires change rights; trusting a player to use the sensor does not grant those rights.
`StockReading` includes both thresholds, the watched face and position when known, whether it is a tank, and the
current signal. A null `amount()` means unreadable or absent; it is not zero. Divide `amount()` by `perUnit()` to
get the amount in `unit()` (chest amounts are item counts with `perUnit() == 1`). The thresholds are whole numbers
in shown units, `0 ≤ low ≤ high ≤ 1,000,000,000`; comparison uses the full stock amount, including fractional tank
units. Reading does not update the saved signal latch. The world step reads it twice a second (at once after new numbers), using the sensor owner's rights
on the target, including `guardPipes()` guards, without applying the admin switch for removing items from chests.

The wrench is also open to mods. `copySettings` gives the closed faces, sides, run setting and switch of a block, and
`pasteSettings` gives them to another, both with the player's rights checked. The `Pasted` answer says what that block
could not take. The owner, the private setting, the trusted list and upgrades are never copied, and a switch is only
taken in the world it was copied in.

```java
api.blocks().copySettings(player.id(), from).thenAccept(copied -> copied.onSuccess(
        settings -> api.blocks().pasteSettings(player.id(), to, settings)));
```

## Reading and changing placed blocks

```java
var at = new BlockAddress("default", new BlockPos(10, 64, -3));
api.blocks().read(at).thenAccept(answer -> answer.onSuccess(readout -> show(readout.energy())));
api.blocks().setFace(player.id(), at, Face.UP, false).thenAccept(done -> done.onFailure(this::explain));
```

- Every call answers later, because a block may only be touched on its world's thread. Never wait for the
  answer with `join()` on a world's thread: that world would wait for itself.
- `trust(player, at, other)` and `untrust(player, at, other)` change who else may use a private block, as its owner or
  an admin: up to 16, and only somebody online can be added. `readout.access().trusted()` is the list.
- `read` also shows private blocks. Check `readout.access()` before you show one to a player.
- A change acts for a player and passes the same checks as a click on the screen: in the same world, within
  7 blocks, the owner or an admin, and paid with what the player carries.
- A player can set each face of a machine apart for each thing that crosses it: items, liquids, gases, its power and
  heat. `readout.sides()` says what each face lets through. `setFace` still opens or closes a whole face and forgets
  what was set on it.
- `press` turns a hand crank and `resetFuse` closes an open fuse. Everyone who may use the block can make these two
  changes, and `emptyBucket` and `fillBucket`.
- Every call that takes a player first asks claims and protection mods whether that player may use the block, as
  opening its screen does. A refusal is `Machine.NotAllowedThere`, or `Machine.StockNotAllowed` for the two stock
  sensor calls.
- An open fuse reads `Readout.State.FUSE_OPEN`. Its `turning()` holds the load and engine force of the moment it
  opened, with speed 0. The state is new after 0.1.0, so a `switch` over every state needs a branch for it.
- `setMode` names the direction you want, so calling it twice is safe.
- `setPipeFace` replaces the whole setting of one face: its mode and its filter. To pull or push, the player must
  also be allowed to use the block beside that face, or the answer is `Machine.NotAllowedThere`.
- A filter entry is an id, `#Family=Value` for an item tag or `#Name` for a resource type. `Filter.withAmount` gives
  an entry an amount in counted units (pieces, millilitres, grams): a pushing face fills up to it, a pulling face leaves
  it behind. `PipeFace.withPriority` (-9 to 9, higher first) is for a pushing face and `withSpread` for a pulling one.
  Priority is a preference: a full or refusing target lets the next one have the items.
- `Filter.withKind` names the content kind of a liquid or gas entry; its amount is then shown in that kind's unit, and
  without it as counted. `Filter.withSource` keeps the item a tag entry was chosen from, so the screen can offer that
  item's other tags.
- A filter knows a full bucket by its liquid. `sciencecore:water` lets through water between tanks and full water
  buckets between chests; the item id of the full bucket matches nothing.
- `emptyBucket` and `fillBucket` move one whole bucket, 1,000,000 millilitres, between the player and a tank, or nothing.
- Liquid amounts in the API and in saved data are millilitres. Screens and settings show litres.
- `readout.jobs()` lists the running jobs of a machine: what each makes, what it pours out and how far it is.
- `readout.contents()` is what is in a tank, and null for every other block. A liquid id is `modid:name` in lower
  case, such as `sciencecore:water`. It may name a mod that is gone, so show the id if you do not know it.
  Names come from ScienceCore's `api.materials()`, where a mod also adds its own liquids. We read no values from it.
- `readout.pipe()` holds only the faces that differ from `PipeFace.CONNECT`.
- `readout.turning()` is null for a block that is not on a shaft, and for one that was just placed.
- Refusals come back as an `Error` with a code such as `Machine.NotOwner`, `Machine.TooFar` or
  `Machine.Gone`. After `Machine.NoAnswer` the change may still happen, so read the block before you retry.
- Only loaded blocks of the world itself are found. An address with a `grid()`, a block on something that moves, answers
  `Machine.Gone`. Events do name such blocks. The grid is another one after a restart, so do not save it.

## Protection mods: what pipes may touch

A pipe works while its owner is away, so no player event tells you what it does. Add a guard in your `setup()`:

```java
Subscription guard = api.guardPipes("myclaims", use -> claims.mayUse(use.owner(), use.block()));
```

- It is asked about both ends of every move, our own blocks included, and when a player sets a side to pull or push.
  One refusal is enough.
- It runs on the thread of the block's world, and several worlds may ask at once. Answer fast and never wait.
- `use.owner()` is null if nobody knows whose pipe it is.
- On something that moves, `use.block().grid()` is not empty, and the position is the one on that thing, not in the world.
- An error in your guard counts as a refusal and is logged once with your mod's name.
- Close the subscription in your `shutdown()`.

Without a guard we ask only once, when the side is set, by sending Hytale's `UseBlockEvent.Pre` for that player. A claim
made later, or a chest placed later beside that side, is then not protected. Admins can turn off "Pipes: may take items
out of chests" in the settings, which works at once.

## Using it from another mod

1. **Repository and dependency** (GitHub Packages needs a token with `read:packages`):

   ```kotlin
   repositories {
       maven {
           url = uri("https://maven.pkg.github.com/OFA-Tech/TechnicalCore-HytaleMod")
           credentials {
               username = providers.gradleProperty("gpr.user").orNull ?: System.getenv("GITHUB_ACTOR")
               password = providers.gradleProperty("gpr.key").orNull ?: System.getenv("GITHUB_TOKEN")
           }
       }
   }
   dependencies {
       compileOnly("net.ofatech:technicalcore:0.1.0")
       vineImplementation("net.ofatech:technicalcore:0.1.0") // run it in your dev server (not vineMod: see docs/platforms.md)
   }
   ```

   Until a release is published, run `./gradlew publishToMavenLocal` in this project and use
   `mavenLocal()` in the other mod instead of the GitHub Packages repository. Once releases exist you
   can also download the jar and use `compileOnly(files("libs/TechnicalCore-0.1.0.jar"))`.
2. **Manifest.** Use `manifest_dependencies = OFATech:TechnicalCore=>=0.1.0`, or
   `manifest_opt_dependencies` if your mod should work without it.
3. **Code.**

   ```java
   @Override
   protected void start() {
       TechnicalCoreApi.find().ifPresent(api -> {
           api.events().subscribe(PlayerJoined.class, event -> onJoin(event.player()));
       });
   }
   ```

   `get()` throws if the mod is not loaded or not set up yet; `find()` returns empty instead. With an
   optional dependency, keep calls to our classes in a separate class that you only touch after
   `PluginManager.get().getPlugin(PluginIdentifier.fromString("OFATech:TechnicalCore"))` is non-null.

## Rules for maintainers

- Only interfaces and the provider live in `api`. Add a method to the interface and implement it in
  the service; never copy models.
- Everything public in `api` (and the `domain` types it exposes) has Javadoc.
- Semantic versioning on `TechnicalCoreApi.VERSION` and the mod version. Removing or changing a method is
  a major version bump; adding one is minor.
- The API is published at the end of `setup()` and withdrawn at the start of `shutdown()`.

## Publishing

`maven-publish` publishes `net.ofatech:technicalcore` (the plugin jar plus sources and javadoc). The
artifact id is `mod_id` in lower case, the repository is `github_repository` in `gradle.properties`.

Pushing a `vX.Y.Z` tag runs `.github/workflows/release.yml`, which publishes to GitHub Packages and
attaches the mod jar to a GitHub Release (see "Releasing" in the README).
