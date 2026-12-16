# Worldcraft Plugin (Player Guide)

## Overview
The Worldcraft plugin brings country flags into the game. You can get a flag as a map item to hold or hang in an item frame, and operators can raise complete flag poles.

## Commands
- `/worldcraft flag <country>` - gives you a map showing the country's flag.
- `/worldcraft flagpole <country>` - builds a flag pole where you stand, with the flag mounted above it and facing you (operators only, permission `worldcraft.flagpole`).
- `/worldcraft reload` - reloads the Worldcraft configuration and country list (operators only, permission `worldcraft.reload`).

## Examples
- `/worldcraft flag France`
- `/worldcraft flag gb`
- `/worldcraft flagpole United Kingdom`

## Tips
- Countries can be named in full or by their two-letter code. Capital letters, accents and punctuation do not matter, so `cote divoire` finds Côte d'Ivoire.
- Press Tab while typing a country name to see suggestions.
- If your inventory is full, the flag map is dropped at your feet.
- A flag pole needs free space: the blocks for the pole, the block above it for the flag and the block behind that for the mount. It cannot be built where you are not allowed to build.
- Only one flag request is prepared for you at a time; wait for it to arrive before asking for the next.
- Just after a server start the country list may still be loading. Try again a few seconds later.
