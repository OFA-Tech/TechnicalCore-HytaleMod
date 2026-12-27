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
