# Changelog

## Unreleased

### Fixed

- On a machine page the slots covered the bottom of the "Items inside" label.
- The titles of the machine, pipe and problem-list windows sat against the left edge. They are now centred, as on
  Hytale's own windows.
- A long state text on a machine page, such as an open fuse's, was cut off. It now goes on to a second line.
- The block placer put a filled bucket, mug, tankard or watering can down as a block instead of keeping it in its
  slot. 0.1.0 has this fault.
- Fixes cables and pipes that could not be placed by hand: Cable, Reinforced Cable, Pipe, Heat Pipe and Reinforced Heat
  Pipe showed the preview but placed nothing. 0.1.0 has this fault.
- A screen left open no longer works after the land is claimed: every click that changes or moves something asks claims
  and protection mods again. Looking still works. 0.1.0 and 0.1.1 have this fault.
- Machine pages leave more room under "Your items", so the first row of slots does not cover it.
- For other mods: every `BlocksApi` call that takes a player now asks claims and protection mods first, as opening the
  screen does. Without it a mod's call could get a player past a land claim. 0.1.0 has this fault.

- Fixes a crash of the whole world when land unloaded. 0.1.0 has this fault.
- The crusher also mills 10 wheat into 1 flour, and saws a tree trunk into 1 plank block for each of the 11 woods
  Hytale has planks for, at the rates of Hytale's own benches. Not tried in the game.
- Fixes a screen text key the game could not read, which stopped players from joining any world. 0.1.0 has this fault.
- Needs ScienceCore 0.3.0 or newer: the heat in steam now comes from its values for water. Machine output does not
  change.
- **Electric tannery**: makes what Hytale's tannery makes, on electric power (`tannery-watts`, 500 W) and without fuel.
  1 Tannery, 4 Copper Bar and 4 Iron Bar make one. Not tried in the game.
- **Fuse**, a new shaft part: when its line stays overloaded for 10 seconds it cuts off the part the engines cannot
  carry, shows a gap and waits to be reset by hand. 2 Iron Bar and 1 Copper Bar make one. Not tried in the game.
- **Power Sender and Power Receiver**: power without cables over a ControlCore frequency, between your own loaded blocks in
  one world, with 10 % lost on the way (`wireless-loss-percent`) and 2,000 W per block (`wireless-watts`). 6 Copper Bar and
  4 Iron Bar make one of either. Not tried in the game.
- For other mods: `BlocksApi.resetFuse` and the readout state `FUSE_OPEN`. A `switch` over every readout state needs a
  branch for it.
- A block breaker, block placer, electric heater or Power Sender with no power now says it is waiting for power instead of "Ready".

## 0.1.0 - 2026-12-27

The first release of TechnicalCore, a **beta**: power, pipes and machines for Hytale, made so that machines from
different mods can work together.

- **Needs:** a Hytale 0.8.3 server (`>=0.8.0 <0.9.0`), Java 25,
  [ControlCore](https://github.com/OFA-Tech/ControlCore-HytaleMod/releases) 0.29.0 or newer and
  [ScienceCore](https://github.com/OFA-Tech/ScienceCore-HytaleMod/releases) 0.2.0 or newer.
- **Not tried in the game.** Everything here is built and checked by automated tests only. Expect faults.
- **Back up your world first**, then put the three jars in the server's `mods` folder.
- More: [README](https://github.com/OFA-Tech/TechnicalCore-HytaleMod/blob/v0.1.0/README.md),
  [what still has to be checked in the game](https://github.com/OFA-Tech/TechnicalCore-HytaleMod/blob/v0.1.0/docs/in-game-checks.md),
  [the API for mod authors](https://github.com/OFA-Tech/TechnicalCore-HytaleMod/blob/v0.1.0/docs/api.md).

### Added

- Admins can confirm emptying Big Tanks whose save is unreadable or whose liquid is no longer registered. Unreadable
  saves are copied to the world folder first, and the action goes in ControlCore History. Forced removal the mod sees
  drops a main with its contents, including unreadable data; chunk unload leaves it in place. Not tested in game.
- A 2×2×2 Big Tank holds one liquid with eight times the ordinary tank capacity, up to the save limit. It fills only when complete and drains through the main block even when incomplete. Normal break, damage and placement guards refuse changes to filled tanks and their casings. The new blocks and recipes have not been tried in game.

- World mods can mark open space and space stations as always-day through `SunStrength.alwaysDay`. Solar panels
  there ignore night on the clock, but still need clear sky and give nothing at zero sun strength. Not tested in game.
- A sorter moves items from chests touching it to chests within 8 blocks that already hold the same item, with no
  power. A chest touching a sorter never receives, and both chests must be where its owner may build. Not tested in
  the game yet.
- Pipes fill and empty Hytale's tannery and campfire, as they do its furnace. The salvage bench stays by hand. Not
  tested in the game yet.
- A smelter that runs on heat, not electricity: it melts copper, iron, gold, silver and cobalt ore (crushed too)
  into bars, each above its real melting point, with the heat values read from ScienceCore. Its page shows the real
  heat, the pace and which ores it cannot melt. Admin settings `smelter-watts` and `smelter-pace`. Not tested in
  the game yet.
- A collector pulls dropped items lying within 4 blocks into its 24 item slots, like a chest that gathers what players drop nearby. It uses no power: a collector without an owner takes nothing, and it takes only items lying where its owner may build (claims are asked about where the item lies, not where the collector stands). Two collectors never take the same item, it looks at most twice a second, and it takes only what fits. Not tested in game.
- A stock sensor watches one touching chest or tank. It turns on below the low threshold, off above the high one, and appears in the machine's switch list. Its page and API show the stock and let the owner set both numbers. Not tested in game.
- A crusher can be driven directly by a shaft (water wheel, engine, …) as well as by electricity. Too little force stops it and the screen says so; the electric crusher keeps working, and one crusher never runs on both at once for double output. Not tested in the game yet.
- The crusher turns each of Hytale's ten ores into 2 crushed ore, and a furnace turns each into a bar.
- Salvaging a copper sickle no longer gives copper ore, so crushing cannot turn one bar into two. Another recipe that makes metal from nothing is named in the server log.
- Batteries, generators and tanks keep their closed sides when picked up. Cables and pipes do not, so they always stack.
- Second tier, four times as strong: reinforced cable (a line runs at its weakest cable), battery, generator
  (burns four times as fast, so a fuel gives the same energy) and heat pipe.
- A crusher, which grinds cobblestone into gravel and gravel into sand, and an alloy smelter, which makes 2 bronze
  bars from a copper bar and an iron bar. Both run on electricity and take upgrades. Not tested in the game yet.
- A machine you break keeps its closed sides, side settings, run setting and switch in its item. Placed again,
  the switch is linked only if you could link it by hand there; if not, the link is dropped and you are told.
  Its contents still drop, and its stored energy is still lost.
- A wrench. Left click copies a machine's closed sides, side settings, run setting and switch; right click pastes
  what fits another block and says what was left; crouch and right click opens or closes a side. Only who may change
  the machine can use it on that machine. Other mods have `copySettings` and `pasteSettings`.
- The owner of a private block can let up to 16 other players use it, from a **Trusted players** button on its screen.
  Their pipes and signal links count too. They cannot break or change it. Mods can do the same (`trust`, `untrust`).
  Saves are new, so an older version refuses them. Not tested in the game yet.
- Every block that looked like a plain cube or shared another block's shape has its own model, made of Hytale's
  textures, and the heat pipe is copper so it differs from the cable. Every item also has an icon of its own, borrowed
  from Hytale, and the radiation medicine is an iridescent bottle. Not seen in the game yet.
- Radiation medicine, made at the alchemy bench and drunk like a potion: one drink makes the radiation sickness one step
  milder. With nothing to treat it is kept. It shares the wait of Hytale's health potions.
- A switch: use it to turn it on or off, crouch and use it for its page. A private switch is for its owner and whom they trust. A machine's page
  sets when it runs (always, with signal, without signal, never) and picks its switch from a list. Mods can read and set both, and add their own signal blocks (`signals()`), and a setting says how far a
  machine reaches one (`signal-reach`). Not tested in the game yet.
- Switches and stock sensors can send on a ControlCore frequency, and machines can listen at any distance in the
  same world grid. Any loaded, eligible sender that is on makes the frequency on. If no sender can be read, the
  machine waits. Private frequencies are for their owner's blocks, and other viewers never see their names on those
  block pages. A picked-up switch or stock sensor keeps the frequency it sends on; placing it again checks the
  frequency for the new owner. One that ControlCore cannot find keeps its saved id and sends nothing until it is
  found again; only one that is found and that the new owner may not use is cleared, and the placer is told.
  Hytale's placement and chunk removal paths were read in source; wireless signals have not been tested in game.
- Pipe filters take tags, resource types and amounts; a pushing side has a priority and a pulling side shares in turn,
  nearest or furthest first. All of it is on the pipe's screen. Pipe saves are new, so an older version refuses them.
  Not tested in the game yet.
- A pulling pipe face can give each named filter entry a set amount: the whole typed set, total at most 256 items, is
  exported to one target inventory, or nothing is. A set larger than the pull rate goes whole and the face then rests.
  The page refuses a total above 256 and shows why a set waits; a picked-up pipe keeps no set amounts. Not tested in
  the game yet.
- Upgrades for energy, capacity, chance and jobs, next to the speed one, with their settings. The
  electric furnace now takes two upgrades. The chance upgrade has no crafting recipe yet.
- Machines of many blocks, for other mods: a machine can need blocks around it, pauses while they are not all there, and
  its screen lists what is missing. Mods can also ask what stands around any block (`checkShape`). Saves of machines are
  new, so an older version refuses them. The example addon's kiln now needs a brick floor and a brick at each side. Not
  tested in the game yet.
- A machine holding only part of a recipe says on its screen what it waits for. Not tested in the game yet.
- A block breaker and a block placer, electric, each reaching the one block its marked side points at. They work only in
  land their owner has claimed, never break containers, machines, crops or a block something may rest on, and ask claims
  and other mods through ControlCore. Addons can add their own (`diggers()`). Needs ControlCore 0.27.0. Not tested in the
  game yet.
- Admins reach the list of stopped lines and machines without a command: ControlCore's Mod Hub has a card for it,
  with **Resume** on each stopped place. Not tested in the game yet.
- `Readout` lists each job of a machine, for other mods. Our screen still shows one bar for all of them.
- Each face of a machine can let items, liquids and gases in, out, both ways or not at all, and have its power and
  heat on or off (heat of a heat machine also in or out only). Saves of machines are new, so an older version refuses
  them. Not tested in the game yet.
- Recipes can ask for a temperature and give heat off, and an addon's machine can run on the heat of a pipe beside it.
  Saves of machines holding heat are new, so an older version refuses them. Not tested in the game yet.
- Other mods can add kinds of power of their own, converters between them, machines that run on them and blocks that
  use power. The example addon adds mana, a crystal and a press. Not tested in the game yet.
- Fixed: stored power never turns into another kind when an addon changes what its block uses. The block stays off and
  keeps it. Saves now name the kind, so an older version refuses them.
- Fixed: an addon's line rule cannot create or lose energy by changing its answer or blocks while asked; our own kinds
  of power cannot be redefined; a failing line is logged once; one slow kind does not pause another.
- Added: a mod can say how strong the sun is in each world (`sunStrengths()`). Solar panels, ours and those that read
  `around().sunlight()`, follow it up to their rating. Without such a mod nothing changes.
- Fixed: an older version refuses a block whose addon keeps a memory, instead of dropping it; a recipe that can never
  fit the outputs no longer holds back another one; a job made up by an addon that can never fit is not started;
  another mod's container that keeps throwing is tried less often; an addon cannot use what is around a block later.
- Other mods can give a machine code of its own (`MachineRule`): it makes up jobs, holds them, adds to their results
  and remembers things per block. Sources and converters remember too. Not tested in the game yet.
- A block whose saved data cannot be read can be used and broken by admins only.
- The base of TechnicalCore: mod identity, runtime, public API entry point (`TechnicalCoreApi`), build and release
  workflows.
- Electric power, not tested in the game yet: a generator, cable, battery, electric furnace, storage crate and speed
  upgrade, with a machine screen, settings and `/tc-lines` for admins.
- Rotating power, not tested in the game yet: a shaft, small and large gear, gearbox, engine, and a converter between
  rotating and electric power. Shafts and gears turn at the real speed of their line.
- Power without fuel, not tested in the game yet: a solar panel, windmill, water wheel and hand crank. Their models are
  placeholders.
- Heat, not tested in the game yet: a heat pipe, a firebox that burns fuel, a lava collector and
  an electric heater. The boiler takes heat out of a pipe. Use a heat pipe to see its
  temperature; the heat blocks show it too, and the highest they reach.
- A high-heat firebox that burns solid fuel with Hytale's burn times. It makes 3,000 W of heat, up to 1,600 °C, as an
  admin setting (`high-heat-firebox-watts`), and takes no liquid fuel. Not tested in the game yet.
- Steam, not tested in the game yet: a boiler that turns water into steam with heat, and a steam engine and a steam
  turbine that turn a shaft with it. Steam carries its energy through pipes and tanks. Their models are placeholders.
- Pipes for items, not tested in the game yet: each side of a pipe joins other pipes, pulls, pushes or is closed, with
  a filter of up to 9 items. They work with Hytale's chests, Hytale's furnace (fuel and ore in, results out; you still switch the furnace on yourself) and our machines. Admins can stop pipes from taking items
  out of chests, and protection mods can refuse every move.
- A tank for one liquid, not tested in the game yet: pipes move liquids between tanks, and its page fills and
  empties water buckets. Its item keeps the liquid when it is broken.
- Gases, counted in grams, move through pipes like liquids (no gas tank block of our own yet), and other mods can add
  kinds of content of their own. A burner another mod adds can name the items it burns, so that pipes bring them.
- Recipes another mod adds can give results by chance, shown on the machine's screen. Not tested in the game yet.
- Liquid fuels, not tested in the game yet: the engine, generator and firebox have a 10 litre tank that pipes fill
  and that burns before the fuel slot. A liquid burns when ScienceCore knows its higher heating value by volume,
  and all of it comes out. Nothing in Hytale or this mod supplies such a liquid yet: another mod has to.
- Recipes and fuels another mod adds can name items by id, material and form, tag or resource type, and a result
  can name a material. Not tested in the game yet. For mod authors: `RecipeType.Ingredient` and
  `RecipeType.Result` have `what()` instead of `item()`, and `FuelType.item()` is now `what()`.
- Machine tanks, and recipes that take and pour liquids and gases; not tested in the game yet. Other mods can add
  such recipes; TechnicalCore ships none yet. A recipe that would give more energy than it takes does not run. Breaking a machine loses the liquids and gases in its tanks and
  running jobs, and its screen says so.
- A machine's screen shows its tanks and what is in them, and says when a finished job waits for room or does not fit.
  A job too large for its tank, after a capacity upgrade is taken out, is poured over the size into empty tanks.
- `PlayerLeft` can come twice for one leave, and is not sent for a connection a newer one has replaced.
- Private machines: only the owner or an admin can change or break them, and nobody else uses them unless trusted.
- API for other mods: add machines, sources, stores and lines of power, fuels, upgrades, converters, pipes and tanks,
  read and change placed blocks, and hear events. `exampleaddon/` shows a complete addon machine.
- Pipes fill the input tanks of a machine and empty its output tanks. Not tested in the game yet.
- A recipe whose results have no room no longer stops another that takes none of the same items or contents. After
  something is taken out, the room is kept for the best recipe for a minute.
- Pipes give each item one input slot of a machine, and cut off a search for what to bring that takes too long.
- A container of another mod that throws is left out alone and no longer pauses the pipe line.
- A machine keeps no room for a recipe that never fits its output, and its screen says why it waits.
- A repeating task goes on after any error, and logs a repeated one at most once a minute.
- A machine with nothing to do does almost no work until something changes for it.
- ControlCore 0.27.0 or newer and ScienceCore 0.2.0 or newer are required. Shared materials now come from
  ScienceCore, with ids like `sciencecore:water` and `sciencecore:steam`.
