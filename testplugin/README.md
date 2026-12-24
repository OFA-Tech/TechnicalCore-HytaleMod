# TechnicalCore probe

Throwaway plugin for the ten checks in section 10 of `docs/superpowers/specs/2026-12-24-machine-base-and-electric-power-design.md`. It is a separate Gradle build. The main build does not know it, so it never reaches the shipped jar. Delete this folder once the answers are in the design.

**Do not start it before all four mods are built** (owner's rule, 2026-12-24). Checks 1 and 2 were run before that rule; `docs/in-game-checks.md` has the results. For the others, "Expected" is what the 0.8.3 source suggests, not a result.

## Start

Ask the lead first. Only one Hytale server can run on this PC.

```
.\gradlew.bat -p testplugin build
.\gradlew.bat -p testplugin runServer
```

Before the first check, look in the server log for errors that name `TCProbe` or `TechnicalCoreProbe`. A broken block file would make every later answer worthless.

The server needs its own login before a player can join: it keeps it in `testplugin/run/auth.enc`, which does not exist yet. Run `/auth login device` in the server console once and finish it in a browser. Later starts reuse it while it stays valid. The console-only checks need no player login.

Use a new test world. A player needs operator rights. Console commands are the same without the `/`.

- `X Y Z` is a free spot far from spawn and from every player, for example `1000 100 1000`.
- Do not use `/chunk unload`: it skips the unload event and does not wait for saving.
- `/block set` does not join shapes. Checks 3 and 4 need blocks placed by hand.
- `/tcprobe read` loads the area it reads.

## Who is needed

| Check | Player in game | Console is enough |
|---|---|---|
| 1 Saved block data | | yes |
| 2 Writes while unloading and stopping | | yes |
| 3 Cable keeps its share when its shape changes | yes | |
| 4 Cable joins a machine | yes | |
| 5 Item slots in a custom screen | yes | |
| 6 Output slot refuses items | yes | |
| 7 Cancelled placement is seen | yes | |
| 8 Items keep charge and burn time | yes | |
| 9 Same recipes as the furnace | yes, to use the furnace | the list only |
| 10 Cost per tick | | yes |

An empty server keeps ticking its world and unloads areas (seen on 2026-12-24).

## Checks

### 1. Block data survives unloading and a restart

1. `/tcprobe unloadmode true`
2. `/block set X Y Z TCProbe_Battery`
3. Wait until the chat says the block has been set, then `/tcprobe write X Y Z 1234 5678`
4. Stay away for two minutes, then `/tcprobe read X Y Z`.
5. `/stop`, start again, `/tcprobe read X Y Z`.

Expected: `energy=1234 burnMillis=5678` both times. `unloadMark` of 1 or more in step 4 proves the area really tried to unload. If it is 0, step 4 proved nothing: wait longer.

### 2. Writes at the last moment are saved

Unloading, continuing from check 1:

1. Note `unloadMark` after a read, wait two minutes, read again.
2. `/tcprobe unloadmode false`, read, wait two minutes, read again.

Expected: with `true` the number is 1 higher after each unload. With `false` it stays the same, because Hytale removes the area right after the event. That would mean our code must cancel one unload to save.

Stopping: note `stopMark`, `/stop`, start, read.

Expected: `stopMark` is exactly 1 higher.

### 3. A cable keeps its share when its shape changes

1. Hold `TCProbe_Cable` (`/give TCProbe_Cable --quantity=20`) and place one upright cable.
2. `/tcprobe write` 700 0 at its position.
3. Place a `TCProbe_Machine` on top of it and another one against its side, at the same height as the cable.
4. The cable turns into a corner. `/tcprobe read` its position.
5. Repeat where the cable's X is a multiple of 32 and the machine at its side is at X - 1, so they are in two areas.

Expected: `energy=700` every time. 0 means the share was lost, 1400 means it was counted twice. If the cable does not change shape, this check has no answer: repeat it with cables in place of the machines.

### 4. A cable joins a machine

Watch the shape in step 3 of check 3.

Expected: the cable bends toward the machine, although the machine has its own rule set. A cable with one neighbour does not change, because Hytale's pipe rules need two.

### 5. Item slots in a custom screen

1. `/tcprobe screen`
2. Drag the battery from slot 1 to slot 2.
3. If your inventory is visible, drag an item from it onto a slot.

Expected: unknown, this is a real question. Write down whether the battery is shown and copy every `Screen event:` line from the chat. It passes only if the events say which item and which slot. The screen moves nothing by itself.

### 6. The output slot refuses items

1. `/tcprobe slots`. Slot 2 starts with a battery and is output only.
2. Take the battery out.
3. Try to put any item into slot 2: by dragging, by shift-click with slot 1 already full, and by dragging a stack across both slots.

Expected: taking out works, and slot 2 never accepts anything. Items left in this window are lost when it closes.

### 7. A cancelled placement is seen

`/tcprobe placeevent`. No block is placed.

Expected:

```
Listener cancels: true, we see cancelled: true
Listener cancels: false, we see cancelled: false
```

If the second line says `true`, something else on the server refuses it and the check has no answer.

### 8. Battery and generator items keep their data

1. `/tcprobe items` gives a battery with 5,000 J and a generator with 42 seconds of burn time.
2. Hold each one and run `/tcprobe held`. Note the text.
3. Put both in a chest, take them out, `/tcprobe held` again.
4. Drop both, pick them up, `/tcprobe held` again.
5. Put one in a chest and keep the other, `/stop`, start, `/tcprobe held` again.
6. Place both and `/tcprobe read` them.

Expected: the text never changes. The placed battery reads `energy=5000`, the placed generator reads `burnMillis=42000`.

Not covered: breaking a charged block. In the 0.8.3 source breaking does not copy block data to the item, so our own code must do that in step 3 of the build order.

### 9. Same recipes as Hytale's furnace

1. `/tcprobe recipes` lists what our machine would make: input, output, seconds.
2. In a Hytale furnace, smelt three recipes from the list, one of them with more than one input or output if there is one.
3. Look for anything the furnace accepts that is missing from the list.

Expected: same outputs and amounts. The furnace may be faster than the listed time if its tier changes the speed; write down both times.

### 10. Cost per tick

Do this last: it changes the energy of every probe block that is loaded.

1. `/tcprobe cost true`, wait for three log lines, `/tcprobe cost false`. This is the line code alone.
2. `/tcprobe fill X Y Z` in an empty area. It overwrites the bottom of that 32x32x32 area.
3. `/tcprobe cost true` right away, before the area stops ticking, wait for three log lines, `/tcprobe cost false`.

Each line shows the average and worst time per tick in microseconds over 200 ticks, and the number of probe blocks written once per 20 ticks.

Expected: at least 1,100 probe blocks in step 3. Limit set by the lead: at most 1 ms (1,000 microseconds) per tick on average. Write down the worst tick too. If it is above 5 ms, find out what caused it instead of calling it a pass. Do not run this check while someone is playing on this PC. Not included: running machine jobs (the 100 machines only ask for power) and Hytale's own saving, which happens outside the measured part.
