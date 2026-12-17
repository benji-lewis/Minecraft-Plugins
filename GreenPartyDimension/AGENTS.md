# GreenPartyDimension Agent Instructions

Scope: everything under `GreenPartyDimension/` plus `.github/workflows/greenpartydimension.yml`.

## Structure
- `src/main/java/uk/greenparty/GreenPartyPlugin.java` — entry point; creates every manager, registers listeners and commands.
- `managers/` — one manager per module (NPCs, quests, credits, debates, motions, leaderboards, cosmetics, ...).
- `routines/` — the one system that decides what councillors do (`steps/` holds one class per step type). `RoutineManager` runs every routine and contains the director; `RoutineScheduler` holds its Bukkit-free decision logic (weighted pick, the `isBusy` rule); `DutyRoster` is the daily timetable; `NpcMover` walks councillors along paths from `routines/pathing/Pathfinder`.
- `structures/` — the four buildings as blueprints (`StructureBlueprint` subclasses drawing into a `BlockCanvas`, coordinates relative to the centre at ground level) with their routine spots and ambience emitters. `StructureManager` applies them to the world (`WorldBlockCanvas`), lays paths and persists what was built.
- `listeners/`, `commands/`, `world/` — event handlers, command executors, chunk generator.
- `util/` — small helpers without game logic (`AtomicFileWriter`, `Inventories`).
- The base package is `uk.greenparty` for historical reasons (it predates the `uk.co.xfour.*` rule); do not rename it without the owner's say-so, existing data folders and permissions depend on the plugin name only.

## Conventions
- Paper API 1.21.1 only (no NMS, no Spigot-only APIs), Java 21. The only shaded dependency is Gson.
- Plugin-owned entities must carry a `PersistentDataContainer` tag, never only Bukkit metadata: metadata is lost on restart while the entity is saved with its chunk. Councillors use a per-session tag (`NpcManager`), recycling bins a permanent one (`RecyclingManager`).
- Councillor names live in `NpcManager` and are mirrored in `CouncilRoster` (Bukkit-free, used by tests); keep both and `routines.yml` in step.
- Write JSON data through `AtomicFileWriter` and catch `IOException | RuntimeException` when loading, so a damaged file cannot stop `onEnable`.
- No disk IO in per-event hot paths (block place, move, chat); rely on the periodic saves and `onDisable`.
- Chat events are asynchronous: only touch thread-safe state there.
- Every repeating task must have an end condition or be cancelled in `onDisable`; clear per-player map entries on quit.
- Only `plugin.yml` is resource-filtered; `config.yml` and `routines.yml` are copied verbatim.
- Document new or changed public classes and methods with Javadoc.
- One engine, one busy-state: anything that makes councillors move, wait or talk as a group must be a routine run by `RoutineManager`, never a second scheduler, timer or "paused" list. Performances come from `routines.yml`; duty is an ambient one-person routine (`DutyStep`) the director starts for idle councillors; game systems that need a performance script one with `Routine.scripted` (+ `ActionStep`/`HoldStep` for callbacks) and start it with `RoutineManager.startScripted`, keeping only their own rules (see `DebateManager`: topics, votes, rewards). A step that takes several goes overrides `RoutineStep.isComplete`.
- Find councillors only through `NpcManager` (`findCouncillor`, `getLoadedCouncillors`, `randomCouncillorName`); do not scan the world for villagers or read the `greenparty_npc` metadata elsewhere. Remarks councillors make about a player live in `HecklerManager` and share its cooldown.
- Councillors have no AI. Move them only through `NpcMover` (walk) or `RoutineManager.placeNpc` (instant); never teleport them along the heightmap, which walks them over roofs.
- Location names used by routines and the schedule are listed once, in `routines/KnownLocations`; condition names in `routines/RoutineConditions`. `StructureManager.registerLocations` registers the real coordinates. Add new names to those classes and to the header of `routines.yml` (`BundledRoutinesTest` checks the bundled file against them).
- `/routine` is handled only by `RoutineCommand` and `/npc` only by `NpcCommand`; do not answer one command from the other's class.
- Structures: the floor replaces the ground block found by `StructureManager.findGroundY` (terrain ring around the footprint). Geometry and spots live together in the blueprint class; never place structure blocks or register structure spots anywhere else. When changing a building, keep `StructureBlueprintTest` green (every spot standable and walkable from the entrance, no doors/gates/ladders), keep the old spot table in `StructureBlueprints.legacyLayout` for un-rebuilt servers, add new spot names to `KnownLocations` and the `routines.yml` header, and bump `LAYOUT_VERSION`. Never read or write blocks in unloaded chunks from pathing or ambience code.
- Update `README.md` when commands, permissions, config keys or player-visible behaviour change.

## Build and test
- `mvn -f GreenPartyDimension/pom.xml clean verify` (needs JDK 21 or newer; set `JAVA_HOME` if the default JDK is older).
- Unit tests are plain JUnit 5 without a server. Registry-backed Bukkit classes (for example `Villager.Profession`) cannot be initialised there, so keep testable logic in static helpers or Bukkit-free classes (`MovementMath`, `CouncilRoster`, `LeaderboardManager.increment`, `Pathfinder`, `RoutineScheduler`, `DutyRoster`, `StructurePlacement`).
- Always run the tests and fix failures before finishing.
