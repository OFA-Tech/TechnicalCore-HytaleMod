# In-game checks

For the one big test after all four mods are built (owner's rule, 2026-12-24). Until then no Hytale server or game runs. Code that compiles and passes its unit tests is **not** listed as working here.

## Already seen in Hytale

Hytale 0.8.3, 2026-12-24, console only, no player, a new world, one battery block of the throwaway plugin in `testplugin/`.

| Question | What the runs showed | Limits |
|---|---|---|
| Does an empty server keep running its world? | Yes. Areas unloaded with nobody online | |
| Does our own data on a block survive its area unloading? | Yes. `energy=1234 burnMillis=5678` came back on every read | One block |
| Does it survive a restart? | Yes. The same values came back after a clean stop and start | One restart, not a crash |
| Is a value written while the area unloads saved? | Only if our code cancels that unload once: the counter then rose by 1 in each of two waits. Without cancelling it stayed at 4 in two waits | Without cancelling, the unload itself was not logged. That it happened is concluded from the same waiting time |
| Is a value written while the server stops saved? | Yes. `stopMark` went from 0 to 1 | One stop, with the area loaded |
| Do the plugin's block files load? | Yes. The log has no error that names `TCProbe` | Nobody has looked at the blocks or the screen in the game |

- The very first `write` stored nothing, because it was sent before the area had been generated. It was repeated. This was a mistake in the test, not in Hytale.
- The second run was stopped early on purpose, after the read that gave the restart answers.

## Still to check

Each row is a guess from the 0.8.3 source. "Steps" are the numbered checks in `testplugin/README.md`.

| # | Guess | Steps | If it is wrong |
|---|---|---|---|
| 1 | A cable that changes shape keeps its share through `BlockReplaceEvent`, also across the border of two areas | 3 | Cables get one fixed shape at first |
| 2 | Hytale's connected-block rules can join a cable to a machine | 4 | Cables get one fixed shape at first |
| 3 | A custom screen can show real item slots | 5 | Use a Hytale container window plus our own page |
| 4 | A slot filter keeps every item out of an output slot | 6 | Move refused items back to the player |
| 5 | Our code sees that a protection mod cancelled the `PlaceBlockEvent` it sent | 7 | Machines may not change blocks where this cannot be seen |
| 6 | Battery and generator items keep their data in a chest, when dropped and after a restart | 8 | Batteries drop empty and the screen warns before breaking |
| 7 | Our machine makes the same things as Hytale's furnace | 9 | Correct how recipes are read |
| 8 | 1,000 cables and 100 machines cost at most 1 ms per tick on average. A worst tick above 5 ms needs an explanation | 10 | Run the lines less often |
