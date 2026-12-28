# Turning power

*Not yet tested in game.* A shaft carries turning power. It has a **force** (how much load it can drive) and a
**speed** (turns per minute).

| Block | What it does |
|---|---|
| Shaft | Carries power in a straight line |
| Fuse | A shaft that opens when the engines cannot carry its line |
| Gearbox | Passes power around a corner |
| Small and large gear | Two gears side by side turn against each other; the small one twice as fast |
| Engine | Burns fuel. Force 1,000 J per turn, 60 turns per minute |
| Windmill | Needs free sky; stronger higher up. Force 1,000, 30 turns per minute |
| Water wheel | Needs flowing water beside it. Force 1,000, 15 turns per minute |
| Hand crank | One press turns it for 2 seconds. Force 200, 30 turns per minute |
| Converter | Turns shaft power into electric power, or back. A part is lost |
| Crusher | Runs on a shaft or on electricity (both together never give more than one crusher's output); says why when the shaft's force is not enough |

A shaft stops, and says why, when the load is too high, when engines or gears work against each other, or when a
part would turn too fast. A machine driven by a shaft draws no more than its rated power, so a shaft and a cable
together never give it more than one machine's worth of output.

## Fuse

*Not yet tested in game.* Put a fuse in the shaft before the part you want it to protect.

- When its line stays overloaded for 10 seconds, one fuse opens and cuts off a side that has machines and no engine,
  so the rest turns again. The smallest load that is enough is cut first.
- A fuse in a loop, or with engines on both sides, never opens. Neither does one while part of the line is in an
  area that is not loaded.
- An open fuse shows a gap. Its screen says what the line needed and what the engines gave.
- **Reset** closes it. Whoever may use the block may reset it. Nothing closes it by itself, and if the line is still
  overloaded it opens again after 10 seconds.
- An open fuse stays open after a restart. A picked-up fuse is a new, closed one.
