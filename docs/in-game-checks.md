# In-game checks

For the one big test after all four mods are built (owner's rule, 2026-12-24). Until then no Hytale server or game runs. Code that compiles and passes its unit tests is **not** listed as working here.

## Already seen in Hytale

Hytale 0.8.3, 2026-12-24, console only, no player, a new world, one battery block of the throwaway plugin in `testplugin/`.

| Question | What the runs showed | Limits |
|---|---|---|
| Does an empty server keep running its world? | Yes. Areas unloaded with nobody online | |
| Does our own data on a block survive its area unloading? | Yes. `energy=1234 burnMillis=5678` came back on every read | One block |
| Does it survive a restart? | Yes. The same values came back after a clean stop and start | One restart, not a crash |
| Is a value written while the area unloads saved? | Only if our code cancels that unload once: the counter then rose by 1 in each of two waits. Without cancelling it stayed at 4 in two waits | Without cancelling, the unload itself was not logged. That it happened is concluded from the same waiting time |
| Is a value written while the server stops saved? | Yes. `stopMark` went from 0 to 1 | One stop, with the area loaded |
| Do the plugin's block files load? | Yes. The log has no error that names `TCProbe` | Nobody has looked at the blocks or the screen in the game |

- The very first `write` stored nothing, because it was sent before the area had been generated. It was repeated. This was a mistake in the test, not in Hytale.
- The second run was stopped early on purpose, after the read that gave the restart answers.

## Still to check

Each row is a guess from the 0.8.3 source. "Steps" are the numbered checks in `testplugin/README.md`. The rows are
in the order to test them. A row keeps its number.

### 1. One person, one sitting: items or energy could be lost (do these first)

Start with rows 13 and 14: without loading blocks and pages nothing else can be checked.

| # | Guess | Steps | If it is wrong |
|---|---|---|---|
| 13 | Hytale loads our block files in `Server/Item/Items/TechnicalCore`, which use its own textures, models and icons for now | Look for errors that name `TechnicalCore_` in the log. Craft all 27 items at the Workbench, place the 26 blocks and read their names | Correct the file the log names |
| 14 | Pressing use on a generator, battery or furnace opens our page (`OpenCustomUI` in the asset file, `TechnicalCore_Machine` in the code), and Hytale accepts `Machine.ui` and `Upgrade.ui` | Open all three and press every button. Then walk 8 blocks away with the page open: it closes and says why. Let another player open a private one: refused | Correct the file the log names |
| 11 | A broken block of ours drops exactly one item of itself. Hytale must drop none, so its asset file names Hytale's own `Empty` drop list. Without a list Hytale drops the block's item | 8 | Correct the asset file, or stop dropping the item in `BlockSystems.Presence` |
| 12 | When another block takes the place of one of ours, for example a battery over a cable, Hytale removes the old one first. `BlockEntity.setBlockEntity` removes and then adds, and a command buffer keeps that order. Hytale refuses a second live block at one position itself (`addBlockReference` throws) | Place a battery over a cable, then break it. The cable and the battery each drop once, and the log has no "There is already a block at" | Let `PlacedBlocks` take the old block out when the new one arrives, and remove a block only if it is still the same one |
| 3 | A custom screen can show real item slots, and a drop names both slots. Only `MachineSlots` and the two grids of `MachinePage` depend on it | 5. Then in the furnace: drag an item in, drag a result out, double-click both ways, and drag an item onto a full output slot, which must change nothing | Open the block's items with Hytale's `ContainerBlockWindow` and keep the rest of our page |
| 4 | A slot filter keeps every item out of an output slot | 6 | Move refused items back to the player |
| 1 | A cable that changes shape keeps its share through `BlockReplaceEvent`, also across the border of two areas | 3 | Cables get one fixed shape at first |
| 24 | Hytale's two buckets (`Container_Bucket`, `Deco_Bucket`) have a state `Filled_Water`, and a full one is an item with its own id that our page can take and give. Only `Buckets` depends on it | Put water into a tank with a full bucket and take it out again, with both buckets and with a full bag: the bucket changes and nothing is lost. Move water between two tanks with a pipe. Break a tank with water and place it again. Hold a full bucket on the pipe's page and add it to a filter: the slot shows the bucket, and full buckets pass between two chests | Correct the names in `Buckets`. If a bucket cannot be swapped from our page, add a bucket slot to the tank |
| 37 | The real item matching and pipes: for a bench recipe and a listed one, pipes never fill two input slots with two items of one ingredient or with the first items of two recipes, a slot filled by hand with something else is respected, and a bench recipe or fuel that causes an error is logged once while the others work | Push two kinds of bar, then the second ingredient, into a furnace by pipe; put a useless item in one input slot and push again | Correct `HytaleBlockHost.pipeSide`, `candidates` or `subject` |
| 7 | Our machine makes the same things as Hytale's furnace. Also try a recipe that takes any item of a kind, and put a non-fuel item such as stone into the generator: it must not burn | 9 | Correct `HytaleBlockHost`, which reads recipes and fuel |
| 52 | A breaker and a placer work after the tick without `Blocks.WrongThread`, in land their owner has claimed and nowhere else, also with admin mode on. A break gives the drops once, a place costs one item, and neither touches the next chunk | In your claim: aim a breaker (marked top side) at stone, ore, a door, a chest, a crop, a tree trunk and a block with a torch on it. Aim a placer at empty space with a block, a filled bucket and a used tool in its slots. Repeat in wilderness, in another player's claim with admin mode on, and at a chunk border | Correct `HytaleBlockChanger` or `PlacedBlocks.DiggerBody`, and take both blocks out of the release until fixed |
| 53 | The support rule catches what a break would bring down: nothing next to the broken block falls or breaks, also across a claim edge. Ordinary ground is not refused as carrying something | Break with the machine under sand or gravel, beside torches, signs, rails, vines, tall grass and large blocks, and in plain stone and dirt. Also aim at the middle of a tree trunk with leaves above it: it is either refused, or broken with nothing falling, at once or a minute later | Widen or narrow `HytaleBlockChanger.carries`; the screen says which refusal it was |

### 2. One person, one sitting: the rest

| # | Guess | Steps | If it is wrong |
|---|---|---|---|
| 2 | Hytale's connected-block rules can join a cable to a machine | 4 | Cables get one fixed shape at first |
| 9 | The player in `PlaceBlockEvent` becomes the owner: the block appears in the same tick, at the place the event names. Also with a charged battery item | | Find the owner another way. Until then nobody owns the block, so only an admin can make it private |
| 20 | The turning blocks use our own models and animations in `Common/Blocks/TechnicalCore`, written by a script. The lead opened them in Blockbench on 2026-12-24 (they load, no holes), before the large gear got 16 narrow teeth; the animations were never played. The teeth of two large gears side by side sit between each other, by calculation, as long as both animations start at the same moment. A shaft or gear can be placed along 3 axes (`Pipe`), an engine or converter in 6 directions (`DoublePipe`), and its top is its front | Place each of the six blocks in every direction. Look for errors that name `Blocks/TechnicalCore` in the log, for holes or flickering on the gears, and for a turn that is not smooth. Put two large gears side by side and look for teeth that pass through each other, also after one was placed later. Known and left as they are: two small gears side by side have a gap, and a gear and its shaft share one copper texture, because a model takes one texture and an iron shaft needs a picture of our own. The shaft of a converter comes out of the side that connects to shafts, and cables bend towards its other five sides | Correct the model or animation file. If the direction is wrong, change `VariantRotation` or `BlockSystems.facing` |
| 22 | Hytale accepts `Pipe.ui`, `PipeRow.ui` and our own shape rules `TechnicalCore_Pipe`. A pipe looks joined only to pipes, not to cables. A pipe with three or more arms uses Hytale's own unused six-armed model `Prototype_Fullsided` with our texture, so it shows six arms even if only three are joined. A double-click on a filter slot reaches us although its items cannot be dragged | Lay pipes beside cables. Join three, four and six pipes at one point, then take them away one by one: the middle changes to the six-armed shape and back, and its texture has no holes. Open a pipe, switch each side through its four settings, add the held item, switch the filter, and take the item out again | Correct the file the log names. If the double-click does not arrive, put a button for each item in the row |
| 15 | The page follows the machine once a second. Hytale ignores a click until the client has answered the last update, so a click can be lost now and then | Click quickly while the furnace works, and drag an item while it finishes a job | Refresh less often, or only the numbers |
| 29 | The heat pipe, firebox, lava collector and electric heater load. The heat pipe bends and joins other heat pipes but not cables, and looks joined to machines. Use (F) on a heat pipe opens its temperature, and a block can still be placed against it. The three heat blocks show their line's temperature and the highest they reach. Lava is `sciencecore:lava` to the adapter | Build a line of heat pipes with a corner and a junction beside a cable. Place a block against a pipe. Give the firebox fuel, then use the pipe and the firebox: the temperature climbs towards 100 and the fuel stops going down once the pipe is hot. Take the fuel out and watch the pipe cool towards 20. Put the collector beside a still and a running lava block. Put the heater between a charged battery's cable and a heat pipe and watch the battery go down, then stop | Correct the item files, `TechnicalCore_Heat_Pipe.json` or `MachinePage`. If lava is not seen, correct the name in the adapter |
| 28 | The solar panel, windmill, water wheel and hand crank load, and their screens show the reason when they give nothing. The three that turn borrow the models of the engine and the gears with wood textures, and the panel uses `Glass_Test_Blue` as its top. The wind is full at height 250, a guess about how high Hytale's worlds are | Panel: at noon, at midnight and under a roof. Windmill: low, high and under a roof. Water wheel: beside running water, beside a still source and with nothing. Crank: press the button once: the shaft turns for 2 seconds and stops. Wait 4 seconds and press again: it turns again. Then press quickly many times: it gives no more. A stranger can turn a public crank but not a private one | Correct the item file the log names, or the numbers in `OwnRules`. If the crank stops late or misses a press, look at `ShaftLines.setForceByHand` |
| 32 | The whole steam chain runs: a fired firebox heats a heat pipe, a boiler with water makes steam, a pipe moves it to a steam engine or turbine, and its shaft runs a converter, a cable and an electric furnace | Place the chain, fill the boiler with water buckets, put fuel in the firebox and iron ore in the furnace, and set the pipe to pull from the boiler and push into the engine | Read each block's page to find the broken link |
| 44 | A full output lets another recipe start that takes none of the same items or contents, for a bench recipe and for a listed one; taking from the output then keeps the room for the best recipe for a minute, and the screen says so; a recipe that would not fit empty outputs keeps no room, and the screen says why | Fill the output, then offer the ingredients of a second recipe | Correct `PlacedBlocks.recipe` |
| 51 | An idle machine wakes at once when an item is put into its input or taken out of its output, by hand, by a hopper-like mod or by one of our pipes | Leave a furnace idle for two minutes, then add an item each way | Correct `HytaleBlockHost.itemsNow`; until then it wakes within a minute |
| 25 | The setting "Pipes: may take items out of chests" and the guards of protection mods are asked on every move, so a change works without a restart | Let a pipe empty a chest, turn the setting off: it stops, and our own machines and tanks still work with pipes. Setting a side to pull from a chest is refused with a message. Turn it on again: the pipe goes on | Look at `PipeRules` and at who calls it in `PlacedBlocks.beside` |
| 16 | The screens in place of `/tc-lines`: **Ctrl+F** opens ControlCore for a new player, **Mod Hub** has the card **Lines and machines with a problem** for an admin and not for another player, **Open the list** shows `Lines.ui` with its rows, and **Resume** takes a place in a world with a space in its name. Hytale accepts `Lines.ui` and `LineRow.ui` | As an admin: Ctrl+F, Mod Hub, the card, Open the list, Refresh. As a player without the permission: the card is not there. The list is empty unless a line is at its limit: connect more than 10,000 W to one cable. With more than 100 entries, Previous and Next turn the pages | Correct the file the log names; if the card does not show, check the page id and the permission in `AdminPages` |
| 26 | `HytaleSurroundings` knows daylight (`WorldTimeResource.getSunlightFactor`), free sky (`HeightmapColumn.getHeight`, the highest opaque block) and the liquid beside a block. A fluid flows unless its name has `_Source` or `_Finite` | With the probe plugin, card **TechnicalCore probe**, **Show around** at noon and at midnight, under free sky, under glass and under stone, beside a water source, beside water that runs from it, beside a puddle, and the same with lava. Daylight goes from 1000 to 0, only stone closes the sky, and only running liquid says `flowing=true` | Daylight: our own curve from the time of day. Sky: look at the blocks above, up to a limit. Liquids: correct the names |
| 8 | 1,000 cables and 100 machines cost at most 1 ms per tick on average. A worst tick above 5 ms needs an explanation | 10 | Run the lines less often |
| 54 | A machine holding part of a recipe waits, its screen names what is missing by the item's own name, and pipes take nothing back out of its inputs | Put one ingredient of a two-ingredient bench recipe into a furnace, with a pipe pulling from the furnace. Open the page: it says it is waiting for the other one. Do the same with a recipe that takes any item of a group | Correct `HytaleBlockHost.partial` or `MachinePage.lacked` |
| 55 | The list of wrong places of a structure fits on the machine screen, with ten places and the "and more" line, in English, Spanish and Portuguese | Open a machine of many blocks with more than ten wrong places, once in each language. No machine of many blocks ships yet, so use the example addon's kiln (it lists 11 places) | Make `#Structure` in `Machine.ui` scroll, or lower `MachinePage.MOST_PLACES` |
| 56 | A machine of many blocks reads the world right: its shape turns with the block, a large block counts once, and breaking or replacing a part pauses it in the same step | With the example addon's kiln, build the floor and sides facing each of the four ways, with a job running. Break one part, put it back, swap one for another block, and leave and come back | Correct `HytaleGround` or `BlockSystems.facing` |
| 61 | A use flips the switch without removing its block entity (`ChangeState` without `UpdateBlockState`): the look changes, the owner and the private setting stay, and breaking it in either state drops one switch item (source reading) | Craft a switch, place it in all four directions, flip it, look at the handle, make it private, flip it again, leave and come back, break one switch while on and one while off | Change the item's interaction or `BlockSystems` |
| 62 | The crouch condition on `Use` opens the page instead of flipping, and the handle models show on and off clearly (they are our own, never seen) | Crouch and use; stand and use; look for errors naming `Switch_` in the log | Correct the item file or the models |
| 66 | ScienceCore reads the containers of our blocks like a chest: a stack of thorium in an electric furnace slot or in the storage crate gives a dose within 5 s, and it stops within 5 s after it is taken out | With no power on the furnace, put one stack of thorium ore in a slot, stand beside it and open the Radiation page; take it out. Then the same with the storage crate, and with a chest to compare | Register our containers with ScienceCore as placed sources, or ask ScienceCore to read them |

### 3. Needs a restart, or leaving the area and coming back

Rows 10, 6 and 21 could lose items or energy: do them first.

| # | Guess | Steps | If it is wrong |
|---|---|---|---|
| 60 | The storage crate, which is Hytale's own container with no code of ours, keeps its 40 slots through a restart and drops each item once when broken, also while pipes move items in or out | Fill a crate with a pipe running into it and one out of it, restart, count, then break it mid-move and count again | Give the crate our own block data and add it to `HoldingBlocksTest` |
| 10 | An area with our blocks unloads after being put to sleep first, and its blocks keep their data when it comes back | 2 | Correct `BlockSystems.Unloading` |
| 6 | Battery and generator items keep their data in a chest, when dropped and after a restart | 8 | Batteries drop empty and the screen warns before breaking |
| 21 | A pipe moves items between Hytale's chests and our machines, one step per move, with the slot filters on. A slot locked for players is locked for pipes, a machine takes only what it can use, and only its result slots are emptied. A chest whose loot was never rolled is left alone. Only `BlockContainer` and `HytaleBlockHost.beside` depend on it | Chest, pipe that pulls, pipe that pushes, second chest: count the items before and after, also with a double chest and with a full target. Put a furnace between two pipes. Break a pipe and leave the area while items move, then count again. The log has no error that names a pipe | Correct `BlockContainer.find` for the chest, or the slot question in `PipeSlots` |
| 50 | The machine screen's sides button changes what the six face buttons set, and each setting holds after a restart: a pipe on an "out" face only takes, on an "in" face only gives, and a cable on an "off" face powers nothing | Put a pipe and a cable on a machine, step through the settings, restart | Correct `MachinePage` or `Machine.ui` |
| 19 | Turning blocks play their animation at the speed of their line, and the other way round through a second block state, `Backwards`. Changing the state keeps the block's data and its speed. Only `ShaftVisuals` depends on it | Place an engine, shafts and two gears side by side. The gears turn against each other, the small one twice as fast as the large one. Turn the engine round: everything turns the other way. Let the fuel run out: everything stands still. Restart the server while it turns. The log has no "no longer animated" | Leave the blocks standing still. The page still shows speed and direction, and the machines do not depend on it |

### 4. Needs a second player

The five steps under "Who can remove a private machine" below come first: a stranger could take items.

| # | Guess | Steps | If it is wrong |
|---|---|---|---|
| 33 | A private boiler stays closed to a stranger. A full boiler or engine, broken and placed again, holds the same. The boiler shows its face buttons and the engines do not. Small amounts read with one decimal, never 0 while something is inside. The workbench shows the three recipes | The boiler's page shows its water, its steam and the temperature, and says which is missing: no water, steam full, no heat pipe, or too cold with both numbers. Its block, the steam engine and the turbine look and turn as they should. Open one as a second player, break and place full ones, and look at the workbench | Open each page in each state. Their models are placeholders borrowed from the firebox and engine | Correct `Machine.ui`, `MachinePage` or the block files |
| 57 | Parts on claimed land count only where the machine's owner may build, admin mode does not change that, and a friend trusted only through `ClaimFriends` is refused (accepted gap) | Build the example kiln partly in another player's claim, with and without trust from them, as admin with admin mode on, and as their friend without claim trust | Correct `HytaleGround.land` |
| 58 | The energy, capacity and jobs upgrades craft at the Workbench, the chance upgrade does not, all five go into an electric furnace (two at a time) and come out, and their icons tell them apart | Craft three, give yourself the chance upgrade with the item command, and put each into a furnace |
| 59 | The pipe screen with filter rules: it fits in the three languages, a click on an entry opens its line, a double-click still takes the entry out, the number field takes input, the listed tags and resource types are the real ones, and a tag entry's slot can be told apart | Set a side to push and one to pull, add the item in your hand, click it, step through "Item or tag", set an amount, change priority and spread, and double-click the entry. Check that a chest is filled up to the amount and keeps the amount left behind | Correct the layout the log names; if the click does not arrive, put a button for each entry in the row |
| 30 | Use (F) on a heat pipe opens a read-only page: the temperature, that it cools to the air, and no energy bar. A block can still be placed against the pipe | Use a cold and a heated pipe, then place a block against it. A stranger tries a private one | Correct `TechnicalCore_Heat_Pipe.json` or `MachinePage` |
| 63 | `UseBlockEvent.Pre` is raised for the switch and cancelling it stops the flip and the page | A second player uses a private switch, standing and crouching, also as admin | Guard the use another way |
| 64 | The switch list takes the place of the items, scrolls when long, and its texts fit in all three languages | Put a dozen switches around a machine, open **Switch** on its page, in each language | Give the list its own page, or show fewer |
| 65 | North in the list is the compass's north (towards -z), and a machine stops and starts within a second of a flip | Link a switch due north, compare with the compass, then flip it while a job runs | Fix the direction words, or wake the machine from the flip |
| 67 | A `PlaceBlockEvent` aimed at a private block's place is refused by our system, the message shows once, and the refused player does not become the owner of anything there | As a stranger, try to place a block into or over a private machine (and, if the game allows it, onto a large block's side cell). Then as the owner, check the machine is still private and still yours | Refuse it another way, and check who placing recorded |
| 68 | `UseQuestion` reaches protection mods: the event it builds is accepted by `Store.invoke`, a large block is asked about at its main cell, and it refuses when the player has no interaction manager or the block cannot be read | With a protection mod: set a pipe side to pull from a large chest from each of its cells, as a stranger (refused) and as the claim's owner (accepted) | Correct `UseQuestion`, or drop the event and use only the API guards |

### 5. Needs another mod or an addon

`exampleaddon/` covers many of these. Rows 41, 43, 39, 35 and 5 could lose items or energy: do them first.

| # | Guess | Steps | If it is wrong |
|---|---|---|---|
| 41 | Pipes fill a machine's input tanks and empty its output tanks; liquid and gas stay apart, and nothing is lost when the chunk unloads or a block is broken. Needs an addon machine and a recipe with contents | Join tank, pipe and machine on both sides, run jobs, unload and reload, break each block | Amounts add up before and after |
| 43 | A finished job too large for its tank after a capacity upgrade is taken out is poured over the size into empty tanks; one that only lacks room waits and says so | Take the upgrade out during a job, with full and with empty output tanks | Correct `Machine.step` or `MachineTanks` |
| 39 | A recipe with liquids: the machine takes and pours, says when a tank is too small, and keeps the job when a capacity upgrade is taken out. We ship none, so this needs an addon. The press of `exampleaddon/` takes water | With such a recipe, run it, add and take out a capacity upgrade, then break the machine | Correct the recipe choice in `PlacedBlocks` or `Machine.step` |
| 35 | A machine working on several jobs: each takes its own ingredients, the screen's watts grow with the jobs, breaking it gives back every job once, and taking out a jobs upgrade lets running jobs finish. We add no jobs upgrade or tier with more jobs, so this needs an addon | With such an addon, fill the input, watch the jobs, take out the upgrade, and break the machine while it works | Correct `Machine.step` or the machine block in `PlacedBlocks` |
| 5 | Our code sees that a protection mod cancelled the `PlaceBlockEvent` it sent | 7 | Machines may not change blocks where this cannot be seen |
| 23 | Before a side is set to pull or push, `UseQuestion` sends `UseBlockEvent.Pre` for the block beside it, as Hytale does before a player opens it, and refuses if a mod cancels it. Hytale's own code listens only to `Post`, which we do not send, so nothing opens. A mod that counts or reacts to `Pre` sees a use that does not follow | With a protection mod: as a stranger, set a pipe at the edge of a claim to pull from a chest inside it (refused), then do the same as the owner of the claim (accepted). No chest opens | Drop the event and use only what protection mods tell us through the API |
| 17 | An addon's machine works like ours, and its entry, added in the addon's `setup()`, is there before the first world loads its blocks | Install `exampleaddon`, place the mana crystal, vein and press, give the press wood and water at night, then restart the server and look again. The log has no `no installed mod adds it` | Tell addons to add entries at another moment, or let blocks look for a missing entry again later |
| 46 | The press of `exampleaddon/` gives one more on every tenth job, on every ninth with an iron bar as upgrade, and keeps its count over a restart and a chunk unload | Install the example addon, press 20 wood at night, restart between | Correct the rule code in `PlacedBlocks.MachineBody` or the saved `Memory` |
| 48 | The mana crystal, vein and press work only at night, the screen says why by day, and a pipe fills the press with water | Build them from the example addon, look by day and by night | Correct the example's assets or `BlockView.around().daylight()` |
| 49 | The example kiln makes charcoal only above 200 °C, says "too cold" with that number below it, gives heat back into its pipe, and says heat is being lost when the pipe is taken away as it finishes | Build it from the example addon with a firebox and heat pipes, then break the pipes | Correct the example's assets, `MachineBody` or `MachinePage` |
| 34 | A recipe from our list with a chance result: a pipe brings its ingredients, the machine shows the chance in percent, and the results come out. This needs an addon that adds one | With such an addon, feed the machine by hand and by pipe, and break one while it works and one with full output | Correct `HytaleBlockHost.pick`, `MachinePage` or `Machine.ui` |
| 36 | Recipes and fuels by material, tag and resource type: any item linked to the material fits, pipes bring it, a result that names a material gives its preferred item, and without one the screen says so. Needs an addon | With such an addon, feed by hand and by pipe, burn a fuel named by resource type, and take away the preferred item | Correct `HytaleBlockHost.subject` or `preferred` |
| 42 | A machine's screen lists its tanks (input or output, content, amount, size), says empty, too small and waiting for room in words, names a content of a removed mod as unknown, and the text fits in all three languages. Needs an addon machine | Open it with empty and filled tanks; take out a capacity upgrade; remove the mod of a content | Correct `Tank.ui` or `MachinePage.drawTanks` |
| 38 | A machine with tanks says on its screen that breaking it loses its liquids and gases, in all three languages, and the text fits. Needs an addon | Open such a machine and a furnace of ours | Correct `#Lost` in `Machine.ui` |
| 31 | A gas tank shows its gas in kg and no bucket buttons. We add no gas tank block, so this needs an addon that registers one | With such an addon, open the tank, and move gas into it with a pipe | Correct `Readout.showsBuckets` or `MachinePage` |
| 47 | A rule that waits or answers none shows its text on the machine screen, and a rule that throws stops only its own machine with one log line, on the thread of its world | A test addon with such a rule in two worlds | Correct `MachinePage` or `MachineBody.step` |
| 45 | An addon's code reads the block types beside its block: the right id on each side, nothing for air or an area that is not loaded, and on a moving grid the blocks of that grid | A source with a rule that logs `view.around().block(face)`, at a chunk edge and on a ship | Correct `HytaleSurroundings.block` |
| 18 | `BlocksApi` reaches the right block: the world's own chunk store is its main grid | Call `read` and `setFace` from a small addon, once next to the block and once from another world (refused as too far) | Correct `BlockCalls` |
| 40 | A player leaving is told to other mods once or twice, and a late second notice after a rejoin is dropped (`HytaleGameEvents` needs a server) | With a mod that logs `PlayerLeft`, join, leave, join again and watch the log | Correct `HytaleGameEvents.onDisconnect` |
| 27 | Each thing that moves has its own `ChunkGrid.getNetworkId()`, already set when its blocks load, and only the world itself has none (`isMainChunkGrid`). Addresses use it: `world[id]:x,y,z` | When ships are tested: put a cable and a broken machine on two ships. the list (row 16) shows each with its own id, and resuming one leaves the other stopped | Read the id when an address is made instead of when the grid is first seen, or use the id of the entity the grid is attached to |
| 28 | Our own interaction type `TechnicalCore_Treat` is registered before the item assets load, runs at the end of the drink and takes exactly one bottle | Drink with a quick dose, with one bottle and with a stack; hold the button down | one bottle each time, one step milder, and holding does not drink twice | Register the type earlier, or take the item with a `ModifyInventory` step after a check of our own |
| 29 | The medicine drinks like Hytale's potion, and the health potion cooldown (`Potion_Consume_Health`, 15 s) also holds it back | Drink a health potion, then the medicine at once; then with no dose | it waits for the cooldown; with no dose the bottle stays and the text shows | Give the medicine its own cooldown id |

## Who can remove a private machine

Read in the 0.8.3 source, not run. The rule: only the owner or an admin breaks a private machine. `GuardSystems` connects this rule to Hytale's events.

**Our code can refuse these:**

| Way | Where it is refused |
|---|---|
| A player breaks it by hand or with a tool, also several blocks at once | `DamageBlockEvent` for each hit, and `BreakBlockEvent` for each block that breaks at once, as in creative mode. The hit has to be refused too, because Hytale drops a tool's special drops even after a refused break |
| A player picks it up by harvesting | `BreakBlockEvent` |
| An explosion somebody caused | `DamageBlockEvent` |
| An explosion nobody caused | `DamageBlockEvent`. It can be cancelled and is sent before the block breaks. The later `EnvironmentBreakBlockEvent` cannot be cancelled |
| A player places another block over it | `PlaceBlockEvent` |
| Our own tools and moving machines | `BlockChanges` asks the same rule |

**Our code cannot refuse these:**

| Way | Why it should not happen to our blocks | If it happens anyway |
|---|---|---|
| The block under or beside it is removed (`BlockPhysicsUtil`) | Our blocks ask for no support | Contents drop |
| A fluid washes it away (`FluidTicker`) | Our blocks must not be of a kind that fluids break | Contents drop |
| Fire burns it (`FireFluidTicker`) | Our blocks must not be flammable | Contents drop |
| Admin and map tools: block commands, builder tools, trigger volumes, prefabs, portals | They are for admins and map makers | Contents drop |
| Another mod calls `BlockOperations.setBlock` | Nothing prevents it | Contents drop |

"Contents drop" means the same as a normal break. It is meant to come from the system that notices the block's data being removed, so it does not depend on an event. A stranger could then pick the items up.

**Carrying:** `CarryBlockInteraction` takes the block's data before it asks whether the block may be broken. If we refused then, the block would stay empty and the player would hold the contents. Only blocks whose item file uses `CarryBlock` can be carried, so none of our machines may use it, and the API text must tell addon authors the same.

To check in the game, with a stranger and a private machine that has items, an upgrade and a running job:

1. Break it by hand and with a tool. It stays, the message says why, and nothing drops.
2. Set off an explosion beside it. It stays with everything inside.
3. Remove the block under it, pour water and lava on it and light a fire beside it. It stays.
4. Remove it with a block command as an admin. Everything drops once.
5. Repeat 1 as the owner and as an admin. It breaks and everything drops once.

If 1 or 2 is wrong, correct the event handler. If 3 is wrong, correct the block's own settings. If 4 is wrong, drop the contents from `BlockReplaceEvent` instead.

## Pipes and protected land: what stays open

The right to use the neighbour is asked when a player sets the side, not on every move. So these are not refused:

- A claim made after the side was set. The pipe goes on until someone changes or breaks it.
- A player who loses their rights in a claim after they set the side.
- A protection mod that does not listen to `UseBlockEvent.Pre`.

An empty place beside the pipe is asked about too, so a side cannot be set in someone's claim to wait for a chest.
