# Transport Plugin (Player Guide)

## Overview
The Transport plugin adds custom vehicle and rail items. Use the commands below to review module status or receive items directly from a server operator.

## Commands
- `/transport status` - shows which Transport modules are enabled.
- `/transport reload` - reloads the Transport configuration (operators / `transport.admin` only).
- `/transport give <player> <item> [amount]` - gives Transport items, up to 64 at a time. Omit `<player>` to give items to yourself (operators / `transport.admin` only).

### Available items
- `train-engine` - Train Engine
- `plane-frame` - Plane Frame
- `car-chassis` - Car Chassis
- `rail-kit` - Rail Kit
- `spaceship-core` - Spaceship Core

## Examples
- `/transport give train-engine`
- `/transport give Alex plane-frame 2`

## Tips
- Train engines must be placed on rails to deploy successfully.
- Planes require a clear runway to deploy and cannot climb above the server's cruise altitude. Leaving a plane or spaceship removes it and gives you slow falling for the way down.
- Cars consume fuel while driving and will shut down when fuel runs out. Getting out does not refill the tank.
- Rail kits place a rail on top of the solid block you click, or a powered rail when sneaking (if high-speed rails are enabled).
- Operators can hand out items to help players skip crafting for testing or events.
- Crafting recipes remain the default way to obtain these items during normal gameplay.
