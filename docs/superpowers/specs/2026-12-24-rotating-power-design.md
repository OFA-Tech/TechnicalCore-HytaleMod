# Rotating power and the converter

Date: 2026-12-24. Status: **approved by the lead on 2026-12-24**, with all recommendations in section 9 and three changes that are worked in below: opposing engines, the gear limit and engines that change all the time. It is built after the machine base and the five electric blocks. Nothing here was run in Hytale.

**[call]** marks my own choice where the approved plan is silent. Section 9 lists the decisions.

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
| Speed | Turns per minute, plus a direction. An engine's top speed is a whole number from 1 to 1,000. Behind gears it can be a fraction such as 7.5 | Players know it |
| Force | Whole joules per turn, at most 1,000,000 for one block | Power is then `force x speed / 60` with no pi in it. What is left after dividing is carried to the next step |
| Gear ratio | How often the speed doubles or halves, as a whole number | It is exact and cannot overflow, however long the row is |

The screen shows force as "load".

**Fractions:** speeds are stored as whole numbers of 1/1,048,576 turn per minute (20 halvings). Within the gear limit of section 2 every speed is exact. Only the screen rounds, to one decimal: 7.5 stays 7.5, and a speed above 0 that would round to 0.0 is shown as "less than 0.1".

## 2. Parts and lines

- A **shaft** connects at its two ends. A **gear** connects at its two ends and to gears beside it that point the same way. Gears side by side turn in opposite directions. A **gearbox** turns the direction of a shaft by 90 degrees.
- A small gear beside a large one changes speed 2 to 1. Twice the speed means half the force, so gears never add power.
- Finding, joining and cutting lines reuses `Lines` from the electric engine. It needs one addition: a face gets a kind, and two faces connect only if the kinds match. Two gears that point different ways then simply do not touch.
- Every part gets its number of doublings compared with the slowest part of the line, found by walking the line once after it changed.
- **Gear limit:** the fastest and the slowest part of a line may be at most 20 doublings apart, about 1 to 1,000,000. Past that the line stops and names its fastest part; with several equally fast ones, the first in position order. Nothing wraps around and nothing throws. With this limit and the force limit, the sums fit for millions of machines on one line.

**Gears in a loop that would have to turn at two speeds at once** are a wrong connection. The line stops and names both positions.

**Engines that turn against each other** do not stop the line:

- The direction with the most rated force wins. Rated force is the most an engine can ever give, converted through the gears.
- Every connected engine counts, running or not. When the strong side runs out of fuel the line does not reverse; it stops for lack of force.
- Engines on the weaker side give nothing, use no fuel and say "turns against this line".
- Only an exact tie stops the line. It names the first engine of each side in position order.
- What this leaves open: a stronger engine placed the wrong way round still takes over the direction, also without fuel. Claims and protection mods decide who may build there. If the strong side is in an area that unloads, the rest is a new line and may turn the other way.

## 3. Which speed a line gets

Only engines on the winning side count here. Each has a force and a top speed. Above its top speed it gives nothing.

1. Collect the top speeds of the running engines, converted to the slowest part of the line.
2. Try them from fast to slow. At each speed, add up the force of the engines that still work at it.
3. The first speed at which that force carries the load wins.
4. If none does, the line is **overloaded**: it stops and shows the force it has and the force it needs.
5. A speed that would turn any part faster than 1,000 turns per minute is skipped. If that leaves none, the line stops and names that part.

Because of step 3, a small fast engine cannot stop a strong slow line: the line keeps the slower speed, where both engines help. An engine that is too slow for the line says so in its readout.

**No flicker [call].** A connected machine always counts with its full load, also when it has nothing to do. Otherwise an overloaded line would stop its machines, lose the load, start again and overload again. Fuel is still used only for work that was really done.

## 4. One step

The speed is only calculated again when something changed:

- **Blocks:** a part, an engine or a machine was added, removed or turned. All such changes of one tick are handled together, on that tick.
- **Engines:** one started, stopped or changed its force. This happens **at most once every 5 seconds per line**. The first change after a quiet time counts at once; later ones wait and then the newest values are used. **Exception, decided by the lead:** the start and the end of a press on a hand crank are read at once.

The limit is for engines such as wind, whose force changes all the time, and an addon cannot get around it with a rule. Only engines turned by hand are excepted: a press lasts 2 seconds, so with the limit a second press could be over before the line reads it, and the player would get nothing. Pressing while it already turns changes no force and causes no calculation. Between two calculations nothing is made for free, because machines only get energy the engines really gave. The API text tells addon authors: report the force as often as you like, the line reads it at most every 5 seconds; the rated force is fixed when the engine is registered.

On all other ticks:

1. Each machine asks for the energy it can use at its speed, at most `force x turns`.
2. The engines give it from their buffers, each in proportion to its force. Nothing is delivered that was not taken.
3. The energy goes to the machines' jobs.

Machines pay their jobs in joules already, so the machine base works unchanged. A machine on a faster shaft is simply faster.

An error pauses that one line, like an electric line, and shows up in the same admin list.

## 5. Engines and the converter

**Engine.** Burns the same fuels as the generator, with the same code: the fire fills a 1,000 J buffer and pauses while it is full. The rules for restarts and for breaking it are the same too.

**Who may break them:** the engine and the converter follow the machine rule. A private one is broken only by its owner or an admin.

**Shaft sides [call]:** the shaft goes through an engine, so engines in a row that face the same way add up. A converter has its shaft only on the side it faces; its other sides connect to cables.

**Converter.** One block with a shaft side and a cable side, and a switch:

| Mode | It is | Loss |
|---|---|---|
| Shaft to cable | A load on the shaft and a generator on the cable | 10% |
| Cable to shaft | A machine on the cable and an engine on the shaft | 10% |

- The loss makes every loop run down. A loop with two converters keeps at most 81% per round.
- When the cable cannot take more, the converter uses nothing from the shaft, so no fuel is wasted.
- **Starting again [call]:** an engine or converter whose buffer ran empty starts again only when the buffer is full. A converter with too little electricity then runs in clear bursts and says "not enough electricity", instead of flickering every tick. Bursts are often shorter than the 5 seconds between two force reads. The line can then show as turning for up to 5 seconds while the converter refills, and a full converter can wait up to 5 seconds for the line to start again. Nothing is lost, but less power gets through.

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
| 1 | Which speed wins with several engines? | The fastest one that carries the load (section 3). Which direction wins is in section 2 |
| 2 | Does an idle machine count as load? | Yes, but it uses no fuel. It is what stops the flicker |
| 3 | How much does the converter lose? | 10% each way. Without a loss, loops would run for free forever |
| 4 | One converter block or two? | One with a switch. It is less code and easier to understand |
| 5 | Do large gears take up more than one block? | No, one block each at first. Larger models need Hytale's multi-block parts and can come later without changing the rules |
| 6 | Is a rotating machine that makes items in the first version? | No. The converter is enough to prove load, and the list is open to addons |
| 7 | Does the line stop on overload, unlike electricity? | Yes, that is the approved rule, and it cannot flicker here because of decision 2 |

## 10. Tests

Unit tests, written first:

- Speed choice: one engine, two equal ones, fast and slow, a small fast engine on a strong slow line, none that carries the load.
- Ratios: long gear rows stay exact, a correct loop is accepted, a contradicting loop stops with both positions. Speeds such as 7.5 are exact inside and rounded only for the screen.
- A gear row at the limit runs; one past the limit stops with a position, and so does one of 100 doublings.
- Opposing engines: a weak one leaves the line running and uses no fuel, the strong side out of fuel does not reverse it, an exact tie stops with both positions.
- An engine that changes on every tick causes at most one calculation in 5 seconds, and the newest force is the one used.
- Overload stops, and resumes by itself after an engine is added or a load removed. It never changes state twice without a change from outside.
- Energy: random lines built, cut and joined with a printed seed. What machines got is never more than what engines gave. A loop of converters always runs down.
- An idle machine uses no fuel. An empty engine starts again only when full.
- Cutting a line in unloaded parts never gives power to the part without an engine.
- An error in one line pauses only that line.

## 11. Build order

1. Face kinds in `Lines`, ratios, direction and speed choice as plain code.
2. Energy per step, engine and converter as plain code.
3. Hytale components, systems and `ShaftVisuals`.
4. Blocks, screens, settings, commands and API entries, with the lists from the machine base.

Steps 1 and 2 need nothing from the five electric blocks. Each step ends with a strict build and a commit.
