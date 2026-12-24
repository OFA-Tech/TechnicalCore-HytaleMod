# Changelog

## Unreleased

### Added

- The base of TechnicalCore: mod identity, runtime, public API entry point (`TechnicalCoreApi`), build and release
  workflows.
- Electric power, not tested in the game yet: a generator, cable, battery, electric furnace, storage crate and speed
  upgrade, with a machine screen, settings and `/tc-lines` for admins.
- Rotating power, not tested in the game yet: a shaft, small and large gear, gearbox, engine, and a converter between
  rotating and electric power. Shafts and gears turn at the real speed of their line.
- Private machines: only the owner or an admin can use, change or break them.
- API for other mods: add machines, generators, batteries, cables, fuels, upgrades, engines and converters, read and
  change placed blocks, and hear events. `exampleaddon/` shows a complete addon machine.
- ControlCore 0.22.2 or newer is required.
