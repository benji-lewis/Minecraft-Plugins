package uk.greenparty.structures;

import org.bukkit.Axis;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;

import java.util.List;

/**
 * The Tree Farm: a timber-framed glasshouse with a stepped glass roof.
 *
 * <p>Gravel walks cross in the middle and divide the floor into four groves (oak, birch,
 * cherry and spruce) of young trees over flower beds. Irrigation channels run beside the main
 * walk and are crossed by the centre walk and four plank bridges. A potting bench stands at
 * the west end and sapling nurseries line the long walls. The door is in the east wall
 * (towards the world spawn).</p>
 */
public final class TreeFarmBlueprint extends StructureBlueprint {

    private static final Material[] FLOWERS = {
        Material.DANDELION, Material.POPPY, Material.AZURE_BLUET, Material.OXEYE_DAISY, Material.FERN,
        Material.CORNFLOWER
    };

    /** Creates the blueprint. */
    public TreeFarmBlueprint() {
        super("tree_farm", "§2Tree Farm",
            "Reforestation glasshouse. 4 groves, 28 saplings in the nursery. 847 trees planned.",
            "tree-farm", -90, 30, 12, 9, 12,
            List.of("Protest Coordinator Meadow", "Recycling Evangelist Bramble"));
    }

    @Override
    public String entranceSpot() {
        return "tree_farm_entrance";
    }

    @Override
    public List<Spot> spots() {
        return List.of(
            new Spot("tree_farm_entrance", 14, 1, 0, "on the path in front of the glasshouse door"),
            new Spot("tree_farm", 0, 1, 0, "where the two gravel walks cross"),
            new Spot("tree_farm_centre", 0, 1, 0, "where the two gravel walks cross"),
            new Spot("tree_farm_oak", -6, 1, -4, "in the oak grove (north-west)"),
            new Spot("tree_farm_birch", 6, 1, -4, "in the birch grove (north-east)"),
            new Spot("tree_farm_cherry", -6, 1, 4, "in the cherry grove (south-west)"),
            new Spot("tree_farm_spruce", 6, 1, 4, "in the spruce grove (south-east)"),
            new Spot("tree_farm_potting_bench", -9, 1, 0, "at the potting bench at the west end"),
            new Spot("tree_farm_nursery", 0, 1, -7, "between the sapling nurseries on the north side"));
    }

    @Override
    public List<Emitter> emitters() {
        return List.of(new Emitter(AmbienceKind.LEAVES, -6, 5, 5), new Emitter(AmbienceKind.GROWTH, 0, 2, -7),
            new Emitter(AmbienceKind.GROWTH, 6, 2, -4), new Emitter(AmbienceKind.GROWTH, -6, 2, -4));
    }

    /** Height of the roof above a given distance from the ridge. */
    private static int roofY(int z) {
        return 8 + (9 - Math.abs(z)) / 2;
    }

    private static boolean isFramePost(int x) {
        int a = Math.abs(x);
        return a == 11 || a == 6 || a == 0;
    }

    @Override
    public void build(BlockCanvas c) {
        // Floor: lawn, gravel walks, irrigation channels with bridges, nursery soil.
        c.fill(-11, 0, -9, 11, 0, 9, Material.GRASS_BLOCK);
        c.fill(-10, 0, -1, 11, 0, 1, Material.GRAVEL);
        c.fill(-1, 0, -8, 1, 0, 8, Material.GRAVEL);
        for (int side = -1; side <= 1; side += 2) {
            for (int a = 3; a <= 10; a++) {
                for (int zs = -2; zs <= 2; zs += 4) {
                    c.set(side * a, 0, zs, a == 6 ? Material.OAK_PLANKS : Material.WATER);
                }
            }
        }

        // Frame: stone footing, glass walls, stripped oak posts and a top beam.
        c.walls(-11, 1, -9, 11, 1, 9, Material.STONE_BRICKS);
        c.walls(-11, 2, -9, 11, 6, 9, Material.GLASS);
        for (int x = -11; x <= 11; x++) {
            c.log(x, 7, -9, Material.STRIPPED_OAK_LOG, Axis.X);
            c.log(x, 7, 9, Material.STRIPPED_OAK_LOG, Axis.X);
        }
        for (int z = -9; z <= 9; z++) {
            c.log(-11, 7, z, Material.STRIPPED_OAK_LOG, Axis.Z);
            c.log(11, 7, z, Material.STRIPPED_OAK_LOG, Axis.Z);
        }
        for (int y = 1; y <= 7; y++) {
            for (int x : new int[]{-11, -6, 0, 6, 11}) {
                c.log(x, y, -9, Material.STRIPPED_OAK_LOG, Axis.Y);
                c.log(x, y, 9, Material.STRIPPED_OAK_LOG, Axis.Y);
            }
            for (int z : new int[]{-5, -2, 2, 5}) {
                c.log(-11, y, z, Material.STRIPPED_OAK_LOG, Axis.Y);
                c.log(11, y, z, Material.STRIPPED_OAK_LOG, Axis.Y);
            }
        }

        // Stepped glass roof with timber ribs, and glazed gable ends.
        for (int z = -9; z <= 9; z++) {
            for (int x = -11; x <= 11; x++) {
                if (isFramePost(x)) {
                    c.log(x, roofY(z), z, Material.STRIPPED_OAK_LOG, Axis.Z);
                } else {
                    c.set(x, roofY(z), z, Material.GLASS);
                }
            }
            for (int y = 8; y < roofY(z); y++) {
                c.set(-11, y, z, Material.GLASS);
                c.set(11, y, z, Material.GLASS);
            }
        }

        // Door (east): three wide, three high, always open.
        for (int z = -1; z <= 1; z++) {
            for (int y = 1; y <= 3; y++) {
                c.clear(11, y, z);
            }
            c.log(11, 4, z, Material.STRIPPED_OAK_LOG, Axis.Z);
        }
        c.set(11, 5, 0, Material.OAK_PLANKS);
        c.sign(12, 5, 0, BlockFace.EAST, "TREE FARM");
        c.fill(12, 0, -2, 12, 0, 2, Material.GRAVEL);
        for (int z = -2; z <= 2; z += 4) {
            c.set(12, 1, z, Material.OAK_FENCE);
            c.set(12, 2, z, Material.LANTERN);
        }
        c.set(12, 1, -3, Material.FLOWERING_AZALEA);
        c.set(12, 1, 3, Material.FLOWERING_AZALEA);

        // Four groves, two trees each.
        grove(c, -1, -1, Material.OAK_LOG, Material.OAK_LEAVES, Material.OAK_SAPLING);
        grove(c, 1, -1, Material.BIRCH_LOG, Material.BIRCH_LEAVES, Material.BIRCH_SAPLING);
        grove(c, -1, 1, Material.CHERRY_LOG, Material.CHERRY_LEAVES, Material.CHERRY_SAPLING);
        grove(c, 1, 1, Material.SPRUCE_LOG, Material.SPRUCE_LEAVES, Material.SPRUCE_SAPLING);
        c.directional(-5, 3, -5, Material.BEE_NEST, BlockFace.SOUTH);

        // Flowers in the beds, never on a spot a councillor stands on.
        for (int x = -10; x <= 10; x++) {
            for (int z = -7; z <= 7; z++) {
                int ax = Math.abs(x);
                int az = Math.abs(z);
                if (ax < 2 || az < 3) continue;
                if ((ax == 4 || ax == 8) && az == 5) continue; // trunks
                if (ax == 6 && az == 4) continue;              // grove spots
                int hash = Math.floorMod(x * 31 + z * 17 + x * z * 7, 23);
                if (hash < 5) {
                    c.set(x, 1, z, FLOWERS[Math.floorMod(x * 5 + z * 3, FLOWERS.length)]);
                }
            }
        }

        // Potting bench at the west end.
        c.set(-10, 1, -1, Material.CRAFTING_TABLE);
        c.set(-10, 1, 0, Material.COMPOSTER);
        c.directional(-10, 1, 1, Material.BARREL, BlockFace.UP);
        c.set(-10, 2, -1, Material.POTTED_OAK_SAPLING);
        c.set(-10, 2, 1, Material.POTTED_CHERRY_SAPLING);

        // Water butts and compost bins in the corners.
        c.set(10, 1, 8, Material.WATER_CAULDRON);
        c.set(-10, 1, -8, Material.WATER_CAULDRON);
        c.set(10, 1, -8, Material.COMPOSTER);
        c.set(-10, 1, 8, Material.COMPOSTER);

        // Lanterns along the ridge and spore blossoms over the groves.
        for (int x : new int[]{-9, -3, 3, 9}) {
            c.log(x, 11, 0, Material.CHAIN, Axis.Y);
            c.log(x, 10, 0, Material.CHAIN, Axis.Y);
            c.hang(x, 9, 0, Material.LANTERN);
        }
        for (int sx = -1; sx <= 1; sx += 2) {
            for (int sz = -1; sz <= 1; sz += 2) {
                c.set(sx * 2, roofY(4) - 1, sz * 4, Material.SPORE_BLOSSOM);
            }
        }
    }

    /** Plants one quadrant: two trees, and a row of saplings in the nursery by the wall. */
    private void grove(BlockCanvas c, int sx, int sz, Material log, Material leaves, Material sapling) {
        tree(c, sx * 4, sz * 5, log, leaves);
        tree(c, sx * 8, sz * 5, log, leaves);
        for (int a = 3; a <= 9; a++) {
            c.set(sx * a, 0, sz * 8, Material.PODZOL);
            c.set(sx * a, 1, sz * 8, sapling);
        }
    }

    /** A young tree: four blocks of trunk under a rounded crown that never decays. */
    private void tree(BlockCanvas c, int x, int z, Material log, Material leaves) {
        c.set(x, 0, z, Material.ROOTED_DIRT);
        for (int y = 4; y <= 5; y++) {
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    if (Math.abs(dx) == 2 && Math.abs(dz) == 2) continue;
                    c.leaves(x + dx, y, z + dz, leaves);
                }
            }
        }
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                c.leaves(x + dx, 6, z + dz, leaves);
            }
        }
        c.leaves(x, 7, z, leaves);
        for (int y = 1; y <= 4; y++) {
            c.log(x, y, z, log, Axis.Y);
        }
    }
}
