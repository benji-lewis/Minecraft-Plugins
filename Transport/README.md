# Transport Plugin

The Transport plugin adds configurable vehicle systems for trains, planes, cars, rail networks, and spaceships. Each vehicle category is a module you can enable or tune through `config.yml`.

## Commands
- `/transport status` - lists module enablement and loaded module count.
- `/transport reload` - reloads the configuration file. Requires `transport.admin`.
- `/transport give <player> <item> [amount]` - gives a transport item to a player (omit `<player>` to give to yourself). Amount is 1-64. Requires `transport.admin`.

## Permissions
- `transport.admin` (default: op) - allows `/transport reload` and `/transport give`.

## Crafting & Usage
Transport vehicles and kits are crafted via custom recipes and used by right-clicking with the crafted item. Planes require a clear runway to deploy, and cars now run on fuel. See the player documentation for full recipes and usage guidance.

## Modules

### Trains
- Config path: `modules.trains`
- Key options: `max-cars`, `default-speed`, `whistle-sound`
- Train engines must be deployed on rails and will inherit the configured speed.

### Planes
- Config path: `modules.planes`
- Key options: `cruise-altitude`, `max-speed`, `runway-length`
- Planes are steered by looking around, cannot climb above `cruise-altitude`, and require a clear runway (`runway-length`, at most 256 blocks) to deploy.
- A plane is removed when its pilot leaves it; the pilot receives slow falling for the descent.

### Cars
- Config path: `modules.cars`
- Key options: `max-speed`, `default-fuel`, `horn-sound`
- Cars use configurable fuel reserves and shut down when fuel runs out. Fuel is only burned while driving and is remembered by the car across dismounts and restarts.
- The horn sound plays when a car is deployed.

### Rail systems
- Config path: `modules.rail-systems`
- Key options: `rail-types`, `signal-interval`

### Spaceships
- Config path: `modules.spaceships`
- Key options: `max-speed`, `auto-launch`
- Optional SpaceTravel integration: set `modules.spaceships.integration.enable-space-travel` to `true` and ensure the SpaceTravel plugin is installed.
  Spaceships can auto-dock at orbital stations when integration is enabled. Auto-docking only happens while SpaceTravel is installed, and arrives on a landing pad above world spawn.
- Speeds (`max-speed`, `default-speed`) are limited to the range 0.1-5.0 for every vehicle.

## Configuration
See `config.yml` for module toggles and tuning options.

## Player Documentation
Player documentation lives in `docs/MC-Docs/docs/plugins/transport.md`.
