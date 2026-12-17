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

    private StructurePlacement() {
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
