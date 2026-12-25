# Pipes and tanks

*Not yet tested in game.*

A **pipe** moves items, liquids and gases between chests, machines and tanks. Use it to choose what each side does:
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
- Admins can stop pipes from taking items out of chests. See [Settings](Settings).
- Chests have no owner. A pipe at the edge of protected land can empty one inside it if your protection mod does not
  answer for pipes.
- There is no gas tank block yet. Gases move through pipes between blocks that other mods add.
