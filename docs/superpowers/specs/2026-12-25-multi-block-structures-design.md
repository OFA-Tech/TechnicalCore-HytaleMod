# Structures of many blocks

Approved by the lead on 2026-12-25, with the rules below. Claims about Hytale 0.8.3 and ControlCore 0.27 come from
reading their code. **Nothing here has been run.**

It builds on section 11 of [the framework design](2026-12-24-power-and-addon-framework-design.md): the main block holds
everything, the other blocks save nothing.

## 1. One checker, two ways to describe a shape

A `Shape` is one of two kinds, and both give the same answer. Only `Pattern` is built now. `Connected` comes with the
moving-block engine.

| Kind | The author says | Good for |
|---|---|---|
| `Pattern` | each position from the main block, and which block ids may stand there (or air) | big machines |
| `Connected` | which block ids may join, the largest size, and least and most counts | ships, anything of free form |

Ids are whole block ids, never a word of an id. A pattern turns with the main block in the four compass directions. A
main block that lies on its side or upside down is "not complete". A large block is listed once, at its main cell; its
other cells are not listed. A listed position that holds another block's side cell is a wrong block, unless the pattern
lists that large block at its main cell. Resizable hollow boxes are left out.

The checker is plain code. It gets the shape, the main block's position and facing, and a way to read a block. It gets
no power to change anything.

## 2. Three answers

| Answer | When | Carries |
|---|---|---|
| Complete | every position is loaded, right, free and allowed | the positions |
| Not complete | at least one loaded position is wrong | for each: where, what belongs there, why |
| Can't tell yet | nothing loaded is wrong, but something could not be read | the positions that could not be read |

Why a position is wrong: wrong block, part of another structure, or the owner may not build there. `Connected` can also
answer "too big" or "needs 2 more of X", so the position is optional in the answer.

A machine works only while the answer is Complete. Otherwise it **pauses**: it takes no power, moves no progress and
finishes no job. Its items, liquids, energy, upgrades and running job stay as they are. Pipes and players can still move
its items as usual. Its status line says which of the two it is. Can't-tell is never treated as not complete.

## 3. One block, one structure

The grid keeps, in memory only, which main block holds each position. A main block takes its positions when its answer
becomes Complete, and gives them up when it becomes Not complete, is broken or is unloaded. Can't-tell keeps them.

When a second main block wants a held position, **the one that completed first keeps it**. The second is Not complete at
that position: "part of another structure".

So that this survives a restart in any loading order, the **main block** saves the time it completed (machine save
version 7 to 8). Parts still save nothing.

- The time is written when a structure becomes complete and is not rewritten while it stays complete. Only a Not
  complete answer clears it.
- A new time is the later of the server clock and one more than the highest time ever given out. The mod keeps that
  highest number in its own data, so a clock that moved back never puts an older structure behind a newer one.
- Equal times (possible only if that data is lost or a crash rolls it back): the lower block position wins, compared by
  height, then x, then z.

While the older main block is not loaded, nobody knows its claim, so a newer one can use the shared block. When the older
one loads, it takes the block back and the newer one pauses, keeping its job, items and energy.

## 4. Breaking something in the middle of work

The check runs on the world thread in the same step, before the machine uses the answer, so no block can change in
between.

- **A part is broken:** the machine pauses. The part drops as that block always does. The job stays in the main block and
  goes on when the part is back.
- **The main block is broken:** the machine breaks as it does today (same drops, same rules for the running job), and
  its positions are free. The parts are untouched.

Parts hold nothing and hand out nothing for the structure, so there is nothing to copy. Pipes and cables connect to the
main block only.

## 5. When it is checked, and the cost

**Limit:** a pattern has at most 125 positions beside the main block, each at most 8 blocks away along each axis. Such a
box touches at most 8 chunk sections and 4 chunks. **One full check:** at most 125 block reads and 4 claim lookups.

Every Hytale block section has a counter that rises when a block in it changes. It is really a lighting counter, so it is
a shortcut and never the only guard.

- **Working:** it reads the counts every step, so a broken part is seen in the same step. A full check follows a changed
  block count at once. A changed claim (ControlCore's `ClaimChanged`) or a change in which structure holds a block is
  seen by every structure together, so those checks are spread over one second.
- **Paused or sleeping:** once a second it reads only the counts. A changed count, claim or holding brings a full check.
  **Before it starts or finishes any work it is checked fully**, so a missing part never makes anything.
- **Safety net:** a full check every 10 seconds even if no count changed, because not every change may count.
- Within one check, the claim is asked once for each chunk, since claims cover whole chunks.
- First checks, and the one-minute wake of sleeping machines, are spread over one second.
- A thousand changes between two looks cost one check.

### Measured

500 structures of 124 parts each, 2 minutes of 50 ms steps, one claim change every 10 seconds, on a Ryzen 7 9800X3D.
The world and claims are test stand-ins, so **Hytale's and ControlCore's own cost is not included**. Times are for one
step of the whole grid. The test was temporary; nothing fails on a slow PC.

| Safety net | State | Median | Mean | 99th percentile | Worst step | Block reads a second | Claim lookups a second |
|---|---|---|---|---|---|---|---|
| 1 s | working | 1.38 ms | 1.65 ms | 6.5 ms | 20 ms | 62,000 | 1,126 |
| 1 s | paused | 0.54 ms | 0.60 ms | 1.5 ms | 5.5 ms | 62,000 | 1,126 |
| 1 s | sleeping | 0.013 ms | 1.15 ms | 26 ms | 52 ms | 62,000 | 1,126 |
| **10 s** | working | 0.23 ms | 0.32 ms | 1.6 ms | 3.5 ms | 6,716 | 121 |
| **10 s** | paused | 0.005 ms | 0.06 ms | 0.7 ms | 1.7 ms | 6,458 | 117 |
| **10 s** | sleeping | 0.009 ms | 0.09 ms | 1.3 ms | 2.9 ms | 7,233 | 131 |

The 1 s rows were taken before the sleeping machines' wake was spread. Counts read a second: 80,000 working, about
4,000 paused or sleeping. 30 s was also measured and saved little more, so 10 s was chosen: it is how long a working
structure can go on after a change that moved no count.

## 6. Claims

Every position, the main block included, must be on land that nobody claimed, or in a claim the main block's owner owns,
or in one that trusts the owner to build. A main block without an owner works on unclaimed land only. While the claim
file cannot be read, the answer is can't-tell.

We do **not** ask `mayBuild`, because it says yes to an admin in admin mode. We read the claim with `claims().at` and
look at its owner and trust list ourselves.

**Accepted gap for the first build:** trust that another mod gives through ControlCore's `ClaimFriends` cannot be seen
this way, so such a friend is refused. It goes into the in-game checks and the API guide. The lead is asking ControlCore
for a build question that ignores admin mode; we switch when it is released.

Other protection mods are not asked about parts, since a structure changes no blocks. The API guide says so.

## 7. Other mods

Additions to the public API, no change to what exists:

- `Shape` (with `Pattern` now), built with a builder that refuses a shape over the limits.
- A machine type may carry a shape. Addons add such machines the same way as others today.
- A check that any mod can call for a shape at a block address (`BlocksApi.checkShape`), with the same answer. It may be
  called from any thread and answers later, like the other block calls. It changes nothing: it takes no positions and
  saves nothing.

The example addon gets one small shaped machine, built from the public API.

## 8. Screen

No command is added. The machine's page shows the answer in its status line. When it is not complete, the page lists up
to 10 wrong positions and how many more there are: "Casing: 2 left, 1 up, 0 back", seen from the front of the main
block. So a player places the main block, opens it and reads what to build. Opening the page changes nothing. A preview
in the world stays an idea.

## 9. Connected blocks (later)

Starting at the main block, collect touching blocks whose id may join, on the same grid, until none are left or the size
limit is passed. Terrain stays out because its ids do not join. A touching position that is not loaded gives
can't-tell. The answer, the ownership rule and the claim rule are the ones above. Its size limit and cost are decided
with the moving-block engine, against real ship rules.

## 10. Tests

Failing test first for: each of the three answers; each reason; four facings; another block's side cell at a listed
position; two main blocks on one block, in both loading orders, with equal times and with a clock moved back; an older
main block taking a shared block back while the newer one keeps its job, items and energy; breaking a part and the main
block mid-job; a change that moves no count, found within a second while working and before any work after sleep; unload
and reload of part of the area; a burst costing one check; each claim case, admin mode included; old saves still loading.
The restart and break test over all holding blocks covers the example machine. Turning a pattern, and reading Hytale's
section counts, facing and large blocks, need in-game check rows.

## What was looked at first

HelixCore's `Rite` checks blocks around a centre and returns what is missing. It counts an unloaded block as air, has no
facing, no claims and no ownership, and matches a word of an id. We take the idea of returning what is missing, not the
code.
