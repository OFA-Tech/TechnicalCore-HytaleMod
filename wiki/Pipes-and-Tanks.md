# Pipes and tanks

*Not yet tested in game.*

A **pipe** moves items, liquids and gases between chests, Hytale's furnace, tannery and campfire, machines and tanks. Use it to choose what each side does:
joins pipes, pulls, pushes or closed. A side can have a **filter** of up to 9 items. A full bucket in your hand adds
its liquid to a filter.

- Click an entry to change it from the item to one of its tags or resource types, or to give it an amount. A side that
  pushes fills the block up to that amount; a side that pulls leaves it behind. 0 means no amount. "All but these" has
  no amounts.
- A pushing side has a **priority** from -9 to 9. Higher is filled first. It is a preference: if that target is full or
  refuses, the next one gets the items.
- A pulling side shares **in turn**, **nearest first** or **furthest first**, counted in pipes.

- By default a pipe moves 8 items, or 1,000 L or kg, per second for each pulling side.
- A **tank** holds 16,000 L of one liquid and keeps it as an item.
- A pipe that pushes into **Hytale's furnace** puts fuel in its fuel slot and the rest in its input slots; one that
  pulls takes only results. The pipe does not switch the furnace on: do that in the furnace, again after it ran dry.
- A **tannery** and a **campfire** work the same way. A tannery burns no fuel and starts by itself; a campfire is
  switched on like a furnace. The **salvage bench** is filled by hand only.
- Admins can stop pipes from taking items out of chests (and results out of furnaces, tanneries and campfires). See [Settings](Settings).
- Chests have no owner. A pipe at the edge of protected land can empty one inside it if your protection mod does not
  answer for pipes.
- There is no gas tank block yet. Gases move through pipes between blocks that other mods add.

## Full sets

A pulling side can give each of its named filter entries a **set amount**: the whole typed set is exported to one
target, or nothing is. Positive set amounts on one pulling side are the lines of one set, for example 2 iron and
1 coal. Blank or zero leaves an entry out of the set; with no set lines the pipe flows normally.

- The whole set moves to one eligible target inventory, or nothing moves. Items already in the target never reduce
  the typed amount, and a set larger than one stack still goes whole if the target has room for it.
- One source inventory and one target inventory per set. Two chests, two faces or two owners are never pooled for
  one set; other pulls can deliver their own sets after a fresh check.
- While a set waits, the pipe's screen says why for that side. Resting after a large set is normal.
- A set totals at most 256 items. The pipe page refuses a larger total and keeps the old value.
- A set larger than the pull's rate still goes whole, then the face rests until the rate has caught up (16 items at
  8 per second rests two seconds). The rest is kept in memory only; after a restart the face may start fresh.
- Sets are items only, including full buckets counted as items. Liquid and gas routing is unchanged.
- While a set is configured, the pulling face sends sets only. Unnumbered entries can still apply Leave to
  overlapping items, but they do not send loose cargo. A tag entry may have a set amount; saved amounts are kept but
  inactive in "All but these".
- A dug-up pipe does not keep its set amounts. Like current pipe filters, set amounts are not carried on picked-up
  pipes and are not copied by the wrench.

## Big Tank

Make a 2×2×2 cube with the main block in the bottom corner and seven casings extending behind and to the right of
its front. The same player must place them all. The main is the only screen, bucket and pipe connection; by default
it holds 128,000 L of one liquid. Adjacent tanks do not merge.

The big tank recipe takes only a plain empty tank. A picked-up tank with saved settings, such as closed sides, is refused (Hytale recipe matching read in code, not seen in game).

The main can still drain an incomplete tank, but will only accept liquid when the cube is complete. Drain the tank
before breaking any of its blocks. At a chunk edge, a casing may be protected until the possible main loads.

If the liquid's mod is gone or the save cannot be read, an admin can open the main, choose **Discard invalid contents**
and confirm. ControlCore History records the action. Unreadable saves are copied to `technicalcore-big-tank-backups/`
in the world's save folder first. If the copy or history entry fails, nothing is discarded.

A forced removal the mod sees drops the main as an item with its contents. A casing drops no liquid. Putting a filled
main back restores its contents, subject to the usual energy repricing if the liquid's energy value changed. Forced
removal, placement and item stacking have not been verified in game.
