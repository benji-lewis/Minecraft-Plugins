package uk.greenparty.structures;

import org.bukkit.Axis;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;

import java.util.List;

/**
 * The Council Chamber: a timber-framed stone hall with a hipped roof and a bell tower.
 *
 * <p>Inside, two banks of benches face each other across a carpeted aisle, parliament style,
 * and rise in three tiers to a public gallery along each side wall. The presiding councillor
 * stands on a dais at the south end behind a lectern. The grand entrance, under a portico, is
 * in the north wall (towards the world spawn); a members' door is in the east wall.</p>
 */
public final class CouncilChamberBlueprint extends StructureBlueprint {

    /** Creates the blueprint. */
    public CouncilChamberBlueprint() {
        super("council_chamber", "§2Council Chamber",
            "Seat of Green Party governance. 94 agenda items pending.",
            "council-chamber", 5, 90, 11, 13, 24,
            List.of("Councillor Wheatgrass", "Policy Officer Sedge"));
    }

    @Override
    public String entranceSpot() {
        return "council_entrance";
    }

    @Override
    public List<Spot> spots() {
        return List.of(
            new Spot("council_entrance", 0, 1, -15, "on the path in front of the portico"),
            new Spot("chamber_lobby", 0, 1, -12, "under the portico, at the main door"),
            new Spot("council_chamber", 0, 1, -3, "the floor of the house, at the end of the carpet"),
            new Spot("chamber_despatch_box", 2, 1, 1, "beside the clerks' table in the middle of the hall"),
            new Spot("chamber_presider", 0, 2, 6, "on the dais, behind the lectern"),
            new Spot("chamber_seat_1", 5, 2, -4, "east front bench"),
            new Spot("chamber_seat_2", -5, 2, -4, "west front bench"),
            new Spot("chamber_seat_3", 5, 2, 0, "east front bench"),
            new Spot("chamber_seat_4", -5, 2, 0, "west front bench"),
            new Spot("chamber_seat_5", 6, 3, -2, "east second bench"),
            new Spot("chamber_seat_6", -6, 3, -2, "west second bench"),
            new Spot("chamber_gallery", 9, 4, -2, "the public gallery above the east benches"),
            new Spot("chamber_gallery_west", -9, 4, -2, "the public gallery above the west benches"));
    }

    @Override
    public List<Emitter> emitters() {
        return List.of(new Emitter(AmbienceKind.SPARKLE, 0, 4, 8), new Emitter(AmbienceKind.SPARKLE, 0, 20, 0));
    }

    @Override
    public void build(BlockCanvas c) {
        shell(c);
        roofAndTower(c);
        portico(c);
        interior(c);
    }

    private void shell(BlockCanvas c) {
        // Floor: a stone brick border round a chequered hall floor, level with the ground.
        c.fill(-10, 0, -10, 10, 0, 10, Material.STONE_BRICKS);
        for (int x = -9; x <= 9; x++) {
            for (int z = -9; z <= 9; z++) {
                c.set(x, 0, z, ((x + z) & 1) == 0 ? Material.POLISHED_ANDESITE : Material.POLISHED_DIORITE);
            }
        }

        // Walls: mossy plinth, stone brick above, dark timber posts every five blocks.
        c.walls(-10, 1, -10, 10, 1, 10, Material.MOSSY_STONE_BRICKS);
        c.walls(-10, 2, -10, 10, 9, 10, Material.STONE_BRICKS);
        for (int k = -10; k <= 10; k += 5) {
            for (int y = 1; y <= 9; y++) {
                c.log(k, y, -10, Material.STRIPPED_DARK_OAK_LOG, Axis.Y);
                c.log(k, y, 10, Material.STRIPPED_DARK_OAK_LOG, Axis.Y);
                c.log(-10, y, k, Material.STRIPPED_DARK_OAK_LOG, Axis.Y);
                c.log(10, y, k, Material.STRIPPED_DARK_OAK_LOG, Axis.Y);
            }
        }

        // Buttresses against the posts (not in front of the main door).
        for (int k = -10; k <= 10; k += 5) {
            if (k != 0) {
                c.fill(k, 1, -11, k, 5, -11, Material.STONE_BRICKS);
                c.stairs(k, 6, -11, Material.STONE_BRICK_STAIRS, BlockFace.SOUTH, false);
            }
            c.fill(k, 1, 11, k, 5, 11, Material.STONE_BRICKS);
            c.stairs(k, 6, 11, Material.STONE_BRICK_STAIRS, BlockFace.NORTH, false);
            c.fill(-11, 1, k, -11, 5, k, Material.STONE_BRICKS);
            c.stairs(-11, 6, k, Material.STONE_BRICK_STAIRS, BlockFace.EAST, false);
            c.fill(11, 1, k, 11, 5, k, Material.STONE_BRICKS);
            c.stairs(11, 6, k, Material.STONE_BRICK_STAIRS, BlockFace.WEST, false);
        }

        // Tall green windows with stone sills.
        for (int sign = -1; sign <= 1; sign += 2) {
            for (int a : new int[]{3, 7, 8}) {
                for (int y = 3; y <= 6; y++) {
                    c.set(sign * a, y, -10, Material.GREEN_STAINED_GLASS_PANE);
                    c.set(sign * a, y, 10, Material.GREEN_STAINED_GLASS_PANE);
                }
                c.stairs(sign * a, 2, -11, Material.STONE_BRICK_STAIRS, BlockFace.SOUTH, true);
                c.stairs(sign * a, 2, 11, Material.STONE_BRICK_STAIRS, BlockFace.NORTH, true);
            }
            for (int a : new int[]{2, 3, 7, 8}) {
                for (int y = 3; y <= 6; y++) {
                    c.set(-10, y, sign * a, Material.GREEN_STAINED_GLASS_PANE);
                    if (!(sign < 0 && a >= 7)) { // the members' door is here on the east wall
                        c.set(10, y, sign * a, Material.GREEN_STAINED_GLASS_PANE);
                    }
                }
                c.stairs(-11, 2, sign * a, Material.STONE_BRICK_STAIRS, BlockFace.EAST, true);
                if (!(sign < 0 && a >= 7)) {
                    c.stairs(11, 2, sign * a, Material.STONE_BRICK_STAIRS, BlockFace.WEST, true);
                }
            }
        }

        // Main door (north): three wide, arched, four high in the middle. Always open.
        for (int x = -1; x <= 1; x++) {
            for (int y = 1; y <= 3; y++) {
                c.clear(x, y, -10);
            }
        }
        c.clear(0, 4, -10);
        c.stairs(-1, 4, -10, Material.STONE_BRICK_STAIRS, BlockFace.WEST, true);
        c.stairs(1, 4, -10, Material.STONE_BRICK_STAIRS, BlockFace.EAST, true);
        c.set(0, 5, -10, Material.EMERALD_BLOCK);

        // Members' door (east): two wide, three high.
        for (int z = -8; z <= -7; z++) {
            for (int y = 1; y <= 3; y++) {
                c.clear(10, y, z);
            }
        }
    }

    private void roofAndTower(BlockCanvas c) {
        // Hipped roof of dark oak, open to the hall below.
        for (int i = 0; i <= 7; i++) {
            c.roofRing(9 + i, 11 - i, Material.DARK_OAK_STAIRS, Material.DARK_OAK_SLAB);
        }
        c.fill(-3, 16, -3, 3, 16, 3, Material.DARK_OAK_PLANKS);

        // Tie beams with chandeliers.
        for (int z = -5; z <= 5; z += 10) {
            for (int x = -9; x <= 9; x++) {
                c.log(x, 9, z, Material.DARK_OAK_LOG, Axis.X);
            }
            for (int x = -4; x <= 4; x += 8) {
                c.set(x, 8, z, Material.CHAIN);
                c.set(x, 7, z, Material.CHAIN);
                c.hang(x, 6, z, Material.LANTERN);
            }
        }

        // Bell tower.
        for (int sx = -2; sx <= 2; sx += 4) {
            for (int sz = -2; sz <= 2; sz += 4) {
                for (int y = 17; y <= 20; y++) {
                    c.log(sx, y, sz, Material.STRIPPED_DARK_OAK_LOG, Axis.Y);
                }
            }
        }
        for (int t = -1; t <= 1; t++) {
            c.set(t, 17, -2, Material.DARK_OAK_FENCE);
            c.set(t, 17, 2, Material.DARK_OAK_FENCE);
            c.set(-2, 17, t, Material.DARK_OAK_FENCE);
            c.set(2, 17, t, Material.DARK_OAK_FENCE);
        }
        for (int x = -3; x <= 3; x++) {
            for (int z = -3; z <= 3; z++) {
                c.slab(x, 21, z, Material.DARK_OAK_SLAB, false);
            }
        }
        c.fill(-2, 21, -2, 2, 21, 2, Material.DARK_OAK_PLANKS);
        c.roofRing(22, 2, Material.DARK_OAK_STAIRS, Material.DARK_OAK_SLAB);
        c.fill(-1, 22, -1, 1, 22, 1, Material.DARK_OAK_PLANKS);
        c.set(0, 23, 0, Material.EMERALD_BLOCK);
        c.set(0, 24, 0, Material.LIGHTNING_ROD);
        c.hang(0, 20, 0, Material.BELL);
    }

    private void portico(BlockCanvas c) {
        c.fill(-4, 0, -13, 4, 0, -11, Material.POLISHED_ANDESITE);
        for (int x = -3; x <= 3; x += 6) {
            for (int y = 1; y <= 5; y++) {
                c.log(x, y, -13, Material.QUARTZ_PILLAR, Axis.Y);
            }
        }
        for (int x = -4; x <= 4; x++) {
            for (int z = -13; z <= -11; z++) {
                c.slab(x, 6, z, Material.DARK_OAK_SLAB, false);
            }
        }
        for (int x = -2; x <= 2; x += 4) {
            c.directional(x, 3, -11, Material.GREEN_WALL_BANNER, BlockFace.NORTH);
            c.hang(x, 5, -12, Material.LANTERN);
        }
        c.sign(0, 5, -11, BlockFace.NORTH, "COUNCIL", "CHAMBER");
    }

    private void interior(BlockCanvas c) {
        // Carpet from the main door to the floor of the house.
        for (int z = -9; z <= -4; z++) {
            c.set(-1, 1, z, Material.LIME_CARPET);
            c.set(0, 1, z, Material.GREEN_CARPET);
            c.set(1, 1, z, Material.LIME_CARPET);
        }

        // Dais at the south end with the chair, the lectern and a wall of books behind.
        c.fill(-4, 1, 5, 4, 1, 8, Material.DARK_OAK_PLANKS);
        for (int x = -1; x <= 1; x++) {
            c.stairs(x, 1, 4, Material.DARK_OAK_STAIRS, BlockFace.SOUTH, false);
        }
        c.fill(-4, 1, 9, 4, 3, 9, Material.BOOKSHELF);
        c.fill(0, 1, 9, 0, 3, 9, Material.EMERALD_BLOCK);
        c.stairs(0, 2, 8, Material.DARK_OAK_STAIRS, BlockFace.SOUTH, false);
        c.directional(0, 2, 5, Material.LECTERN, BlockFace.SOUTH);
        c.set(-4, 2, 5, Material.POTTED_FERN);
        c.set(4, 2, 5, Material.POTTED_FERN);
        c.directional(-3, 5, 9, Material.GREEN_WALL_BANNER, BlockFace.NORTH);
        c.directional(3, 5, 9, Material.GREEN_WALL_BANNER, BlockFace.NORTH);

        // Clerks' table.
        for (int x = -1; x <= 1; x++) {
            c.slab(x, 1, 0, Material.DARK_OAK_SLAB, true);
        }
        c.set(1, 2, 0, Material.LANTERN);
        c.set(-1, 2, 0, Material.POTTED_OXEYE_DAISY);

        // Benches in three tiers on each side, rising to the public galleries. The benches
        // are also the stairs to the gallery; tall end panels stop anyone stepping off the
        // ends of the upper tiers.
        for (int side = -1; side <= 1; side += 2) {
            BlockFace back = side > 0 ? BlockFace.EAST : BlockFace.WEST;
            for (int tier = 0; tier <= 2; tier++) {
                int x = side * (5 + tier);
                for (int z = -6; z <= 3; z++) {
                    if (tier > 0) {
                        c.fill(x, 1, z, x, tier, z, Material.DARK_OAK_PLANKS);
                    }
                    c.stairs(x, 1 + tier, z, Material.DARK_OAK_STAIRS, back, false);
                }
                c.fill(x, 1, -7, x, tier + 3, -7, Material.DARK_OAK_PLANKS);
                c.fill(x, 1, 4, x, tier + 3, 4, Material.DARK_OAK_PLANKS);
            }
            c.fill(side * 8, 3, -6, side * 9, 3, 3, Material.DARK_OAK_PLANKS);
            for (int gx = 8; gx <= 9; gx++) {
                c.set(side * gx, 4, -6, Material.DARK_OAK_FENCE);
                c.set(side * gx, 4, 3, Material.DARK_OAK_FENCE);
            }
        }
    }
}
