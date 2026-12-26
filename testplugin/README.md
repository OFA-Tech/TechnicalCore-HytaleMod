# TechnicalCore probe

Throwaway plugin for the ten checks in section 10 of `docs/superpowers/specs/2026-12-24-machine-base-and-electric-power-design.md`. It is a separate Gradle build. The main build does not know it, so it never reaches the shipped jar. Delete this folder once the answers are in the design.

**Do not start it before all four mods are built** (owner's rule, 2026-12-24). Checks 1 and 2 were run before that rule; `docs/in-game-checks.md` has the results. For the others, "Expected" is what the 0.8.3 source suggests, not a result.

## Start

Ask the lead first. Only one Hytale server can run on this PC.

No check needs a `/tcprobe` command typed: each one is a button. Press **Ctrl+F**, open **Mod Hub** and pick the card
**TechnicalCore probe**. Type a position in **Place** as `X Y Z` and press Save; type `energy burn` in **Write** and
press Save. The answer to a button is in the chat. The commands stay for the console. ControlCore is needed, and the
build takes it from its checkout beside this one.

```
.\gradlew.bat -p testplugin build
.\gradlew.bat -p testplugin runServer
```

Before the first check, look in the server log for errors that name `TCProbe` or `TechnicalCoreProbe`. A broken block file would make every later answer worthless.

The server needs its own login before a player can join: it keeps it in `testplugin/run/auth.enc`, which does not exist yet. Run `/auth login device` in the server console once and finish it in a browser. Later starts reuse it while it stays valid. The console-only checks need no player login.

Use a new test world. A player needs operator rights.

- `X Y Z` is a free spot far from spawn and from every player, for example `1000 100 1000`.
- Do not use `/chunk unload`: it skips the unload event and does not wait for saving.
- Place the probe blocks by hand, from the creative inventory: a block set by command does not join shapes.
- **Read block** loads the area it reads.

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

## One sitting: liquid, text and ship tests

Do these in order, top to bottom. You need one account and one world that may be destroyed, and you restart the server
once. Nothing here has been run yet, so a step that fails is a result: write down what happened and go on.

`C>` means type it in the server window, without `/`. `G>` means type it in the game chat. The commands below assume the
world is called `default`, which is the name a new server gives it.

| # | Do | You should see | Write down |
|---|---|---|---|
| 1 | If the folder `testplugin\run\universe` exists, rename it to `universe-old` | | |
| 2 | In the repo folder: `.\gradlew.bat -p testplugin runServer` | The server starts | Every error line that names `TCProbe` or `TechnicalCoreProbe` |
| 3 | `C> auth login device`, then finish it in the browser | The login is accepted | |
| 4 | Join the server from the game (address `localhost`). Then `C> op add <your name>` | You are in a new world and are an operator | |
| 5 | Walk to the area where x and z are both between 0 and 31, and look around | | Take screenshots of what stands there. Then go well away from it until step 18 |
| 6 | `G> /tcprobe look` | A line at the top left names the block under your crosshair and its position | |
| 7 | Look at five different blocks, near and far, then at the sky | The name matches the block each time; the sky says `nothing within 32 blocks` | Wrong names and flicker |
| 8 | Look at a block, `G> /tcprobe label` | "TCProbe label" stands over that block | |
| 9 | Walk away until you cannot read it, then look at it from behind a wall | | The distance, and whether it shows through the wall |
| 10 | `G> /tcprobe label`, then `G> /tcprobe look` | The label and the line are both gone | Anything that stays |
| 11 | Stand on flat ground with 5 free blocks ahead. `G> /tcprobe water place throwaway` | Water shows 5 blocks ahead at your feet. If it says the place is not air, turn and try again | What the chat says |
| 12 | Watch for half a minute | The water flows outwards | How far it goes |
| 13 | `G> /tcprobe water remove`, watch for half a minute | The source is gone and the flowed water drains. Always do this before the server stops | Any water that stays |
| 14 | `G> /tcprobe look` (leave it on) | The line is back | |
| 15 | Stand on flat ground. `G> /tcprobe ship make throwaway` | A 5x5 stone floor with a post and a chest, named "TCProbe ship", 10 blocks ahead. The server window says `Ship grid asked for column 0 0` | Which of floor, post, chest and name you see |
| 16 | Jump onto the floor and walk. Then stand still and `G> /tcprobe ship move 20` | You walk on it without being pulled back or hurt, and you travel 20 blocks east in 20 seconds | Whether you fall through, get pulled back, or are left behind |
| 17 | On the floor: open the chest, then place and break a block | All three work | Which do not |
| 18 | Stand on the floor and leave the game. `C> tcprobe ship move 20 --world=default`. Wait 20 seconds and join again | Probably you are where you left and the ship has moved on. The look line is gone | Where you appear, and whether the line is gone |
| 19 | `C> tcprobe ship remove --world=default`, then `C> stop`, start the server again (step 2) and join | The ship is removed and the server stops and starts | Error lines |
| 20 | Go to the area from step 5, then to the places of the label and the water | The area matches your screenshots. No ship, no label, no water | Every difference |

If the window says `No ship in this world` in step 18, or `The ship's entity is gone without a remove command`, write
that down.

The water is written **without asking any claim**, and the probe forgets it at a restart. The label's area is kept awake,
so a label that vanishes far away is how the game draws it. The ship design and what each failure would mean for the
ship engine are in `plans/designs/moving-blocks-t1.md`; the tests are T8 (look ray and label), T6 (water) and T1 (ship).

## Checks

### 1. Block data survives unloading and a restart

1. **Cancel unload: on**
2. Place a `TCProbe_Battery` and note its position.
3. **Place** = that position, **Write** = `1234 5678`, **Write block**.
4. Go far away for two minutes, then **Read block**.
5. Stop the server from its window, start again, **Read block**.

Expected: `energy=1234 burnMillis=5678` both times. `unloadMark` of 1 or more in step 4 proves the area really tried to unload. If it is 0, step 4 proved nothing: wait longer.

### 2. Writes at the last moment are saved

Unloading, continuing from check 1:

1. Note `unloadMark` after **Read block**, stay away two minutes, read again.
2. **Cancel unload: off**, **Read block**, stay away two minutes, read again.

Expected: with `true` the number is 1 higher after each unload. With `false` it stays the same, because Hytale removes the area right after the event. That would mean our code must cancel one unload to save.

Stopping: note `stopMark`, stop the server from its window, start, **Read block**.

Expected: `stopMark` is exactly 1 higher.

### 3. A cable keeps its share when its shape changes

1. Take `TCProbe_Cable` from the creative inventory and place one upright cable.
2. **Write block** with `700 0` at its position.
3. Place a `TCProbe_Machine` on top of it and another one against its side, at the same height as the cable.
4. The cable turns into a corner. **Read block** at its position.
5. Repeat where the cable's X is a multiple of 32 and the machine at its side is at X - 1, so they are in two areas.

Expected: `energy=700` every time. 0 means the share was lost, 1400 means it was counted twice. If the cable does not change shape, this check has no answer: repeat it with cables in place of the machines.

### 4. A cable joins a machine

Watch the shape in step 3 of check 3.

Expected: the cable bends toward the machine, although the machine has its own rule set. A cable with one neighbour does not change, because Hytale's pipe rules need two.

### 5. Item slots in a custom screen

1. **Open screen**
2. Drag the battery from slot 1 to slot 2.
3. If your inventory is visible, drag an item from it onto a slot.

Expected: unknown, this is a real question. Write down whether the battery is shown and copy every `Screen event:` line from the chat. It passes only if the events say which item and which slot. The screen moves nothing by itself.

### 6. The output slot refuses items

1. **Open slots**. Slot 2 starts with a battery and is output only.
2. Take the battery out.
3. Try to put any item into slot 2: by dragging, by shift-click with slot 1 already full, and by dragging a stack across both slots.

Expected: taking out works, and slot 2 never accepts anything. Items left in this window are lost when it closes.

### 7. A cancelled placement is seen

**Place event**. No block is placed.

Expected:

```
Listener cancels: true, we see cancelled: true
Listener cancels: false, we see cancelled: false
```

If the second line says `true`, something else on the server refuses it and the check has no answer.

### 8. Battery and generator items keep their data

1. **Give test items** gives a battery with 5,000 J and a generator with 42 seconds of burn time.
2. Hold each one and press **Show held item**. Note the text.
3. Put both in a chest, take them out, **Show held item** again.
4. Drop both, pick them up, **Show held item** again.
5. Put one in a chest and keep the other, restart the server, **Show held item** again.
6. Place both and use **Read block** on them.

Expected: the text never changes. The placed battery reads `energy=5000`, the placed generator reads `burnMillis=42000`.

Not covered: breaking a charged block. In the 0.8.3 source breaking does not copy block data to the item, so our own code must do that in step 3 of the build order.

### 9. Same recipes as Hytale's furnace

1. **List recipes** lists what our machine would make: input, output, seconds.
2. In a Hytale furnace, smelt three recipes from the list, one of them with more than one input or output if there is one.
3. Look for anything the furnace accepts that is missing from the list.

Expected: same outputs and amounts. The furnace may be faster than the listed time if its tier changes the speed; write down both times.

### 10. Cost per tick

Do this last: it changes the energy of every probe block that is loaded.

1. **Measure: on**, wait for three log lines, **Measure: off**. This is the line code alone.
2. **Fill area** (press twice) with a position in an empty area. It overwrites the bottom of that 32x32x32 area.
3. **Measure: on** right away, before the area stops ticking, wait for three log lines, **Measure: off**.

Each line shows the average and worst time per tick in microseconds over 200 ticks, and the number of probe blocks written once per 20 ticks.

Expected: at least 1,100 probe blocks in step 3. Limit set by the lead: at most 1 ms (1,000 microseconds) per tick on average. Write down the worst tick too. If it is above 5 ms, find out what caused it instead of calling it a pass. Do not run this check while someone is playing on this PC. Not included: running machine jobs (the 100 machines only ask for power) and Hytale's own saving, which happens outside the measured part.
