# Structures of many blocks

Design only. No code until the lead approves it. Claims about Hytale 0.8.3 and ControlCore 0.27 come from reading their
code. **Nothing here has been run.**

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
other cells are not listed. Resizable hollow boxes are left out.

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
that position: "part of another structure". So that this survives a restart in any loading order, the **main block**
saves one number, the time it last became complete (machine save version 7 to 8). It is cleared only by a Not complete
answer. Parts still save nothing.

One limit: while the older main block is not loaded, nobody knows its claim, so a newer one can use the shared block.
When the older one loads, it takes the block back and the newer one pauses. Nothing is made or lost by this.

## 4. Breaking something in the middle of work

The check runs on the world thread in the same step, before the machine uses the answer, so no block can change in
between.

- **A part is broken:** the next step answers Not complete and the machine pauses. The part drops as that block always
  does. The job stays in the main block and goes on when the part is back.
- **The main block is broken:** the machine breaks as it does today (same drops, same rules for the running job), and
  its positions are free. The parts are untouched.

Parts hold nothing and hand out nothing for the structure, so there is nothing to copy. In this first build, pipes and
cables connect to the main block only.

## 5. Cost

- **Limit:** a pattern has at most 125 positions beside the main block, each at most 8 blocks away along each axis.
  Such a box touches at most 8 chunk sections.
- **One check:** at most 125 block reads and 4 claim lookups.
- **Burst:** every Hytale block section counts its changes. The main block remembers the counts of its sections. A step
  reads at most 8 counts; only if one differs, or a section appeared or went, does it check again. A thousand changes
  between two steps cost one check. Changes near the structure but not part of it can also cause one; light updates can
  too.
- Claims do not change a section's count. They are asked again after ControlCore's `ClaimChanged` event, and at most
  once a second otherwise, so that the claim switch is noticed too.
- A sleeping machine also wakes when a count or a claim answer changes.

The time of a check is **not measured**. It will be, and reported as numbers, not as a test.

## 6. Claims

Every position, the main block included, must be on land that nobody claimed, or in a claim the main block's owner owns,
or in one that trusts the owner to build. A main block without an owner works on unclaimed land only. While the claim
file cannot be read, the answer is can't-tell.

We do **not** ask `mayBuild`, because it says yes to an admin in admin mode. We read the claim with `claims().at` and
look at its owner and trust list ourselves.

**Known gap:** trust that another mod gives through ControlCore's `ClaimFriends` cannot be seen this way, so such a
friend is refused. To close it, ControlCore needs a question like `mayBuild` that ignores admin mode.

## 7. Other mods

Additions to the public API, no change to what exists:

- `Shape` (with `Pattern` now), built with a builder that refuses a shape over the limits.
- A machine type may carry a shape. Addons add such machines the same way as others today.
- A check that any mod can call for a shape at a block address, with the same answer. World thread only. It changes
  nothing: it takes no positions and saves nothing.

The example addon gets one small shaped machine, built from the public API.

## 8. Screen

No command is added. The machine's page shows the answer in its status line. When it is not complete, the page lists up
to 10 wrong positions and how many more there are: "Casing: 2 left, 1 up, 0 back", seen from the front of the main
block. So a player places the main block, opens it and reads what to build. Opening the page changes nothing.

## 9. Connected blocks (later)

Starting at the main block, collect touching blocks whose id may join, on the same grid, until none are left or the size
limit is passed. Terrain stays out because its ids do not join. A touching position that is not loaded gives
can't-tell. The answer, the ownership rule and the claim rule are the ones above. Its size limit and cost are decided
with the moving-block engine, against real ship rules.

## 10. Tests

Failing test first for: each of the three answers; each reason; four facings; two main blocks on one block, in both
loading orders; breaking a part and the main block mid-job; unload and reload of part of the area; a burst costing one
check; each claim case, admin mode included; old saves still loading. The restart and break test over all holding
blocks covers the example machine. Turning a pattern, and reading Hytale's section counts, facing and large blocks,
need in-game check rows.

## What was looked at first

HelixCore's `Rite` checks blocks around a centre and returns what is missing. It counts an unloaded block as air, has no
facing, no claims and no ownership, and matches a word of an id. We take the idea of returning what is missing, not the
code.
