package uk.greenparty.structures;

import org.bukkit.Axis;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;

import java.util.List;

/**
 * The Recycling Centre: a white, flat-roofed sorting hall with a glass front, solar panels
 * and a wind turbine on the roof.
 *
 * <p>Four colour-coded bays line the back wall, a conveyor runs across the hall into a baler,
 * and a loading dock opens in the west wall. The glass front and main door face south
 * (towards the world spawn).</p>
 */
public final class RecyclingCentreBlueprint extends StructureBlueprint {

    /** Creates the blueprint. */
    public RecyclingCentreBlueprint() {
        super("recycling_centre", "§bRecycling Centre",
            "4-bay sorting hall: organic, paper, glass and metal, general waste. The council is very proud.",
            "recycling-centre", -10, -90, 10, 9, 20,
            List.of("Recycling Evangelist Bramble"));
    }

    @Override
    public String entranceSpot() {
        return "recycling_entrance";
    }

    @Override
    public List<Spot> spots() {
        return List.of(
            new Spot("recycling_entrance", 0, 1, 11, "on the path in front of the glass doors"),
            new Spot("recycling_centre", 0, 1, 3, "the middle of the hall, in front of the conveyor"),
            new Spot("recycling_bays", 0, 1, -3, "in front of the four sorting bays"),
            new Spot("recycling_baler", 5, 1, 2, "beside the baler at the end of the conveyor"),
            new Spot("recycling_reception", 4, 1, 6, "at the reception desk by the door"),
            new Spot("recycling_loading_dock", -9, 1, -2, "on the loading dock outside the west door"));
    }

    @Override
    public List<Emitter> emitters() {
        return List.of(new Emitter(AmbienceKind.SPARKLE, 6, 4, 0), new Emitter(AmbienceKind.COMPOST, -6, 2, -5));
    }

    @Override
    public void build(BlockCanvas c) {
        // Floor and walls: grey skirting, white concrete, a lime band near the top.
        c.fill(-8, 0, -7, 8, 0, 7, Material.LIGHT_GRAY_CONCRETE);
        c.walls(-8, 1, -7, 8, 1, 7, Material.GRAY_CONCRETE);
        c.walls(-8, 2, -7, 8, 7, 7, Material.WHITE_CONCRETE);
        c.walls(-8, 6, -7, 8, 6, 7, Material.LIME_CONCRETE);

        // Glass front (south) and side windows.
        for (int side = -1; side <= 1; side += 2) {
            for (int a = 3; a <= 7; a++) {
                for (int y = 2; y <= 5; y++) {
                    c.set(side * a, y, 7, Material.LIGHT_BLUE_STAINED_GLASS);
                }
            }
        }
        for (int y = 3; y <= 4; y++) {
            for (int z = 2; z <= 4; z++) {
                c.set(8, y, z, Material.CYAN_STAINED_GLASS_PANE);
                c.set(8, y, -z, Material.CYAN_STAINED_GLASS_PANE);
                c.set(-8, y, z, Material.CYAN_STAINED_GLASS_PANE);
            }
        }

        // Flat roof with a parapet, solar panels and ceiling lights.
        c.fill(-8, 8, -7, 8, 8, 7, Material.SMOOTH_STONE);
        c.walls(-8, 9, -7, 8, 9, 7, Material.WHITE_CONCRETE);
        c.fill(-6, 9, -5, 1, 9, 0, Material.DAYLIGHT_DETECTOR);
        for (int x = -4; x <= 4; x += 4) {
            c.set(x, 8, -3, Material.SEA_LANTERN);
            c.set(x, 8, 3, Material.SEA_LANTERN);
        }

        // Wind turbine on the roof.
        for (int y = 9; y <= 16; y++) {
            c.log(5, y, 3, Material.QUARTZ_PILLAR, Axis.Y);
        }
        c.set(5, 17, 3, Material.IRON_BLOCK);
        for (int k = 1; k <= 3; k++) {
            c.set(5, 17 + k, 3, Material.WHITE_CONCRETE);
            c.set(5 - k, 17 - k, 3, Material.WHITE_CONCRETE);
            c.set(5 + k, 17 - k, 3, Material.WHITE_CONCRETE);
        }

        // Main door (south): three wide, three high, always open, under a canopy.
        for (int x = -1; x <= 1; x++) {
            for (int y = 1; y <= 3; y++) {
                c.clear(x, y, 7);
            }
        }
        for (int x = -2; x <= 2; x++) {
            c.slab(x, 4, 8, Material.SMOOTH_STONE_SLAB, true);
        }
        c.sign(0, 5, 8, BlockFace.SOUTH, "RECYCLING", "CENTRE");
        c.directional(-2, 3, 8, Material.LIME_WALL_BANNER, BlockFace.SOUTH);
        c.directional(2, 3, 8, Material.LIME_WALL_BANNER, BlockFace.SOUTH);
        c.fill(-2, 0, 8, 2, 0, 9, Material.SMOOTH_STONE);

        // Public recycling bins along the front.
        c.directional(4, 1, 8, Material.BARREL, BlockFace.UP);
        c.directional(5, 1, 8, Material.BARREL, BlockFace.UP);
        c.set(6, 1, 8, Material.COMPOSTER);
        c.set(-4, 1, 8, Material.COMPOSTER);
        c.set(-5, 1, 8, Material.CAULDRON);
        c.directional(-6, 1, 8, Material.BARREL, BlockFace.UP);

        // Loading dock (west): three wide, three high, with bales waiting outside.
        for (int z = -3; z <= -1; z++) {
            for (int y = 1; y <= 3; y++) {
                c.clear(-8, y, z);
            }
        }
        c.fill(-10, 0, -4, -9, 0, 0, Material.SMOOTH_STONE);
        for (int z = -4; z <= 0; z++) {
            c.slab(-9, 4, z, Material.SMOOTH_STONE_SLAB, true);
        }
        c.set(-10, 1, -4, Material.DRIED_KELP_BLOCK);
        c.set(-10, 2, -4, Material.DRIED_KELP_BLOCK);
        c.set(-10, 1, 0, Material.WHITE_WOOL);

        // Four colour-coded bays along the back wall.
        Material[] colours = {Material.LIME_CONCRETE, Material.LIGHT_BLUE_CONCRETE, Material.YELLOW_CONCRETE,
            Material.RED_CONCRETE};
        String[][] labels = {{"ORGANIC"}, {"PAPER"}, {"GLASS &", "METAL"}, {"GENERAL", "WASTE"}};
        for (int bay = 0; bay < 4; bay++) {
            int x1 = -7 + bay * 4;
            c.fill(x1, 0, -6, x1 + 2, 0, -4, colours[bay]);
            c.sign(x1 + 1, 3, -6, BlockFace.SOUTH, labels[bay]);
            if (bay > 0) {
                c.fill(x1 - 1, 1, -6, x1 - 1, 2, -5, Material.WHITE_CONCRETE);
            }
        }
        c.fill(-7, 1, -6, -5, 1, -6, Material.COMPOSTER);
        c.fill(-3, 1, -6, -1, 1, -6, Material.WHITE_WOOL);
        c.set(-2, 2, -6, Material.WHITE_WOOL);
        c.set(1, 1, -6, Material.GLASS);
        c.set(2, 1, -6, Material.LIGHT_BLUE_STAINED_GLASS);
        c.set(3, 1, -6, Material.CAULDRON);
        c.set(2, 2, -6, Material.GLASS);
        c.set(5, 1, -6, Material.GRAY_CONCRETE_POWDER);
        c.set(6, 1, -6, Material.GRAY_CONCRETE_POWDER);
        c.set(7, 1, -6, Material.CAULDRON);
        c.set(6, 2, -6, Material.BLACK_CONCRETE_POWDER);

        // Conveyor across the hall into the baler.
        for (int x = -5; x <= 5; x++) {
            c.set(x, 1, 0, Material.GRAY_CONCRETE);
            c.trapdoor(x, 2, 0, Material.IRON_TRAPDOOR, BlockFace.EAST, false, false);
        }
        c.fill(6, 1, -1, 7, 2, 1, Material.IRON_BLOCK);
        c.directional(6, 3, 0, Material.PISTON, BlockFace.DOWN);
        c.set(7, 3, 0, Material.REDSTONE_LAMP);
        c.set(7, 1, 2, Material.DRIED_KELP_BLOCK);
        c.set(7, 1, 3, Material.DRIED_KELP_BLOCK);
        c.set(7, 2, 3, Material.DRIED_KELP_BLOCK);

        // Reception desk.
        c.fill(3, 1, 5, 5, 1, 5, Material.SMOOTH_QUARTZ);
        c.set(5, 2, 5, Material.POTTED_BAMBOO);
        c.directional(3, 2, 5, Material.LECTERN, BlockFace.SOUTH);
    }
}
