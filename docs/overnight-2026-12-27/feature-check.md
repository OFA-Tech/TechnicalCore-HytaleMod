# Feature check, TechnicalCore 0.2.0 (branch feat/technicalcore-base, 6c1f51f)

Made from the code on 2026-12-28. "Automatic test" names a test only where it fails when that part breaks. "none" means no test covers it.
"none (not checked)" means nobody has yet checked whether a test would fail; it may be covered. The server column only says what a real
server has shown: the jar loaded and, with a throwaway probe mod, generators and batteries were placed, unloaded
and loaded again, and restarted. No player joined, so no button or screen has been tried by me. "In game" is for
the lead.

## Commands and admin card (4)

| Name | How to try it | Expected result | Automatic test | Test server | In game |
|---|---|---|---|---|---|
| `/tc-lines` | Run as an admin in chat | Opens the list of stopped lines and machines | LinesCommandTest.aPlayerGetsTheScreenAndTheConsoleGetsTheList (that a player is sent to the screen, not the screen itself) | not tested | |
| `/tc-lines` on the console | Type it in the server console | Prints each stopped place, or that there are none | LinesCommandTest.theConsoleListNamesEachStoppedPlaceOrSaysThereAreNone (the printing) | not tested | |
| `/tc-lines resume <id>` | Run with an id from the list | That place runs again; a wrong id says nothing is stopped there | LinesCommandTest.resumeRunsThePlaceNamedAndRefusesAnIdThatNamesNone | not tested | |
| Mod Hub card: Lines and machines with a problem | Ctrl+F, Mod Hub, the card, Open the list | Only admins see it; it opens the list | AdminPagesTest.theModHubCardOpensTheListForAnAdminOnly (the card's logic, not how ControlCore draws it) | not tested | |

## Screen buttons (28)

| Name | How to try it | Expected result | Automatic test | Test server | In game |
|---|---|---|---|---|---|
| Lines: Resume | Press on a row | The place runs again and the row goes | LinesPageButtonsTest.aRowsResumeButtonResumesItsPlace (the press; not that the row goes) | not tested (needs a player) | |
| Lines: Page back / forward | Press with more rows than one page | Shows the other page | LinesPageButtonsTest.nextAndPreviousTurnThePage | not tested (needs a player) | |
| Machine: Side buttons | Press a side | Cycles that side through off, in, out, both as the machine allows | MachinePageButtonsTest.theFaceButtonStepsThatSideOfTheChosenChannel | not tested (needs a player) | |
| Machine: Channel | Press | Changes the channel | MachinePageButtonsTest.theChannelButtonMovesTheFaceButtonsToTheNextChannel | not tested (needs a player) | |
| Machine: Private | Press as the owner | Toggles who may use the block | MachinePageButtonsTest.thePrivateButtonTogglesWhoMayUseTheBlock | not tested (needs a player) | |
| Machine: Trusted, then Trust / Untrust | Press, then a player row | That player may or may no longer use the block | MachinePageButtonsTest.theTrustButtonsReachTheList (the press reaches the list, not the change) | not tested (needs a player) | |
| Machine: Upgrade tier | Press with the items carried | Takes the items and raises the tier | MachinePageButtonsTest.theTierAndDiscardButtonsReachTheirActions (the press only); MachineActionsTest.aTierTakesItsFullPriceOrNothing (the price) | not tested (needs a player) | |
| Machine: Mode (converter) | Press | Switches between electricity and shaft | MachinePageButtonsTest.theModeCrankAndResetButtonsReachTheirActions (the press only) | not tested (needs a player) | |
| Machine: Turn the crank | Press on a hand crank | The crank turns for a moment | MachinePageButtonsTest.theModeCrankAndResetButtonsReachTheirActions (the press only) | not tested (needs a player) | |
| Machine: Reset (fuse) | Press on an open fuse | The fuse closes | MachinePageButtonsTest.theModeCrankAndResetButtonsReachTheirActions (the press only) | not tested (needs a player) | |
| Machine: Run | Press | Cycles always, with signal, without signal, never | MachinePageButtonsTest.theRunButtonStepsToTheNextRunSetting | not tested (needs a player) | |
| Machine: Signal source / frequency, then Pick | Press, then a row | Links the switch or frequency picked | MachinePageButtonsTest.everyButtonIsBound (the binding only, not Pick) | not tested (needs a player) | |
| Machine: Send frequency (sender, receiver) | Press, then a row | Sets the frequency power goes over | MachinePageButtonsTest.everyButtonIsBound (the binding only) | not tested (needs a player) | |
| Machine: Set stock thresholds | Type low and high, press | The sensor uses them | MachinePageButtonsTest.theStockButtonSetsBothLimitsAndOnlyWhereThePlayerMayUseTheSensor (not that the open screen binds the button) | not tested (needs a player) | |
| Machine: Fill my bucket | Press on a tank holding water or lava | The bucket fills, the tank goes down | TankBlocksTest.bucketsFillATankAndATankFillsBuckets (the rule); MachinePageButtonsTest.everyButtonIsBound (the binding; the press itself has no test) | not tested (needs a player) | |
| Machine: Empty my bucket | Press with a full bucket | The tank goes up, the bucket empties | TankBlocksTest.bucketsFillATankAndATankFillsBuckets (the rule); MachinePageButtonsTest.everyButtonIsBound (the binding; the press itself has no test) | not tested (needs a player) | |
| Machine: Discard big tank contents, Confirm, Cancel | Admin, on an unreadable big tank | Confirm empties it after keeping a copy; Cancel changes nothing | MachinePageButtonsTest.theTierAndDiscardButtonsReachTheirActions (Discard press; Confirm and Cancel binding only) | not tested (needs a player) | |
| Machine: Add upgrade / Remove upgrade | Carry an upgrade, press; then remove | The upgrade moves into the machine and back | MachinePageButtonsTest.theUpgradeButtonsPutOneInAndTakeItOutAgain | not tested (needs a player) | |
| Machine: Drag or double click item slots | Move items in and out | Items move; nothing is lost or copied | none | not tested (needs a player) | |
| Pipe: Private, Trusted | Press | Same as on machines | PipePageButtonsTest.thePrivateAndTrustButtonsReachTheirActions | not tested (needs a player) | |
| Pipe: Mode (per side) | Press | Connects, pulls, pushes, closed | PipePageButtonsTest.theModeButtonStepsTheFaceAndAsksBeforeTouchingTheBlockBeside | not tested (needs a player) | |
| Pipe: Add held item | Hold an item, press | It joins that side's filter | PipePageButtonsTest.theFilterButtonsAddSelectSetAndRemove | not tested (needs a player) | |
| Pipe: All but | Press | The filter turns into everything except | PipePageButtonsTest.theFilterButtonsAddSelectSetAndRemove | not tested (needs a player) | |
| Pipe: Select / remove filter entry | Click, double click an entry | Selects it; double click removes it | PipePageButtonsTest.theFilterButtonsAddSelectSetAndRemove | not tested (needs a player) | |
| Pipe: Up / Down (priority) | Press | Changes which push side is served first | PipePageButtonsTest.thePriorityAndSpreadButtonsChangeThem | not tested (needs a player) | |
| Pipe: Spread | Press | In turn, nearest, furthest | PipePageButtonsTest.thePriorityAndSpreadButtonsChangeThem | not tested (needs a player) | |
| Pipe: Set amount (leave / fill up to) | Type a number, press | The pipe keeps that amount | PipePageButtonsTest.theFilterButtonsAddSelectSetAndRemove | not tested (needs a player) | |
| Pipe: Set the set amount | Type a number, press | The pipe moves whole sets; over 256 is refused | PipePageButtonsTest.theFilterButtonsAddSelectSetAndRemove (kept, and over 256 refused) | not tested (needs a player) | |

## Screen files (8)

| Name | How to try it | Expected result | Automatic test | Test server | In game |
|---|---|---|---|---|---|
| `LineRow.ui` | Open a block that uses it | Opens, no disconnect | UiFilesTest.everyTextKeyInAScreenIsOneTheGameCanRead (text keys only) | not tested (a server never reads .ui files) | |
| `Lines.ui` | Open a block that uses it | Opens, no disconnect | UiFilesTest.everyTextKeyInAScreenIsOneTheGameCanRead (text keys only) | not tested (a server never reads .ui files) | |
| `Machine.ui` | Open a block that uses it | Opens, no disconnect | UiFilesTest.everyTextKeyInAScreenIsOneTheGameCanRead (text keys only) | not tested (a server never reads .ui files) | |
| `Pipe.ui` | Open a block that uses it | Opens, no disconnect | UiFilesTest.everyTextKeyInAScreenIsOneTheGameCanRead (text keys only) | not tested (a server never reads .ui files) | |
| `PipeRow.ui` | Open a block that uses it | Opens, no disconnect | UiFilesTest.everyTextKeyInAScreenIsOneTheGameCanRead (text keys only) | not tested (a server never reads .ui files) | |
| `PipeWait.ui` | Open a block that uses it | Opens, no disconnect | UiFilesTest.everyTextKeyInAScreenIsOneTheGameCanRead (text keys only) | not tested (a server never reads .ui files) | |
| `Tank.ui` | Open a block that uses it | Opens, no disconnect | UiFilesTest.everyTextKeyInAScreenIsOneTheGameCanRead (text keys only) | not tested (a server never reads .ui files) | |
| `Upgrade.ui` | Open a block that uses it | Opens, no disconnect | UiFilesTest.everyTextKeyInAScreenIsOneTheGameCanRead (text keys only) | not tested (a server never reads .ui files) | |

## Server settings (50)

| Name | How to try it | Expected result | Automatic test | Test server | In game |
|---|---|---|---|---|---|
| `generator-watts` (default 1000) | Ctrl+F, server settings, change it, restart if asked | The block behaves by the new value; out-of-range is refused | OwnBlocksTest.adminsChangeTheNumbersOfOurBlocks (the admin's value reaches its use), OwnBlocksTest.everyNumberSettingRefusesWhatIsOutsideItsRange | not tested | |
| `fuel-tank-litres` (default 10) | Ctrl+F, server settings, change it, restart if asked | The block behaves by the new value; out-of-range is refused | OwnBlocksTest.adminsChangeTheNumbersOfOurBlocks (the admin's value reaches its use), OwnBlocksTest.everyNumberSettingRefusesWhatIsOutsideItsRange | not tested | |
| `cable-joules` (default 1000) | Ctrl+F, server settings, change it, restart if asked | The block behaves by the new value; out-of-range is refused | OwnBlocksTest.adminsChangeTheNumbersOfOurBlocks (the admin's value reaches its use), OwnBlocksTest.everyNumberSettingRefusesWhatIsOutsideItsRange | not tested | |
| `cable-watts` (default 10000) | Ctrl+F, server settings, change it, restart if asked | The block behaves by the new value; out-of-range is refused | OwnBlocksTest.adminsChangeTheNumbersOfOurBlocks (the admin's value reaches its use), OwnBlocksTest.everyNumberSettingRefusesWhatIsOutsideItsRange | not tested | |
| `battery-joules` (default 1000000) | Ctrl+F, server settings, change it, restart if asked | The block behaves by the new value; out-of-range is refused | OwnBlocksTest.adminsChangeTheNumbersOfOurBlocks (the admin's value reaches its use), OwnBlocksTest.everyNumberSettingRefusesWhatIsOutsideItsRange | not tested | |
| `battery-watts` (default 2000) | Ctrl+F, server settings, change it, restart if asked | The block behaves by the new value; out-of-range is refused | OwnBlocksTest.adminsChangeTheNumbersOfOurBlocks (the admin's value reaches its use), OwnBlocksTest.everyNumberSettingRefusesWhatIsOutsideItsRange | not tested | |
| `furnace-watts` (default 500) | Ctrl+F, server settings, change it, restart if asked | The block behaves by the new value; out-of-range is refused | OwnBlocksTest.adminsChangeTheNumbersOfOurBlocks (the admin's value reaches its use), OwnBlocksTest.everyNumberSettingRefusesWhatIsOutsideItsRange | not tested | |
| `tannery-watts` (default 500) | Ctrl+F, server settings, change it, restart if asked | The block behaves by the new value; out-of-range is refused | OwnBlocksTest.adminsChangeTheNumbersOfOurBlocks (the admin's value reaches its use), OwnBlocksTest.everyNumberSettingRefusesWhatIsOutsideItsRange | not tested | |
| `engine-force` (default 1000) | Ctrl+F, server settings, change it, restart if asked | The block behaves by the new value; out-of-range is refused | OwnBlocksTest.adminsChangeTheNumbersOfOurBlocks (the admin's value reaches its use), OwnBlocksTest.everyNumberSettingRefusesWhatIsOutsideItsRange | not tested | |
| `engine-speed` (default 60) | Ctrl+F, server settings, change it, restart if asked | The block behaves by the new value; out-of-range is refused | OwnBlocksTest.adminsChangeTheNumbersOfOurBlocks (the admin's value reaches its use), OwnBlocksTest.everyNumberSettingRefusesWhatIsOutsideItsRange | not tested | |
| `converter-force` (default 1000) | Ctrl+F, server settings, change it, restart if asked | The block behaves by the new value; out-of-range is refused | OwnBlocksTest.adminsChangeTheNumbersOfOurBlocks (the admin's value reaches its use), OwnBlocksTest.everyNumberSettingRefusesWhatIsOutsideItsRange | not tested | |
| `converter-speed` (default 120) | Ctrl+F, server settings, change it, restart if asked | The block behaves by the new value; out-of-range is refused | OwnBlocksTest.adminsChangeTheNumbersOfOurBlocks (the admin's value reaches its use), OwnBlocksTest.everyNumberSettingRefusesWhatIsOutsideItsRange | not tested | |
| `solar-watts` (default 200) | Ctrl+F, server settings, change it, restart if asked | The block behaves by the new value; out-of-range is refused | OwnBlocksTest.adminsChangeTheNumbersOfOurBlocks (the admin's value reaches its use), OwnBlocksTest.everyNumberSettingRefusesWhatIsOutsideItsRange | not tested | |
| `windmill-force` (default 1000) | Ctrl+F, server settings, change it, restart if asked | The block behaves by the new value; out-of-range is refused | OwnBlocksTest.adminsChangeTheNumbersOfOurBlocks (the admin's value reaches its use), OwnBlocksTest.everyNumberSettingRefusesWhatIsOutsideItsRange | not tested | |
| `windmill-speed` (default 30) | Ctrl+F, server settings, change it, restart if asked | The block behaves by the new value; out-of-range is refused | OwnBlocksTest.adminsChangeTheNumbersOfOurBlocks (the admin's value reaches its use), OwnBlocksTest.everyNumberSettingRefusesWhatIsOutsideItsRange | not tested | |
| `water-wheel-force` (default 1000) | Ctrl+F, server settings, change it, restart if asked | The block behaves by the new value; out-of-range is refused | OwnBlocksTest.adminsChangeTheNumbersOfOurBlocks (the admin's value reaches its use), OwnBlocksTest.everyNumberSettingRefusesWhatIsOutsideItsRange | not tested | |
| `water-wheel-speed` (default 15) | Ctrl+F, server settings, change it, restart if asked | The block behaves by the new value; out-of-range is refused | OwnBlocksTest.adminsChangeTheNumbersOfOurBlocks (the admin's value reaches its use), OwnBlocksTest.everyNumberSettingRefusesWhatIsOutsideItsRange | not tested | |
| `crank-force` (default 200) | Ctrl+F, server settings, change it, restart if asked | The block behaves by the new value; out-of-range is refused | OwnBlocksTest.adminsChangeTheNumbersOfOurBlocks (the admin's value reaches its use), OwnBlocksTest.everyNumberSettingRefusesWhatIsOutsideItsRange | not tested | |
| `crank-speed` (default 30) | Ctrl+F, server settings, change it, restart if asked | The block behaves by the new value; out-of-range is refused | OwnBlocksTest.adminsChangeTheNumbersOfOurBlocks (the admin's value reaches its use), OwnBlocksTest.everyNumberSettingRefusesWhatIsOutsideItsRange | not tested | |
| `pipe-items` (default 8) | Ctrl+F, server settings, change it, restart if asked | The block behaves by the new value; out-of-range is refused | OwnBlocksTest.adminsChangeTheNumbersOfOurBlocks (the admin's value reaches its use), OwnBlocksTest.everyNumberSettingRefusesWhatIsOutsideItsRange | not tested | |
| `pipe-litres` (default 1000) | Ctrl+F, server settings, change it, restart if asked | The block behaves by the new value; out-of-range is refused | OwnBlocksTest.adminsChangeTheNumbersOfOurBlocks (the admin's value reaches its use), OwnBlocksTest.everyNumberSettingRefusesWhatIsOutsideItsRange | not tested | |
| `tank-litres` (default 16000) | Ctrl+F, server settings, change it, restart if asked | The block behaves by the new value; out-of-range is refused | OwnBlocksTest.adminsChangeTheNumbersOfOurBlocks (the admin's value reaches its use), OwnBlocksTest.everyNumberSettingRefusesWhatIsOutsideItsRange | not tested | |
| `firebox-watts` (default 3000) | Ctrl+F, server settings, change it, restart if asked | The block behaves by the new value; out-of-range is refused | OwnBlocksTest.adminsChangeTheNumbersOfOurBlocks (the admin's value reaches its use), OwnBlocksTest.everyNumberSettingRefusesWhatIsOutsideItsRange | not tested | |
| `high-heat-firebox-watts` (default 3000) | Ctrl+F, server settings, change it, restart if asked | The block behaves by the new value; out-of-range is refused | OwnBlocksTest.adminsChangeTheNumbersOfOurBlocks (the admin's value reaches its use), OwnBlocksTest.everyNumberSettingRefusesWhatIsOutsideItsRange | not tested | |
| `lava-collector-watts` (default 500) | Ctrl+F, server settings, change it, restart if asked | The block behaves by the new value; out-of-range is refused | OwnBlocksTest.adminsChangeTheNumbersOfOurBlocks (the admin's value reaches its use), OwnBlocksTest.everyNumberSettingRefusesWhatIsOutsideItsRange | not tested | |
| `heat-pipe-joules` (default 200) | Ctrl+F, server settings, change it, restart if asked | The block behaves by the new value; out-of-range is refused | OwnBlocksTest.adminsChangeTheNumbersOfOurBlocks (the admin's value reaches its use), OwnBlocksTest.everyNumberSettingRefusesWhatIsOutsideItsRange | not tested | |
| `heat-pipe-watts` (default 10000) | Ctrl+F, server settings, change it, restart if asked | The block behaves by the new value; out-of-range is refused | OwnBlocksTest.adminsChangeTheNumbersOfOurBlocks (the admin's value reaches its use), OwnBlocksTest.everyNumberSettingRefusesWhatIsOutsideItsRange | not tested | |
| `heat-pipe-loss` (default 100) | Ctrl+F, server settings, change it, restart if asked | The block behaves by the new value; out-of-range is refused | OwnBlocksTest.adminsChangeTheNumbersOfOurBlocks (the admin's value reaches its use), OwnBlocksTest.everyNumberSettingRefusesWhatIsOutsideItsRange | not tested | |
| `heater-watts` (default 2000) | Ctrl+F, server settings, change it, restart if asked | The block behaves by the new value; out-of-range is refused | OwnBlocksTest.adminsChangeTheNumbersOfOurBlocks (the admin's value reaches its use), OwnBlocksTest.everyNumberSettingRefusesWhatIsOutsideItsRange | not tested | |
| `boiler-watts` (default 3000) | Ctrl+F, server settings, change it, restart if asked | The block behaves by the new value; out-of-range is refused | OwnBlocksTest.adminsChangeTheNumbersOfOurBlocks (the admin's value reaches its use), OwnBlocksTest.everyNumberSettingRefusesWhatIsOutsideItsRange | not tested | |
| `steam-engine-force` (default 6000) | Ctrl+F, server settings, change it, restart if asked | The block behaves by the new value; out-of-range is refused | OwnBlocksTest.adminsChangeTheNumbersOfOurBlocks (the admin's value reaches its use), OwnBlocksTest.everyNumberSettingRefusesWhatIsOutsideItsRange | not tested | |
| `steam-engine-speed` (default 10) | Ctrl+F, server settings, change it, restart if asked | The block behaves by the new value; out-of-range is refused | OwnBlocksTest.adminsChangeTheNumbersOfOurBlocks (the admin's value reaches its use), OwnBlocksTest.everyNumberSettingRefusesWhatIsOutsideItsRange | not tested | |
| `turbine-force` (default 1500) | Ctrl+F, server settings, change it, restart if asked | The block behaves by the new value; out-of-range is refused | OwnBlocksTest.adminsChangeTheNumbersOfOurBlocks (the admin's value reaches its use), OwnBlocksTest.everyNumberSettingRefusesWhatIsOutsideItsRange | not tested | |
| `turbine-speed` (default 60) | Ctrl+F, server settings, change it, restart if asked | The block behaves by the new value; out-of-range is refused | OwnBlocksTest.adminsChangeTheNumbersOfOurBlocks (the admin's value reaches its use), OwnBlocksTest.everyNumberSettingRefusesWhatIsOutsideItsRange | not tested | |
| `signal-reach` (default 16) | Ctrl+F, server settings, change it, restart if asked | The block behaves by the new value; out-of-range is refused | OwnBlocksTest.theReachOfASwitchIsTheServersSetting (the admin's value reaches its use), OwnBlocksTest.everyNumberSettingRefusesWhatIsOutsideItsRange | not tested | |
| `crusher-watts` (default 500) | Ctrl+F, server settings, change it, restart if asked | The block behaves by the new value; out-of-range is refused | OwnBlocksTest.theCrusherAndTheAlloySmelterWorkOnTheirOwnRecipesAndTakeUpgrades (the admin's value reaches its use), OwnBlocksTest.everyNumberSettingRefusesWhatIsOutsideItsRange | not tested | |
| `crusher-force` (default 1000) | Ctrl+F, server settings, change it, restart if asked | The block behaves by the new value; out-of-range is refused | OwnBlocksTest.theCrusherAndTheAlloySmelterWorkOnTheirOwnRecipesAndTakeUpgrades (the admin's value reaches its use), OwnBlocksTest.everyNumberSettingRefusesWhatIsOutsideItsRange | not tested | |
| `alloy-smelter-watts` (default 500) | Ctrl+F, server settings, change it, restart if asked | The block behaves by the new value; out-of-range is refused | OwnBlocksTest.theCrusherAndTheAlloySmelterWorkOnTheirOwnRecipesAndTakeUpgrades (the admin's value reaches its use), OwnBlocksTest.everyNumberSettingRefusesWhatIsOutsideItsRange | not tested | |
| `smelter-watts` (default 3000) | Ctrl+F, server settings, change it, restart if asked | The block behaves by the new value; out-of-range is refused | OwnBlocksTest.adminsChangeTheNumbersOfOurBlocks (the admin's value reaches its use), OwnBlocksTest.everyNumberSettingRefusesWhatIsOutsideItsRange | not tested | |
| `smelter-pace` (default 30) | Ctrl+F, server settings, change it, restart if asked | The block behaves by the new value; out-of-range is refused | OwnBlocksTest.theSmelterPaceDividesTheRealHeat (the admin's value reaches its use), OwnBlocksTest.everyNumberSettingRefusesWhatIsOutsideItsRange | not tested | |
| `breaker-watts` (default 1000) | Ctrl+F, server settings, change it, restart if asked | The block behaves by the new value; out-of-range is refused | OwnBlocksTest.adminsChangeTheNumbersOfOurBlocks (the admin's value reaches its use), OwnBlocksTest.everyNumberSettingRefusesWhatIsOutsideItsRange | not tested | |
| `placer-watts` (default 500) | Ctrl+F, server settings, change it, restart if asked | The block behaves by the new value; out-of-range is refused | OwnBlocksTest.adminsChangeTheNumbersOfOurBlocks (the admin's value reaches its use), OwnBlocksTest.everyNumberSettingRefusesWhatIsOutsideItsRange | not tested | |
| `speed-percent` (default 50) | Ctrl+F, server settings, change it, restart if asked | The block behaves by the new value; out-of-range is refused | OwnBlocksTest.adminsChangeTheNumbersOfOurBlocks (the admin's value reaches its use), OwnBlocksTest.everyNumberSettingRefusesWhatIsOutsideItsRange | not tested | |
| `energy-percent` (default 20) | Ctrl+F, server settings, change it, restart if asked | The block behaves by the new value; out-of-range is refused | OwnBlocksTest.adminsChangeTheNumbersOfOurBlocks (the admin's value reaches its use), OwnBlocksTest.everyNumberSettingRefusesWhatIsOutsideItsRange | not tested | |
| `capacity-percent` (default 100) | Ctrl+F, server settings, change it, restart if asked | The block behaves by the new value; out-of-range is refused | OwnBlocksTest.adminsChangeTheNumbersOfOurBlocks (the admin's value reaches its use), OwnBlocksTest.everyNumberSettingRefusesWhatIsOutsideItsRange | not tested | |
| `chance-percent` (default 20) | Ctrl+F, server settings, change it, restart if asked | The block behaves by the new value; out-of-range is refused | OwnBlocksTest.adminsChangeTheNumbersOfOurBlocks (the admin's value reaches its use), OwnBlocksTest.everyNumberSettingRefusesWhatIsOutsideItsRange | not tested | |
| `jobs-added` (default 1) | Ctrl+F, server settings, change it, restart if asked | The block behaves by the new value; out-of-range is refused | OwnBlocksTest.adminsChangeTheNumbersOfOurBlocks (the admin's value reaches its use), OwnBlocksTest.everyNumberSettingRefusesWhatIsOutsideItsRange | not tested | |
| `wireless-watts` (default 2000) | Ctrl+F, server settings, change it, restart if asked | The block behaves by the new value; out-of-range is refused | OwnBlocksTest.adminsChangeTheNumbersOfOurBlocks (the admin's value reaches its use), OwnBlocksTest.everyNumberSettingRefusesWhatIsOutsideItsRange | not tested | |
| `wireless-loss-percent` (default 10) | Ctrl+F, server settings, change it, restart if asked | The block behaves by the new value; out-of-range is refused | OwnBlocksTest.adminsChangeTheNumbersOfOurBlocks (the admin's value reaches its use), OwnBlocksTest.everyNumberSettingRefusesWhatIsOutsideItsRange | not tested | |
| `pipe-pulls-from-chests` (default true) | Ctrl+F, server settings, change it, restart if asked | The block behaves by the new value; out-of-range is refused | OwnBlocksTest.theSwitchForChestsIsOnAndWorksWithoutARestart (the admin's value reaches its use) (a yes/no setting, so it has no range) | not tested | |

## Blocks and items (61)

| Name | How to try it | Expected result | Automatic test | Test server | In game |
|---|---|---|---|---|---|
| `TechnicalCore_Alloy_Smelter` | Craft it at the bench named in its recipe | Crafts, places and does what the wiki says | none (not checked) | server boots with it; use not tested | |
| `TechnicalCore_Battery` | Craft it at the bench named in its recipe | Crafts, places and does what the wiki says | none (not checked) | server boots with it; use not tested | |
| `TechnicalCore_Big_Tank` | Craft it at the bench named in its recipe | Crafts, places and does what the wiki says | none (not checked) | server boots with it; use not tested | |
| `TechnicalCore_Big_Tank_Casing` | Craft it at the bench named in its recipe | Crafts, places and does what the wiki says | none (not checked) | server boots with it; use not tested | |
| `TechnicalCore_Block_Breaker` | Craft it at the bench named in its recipe | Crafts, places and does what the wiki says | none (not checked) | server boots with it; use not tested | |
| `TechnicalCore_Block_Placer` | Craft it at the bench named in its recipe | Crafts, places and does what the wiki says | none (not checked) | server boots with it; use not tested | |
| `TechnicalCore_Boiler` | Craft it at the bench named in its recipe | Crafts, places and does what the wiki says | none (not checked) | server boots with it; use not tested | |
| `TechnicalCore_Cable` | Craft it at the bench named in its recipe | Crafts, places and does what the wiki says | none (not checked) | server boots with it; use not tested | |
| `TechnicalCore_Collector` | Craft it at the bench named in its recipe | Crafts, places and does what the wiki says | none (not checked) | server boots with it; use not tested | |
| `TechnicalCore_Converter` | Craft it at the bench named in its recipe | Crafts, places and does what the wiki says | none (not checked) | server boots with it; use not tested | |
| `TechnicalCore_Crushed_Adamantite_Ore` | Crush the ore in a crusher | Comes out and smelts into its bar | none (not checked) | server boots with it; use not tested | |
| `TechnicalCore_Crushed_Cobalt_Ore` | Crush the ore in a crusher | Comes out and smelts into its bar | none (not checked) | server boots with it; use not tested | |
| `TechnicalCore_Crushed_Copper_Ore` | Crush the ore in a crusher | Comes out and smelts into its bar | none (not checked) | server boots with it; use not tested | |
| `TechnicalCore_Crushed_Gold_Ore` | Crush the ore in a crusher | Comes out and smelts into its bar | none (not checked) | server boots with it; use not tested | |
| `TechnicalCore_Crushed_Iron_Ore` | Crush the ore in a crusher | Comes out and smelts into its bar | none (not checked) | server boots with it; use not tested | |
| `TechnicalCore_Crushed_Mithril_Ore` | Crush the ore in a crusher | Comes out and smelts into its bar | none (not checked) | server boots with it; use not tested | |
| `TechnicalCore_Crushed_Onyxium_Ore` | Crush the ore in a crusher | Comes out and smelts into its bar | none (not checked) | server boots with it; use not tested | |
| `TechnicalCore_Crushed_Prisma_Ore` | Crush the ore in a crusher | Comes out and smelts into its bar | none (not checked) | server boots with it; use not tested | |
| `TechnicalCore_Crushed_Silver_Ore` | Crush the ore in a crusher | Comes out and smelts into its bar | none (not checked) | server boots with it; use not tested | |
| `TechnicalCore_Crushed_Thorium_Ore` | Crush the ore in a crusher | Comes out and smelts into its bar | none (not checked) | server boots with it; use not tested | |
| `TechnicalCore_Crusher` | Craft it at the bench named in its recipe | Crafts, places and does what the wiki says | none (not checked) | server boots with it; use not tested | |
| `TechnicalCore_Electric_Furnace` | Craft it at the bench named in its recipe | Crafts, places and does what the wiki says | none (not checked) | server boots with it; use not tested | |
| `TechnicalCore_Electric_Heater` | Craft it at the bench named in its recipe | Crafts, places and does what the wiki says | none (not checked) | server boots with it; use not tested | |
| `TechnicalCore_Electric_Tannery` | Craft it at the bench named in its recipe | Crafts, places and does what the wiki says | none (not checked) | server boots with it; use not tested | |
| `TechnicalCore_Engine` | Craft it at the bench named in its recipe | Crafts, places and does what the wiki says | none (not checked) | server boots with it; use not tested | |
| `TechnicalCore_Firebox` | Craft it at the bench named in its recipe | Crafts, places and does what the wiki says | none (not checked) | server boots with it; use not tested | |
| `TechnicalCore_Fuse` | Craft it at the bench named in its recipe | Crafts, places and does what the wiki says | none (not checked) | server boots with it; use not tested | |
| `TechnicalCore_Gear_Large` | Craft it at the bench named in its recipe | Crafts, places and does what the wiki says | none (not checked) | server boots with it; use not tested | |
| `TechnicalCore_Gear_Small` | Craft it at the bench named in its recipe | Crafts, places and does what the wiki says | none (not checked) | server boots with it; use not tested | |
| `TechnicalCore_Gearbox` | Craft it at the bench named in its recipe | Crafts, places and does what the wiki says | none (not checked) | server boots with it; use not tested | |
| `TechnicalCore_Generator` | Craft it at the bench named in its recipe | Crafts, places and does what the wiki says | none (not checked) | server boots with it; use not tested | |
| `TechnicalCore_Hand_Crank` | Craft it at the bench named in its recipe | Crafts, places and does what the wiki says | none (not checked) | server boots with it; use not tested | |
| `TechnicalCore_Heat_Pipe` | Craft it at the bench named in its recipe | Crafts, places and does what the wiki says | none (not checked) | server boots with it; use not tested | |
| `TechnicalCore_High_Heat_Firebox` | Craft it at the bench named in its recipe | Crafts, places and does what the wiki says | none (not checked) | server boots with it; use not tested | |
| `TechnicalCore_Lava_Collector` | Craft it at the bench named in its recipe | Crafts, places and does what the wiki says | none (not checked) | server boots with it; use not tested | |
| `TechnicalCore_Pipe` | Craft it at the bench named in its recipe | Crafts, places and does what the wiki says | none (not checked) | server boots with it; use not tested | |
| `TechnicalCore_Power_Receiver` | Craft it at the bench named in its recipe | Crafts, places and does what the wiki says | none (not checked) | server boots with it; use not tested | |
| `TechnicalCore_Power_Sender` | Craft it at the bench named in its recipe | Crafts, places and does what the wiki says | none (not checked) | server boots with it; use not tested | |
| `TechnicalCore_Radiation_Medicine` | Craft it at the bench named in its recipe | Crafts, places and does what the wiki says | none (not checked) | server boots with it; use not tested | |
| `TechnicalCore_Reinforced_Battery` | Craft it at the bench named in its recipe | Crafts, places and does what the wiki says | none (not checked) | server boots with it; use not tested | |
| `TechnicalCore_Reinforced_Cable` | Craft it at the bench named in its recipe | Crafts, places and does what the wiki says | none (not checked) | server boots with it; use not tested | |
| `TechnicalCore_Reinforced_Generator` | Craft it at the bench named in its recipe | Crafts, places and does what the wiki says | none (not checked) | server boots with it; use not tested | |
| `TechnicalCore_Reinforced_Heat_Pipe` | Craft it at the bench named in its recipe | Crafts, places and does what the wiki says | none (not checked) | server boots with it; use not tested | |
| `TechnicalCore_Shaft` | Craft it at the bench named in its recipe | Crafts, places and does what the wiki says | none (not checked) | server boots with it; use not tested | |
| `TechnicalCore_Smelter` | Craft it at the bench named in its recipe | Crafts, places and does what the wiki says | none (not checked) | server boots with it; use not tested | |
| `TechnicalCore_Solar_Panel` | Craft it at the bench named in its recipe | Crafts, places and does what the wiki says | none (not checked) | server boots with it; use not tested | |
| `TechnicalCore_Sorter` | Craft it at the bench named in its recipe | Crafts, places and does what the wiki says | none (not checked) | server boots with it; use not tested | |
| `TechnicalCore_Steam_Engine` | Craft it at the bench named in its recipe | Crafts, places and does what the wiki says | none (not checked) | server boots with it; use not tested | |
| `TechnicalCore_Stock_Sensor` | Craft it at the bench named in its recipe | Crafts, places and does what the wiki says | none (not checked) | server boots with it; use not tested | |
| `TechnicalCore_Storage_Crate` | Craft it at the bench named in its recipe | Crafts, places and does what the wiki says | none (not checked) | server boots with it; use not tested | |
| `TechnicalCore_Switch` | Craft it at the bench named in its recipe | Crafts, places and does what the wiki says | none (not checked) | server boots with it; use not tested | |
| `TechnicalCore_Tank` | Craft it at the bench named in its recipe | Crafts, places and does what the wiki says | none (not checked) | server boots with it; use not tested | |
| `TechnicalCore_Turbine` | Craft it at the bench named in its recipe | Crafts, places and does what the wiki says | none (not checked) | server boots with it; use not tested | |
| `TechnicalCore_Upgrade_Capacity` | Craft it at the bench named in its recipe | Crafts, places and does what the wiki says | none (not checked) | server boots with it; use not tested | |
| `TechnicalCore_Upgrade_Chance` | `/give` `TechnicalCore_Upgrade_Chance` | Exists and does what the wiki says | none (not checked) | server boots with it; use not tested | |
| `TechnicalCore_Upgrade_Energy` | Craft it at the bench named in its recipe | Crafts, places and does what the wiki says | none (not checked) | server boots with it; use not tested | |
| `TechnicalCore_Upgrade_Jobs` | Craft it at the bench named in its recipe | Crafts, places and does what the wiki says | none (not checked) | server boots with it; use not tested | |
| `TechnicalCore_Upgrade_Speed` | Craft it at the bench named in its recipe | Crafts, places and does what the wiki says | none (not checked) | server boots with it; use not tested | |
| `TechnicalCore_Water_Wheel` | Craft it at the bench named in its recipe | Crafts, places and does what the wiki says | none (not checked) | server boots with it; use not tested | |
| `TechnicalCore_Windmill` | Craft it at the bench named in its recipe | Crafts, places and does what the wiki says | none (not checked) | server boots with it; use not tested | |
| `TechnicalCore_Wrench` | Craft it at the bench named in its recipe | Crafts, places and does what the wiki says | none (not checked) | server boots with it; use not tested | |

## Public API (59)

| Name | How to try it | Expected result | Automatic test | Test server | In game |
|---|---|---|---|---|---|
| `blocks().read(…)` | Call from another mod | Gives the block's state without changing it | BlockCallsTest: readingCallsAnswerForTheBlockAsked | not tested | |
| `blocks().checkShape(player, …)` | Call from another mod for a player | Does 'check shape' for the named owner (no right-to-use check) | BlockCallsTest: readingCallsAnswerForTheBlockAsked | not tested | |
| `blocks().setFace(player, …)` | Call from another mod for a player | Does 'set face', refused without the right to use the block | BlockCallsTest: facePrivacyAndTrustReachTheBlock, everyPlayerChangeRefusesAStrangerAndAnAbsentPlayer | not tested | |
| `blocks().setPrivate(player, …)` | Call from another mod for a player | Does 'set private', refused without the right to use the block | BlockCallsTest: facePrivacyAndTrustReachTheBlock, everyPlayerChangeRefusesAStrangerAndAnAbsentPlayer | not tested | |
| `blocks().trust(player, …)` | Call from another mod for a player | Does 'trust', refused without the right to use the block | BlockCallsTest: facePrivacyAndTrustReachTheBlock, everyPlayerChangeRefusesAStrangerAndAnAbsentPlayer | not tested | |
| `blocks().untrust(player, …)` | Call from another mod for a player | Does 'untrust', refused without the right to use the block | BlockCallsTest: facePrivacyAndTrustReachTheBlock, everyPlayerChangeRefusesAStrangerAndAnAbsentPlayer | not tested | |
| `blocks().signal(…)` | Call from another mod | Does 'signal' | BlockCallsTest: readingCallsAnswerForTheBlockAsked | not tested | |
| `blocks().signalSetting(…)` | Call from another mod | Does 'signal setting' | BlockCallsTest: readingCallsAnswerForTheBlockAsked | not tested | |
| `blocks().stockSensor(player, …)` | Call from another mod for a player | Does 'stock sensor', refused without the right to use the block | BlockCallsTest: whoMayNotUseAPrivateBlockCannotTurnACrankResetAFuseOrReadASensor, protectionModsAreAskedAboutTheStockSensorTheCrankTheFuseAndBuckets, stockThresholdsKeepTheirOrder | not tested | |
| `blocks().setStockThresholds(player, …)` | Call from another mod for a player | Does 'set stock thresholds', refused without the right to use the block | BlockCallsTest: stockThresholdsKeepTheirOrder, protectionModsAreAskedAboutTheStockSensorTheCrankTheFuseAndBuckets, everyPlayerChangeRefusesAStrangerAndAnAbsentPlayer | not tested | |
| `blocks().switches(player, …)` | Call from another mod for a player | Does 'switches', refused without the right to use the block | BlockCallsTest: runAndSwitchCallsWithAndWithoutAPlayer, everyPlayerChangeRefusesAStrangerAndAnAbsentPlayer | not tested | |
| `blocks().switches(…)` | Call from another mod | Does 'switches' | BlockCallsTest: runAndSwitchCallsWithAndWithoutAPlayer | not tested | |
| `blocks().setRun(player, …)` | Call from another mod for a player | Does 'set run', refused without the right to use the block | BlockCallsTest: runAndSwitchCallsWithAndWithoutAPlayer, everyPlayerChangeRefusesAStrangerAndAnAbsentPlayer | not tested | |
| `blocks().setRun(…)` | Call from another mod | Does 'set run' | BlockCallsTest: runAndSwitchCallsWithAndWithoutAPlayer | not tested | |
| `blocks().setSwitch(player, …)` | Call from another mod for a player | Does 'set switch', refused without the right to use the block | BlockCallsTest: runAndSwitchCallsWithAndWithoutAPlayer, everyPlayerChangeRefusesAStrangerAndAnAbsentPlayer | not tested | |
| `blocks().setSwitch(…)` | Call from another mod | Does 'set switch' | BlockCallsTest: runAndSwitchCallsWithAndWithoutAPlayer | not tested | |
| `blocks().linkFrequency(…)` | Call from another mod | Does 'link frequency' | BlockCallsTest: frequencyCallsWithAndWithoutAPlayer | not tested | |
| `blocks().linkFrequency(player, …)` | Call from another mod for a player | Does 'link frequency', refused without the right to use the block | BlockCallsTest: frequencyCallsWithAndWithoutAPlayer, everyPlayerChangeRefusesAStrangerAndAnAbsentPlayer | not tested | |
| `blocks().frequencySwitches(player, …)` | Call from another mod for a player | Does 'frequency switches', refused without the right to use the block | BlockCallsTest: frequencyCallsWithAndWithoutAPlayer, everyPlayerChangeRefusesAStrangerAndAnAbsentPlayer | not tested | |
| `blocks().frequencySwitches(…)` | Call from another mod | Does 'frequency switches' | BlockCallsTest: frequencyCallsWithAndWithoutAPlayer | not tested | |
| `blocks().setSwitchFrequency(player, …)` | Call from another mod for a player | Does 'set switch frequency', refused without the right to use the block | BlockCallsTest: frequencyCallsWithAndWithoutAPlayer, everyPlayerChangeRefusesAStrangerAndAnAbsentPlayer | not tested | |
| `blocks().setSwitchFrequency(…)` | Call from another mod | Does 'set switch frequency' | BlockCallsTest: frequencyCallsWithAndWithoutAPlayer | not tested | |
| `blocks().copySettings(player, …)` | Call from another mod for a player | Does 'copy settings', refused without the right to use the block | BlockCallsTest: settingsModeCrankAndFuse, everyPlayerChangeRefusesAStrangerAndAnAbsentPlayer | not tested | |
| `blocks().pasteSettings(player, …)` | Call from another mod for a player | Does 'paste settings', refused without the right to use the block | BlockCallsTest: settingsModeCrankAndFuse, everyPlayerChangeRefusesAStrangerAndAnAbsentPlayer | not tested | |
| `blocks().setMode(player, …)` | Call from another mod for a player | Does 'set mode', refused without the right to use the block | BlockCallsTest: settingsModeCrankAndFuse, everyPlayerChangeRefusesAStrangerAndAnAbsentPlayer | not tested | |
| `blocks().press(player, …)` | Call from another mod for a player | Does 'press', refused without the right to use the block | BlockCallsTest: settingsModeCrankAndFuse, protectionModsAreAskedAboutTheStockSensorTheCrankTheFuseAndBuckets, whoMayNotUseAPrivateBlockCannotTurnACrankResetAFuseOrReadASensor | not tested | |
| `blocks().resetFuse(player, …)` | Call from another mod for a player | Does 'reset fuse', refused without the right to use the block | BlockCallsTest: settingsModeCrankAndFuse, protectionModsAreAskedAboutTheStockSensorTheCrankTheFuseAndBuckets, whoMayNotUseAPrivateBlockCannotTurnACrankResetAFuseOrReadASensor | not tested | |
| `blocks().setPipeFace(player, …)` | Call from another mod for a player | Does 'set pipe face', refused without the right to use the block | BlockCallsTest: aPipeSideAsksAboutTheBlockBesideIt, everyPlayerChangeRefusesAStrangerAndAnAbsentPlayer | not tested | |
| `blocks().emptyBucket(player, …)` | Call from another mod for a player | Does 'empty bucket', refused without the right to use the block | BlockCallsTest: bucketsUpgradesAndTiersUseTheCallersItems, protectionModsAreAskedAboutTheStockSensorTheCrankTheFuseAndBuckets, everyPlayerChangeRefusesAStrangerAndAnAbsentPlayer | not tested | |
| `blocks().fillBucket(player, …)` | Call from another mod for a player | Does 'fill bucket', refused without the right to use the block | BlockCallsTest: bucketsUpgradesAndTiersUseTheCallersItems, protectionModsAreAskedAboutTheStockSensorTheCrankTheFuseAndBuckets, everyPlayerChangeRefusesAStrangerAndAnAbsentPlayer | not tested | |
| `blocks().addUpgrade(player, …)` | Call from another mod for a player | Does 'add upgrade', refused without the right to use the block | BlockCallsTest: bucketsUpgradesAndTiersUseTheCallersItems, everyPlayerChangeRefusesAStrangerAndAnAbsentPlayer | not tested | |
| `blocks().removeUpgrade(player, …)` | Call from another mod for a player | Does 'remove upgrade', refused without the right to use the block | BlockCallsTest: bucketsUpgradesAndTiersUseTheCallersItems, everyPlayerChangeRefusesAStrangerAndAnAbsentPlayer | not tested | |
| `blocks().raiseTier(player, …)` | Call from another mod for a player | Does 'raise tier', refused without the right to use the block | BlockCallsTest: bucketsUpgradesAndTiersUseTheCallersItems, everyPlayerChangeRefusesAStrangerAndAnAbsentPlayer | not tested | |
| `TechnicalCoreApi.get()` | Call from another mod | Returns the API or its version (1.0.0) | none (not checked) | not tested | |
| `TechnicalCoreApi.find()` | Call from another mod | Returns the API or its version (1.0.0) | none (not checked) | not tested | |
| `TechnicalCoreApi.apiVersion()` | Call from another mod | Returns the API or its version (1.0.0) | none (not checked) | not tested | |
| `TechnicalCoreApi.events()` | Call from another mod | Subscribers get the events | none (not checked) | not tested | |
| `TechnicalCoreApi.machines()` | Call from another mod | An added entry works like one of ours; the subscription removes it | none (not checked) | not tested | |
| `TechnicalCoreApi.sources()` | Call from another mod | An added entry works like one of ours; the subscription removes it | none (not checked) | not tested | |
| `TechnicalCoreApi.users()` | Call from another mod | An added entry works like one of ours; the subscription removes it | none (not checked) | not tested | |
| `TechnicalCoreApi.diggers()` | Call from another mod | An added entry works like one of ours; the subscription removes it | none (not checked) | not tested | |
| `TechnicalCoreApi.signals()` | Call from another mod | An added entry works like one of ours; the subscription removes it | none (not checked) | not tested | |
| `TechnicalCoreApi.stores()` | Call from another mod | An added entry works like one of ours; the subscription removes it | none (not checked) | not tested | |
| `TechnicalCoreApi.lines()` | Call from another mod | An added entry works like one of ours; the subscription removes it | none (not checked) | not tested | |
| `TechnicalCoreApi.fuels()` | Call from another mod | An added entry works like one of ours; the subscription removes it | none (not checked) | not tested | |
| `TechnicalCoreApi.upgrades()` | Call from another mod | An added entry works like one of ours; the subscription removes it | none (not checked) | not tested | |
| `TechnicalCoreApi.recipes()` | Call from another mod | An added entry works like one of ours; the subscription removes it | none (not checked) | not tested | |
| `TechnicalCoreApi.converters()` | Call from another mod | An added entry works like one of ours; the subscription removes it | none (not checked) | not tested | |
| `TechnicalCoreApi.pipes()` | Call from another mod | An added entry works like one of ours; the subscription removes it | none (not checked) | not tested | |
| `TechnicalCoreApi.tanks()` | Call from another mod | An added entry works like one of ours; the subscription removes it | none (not checked) | not tested | |
| `TechnicalCoreApi.contentEnergies()` | Call from another mod | An added entry works like one of ours; the subscription removes it | none (not checked) | not tested | |
| `TechnicalCoreApi.contentKinds()` | Call from another mod | An added entry works like one of ours; the subscription removes it | none (not checked) | not tested | |
| `TechnicalCoreApi.powerKinds()` | Call from another mod | An added entry works like one of ours; the subscription removes it | none (not checked) | not tested | |
| `TechnicalCoreApi.sunStrengths()` | Call from another mod | An added entry works like one of ours; the subscription removes it | none (not checked) | not tested | |
| `TechnicalCoreApi.guardPipes()` | Call from another mod | The guard can refuse a pipe move | PipeBlocksTest.aProtectionModIsAskedOnEveryMoveForBothEnds (that pipe moves obey the guards; registering through this call was not broken) | not tested | |
| `AddonList.add()` | Call on any list | Adds, finds or lists entries | none (not checked) | not tested | |
| `AddonList.find()` | Call on any list | Adds, finds or lists entries | none (not checked) | not tested | |
| `AddonList.all()` | Call on any list | Adds, finds or lists entries | none (not checked) | not tested | |
| `events().subscribe(…)` | Subscribe from another mod | The listener is called until closed | none (not checked) | not tested | |
