package uk.greenparty.managers;

import org.bukkit.Material;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Pure helpers for deciding where a structure sits, kept apart from {@link StructureManager}
 * so they can be unit tested without a world.
 */
public final class StructurePlacement {

    /**
     * Blocks that count as the ground. Deliberately excludes everything that grows on or is
     * built on top of it: logs, leaves, plants, composters, wool and the building materials
     * the structures themselves use.
     */
    private static final Set<Material> TERRAIN = EnumSet.of(
        Material.GRASS_BLOCK, Material.DIRT, Material.COARSE_DIRT, Material.ROOTED_DIRT,
        Material.PODZOL, Material.MYCELIUM, Material.MUD, Material.DIRT_PATH, Material.FARMLAND,
        Material.STONE, Material.DEEPSLATE, Material.GRANITE, Material.DIORITE, Material.ANDESITE,
        Material.TUFF, Material.CALCITE, Material.SAND, Material.RED_SAND, Material.SANDSTONE,
        Material.RED_SANDSTONE, Material.GRAVEL, Material.CLAY, Material.TERRACOTTA,
        Material.SNOW_BLOCK, Material.ICE, Material.PACKED_ICE, Material.BEDROCK
    );

    /** Small plants that may be cleared to lay a path. Trees and anything built are left alone. */
    private static final Set<Material> SMALL_PLANTS = EnumSet.of(
        Material.SHORT_GRASS, Material.TALL_GRASS, Material.FERN, Material.LARGE_FERN, Material.DEAD_BUSH,
        Material.DANDELION, Material.POPPY, Material.BLUE_ORCHID, Material.ALLIUM, Material.AZURE_BLUET,
        Material.RED_TULIP, Material.ORANGE_TULIP, Material.WHITE_TULIP, Material.PINK_TULIP,
        Material.OXEYE_DAISY, Material.CORNFLOWER, Material.LILY_OF_THE_VALLEY, Material.SUNFLOWER,
        Material.LILAC, Material.ROSE_BUSH, Material.PEONY, Material.SNOW, Material.VINE,
        Material.PINK_PETALS, Material.MOSS_CARPET
    );

    private StructurePlacement() {
    }

    /**
     * Returns whether a block is loose vegetation that a path may replace: grass, flowers,
     * saplings and leaves. Logs and everything man-made are not, so a path stops at a tree
     * trunk or a building instead of cutting through it.
     *
     * @param material the block type; may be {@code null}
     * @return {@code true} if the block may be cleared for a path
     */
    public static boolean isClearableVegetation(Material material) {
        if (material == null) {
            return false;
        }
        String name = material.name();
        if (name.startsWith("POTTED_")) {
            return false; // a flower pot is furniture, whatever grows in it
        }
        return SMALL_PLANTS.contains(material) || name.endsWith("_LEAVES") || name.endsWith("_SAPLING");
    }

    /**
     * Picks the surface block for one column of a path. The choice depends only on the
     * coordinates, so relaying a path gives the same pattern, and every choice is a terrain
     * block (see {@link #isTerrain}) so paths never confuse the ground measurement.
     *
     * @param x    world X of the column
     * @param z    world Z of the column
     * @param edge whether the column is on the edge of the path rather than its centre line
     * @return {@code DIRT_PATH}, {@code GRAVEL} or {@code COARSE_DIRT}
     */
    public static Material pathMaterial(int x, int z, boolean edge) {
        int roll = Math.floorMod(x * 73428767 ^ z * 912931, 10);
        if (edge) {
            return roll < 5 ? Material.DIRT_PATH : roll < 8 ? Material.COARSE_DIRT : Material.GRAVEL;
        }
        return roll < 7 ? Material.DIRT_PATH : roll < 9 ? Material.GRAVEL : Material.COARSE_DIRT;
    }

    /**
     * Returns whether a block is natural ground a building can be founded on.
     *
     * @param material the block type; may be {@code null}
     * @return {@code true} for soil, stone, sand and similar terrain blocks
     */
    public static boolean isTerrain(Material material) {
        return material != null && TERRAIN.contains(material);
    }

    /**
     * Returns the median of some height samples. For an even number of samples the lower of
     * the two middle values is used, so the result is always one of the sampled heights.
     *
     * @param samples the sampled heights; must not be empty
     * @return the median height
     * @throws IllegalArgumentException if there are no samples
     */
    public static int median(List<Integer> samples) {
        if (samples.isEmpty()) {
            throw new IllegalArgumentException("no samples");
        }
        List<Integer> sorted = new ArrayList<>(samples);
        Collections.sort(sorted);
        return sorted.get((sorted.size() - 1) / 2);
    }
}
