# Shared base, machine base and electric power

Date: 2026-12-24. Status: **approved by the lead session for the owner on 2026-12-24**, with all recommendations of section 12. The build order is in section 11.

Marks: **[owner]** is already decided. **[call]** is a proposal that can be changed. **[test]** must be proven in game before code depends on it. Hytale facts come from reading the 0.8.3 sources; none of them was run.

## Why

TechnicalCore is an engine first **[owner]**. Other people should be able to add a machine, a fuel or a cable without touching our code. We ship five blocks that work out of the box: generator, cable, battery, one machine and one storage block **[owner]**.

## Not in this design

Rotating power and its converter, item, liquid and gas lines, signals, storage networks, automatic crafting, machines made of several blocks, moving machines. Each gets its own design. Section 7 shows that nothing here blocks them.

## What would make it a failure

- Energy or items appear or vanish when a line is cut, joined, unloaded or restarted.
- One broken machine or line stops the server or the other lines.
- An addon author has to change our code to add a machine.
- A machine stops and the player cannot see why.

## 1. Approaches

| | Approach | For | Against |
|---|---|---|---|
| A | Extend Hytale's own processing bench | Least code, ready-made screen | It is built around fuel slots, not power. It catches up on game time after unloading, which would need energy nobody paid. Its tick is one closed method |
| B | **Our own machine data on Hytale's block entities (recommended)** | Full control of the safety rules. Hytale still saves, loads and drops the contents | We write the job logic and the screen |
| C | Our own store in a separate file | Independent of Hytale's block data | Two saves that can disagree after a crash. That is how items get duplicated |

## 2. Shared base

### Lists addons can extend

- Machine types, fuels, cable tiers, upgrades and readouts are lists in our public API. An entry has an id such as `mymod:crusher`.
- A broken entry is skipped and reported by name; the rest still loads **[owner]**.
- **Clash rule:** the lists use ControlCore's `AddonTable`: the higher priority wins, then the mod id that comes first in the alphabet. The loading order never matters, and admins see both names. It is approved for ControlCore 0.23.0 (`2026-12-23-mod-links-and-materials-design.md`).

### One door for block changes

- One function, `BlockChanges`, is the only code in the mod that changes blocks. A test in `ArchitectureTest` enforces it.
- It checks the player's rights, then asks other mods by sending Hytale's own `PlaceBlockEvent` or `BreakBlockEvent` as that player. If a mod cancels the event, nothing changes.
- Those events are sent only for a real change, never as a question, because trigger volumes react to them.
- Changes are queued with a limit per tick, set by admins.
- With no player online to act for, the change is refused **[call]**. ControlCore has no land claims yet, and the first five blocks do not need this case.

### One readout per machine

- Each machine gives one list of lines: state, reason, energy, progress. The screen uses it now. Goggles, boards and hover text can use the same list later.
- A reason is a fixed code plus a translated text, for example `Machine.OutputFull`.

## 3. Machine base

### Data

One component per machine, saved by Hytale with the block: a save version number, type id, owner, tier, upgrades, side settings, energy, and the current job. The items sit in Hytale's `ItemContainerBlock` on the same block entity, so items and job are saved together. If the addon that owns a machine type is removed, the machine stops, says so and keeps its data.

### A job

1. **Check:** the ingredients are there and everything the job makes fits. Otherwise wait and say why. Nothing is used yet.
2. **Start:** take the ingredients and keep them inside the job. They are taken all or nothing, so a failed start changes nothing.
3. **Work:** progress is paid in energy. Without power the job pauses and keeps its progress.
4. **Finish:** check again that the output fits, add it, then clear the job. If it no longer fits, the finished items wait inside the job.
5. **Broken mid-job:** the ingredients drop, or the finished items if the work was done. Never both.

The time left is saved with the job, so a restart continues where it was. Machines do not catch up for time spent unloaded **[call]**.

### Breaking a machine

| What | What happens |
|---|---|
| Slots | Hytale drops the items |
| Job | Rule 5 above. The energy already spent on an unfinished job is lost |
| Upgrades | Each one drops as the item it was |
| Tier | The items paid for it drop. The machine remembers exactly what was paid, so a later price change does not matter |
| The machine itself | Drops as a plain first-tier block, so machines still stack |
| Energy in its own buffer | **Lost**, at most what the buffer holds: 1,000 J for the generator and the furnace. See decision 6 |

- A battery is the exception: its item keeps the charge.
- A generator that still has fuel burning is the other one, see section 5.
- **Who may break it:** a private machine is broken only by its owner or an admin. Others are refused with a message that says why. One without an owner is broken by an admin only. A machine that is not private keeps the normal rules (claims and protection mods). The server checks this when the block breaks, and tools and moving machines go through the same check. Ways that cannot be refused are listed in `docs/in-game-checks.md`.
- Breaking happens once. A second break of the same machine gives nothing, so two players cannot both get the drops.

### Save versions

- Machine and cable data is saved by Hytale inside the block, so ControlCore's `saves()` cannot hold it. It carries its own version number and follows the same rules: older data is upgraded step by step, and data that is newer or cannot be upgraded is kept untouched while that block stays off and says why.
- A block whose data cannot be read gives its item that data untouched when it is broken, so nothing inside it vanishes.
- The data on a battery or generator item uses the same format and version as the block. It leaves out the owner: whoever places it owns it.
- Hytale replaces all of a block's data with the data on its item. An item must therefore also carry the block's normal parts, such as the generator's fuel slot, or the placed block has none.
- Anything we keep outside blocks, in a file or per player, uses `saves()`. The first version needs nothing of that kind.

### Sleep

An idle machine leaves the work list. It wakes when its items change, its line has power again, a setting changes or it is loaded. Hytale reports item changes through `ItemContainer.registerChangeEvent`.

Built without that event: a sleeping machine compares its slots, its data and the addon lists at each step and runs nothing else. It looks again after a minute, for what gives no sign. A machine with an addon rule never sleeps.

### Upgrade in place

The tier is a number in the machine's data and the look is a block state. The block is never swapped, so settings, contents and the job stay. The full price is taken or nothing is.

### Sides

Each of the six faces has a mode per channel: off, in, out or both. Electricity is the only channel now. Channels are saved by id, so items and liquids can be added later without changing saves. Faces turn with the block.

### Checks on every click

Before any change the server checks again: the block is still that machine, the player is within reach, the player has the right, and the value is within its limits. The public API takes the same path.

## 4. Electric power

### Units

Energy is a whole number of joules and power is in watts **[call]**. Whole numbers cannot lose energy to rounding.

### Lines

- Cables that touch form one line with one shared store. Its size is the sum of its cables.
- Each cable saves only its own share and its closed faces. The line itself is never saved; it is rebuilt from its cables. A damaged line therefore repairs itself on load.
- Changes are collected and handled once per tick. Cutting ten cables at once costs one search, and it starts only from the neighbours of the removed cables.
- **Splitting:** shares are whole joules. What is left after dividing goes one joule at a time in position order, so the sum is always exact.

| Event | What happens to the energy |
|---|---|
| Join | The stores are added |
| Cut | Each piece gets the shares of its own cables |
| Cable broken | Its share goes to the cables it touched. A line may be over full for a while: it accepts nothing until it is below its limit |
| Last cable broken | What it holds is lost, because no line is left to hold it. When a whole line is taken down cable by cable, that is everything the line still held, see decision 6 |
| Area unloads | Its cables take their shares with them |
| Area loads | Its cables bring their shares back |

### One step

1. Machines take what they need from the line. If there is too little, all get the same proportion.
2. Generators fill the line.
3. Batteries take what is left over, or give what is missing. A battery never does both in one step.

The whole step is calculated first and applied after. If the calculation fails, nothing has moved: that line alone pauses, admins see its name and position, and they can resume it.

A paused line also tries again when a cable is added, removed or changed, because that is often the repair.

### Limits

- Each cable tier has a power limit, and a line's limit is that of its weakest cable. The readout names that cable.
- **Too much demand [call]:** the line delivers up to its limit, machines run slower, and the readout says "at its limit". The approved rule says an overloaded line stops. For electricity I recommend slowing down, because a stopped line would switch on and off all the time. A wrong connection still stops and says why. Nothing is ever destroyed.

## 5. The first five blocks

All numbers are starting values that admins can change **[call]**. They are game balance, not science.

| Block | What it does | Start value |
|---|---|---|
| Generator | Burns any item Hytale counts as fuel. One point of Hytale's `FuelQuality` is one second, as in Hytale's furnace. It does not start new fuel while its energy has nowhere to go | 1,000 W |
| Cable | One tier to start | Holds 1,000 J, carries 10,000 W |
| Battery | Keeps its charge when picked up **[call]** | Holds 1,000,000 J, 2,000 W in or out |
| Electric furnace **[call]** | Uses Hytale's own furnace recipes, so recipes from other mods for that furnace can work too | 500 W |
| Storage crate **[call]** | Plain item storage on Hytale's container block, ready for item lines later | 40 slots |

The first version gives the furnace two tiers and one upgrade (speed), enough to prove both systems.

### Fuel that is already burning

- When the generator's energy has nowhere to go, the fire pauses. The burn time left is kept, and nothing is wasted.
- The burn time left is saved with the block, so a restart continues with it.
- **Broken while fuel is left:** the generator's item keeps the burn time left, in the same way as a battery keeps its charge. Without fuel left it drops as a plain item that stacks.
- This rests on test 8. If that test fails, the burn time left is lost, at most one fuel item, and the screen warns before breaking.

## 6. Screens, commands and API

- **Machine screen:** slots, progress, energy, the reason it waits, sides, upgrades.
- **Admin page:** lines and machines with a problem, with position, reason and a resume button. `/tc-lines` shows the same list and `/tc-lines resume <id>` does the same as the button.
- **Settings** are registered in ControlCore, so its control panel, permissions and history cover them.
- **API:** register and change the lists of section 2, read any machine or line, change a machine's settings acting for a player, and events for job started, job finished, machine stopped and line paused.

## 7. What this rests on in Hytale

| Part | Hytale classes |
|---|---|
| Saved block data | `PluginBase.getChunkStoreRegistry`, `registerComponent` with a `BuilderCodec`, `BlockModule.BlockStateInfo.markNeedsSaving` |
| Noticing a cable or machine appear or go | `RefSystem<ChunkStore>` with `AddReason` and `RemoveReason`. It works on the block's data, so it does not depend on player events |
| Items | `ItemContainerBlock`, `SimpleItemContainer.setSlotFilter`, `canAddItemStacks`, `addItemStacks` and `removeMaterials` with `allOrNothing` |
| Recipes | `CraftingPlugin.getBenchRecipes`, `CraftingManager.getInputMaterials` and `getOutputItemStacks` |
| Fuel | `Item.getFuelQuality` |
| Changing a block's look | `BlockOperations.setBlockInteractionState`, which keeps the block's data |
| Cable shapes | `CustomTemplateConnectedBlockRuleSet` |
| Screen | `OpenCustomUIInteraction.registerBlockEntityCustomPage`, `InteractiveCustomUIPage` |
| Battery that keeps its charge | `ItemStack.Metadata.BLOCK_HOLDER`, read back by `BlockPlaceUtils` when placed |

Findings that shaped the design:

- **Cable shapes replace the block's data.** `ConnectedBlocksUtil` calls `BlockOperations.setBlock` without the flag that keeps it, so a cable would lose its share whenever a neighbour is placed. Hytale's chests avoid this by moving their items on `BlockReplaceEvent`. Cables must do the same, for loaded blocks and for blocks in areas that are not ticking.
- **Hytale saves each area on its own**, and a changed area is saved almost at once. Writing shares every tick would mean constant disk writes. Shares and job progress are therefore written every 5 seconds **[call]**, and also on job start and finish, cut, join, unload and shutdown.
- **After a crash**, areas can be a few seconds apart. Up to about 5 seconds of energy flow may be lost or gained. A clean stop is exact. A machine's items and job share one block entity, so a crash should not duplicate them **[test]**.
- `ItemContainerBlock` drops its items itself when the block is broken. We drop only what is inside the job.
- `BlockWindow` skips its distance check on block groups that move. Our own check refuses those until the moving-block design.

### Later engines are not blocked

- Finding, joining and cutting lines knows nothing about energy, so pipes and shafts can reuse it.
- A converter is a machine with two channels.
- Lines are kept per `ChunkGrid`, so a machine on a ship has an address: its grid and its position. Hytale only saves the main grid today.

## 8. Where the code goes

- `domain` and `application`: jobs, lines, splitting and rules, with no Hytale classes, so all of it is unit tested.
- `platforms/hytale`: components, systems and screens. The ticking systems are added to the list of allowed exceptions in `docs/architecture.md`.
- Lines are handled by one system on the world thread, never in parallel.

## 9. Tests

**Unit tests, written first**

- Lines: thousands of random placements, cuts, joins, unloads and loads. After every step the total energy is exactly what went in minus what went out.
- Splitting with remainders, over-full lines, the weakest cable, proportional delivery.
- A calculation that throws pauses one line and moves nothing.
- Jobs: output full at the start and at the end, power lost midway, ingredients removed, broken in every phase, saved and loaded in every phase.
- Breaking a machine outside of a job: upgrades and the items paid for the tier drop once, and the energy lost is reported.
- Generator: burning fuel pauses when there is no room, continues later and after a restart, and the burn time left comes out when it is broken.
- A machine type whose addon is missing: its data survives saving and loading.
- Settings: too far away, no right, value out of range, block replaced meanwhile.

**In game, for each of the five blocks**

- Item duplication: break, carry, upgrade and shift-click during a job, and two players on one machine.
- Restart in the middle of a job: it continues with the time that was left.
- Line: cut, join, unload and restart, with the total compared before and after.

## 10. What must be proven in game

**Changed on 2026-12-24 by the owner:** nothing runs in Hytale until all four mods are built, and nothing waits for these answers. 1 and 2 were answered before that rule: block data survives, and a value written during unloading is saved only if we cancel that unload once. Results, open guesses and fallbacks are in `docs/in-game-checks.md`.

1. Our own component on a block survives a restart, and an area unloading and loading.
2. A value written during unloading, and during server shutdown, is really saved.
3. A cable that changes shape keeps its share through `BlockReplaceEvent`, also across the border of two areas.
4. The connected-block rules can join a cable to a machine, not only to another cable.
5. A custom screen can show real item slots. If not, the machine uses a Hytale container window plus our own page.
6. Slot filters stop a player from putting items into output slots, also with shift-click.
7. A cancelled `PlaceBlockEvent` that our code sent is seen as cancelled by our code.
8. A battery item keeps its charge in a chest, when dropped and after a restart.
9. Our machine makes the same things as Hytale's furnace from the same recipes.
10. The cost per tick of 1,000 cables and 100 machines.

If 3 fails, cables get one fixed shape at first. If 8 fails, batteries drop empty and the screen warns before breaking.

## 11. Build order

| Step | What | ControlCore |
|---|---|---|
| 1 | Lines and jobs as plain code, with their unit tests | 0.22.2 |
| 2 | The throwaway test plugin of section 10. Running it needs the lead's yes | 0.22.2 |
| 3 | Saved block data, `BlockChanges`, readouts, the job and line systems | 0.22.2 |
| 4 | Addon lists and their public API, on `AddonTable` | **0.23.0** |
| 5 | Generator and electric furnace, then cable, battery and storage crate | **0.23.0**, because they are entries in those lists |
| 6 | Machine screen, admin page, commands, settings, API documentation and one example addon machine | **0.23.0**. The screens and settings alone would work on 0.22.2 |

- Step 3 no longer waits for the tests of step 2. Each guess about Hytale sits behind one small class.
- The manifest lists only ControlCore. The table shows what each step needed when it was planned. Materials in recipes
  came later, so the mod now asks for 0.25.0. Block changes (not built) will need 0.26.0.
- Shared materials come later. The first blocks use only Hytale's items, fuels and recipes.
- Each step ends with a strict build and a commit. No step starts before approval.

## 12. Decisions

| # | Question | Recommendation |
|---|---|---|
| 1 | What does a power line do when machines want more than it can carry? | Slow the machines down and say so. This is an exception to the approved "overloaded line stops" rule, for electricity only |
| 2 | Which machine comes first? | An electric furnace, because it works with Hytale's existing recipes |
| 3 | What is the storage block? | A crate for items. The battery already stores energy |
| 4 | Do machines catch up for the time an area was unloaded? | No. They continue where they stopped, so no unpaid energy is used |
| 5 | Does a battery keep its charge when picked up? | Yes |
| 6 | What energy is lost when blocks are broken? | (a) What the very last cable of a line holds. **Corrected after approval:** the draft said at most 1,000 J, but taking down a whole line cable by cable moves its energy along, so the last one can hold up to 1,000 J for every cable the line had. (b) The energy in a machine's own buffer, at most 1,000 J. Keeping either would stop the items from stacking. These are small exceptions to the "never destroys energy" rule |
| 7 | Who may use a machine? | Anyone who can reach it may open it and use its slots, like a chest. Only the owner and admins change settings or upgrade it. The owner can make it private |
| 8 | Is it fine that a crash can shift about 5 seconds of energy? | Yes. Admins can shorten the time, at the cost of more disk writes |
| 9 | Which units? | Joules and watts, as in real life |

## 13. Not checked

- Nothing was run in Hytale.
- Whether a custom screen can hold slots players move items in and out of. The source has `ItemGridSlot`, which shows items, but I found no proof of moving them (test 5).
- Whether our plugin's shutdown runs before Hytale's last save (test 2).
- Textures and models for the five blocks. They need their own small task.
