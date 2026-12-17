package uk.greenparty.structures;

import org.bukkit.Axis;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;

import java.util.List;

/**
 * The Compost Processing Plant: a brick factory shed with a tiled gable roof and two smoking
 * chimney stacks.
 *
 * <p>Inside, two lines of composters are fed by overhead pipes that run into a pair of copper
 * fermentation tanks; a staircase along the north wall climbs to a catwalk above the tanks.
 * The loading door is in the west wall (towards the world spawn).</p>
 */
public final class CompostPlantBlueprint extends StructureBlueprint {

    /** Creates the blueprint. */
    public CompostPlantBlueprint() {
        super("compost_plant", "§aCompost Processing Plant",
            "Industrial-scale composting facility. 10 composters, 2 fermentation tanks. The smell is intentional.",
            "compost-plant", 90, 10, 11, 8, 17,
            List.of("Elder Composting Sage Fern"));
    }

    @Override
    public String entranceSpot() {
        return "compost_entrance";
    }

    @Override
    public List<Spot> spots() {
        return List.of(
            new Spot("compost_entrance", -13, 1, 0, "on the path in front of the loading door"),
            new Spot("compost_processing", 0, 1, 0, "the central aisle between the composter lines"),
            new Spot("compost_vats", -3, 1, -2, "beside the north composter line"),
            new Spot("compost_tanks", 4, 1, 2, "at the foot of the south fermentation tank"),
            new Spot("compost_control_desk", -7, 1, -5, "at the control lectern by the door"),
            new Spot("compost_catwalk", 8, 5, 0, "on the catwalk above the tanks"));
    }

    @Override
    public List<Emitter> emitters() {
        return List.of(new Emitter(AmbienceKind.COMPOST, -4, 4, -4), new Emitter(AmbienceKind.COMPOST, 0, 4, 4),
            new Emitter(AmbienceKind.COMPOST, 6, 6, -4), new Emitter(AmbienceKind.COMPOST, 6, 6, 4));
    }

    @Override
    public void build(BlockCanvas c) {
        // Floor with hazard stripes either side of the aisle.
        c.fill(-9, 0, -7, 9, 0, 7, Material.SMOOTH_STONE);
        for (int x = -8; x <= 4; x++) {
            Material stripe = (x & 1) == 0 ? Material.YELLOW_CONCRETE : Material.BLACK_CONCRETE;
            c.set(x, 0, -2, stripe);
            c.set(x, 0, 2, stripe);
        }

        // Walls: stone brick base, red brick above, deepslate piers, barred windows.
        c.walls(-9, 1, -7, 9, 2, 7, Material.STONE_BRICKS);
        c.walls(-9, 3, -7, 9, 8, 7, Material.BRICKS);
        for (int x = -9; x <= 9; x += 6) {
            c.fill(x, 1, -7, x, 8, -7, Material.DEEPSLATE_BRICKS);
            c.fill(x, 1, 7, x, 8, 7, Material.DEEPSLATE_BRICKS);
        }
        c.fill(9, 1, 0, 9, 8, 0, Material.DEEPSLATE_BRICKS);
        for (int centre = -6; centre <= 6; centre += 6) {
            for (int x = centre - 1; x <= centre + 1; x++) {
                for (int y = 4; y <= 5; y++) {
                    c.set(x, y, -7, Material.IRON_BARS);
                    c.set(x, y, 7, Material.IRON_BARS);
                }
            }
        }

        // Gable roof of deepslate tiles with a flat, glazed ridge.
        for (int i = 0; i <= 4; i++) {
            for (int x = -10; x <= 10; x++) {
                c.stairs(x, 8 + i, -(8 - i), Material.DEEPSLATE_TILE_STAIRS, BlockFace.SOUTH, false);
                c.stairs(x, 8 + i, 8 - i, Material.DEEPSLATE_TILE_STAIRS, BlockFace.NORTH, false);
            }
        }
        c.fill(-10, 12, -3, 10, 12, 3, Material.DEEPSLATE_TILES);
        for (int x = -8; x <= 8; x += 4) {
            c.set(x, 12, 0, Material.GLASS);
        }
        for (int y = 9; y <= 11; y++) {
            int reach = 15 - y;
            c.fill(-9, y, -reach, -9, y, reach, Material.BRICKS);
            c.fill(9, y, -reach, 9, y, reach, Material.BRICKS);
        }
        c.set(-9, 10, 0, Material.GLASS);
        c.set(9, 10, 0, Material.GLASS);

        // Two chimney stacks on the east end; campfires over hay give tall smoke.
        for (int z : new int[]{-4, 3}) {
            c.fill(10, 1, z, 11, 16, z + 1, Material.BRICKS);
            c.set(10, 16, z, Material.HAY_BLOCK);
            c.set(11, 16, z + 1, Material.HAY_BLOCK);
            c.set(10, 17, z, Material.CAMPFIRE);
            c.set(11, 17, z + 1, Material.CAMPFIRE);
            c.slab(11, 17, z, Material.BRICK_SLAB, false);
            c.slab(10, 17, z + 1, Material.BRICK_SLAB, false);
        }

        // Loading door (west): three wide, three high, always open, under an awning.
        for (int z = -1; z <= 1; z++) {
            for (int y = 1; y <= 3; y++) {
                c.clear(-9, y, z);
            }
            c.set(-9, 4, z, Material.POLISHED_DEEPSLATE);
        }
        c.fill(-9, 1, -2, -9, 4, -2, Material.POLISHED_DEEPSLATE);
        c.fill(-9, 1, 2, -9, 4, 2, Material.POLISHED_DEEPSLATE);
        c.set(-9, 5, 0, Material.POLISHED_DEEPSLATE);
        for (int z = -2; z <= 2; z++) {
            c.slab(-10, 4, z, Material.SMOOTH_STONE_SLAB, true);
        }
        c.sign(-10, 5, 0, BlockFace.WEST, "COMPOST", "PROCESSING", "PLANT");
        c.fill(-11, 0, -3, -10, 0, 3, Material.SMOOTH_STONE);

        // Yard clutter beside the door and along the north wall.
        c.set(-10, 1, 4, Material.HAY_BLOCK);
        c.set(-10, 2, 4, Material.HAY_BLOCK);
        c.set(-10, 1, 5, Material.COMPOSTER);
        c.set(-10, 1, -4, Material.COMPOSTER);
        c.directional(-10, 1, -5, Material.BARREL, BlockFace.UP);
        c.set(-6, 1, -8, Material.HAY_BLOCK);
        c.set(-5, 1, -8, Material.HAY_BLOCK);
        c.set(-5, 2, -8, Material.HAY_BLOCK);
        c.set(2, 1, -8, Material.COMPOSTER);
        c.directional(3, 1, -8, Material.BARREL, BlockFace.UP);

        // Two composter lines with hoppers and an overhead pipe each.
        for (int z = -4; z <= 4; z += 8) {
            for (int x = -6; x <= 2; x += 2) {
                c.set(x, 1, z, Material.COMPOSTER);
                c.set(x, 2, z, Material.HOPPER);
            }
            // The pipe stops one block short of the tank, so its top is not a way down from
            // the tank roof for a councillor on the catwalk.
            for (int x = -7; x <= 3; x++) {
                c.directional(x, 3, z, Material.LIGHTNING_ROD, BlockFace.EAST);
            }
        }

        // Copper fermentation tanks at the east end.
        for (int z1 : new int[]{-5, 3}) {
            c.fill(5, 1, z1, 7, 4, z1 + 2, Material.WAXED_WEATHERED_COPPER);
            c.set(5, 2, z1 + 1, Material.LIME_STAINED_GLASS);
            c.set(6, 5, z1 + 1, Material.HOPPER);
            for (int y = 6; y <= 11; y++) {
                c.log(6, y, z1 + 1, Material.CHAIN, Axis.Y);
            }
        }

        // Staircase along the north wall up to the catwalk.
        for (int k = 0; k <= 3; k++) {
            int x = 4 + k;
            if (k > 0) {
                c.fill(x, 1, -6, x, k, -6, Material.STONE_BRICKS);
            }
            c.stairs(x, 1 + k, -6, Material.STONE_BRICK_STAIRS, BlockFace.EAST, false);
        }
        for (int z = -6; z <= 6; z++) {
            c.slab(8, 4, z, Material.SMOOTH_STONE_SLAB, true);
        }
        for (int z = -2; z <= 2; z++) {
            c.slab(7, 4, z, Material.SMOOTH_STONE_SLAB, true);
        }
        // A railing the whole length of the catwalk, across the tank roofs too, so nobody
        // steps off it onto a tank and down the far side.
        for (int z = -5; z <= 5; z++) {
            c.set(7, 5, z, Material.IRON_BARS);
        }

        // Control desk and lighting.
        c.directional(-8, 1, -5, Material.LECTERN, BlockFace.EAST);
        c.directional(-8, 1, -6, Material.BARREL, BlockFace.UP);
        for (int x = -6; x <= 2; x += 8) {
            for (int y = 9; y <= 11; y++) {
                c.log(x, y, 0, Material.CHAIN, Axis.Y);
            }
            c.hang(x, 8, 0, Material.LANTERN);
        }
    }
}
