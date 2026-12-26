# Commands and their screens

Every command has a screen, so nobody has to type one. The commands stay for the server console.

Open ControlCore with **Ctrl+F** (its default key), go to **Mod Hub** and pick the TechnicalCore card
**Lines and machines with a problem**, then **Open the list**. Only admins see the card.

| Command | Screen | Control |
| --- | --- | --- |
| `/tc-lines` | Mod Hub card "Lines and machines with a problem" | **Open the list**; **Refresh**, **Previous** and **Next** in the list |
| `/tc-lines resume <id>` | The same list | **Resume** on the row of the stopped place |

A test fails when a registered command is missing from this table.

## The probe (testplugin, never shipped)

Only on a test server with the probe installed: **Ctrl+F**, **Mod Hub**, card **TechnicalCore probe** (needs the permission `technicalcore.probe`). Each button runs the command as you; the answer is in the chat.

| Command | Screen | Control |
| --- | --- | --- |
| `/tcprobe` | The Mod Hub card "TechnicalCore probe" | The card itself lists the checks |
| `/tcprobe read <x y z> [--world]` | Card "TechnicalCore probe" | **Place** + Save, **World**, **Read block** |
| `/tcprobe write <x y z> <energy> <burn> [--world]` | Same card | **Place** and **Write** + Save, **World**, **Write block** |
| `/tcprobe unloadmode <cancel> [--world]` | Same card | **Cancel unload: on** / **off** |
| `/tcprobe items` | Same card | **Give test items** |
| `/tcprobe held` | Same card | **Show held item** |
| `/tcprobe slots` | Same card | **Open slots** |
| `/tcprobe recipes [--world]` | Same card | **List recipes** |
| `/tcprobe screen` | Same card | **Open screen** |
| `/tcprobe placeevent` | Same card | **Place event** |
| `/tcprobe cost <on> [--world]` | Same card | **Measure: on** / **off** |
| `/tcprobe fill <x y z> [--world]` | Same card | **Place** + Save, **Fill area** (press twice) |
| `/tcprobe around <x y z> [--world]` | Same card | **Place** + Save, **Show around** |
| `/tcprobe ship` | Same card | **Ship: list** |
| `/tcprobe ship make <word>` | Same card | **Write** = `throwaway` + Save, **Ship: make** (**World** on "My world") |
| `/tcprobe ship move <blocks> [--world]` | Same card | **Write** = blocks + Save, **World**, **Ship: move** |
| `/tcprobe ship remove [--world]` | Same card | **World**, **Ship: remove** |
| `/tcprobe water` | Same card | **Water: list** |
| `/tcprobe water place <word>` | Same card | **Write** = `throwaway` + Save, **Water: place** (**World** on "My world") |
| `/tcprobe water remove [--world]` | Same card | **World**, **Water: remove** |
| `/tcprobe look` | Same card | **Look line** (press again to switch off) |
| `/tcprobe label` | Same card | **Label** (press again to take it away) |
