# Rotating power and the converter

Date: 2026-12-24. Status: **waiting for the lead.** No code before approval. Nothing here was run in Hytale.

**[call]** marks my own choice where the approved plan is silent. Section 9 lists the ones worth a look.

## Why

The owner wants power you can see turning, next to electricity, with a converter between them. The approved rules are: two numbers (speed and load), an overloaded or wrongly connected line stops and says why, it resumes by itself, nothing is destroyed, and engines on one shaft add only what they make at its real speed.

## Not in this design

Moving machines, belts, wind and water engines, a rotating machine that makes items, and heat or wear. Other mods can add engines and machines through the lists.

## What would make it a failure

- More energy comes out of a loop of converters than went in.
- A line switches on and off all the time.
- One player's small engine can stop another player's working line.
- A long shaft costs time on every tick although nothing changes.

## 1. Units

| What | Unit | Why |
|---|---|---|
| Speed | Whole turns per minute, plus a direction | Players know it |
| Force | Joules per turn | Power is then `force x speed / 60` with no pi in it, so all sums stay whole numbers. What is left after dividing is carried to the next step |
| Gear ratio | An exact fraction | A long row of gears cannot drift |

The screen shows force as "load".

## 2. Parts and lines

- A **shaft** connects at its two ends. A **gear** connects at its two ends and to gears beside it that point the same way. Gears side by side turn in opposite directions. A **gearbox** turns the direction of a shaft by 90 degrees.
- A small gear beside a large one changes speed 2 to 1. Twice the speed means half the force, so gears never add power.
- Finding, joining and cutting lines reuses `Lines` from the electric engine. It needs one addition: a face gets a kind, and two faces connect only if the kinds match. Two gears that point different ways then simply do not touch.
- Every part gets its ratio to the first part of the line, found by walking the line once after it changed.

**Only two things are a wrong connection.** The line stops and names both positions:

1. Gears in a loop that would have to turn at two speeds at once.
2. Two engines that turn the line in opposite directions.

## 3. Which speed a line gets

Each engine has a force and a top speed. Above its top speed it gives nothing.

1. Collect the top speeds of the running engines, converted to the first part of the line.
2. Try them from fast to slow. At each speed, add up the force of the engines that still work at it.
3. The first speed at which that force carries the load wins.
4. If none does, the line is **overloaded**: it stops and shows the force it has and the force it needs.
5. A speed that would turn any part faster than 1,000 turns per minute is skipped. If that leaves none, the line stops and names that part.

Because of step 3, a small fast engine cannot stop a strong slow line: the line keeps the slower speed, where both engines help. An engine that is too slow for the line says so in its readout.

**No flicker [call].** A connected machine always counts with its full load, also when it has nothing to do. Otherwise an overloaded line would stop its machines, lose the load, start again and overload again. Fuel is still used only for work that was really done.

## 4. One step

The speed is only calculated again when something changed: a part, an engine starting or stopping, or a machine added or removed. On all other ticks:

1. Each machine asks for the energy it can use at its speed, at most `force x turns`.
2. The engines give it from their buffers, each in proportion to its force. Nothing is delivered that was not taken.
3. The energy goes to the machines' jobs.

Machines pay their jobs in joules already, so the machine base works unchanged. A machine on a faster shaft is simply faster.

An error pauses that one line, like an electric line, and shows up in the same admin list.

## 5. Engines and the converter

**Engine.** Burns the same fuels as the generator, with the same code: the fire fills a 1,000 J buffer and pauses while it is full. The rules for restarts and for breaking it are the same too.

**Converter.** One block with a shaft side and a cable side, and a switch:

| Mode | It is | Loss |
|---|---|---|
| Shaft to cable | A load on the shaft and a generator on the cable | 10% |
| Cable to shaft | A machine on the cable and an engine on the shaft | 10% |

- The loss makes every loop run down. A loop with two converters keeps at most 81% per round.
- When the cable cannot take more, the converter uses nothing from the shaft, so no fuel is wasted.
- **Starting again [call]:** an engine or converter whose buffer ran empty starts again only when the buffer is full. A converter with too little electricity then runs in clear bursts and says "not enough electricity", instead of flickering every tick.

## 6. First blocks

All numbers are starting values that admins can change.

| Block | Start value |
|---|---|
| Shaft | No loss |
| Small gear, large gear | 2 to 1 |
| Gearbox | Same speed on all sides |
| Engine | 1,000 J per turn, up to 60 turns per minute: 1,000 W, the same as the generator |
| Converter | 1,000 J per turn, up to 120 turns per minute: 2,000 W |

## 7. What is saved

- Speed and lines are never saved. They are calculated again from the blocks, so a damaged line repairs itself on load.
- The engine saves what the generator saves. The converter saves its mode, its buffer and its owner. Both use `SaveFormat` with their own version.
- When part of a line unloads, the loaded rest is a line of its own. Without its engine it stops. It never gets power from an area that is not loaded.
- The converter's buffer is lost when it breaks, like other machine buffers: at most 1,000 J.

## 8. What this rests on in Hytale

Read in the 0.8.3 source, not run:

- `BlockAnimationModule.setBlockAnimationSpeed(ChunkGrid, x, y, z, speed, phase)` sets how fast one block's model animation plays, while the server runs. It takes any `ChunkGrid`, so it may also work on ships later. The versions that take a `World` are marked for removal, so we do not use them.
- **The speed must be 0 or more and below 100.** It cannot play backwards. Each turning block therefore needs two block states with two animations, one per direction. Hytale keeps the speed when a block changes to another of its own states.
- Every change marks the area for saving. Speeds are therefore sent only when a line's speed changes, with a limit per tick.
- Hytale calls the phase "best effort", so neighbouring gears may not line up perfectly.

All of this sits in one class, `ShaftVisuals`. **If it fails in the game:** parts stand still or show a simple "running" state, and the readout gives speed and direction. The engine itself does not depend on it.

These guesses go into `docs/in-game-checks.md` with the code.

## 9. Decisions

| # | Question | Recommendation |
|---|---|---|
| 1 | Which speed wins with several engines? | The fastest one that carries the load (section 3) |
| 2 | Does an idle machine count as load? | Yes, but it uses no fuel. It is what stops the flicker |
| 3 | How much does the converter lose? | 10% each way. Without a loss, loops would run for free forever |
| 4 | One converter block or two? | One with a switch. It is less code and easier to understand |
| 5 | Do large gears take up more than one block? | No, one block each at first. Larger models need Hytale's multi-block parts and can come later without changing the rules |
| 6 | Is a rotating machine that makes items in the first version? | No. The converter is enough to prove load, and the list is open to addons |
| 7 | Does the line stop on overload, unlike electricity? | Yes, that is the approved rule, and it cannot flicker here because of decision 2 |

## 10. Tests

Unit tests, written first:

- Speed choice: one engine, two equal ones, fast and slow, a small fast engine on a strong slow line, none that carries the load.
- Ratios: long gear rows stay exact, a correct loop is accepted, a contradicting loop and opposing engines stop with both positions.
- Overload stops, and resumes by itself after an engine is added or a load removed. It never changes state twice without a change from outside.
- Energy: random lines built, cut and joined with a printed seed. What machines got is never more than what engines gave. A loop of converters always runs down.
- An idle machine uses no fuel. An empty engine starts again only when full.
- Cutting a line in unloaded parts never gives power to the part without an engine.
- An error in one line pauses only that line.

## 11. Build order

1. Face kinds in `Lines`, ratios and speed choice as plain code.
2. Energy per step, engine and converter as plain code.
3. Hytale components, systems and `ShaftVisuals`.
4. Blocks, screens, settings, commands and API entries, with the lists from the machine base.

Steps 1 and 2 need nothing from the five electric blocks. Each step ends with a strict build and a commit.
