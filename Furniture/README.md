# Furniture Plugin

Furniture adds a large catalog of decorative items split into themed modules. Enable the modules you need and customise their item lists in `config.yml`.

## Commands
- `/furniture status` - lists module enablement and loaded module count.
- `/furniture reload` - reloads the configuration file and re-applies it (item definitions, recipes and module toggles). Requires `furniture.admin`.
- `/furniture give <player> <item> [amount]` - gives a furniture item to a player (omit `<player>` to give to yourself). Requires `furniture.admin`; the amount is limited to 2304 (one full inventory).

## Permissions
- `furniture.admin` (default: op) - allows `/furniture reload` and `/furniture give`.

## Crafting & Usage
Furniture items are crafted via themed recipes and placed by right-clicking blocks. Furniture now places real blocks (or wall decor) and can be broken to recover the original item. See the player documentation for full recipes and placement guidance.

- Placement fires the normal block/hanging place events, so region protection plugins can deny it.
- Items of a disabled module cannot be crafted or placed; furniture that is already placed can still be broken and recovered.
- Placed furniture cannot be moved or crushed by pistons, and explosions drop the furniture item rather than the plain block.
- Wall decor is an invisible item frame on the side of a solid block; hitting it returns the furniture item.

## Modules

### Seating
- Config path: `modules.seating`
- Sample items: oak-armchair, spruce-sofa, crimson-bench, leather-recliner

### Tables
- Config path: `modules.tables`
- Sample items: oak-dining-table, birch-coffee-table, granite-side-table

### Storage
- Config path: `modules.storage`
- Sample items: wardrobe, cabinet, dresser, bookshelf

### Lighting
- Config path: `modules.lighting`
- Sample items: chandelier, floor-lamp, wall-sconce

### Decor
- Config path: `modules.decor`
- Sample items: rug, wall-clock, vase

### Outdoor
- Config path: `modules.outdoor`
- Sample items: patio-chair, garden-bench, pergola

### Kitchen
- Config path: `modules.kitchen`
- Sample items: oven-range, kitchen-island, pantry-shelf

### Bedroom
- Config path: `modules.bedroom`
- Sample items: canopy-bed, bunk-bed, bedside-table

### Bathroom
- Config path: `modules.bathroom`
- Sample items: bathtub, sink-basin, towel-rack

## Tuning
- `modules.tuning.max-items-per-module` limits the maximum items loaded per module (clamped to 4-48). Items beyond the limit are not loaded.

## Configuration
Use `modules.*.items` to control which furniture keys are craftable, and use the optional `items` section to override
what each item looks like in-hand and when placed. Wall decor items should use the `WALL_DECOR` placement style.
Item keys must be lower case and may only contain `a-z`, `0-9`, `.`, `_` and `-`; invalid or duplicate keys are skipped
with a console warning. `item-material` must be an item and `place-material` must be a block (or, for wall decor, an
item); otherwise a default is used and a warning is logged.

Storing items in furniture made from a shulker box (the default `dresser`) is supported: the contents are dropped when
the dresser is broken. Consider a different `place-material` if you do not want cheap portable storage.

## Player Documentation
Player documentation lives in `docs/MC-Docs/docs/plugins/furniture.md`.
