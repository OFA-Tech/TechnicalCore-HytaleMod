# Machines

*Not yet tested in game.*

## What our machines make

- **Electric furnace:** what Hytale's furnace makes.
- **Electric tannery:** what Hytale's tannery makes.
- **Crusher:** cobblestone into gravel, gravel into sand, and each of Hytale's ten ores into 2 crushed ore. A furnace
  turns each crushed ore into a bar. Salvaging a copper sickle gives no copper ore, so this cannot make metal from
  nothing. It also mills 10 wheat into 1 flour and saws a tree trunk into 1 plank block of its wood, at the same rates as
  Hytale's benches. The wheat must be harvested by hand. Planks come from the 11 woods Hytale has planks for; azure,
  crystal, ice, poisoned, spiral, stormbark, windwillow and mushroom trunks have none. It runs on a shaft or on electricity; both together never give more than one crusher's output. See Turning power.
- **Alloy smelter:** a copper bar and an iron bar into 2 bronze bars.
- **Smelter:** copper, iron, gold, silver or cobalt ore, crushed or not, into a bar. It takes heat from a heat pipe
  beside it, no electricity, and only above the metal's melting point, so it needs the High-Heat Firebox.
  Lost heat pauses it and keeps its progress. Ores without real heat values are named on its screen.
  If an admin changes `smelter-pace`, a bar that was already melting keeps its old cost, and its screen shows a wrong
  real heat until it is done.

## Sides

On a machine's screen, choose what the six face buttons set: items, liquids, gases, electricity or heat. Items,
liquids and gases can go **in**, **out**, **both** or **off**. Electricity is **on** or **off**.

## Waiting

- A machine with only part of a recipe **waits**, and its screen says for what. Pipes never take items back out. Take
  them out by hand, or set a filter on the pipe side that feeds it.
- **No room for the result**: empty the output slots. After you take something out, room is kept for the best recipe
  for one minute.

## Machines of many blocks

Other mods can add machines that need blocks built around them. TechnicalCore itself has none yet. Place the main block
and open it: the screen lists what is missing and where, seen from the front.

- **The structure is not complete**: build or repair what the screen lists. The machine keeps everything meanwhile.
- **Waiting: part of the structure is not loaded**: come closer. Nothing is lost.
- All of it must stand on land nobody claimed, or where the machine's owner may build.

## Upgrades and privacy

Add an upgrade with **Add upgrade** while you hold it or carry it. **Make private** keeps others out. Admins can
always get in.

## The switch

Use a switch to turn it on or off. Crouch and use it to open its page, where its owner can make it private: then only
the owner and trusted players can flip it or open it.

A machine's page has two buttons for it. **Runs** goes through always, with signal, without signal and never; a machine
runs always until you change it. **Switch** opens the list of switches you may use within reach (16 blocks, a server
setting), nearest first, with where each one is by the compass; "No switch" removes the link. Only who may change the
machine can set either, and both the machine's owner and the player who chooses must be allowed to use the switch. While
a machine waits for a switch that is broken, not loaded, out of reach or no longer allowed, it pauses and keeps
everything. *Not yet tested in game.*

A machine's switch can also be a ControlCore frequency. Pick it from the machine's **Switch** list. The list shows up to 50 switches and 50 frequencies, plus the current one, and says how many more it left out. Crouch-use a
switch or open a stock sensor, then choose **Sends on** to bind it to the same frequency. **No frequency** clears a
sender. The signal reaches any distance on the same world grid. If any eligible loaded sender is on, the signal
is on; if no sender can be read, machines waiting for the signal to be on or off pause. Only the frequency owner's
blocks can use a private frequency, and only that owner sees its name. A picked-up switch or stock sensor keeps
the frequency it sends on; placing it again checks the frequency for the new owner. One that ControlCore cannot
find keeps its saved id and sends nothing until it is found again; only one that is found and that the new owner
may not use is cleared and the placer is told. The private name is never shown, not even to an admin. If the
frequency list cannot be read when the block is placed, the saved id is kept and never erased. *Not yet tested
in game.*

## Stock sensor

Place a stock sensor against a chest or tank and use the sensor to open its page. It watches one face, in this
order: east, west, top, bottom, south, north. A chest counts all items, and a tank uses the units shown on its page.
The sensor does not move anything.

Set two whole numbers with `0 ≤ low ≤ high ≤ 1,000,000,000`. The sensor turns **on** strictly below low and **off**
strictly above high, keeping its last state in between and at either number. A new sensor starts off with both
numbers at zero. The threshold and last state survive a restart. Picking up a sensor resets its thresholds and
state; the wrench does not copy them.

Pick a readable sensor from a machine's **Switch** list and use **Runs: with signal** to stop production when stock is
high. If the sensor cannot read the first target, it looks off, its page reports **unknown**, and linked machines wait. The sensor's
owner must be allowed to use the target by its claim and the target's privacy rules. Trusted players can use a
private sensor but cannot change its thresholds. *Not yet tested in game.*

## Collector

A collector pulls dropped items lying within 4 blocks into its 24 item slots, like a chest that gathers what players drop nearby. It uses no power.

- It takes nothing without an owner.
- It takes only items lying where its owner may build: it asks land claims about where the item lies, not where the collector stands. If claims cannot be read, it takes nothing.
- Two collectors never take the same item twice.
- It looks at most twice a second, and takes only what fits in its slots, leaving the rest lying with the right count.

Open it to see its slots, like any chest. It does not take from another machine, pipe or tank: only from items lying on the ground. *Not yet tested in game.*

## Recipes from other mods

Other mods can add recipes with chance results, liquids, gases and heat. TechnicalCore itself ships none of those.

## Moving a machine

A machine you break keeps its closed sides, side settings, run setting and switch in its item. When you place it,
the switch is linked only if you could link it by hand from there. If you could not, the link is dropped, the rest
stays and you are told. Its contents and upgrades drop as items, and its stored energy is lost. Machines with
different settings do not stack.

Batteries, generators and tanks keep their closed sides too. Cables and pipes do not, so they always stack.

## Wrench

Craft it from 3 iron bars and 1 stick at the Workbench, under tools.

- Left click a machine to copy its closed sides, side settings, run setting and switch.
- Right click another block to paste them. It takes what fits and tells you what was left.
- Crouch and right click a side to open or close it.

Only who may change a machine can use the wrench on it. Trusted players cannot. Upgrades, the owner and the trusted
list are never copied. The server forgets what you copied when it restarts.

## Power without cables

A Power Sender takes power from its cable and sends it to your Power Receivers on the same ControlCore frequency. Each gives it to its own cable. Choose the frequency on the block's page.

- 10 % is lost on the way (admin setting `wireless-loss-percent`). Each block moves at most 2,000 W (`wireless-watts`).
- It works anywhere in one world, between loaded blocks only. It does not cross worlds.
- A public frequency links only blocks of the same owner.
- A receiver on the same cable as a sender of its frequency stays off. A longer loop over two frequencies only loses energy.
- Batteries on the sender's cable feed it, and batteries on the receiver's cable are filled.
- The blocks' own buffers are not saved, so a restart or unload loses at most 2,000 J per block. Batteries in different chunks may be saved at different moments, so a hard crash can repeat the last seconds of a transfer.

## Sorter

A sorter moves items from chests touching it to chests within 8 blocks that already hold the same item. It uses no power.
Craft it from 2 sticks and 2 iron bars. Not tested in the game yet.

- Items with no matching chest stay where they are. A full chest takes what fits and the rest stays.
- Only plain chests count: no furnace, tannery, campfire, machine, tank, or chest whose loot nobody has rolled yet.
- A chest touching a sorter never receives sorted items, so two sorters cannot pass items back and forth.
- Without an owner it moves nothing. Both chests must be where its owner may build.
- It moves items twice a second, checking up to 32 chests each time. A newly placed chest is found within 5 seconds.
