# Pipes for items, liquids and gases

Date: 2026-12-24. Status: **approved by the lead on 2026-12-24** with four changes, which are written in. Step 3 waits for the liquid id. Nothing here was run in Hytale.

**[call]** marks my own choice where the approved plan is silent. Section 9 lists the decisions.

## Why

Machines need to be fed and emptied without a player. The approved rules are: one transport network for items, liquids and gases, with filters; each pipe saves its own part, so a damaged network is rebuilt from its blocks; an error pauses one network only; take first, deliver only what was taken, and what does not fit goes back.

## Not in this design

- Pumps that take liquids out of the world or pour them back. See decision 6.
- Machines that use liquids, breathing gas, pressure, temperature and leaks.
- Storage networks with a search screen, crafting on request, and item sorting by tag.
- Items you can see moving through the pipe.

## What would make it a failure

- An item or a litre is lost or doubled by cutting a pipe, unloading an area or an error.
- A player empties somebody else's private machine through a pipe.
- A full factory that moves nothing still costs time on every tick.
- Junk fills a machine's input and stops it.

## 1. The main idea: a pipe holds nothing [call]

A pipe only connects. An item goes from one container to the other in one step, on one tick. It is never "inside" the pipe.

| | Pipes that hold nothing (recommended) | Items travel through the pipe |
|---|---|---|
| Breaking, cutting, joining, unloading | Nothing to lose or double | Every case needs its own rule and test |
| What a pipe saves | Its owner and settings | Also its contents |
| Server cost | Only when something moves | Every item, on every tick |
| Look | Nothing visible moves | Nicer to watch |

This also covers the "each block saves its own part" rule: the network is worked out again from the blocks and their settings.

## 2. The pipe block

One pipe block carries items, liquids and gases **[call]**. Since it holds nothing, they cannot mix inside it. Finding, joining and cutting lines reuses `Lines` from the electric engine, and the shape follows the cable.

Each of the six faces has one setting:

| Setting | What it does |
|---|---|
| Connect (start value) | Joins a pipe next to it. Does nothing to a chest or machine |
| Pull | Takes out of the block next to it |
| Push | Puts into the block next to it |
| Closed | Joins nothing |

A pipe next to a chest does nothing until a player sets the face. So placing a pipe never empties a chest by accident.

**Filter:** each pull or push face has a list of up to 9 item or liquid ids, and a switch: "only these" or "all but these". An empty list lets everything through.

## 3. Moving

Each pull face works once per second and moves up to 8 items, or 1,000 litres, per second. Admins can change both numbers.

1. Look for the first thing in the source that passes the pull filter and may be taken out.
2. Find a push face on the same line that accepts it. Faces whose filter names it come first, then faces without a filter **[call]**. Within a group they take turns.
3. Move it. What does not fit stays in the source.

More rules:

- It never delivers into the container it came from.
- **Machines:** pulling takes from the output slots only. Pushing puts fuel into fuel slots, and into input slots only what one of the machine's recipes uses.
- **Closed faces:** a face closed on a machine stops pipes as well as cables.
- A whole item stack is moved with its data, so a charged battery stays charged.
- Both blocks must be loaded and active, and in the same block grid. A pipe never loads an area.

**When nothing can move,** the pull face waits longer each time: 1, 2, 4, then 8 seconds. A successful move or a changed setting brings it back to 1. A chest that gets room again is therefore noticed after at most 8 seconds.

**Limit per try [call]:** one try looks at no more than 64 pairs of slot and target, and the next try continues from there. One huge storage room then cannot slow down a tick.

**Errors:** an error pauses that line only. It is listed in the same admin page and `/tc-lines` as the other lines.

## 4. Who may do what

- **Private machines:** a pull or push face works on a private machine only if the pipe has the same owner. This is checked on every move, because a machine can be made private later.
- **Private pipes:** a private pipe joins only private pipes of the same owner. It does not join the owner's open pipes either, because a stranger could attach to those and lead the items away. Pipes are open at first, like machines.
- **Breaking:** the rule for private machines applies.
- **Settings:** setting a face needs the right to change that pipe, and the player in reach. Each click is checked again on the server, and the API takes the same path.
- **Hytale's chests have no owner.** Whoever can open one can empty it, so a pipe may too. When a player sets a face to pull or push, we ask on behalf of that player: we send the "use block" event Hytale sends before that player opens the block beside the face. If a protection mod cancels it, the setting is refused.
  - **Why this is safe in Hytale 0.8.3** (read in the source, not run): there is one event before the use and one after it. We send only the first. The chest opens only when Hytale then runs the block's own action, which we never do. In Hytale only the "no use", "no door" and "no harvest" area rules listen to the first event. Mobs and the "block used" trigger listen to the second.
  - **What another mod could do:** treat the first event as a real opening, for example count it or show its own window. If it cancels the event to do so, the setting is refused, so the mistake is on the safe side. An error in such a mod also refuses the setting.
  - **What stays open:** a claim made after the face was set; a chest placed later beside a face that is already set; rights taken away later; a protection mod that uses something other than this event. For these the API has one question protection mods can answer on every move: "may this owner's pipe use the block here?"

## 5. Liquids and gases

- **Unit:** litres, as whole numbers. One full block of water, and one bucket, is 1,000 litres, because a block is one cubic metre.
- A gas uses the same code as a liquid. It only has a mark that says it is a gas.
- **Tank:** one block, 16,000 litres, one kind at a time. Its item keeps the contents when broken, like a battery.
- **Buckets:** the tank's page has two buttons, "empty my bucket" and "fill my bucket". Hytale's bucket can hold water and two kinds of milk, but no lava. The first version handles water.
- Moving liquid follows section 3. Tank contents are plain numbers in our own data, so a move is one subtraction and one addition after both were checked.

**Liquid id, proposed to the lead:** ControlCore's approved design fixes no form for material ids, but its lists already use `modId:key`. We use the same form in lower case. Water, which ControlCore will define, is `controlcore:water`, and a liquid only we have is `technicalcore:name`. Hytale's own names, such as `Water_Source`, are translated to it in the adapter and never saved. Step 3 waits for the answer.

## 6. First blocks

| Block | Start value |
|---|---|
| Pipe | 8 items and 1,000 litres per second for each pull face |
| Tank | 16,000 litres |

Other mods can add their own pipes and tanks through the same kind of lists as cables and batteries, and can make their own blocks a source or target through the API.

## 7. What is saved

- **Pipe:** owner, private or not, and for each face its setting and filter.
- **Tank:** owner, private or not, the liquid id and the litres.
- Both use `SaveFormat` with their own version. A liquid whose mod is missing is kept and shown as unknown.
- **A server crash** (not a clean stop) can lose or double what moved since the last save, if the source was saved and the target was not. A pipe cannot prevent this, because Hytale saves areas one by one.

## 8. What this rests on in Hytale

Read in the 0.8.3 source, not run:

- `ItemContainer.moveItemStackFromSlot(slot, quantity, target, ...)` locks both containers, takes the items out, adds them to the target and puts the rest back. We use it instead of writing our own.
- **A trap:** with filters on, that method fails with an error if the slot does not allow taking out. Our code asks first and skips such slots.
- A chest is an `ItemContainerBlock` on the block entity. Hytale marks it for saving on each change by itself.
- A chest larger than one block has its data on one of its blocks. The others point to it.
- `ItemContainerBlock` can name a loot list. Pipes skip a chest that has one, so they never touch unopened loot **[call]**.
- Hytale's own furnaces are a different component with separate input, fuel and output containers. See decision 7.
- The bucket is one item with states such as `Filled_Water`.

To prove in the game, added to `docs/in-game-checks.md` with the code:

| Guess | If it is wrong |
|---|---|
| An open chest window shows items that a pipe moves | Skip chests while someone has them open |
| A large chest is found from each of its blocks | Pipes work only at its main block |
| We can tell that an area is loaded but no longer active | Move only when both blocks are in the same area as an active block of ours |
| The held bucket can be swapped from our page | Add a bucket slot to the tank |
| 1,000 pipes with 100 pull faces stay within 1 ms per tick on average | Move less often |

All Hytale code sits in one adapter that offers "what can be taken, what fits, move it".

## 9. Decisions

| # | Question | Recommendation |
|---|---|---|
| 1 | Do items travel visibly through pipes? | No. Pipes hold nothing, so nothing can be lost or doubled |
| 2 | One pipe for everything, or one per kind? | One. It matches "one transport network" and is less to build and carry |
| 3 | Who gets an item first? | A face whose filter names it, then the others in turn. No priority numbers at first |
| 4 | Do liquids wait for ControlCore's materials? | Build items now. For liquids, agree with ControlCore on the form of the id first, and nothing more. I need your answer before step 3 of the build order |
| 5 | May pipes pull from Hytale's chests? | Yes, with an admin setting to turn it off, and the question for protection mods in the API. The gap at the edge of a claim goes into the docs |
| 6 | Pumps for water in the world? | Later. Hytale sends no event when a liquid is taken, so protection mods would not see it. That belongs with the moving-block design, which needs the same answer |
| 7 | Do pipes work with Hytale's own furnaces? | Not at first. Our electric furnace makes the same things. It can be added in the adapter later |

## 10. Tests

Unit tests, written first:

- Random lines are built, cut, joined and unloaded while items and liquids move, with a printed seed. The totals never change.
- A target with too little room gets what fits and the rest stays in the source. A full target gets nothing.
- An item keeps its data.
- Filters: only these, all but these, and empty. A target whose filter names the item comes first. Targets without a filter take turns.
- Nothing is delivered into its own source, also when two faces touch the same large chest.
- A machine gives only its output, and accepts only fuel and what its recipes use.
- Private: a stranger's pipe cannot pull or push, also when the machine becomes private later. A stranger's pipe does not join a private line.
- A closed machine face stops pipes and cables.
- Waiting: 1, 2, 4, 8 seconds, and back to 1 after a move or a changed setting.
- The limit of 64 pairs holds, and the next try continues where the last one stopped, so every slot gets its turn.
- Two chests set to feed each other on one line neither lose nor double items, and every try stays inside the limit.
- Setting a face is refused when the use event is cancelled, when the player may not change the pipe, and when the player is too far away.
- An error in one line pauses only that line, and nothing is missing afterwards.
- A slot that does not allow taking out is skipped without an error.
- Tank: two liquids never mix, the item keeps its contents, and a bucket moves all of its 1,000 litres or none.

## 11. Build order

1. Lines, faces, filters, choosing a target and waiting, as plain code.
2. The item adapter for Hytale's chests and our machines, saved data, and the pipe block with its page.
3. The tank, liquids and buckets, after decision 4.
4. Settings, admin page, API and texts in three languages, then a pipe target in the example addon.

Each step ends with a strict build and a local commit.
