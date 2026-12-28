# Breaker and placer

*Not yet tested in game.*

Both run on electric power and reach **one block**: the one their marked top side points at.

| | Block breaker | Block placer |
|---|---|---|
| Power | 1,000 W | 500 W |
| Energy for each block | 1,000 J | 200 J |
| Speed | At most one block a second | At most one block a second |

## Where they work

- Only in land their **owner has claimed**. Admin mode does not widen this.
- While ControlCore cannot read its claims file, they wait and keep everything.
- Never into the next chunk (a 32 block square).
- Claims and other mods can refuse, through ControlCore. While the owner is away, other mods are not asked about a
  placement; claims and ControlCore's block guards still are.
- ControlCore's own switches for block changes by machines apply too.

## What they never break

Containers, other machines, growing crops, unbreakable blocks, and blocks that something may be resting on. The
breaker needs 3 empty output slots. The placer only fills empty space, and does not place blocks or items that carry
their own data. Filled buckets, mugs, tankards and watering cans stay in its slot.

A server makes at most 100 block changes a second with these machines, and 8 in one tick of a world.
