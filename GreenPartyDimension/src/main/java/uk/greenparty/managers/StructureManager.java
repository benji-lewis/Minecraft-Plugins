package uk.greenparty.managers;

import com.google.gson.*;
import com.google.gson.reflect.TypeToken;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.*;
import org.bukkit.block.*;
import org.bukkit.block.sign.Side;
import org.bukkit.block.sign.SignSide;
import org.bukkit.block.data.*;
import org.bukkit.block.data.type.Stairs;
import org.bukkit.block.data.type.Slab;
import org.bukkit.block.data.type.TrapDoor;
import org.bukkit.block.data.type.Door;
import org.bukkit.block.data.Orientable;
import org.bukkit.entity.Player;
import uk.greenparty.GreenPartyPlugin;
import uk.greenparty.util.AtomicFileWriter;
import uk.greenparty.routines.LocationRegistry;
import uk.greenparty.routines.RoutineManager;
import uk.greenparty.routines.pathing.PathNode;
import uk.greenparty.routines.pathing.Pathfinder;
import uk.greenparty.routines.pathing.WorldWalkGrid;

import java.io.*;
import java.lang.reflect.Type;
import java.util.*;

/**
 * StructureManager — Phase 4 auto-generation of 4 themed structures.
 *
 * Builds magnificent landmarks so players know this is a serious utopia,
 * not just a flat green field with composters. (It is also that. But now with buildings.)
 *
 * Structures built once on dimension startup, persisted across restarts.
 *
 * v1.4.1: Dynamic ground detection — scans downward to find solid ground beneath
 *         surface vegetation (flowers, tall grass, etc.) so structures spawn at
 *         the correct Y level on uneven terrain.
 * v1.4.3: Initialize 4 default structures on fresh start so initialiseStructures()
 *         always has entries to detect and build even when structures.json is absent.
 * v1.4.4: Add entrance signs to each structure; fix directional block data
 *         (stairs facing, door hinge/facing, log axis, trapdoor orientation).
 * Later:  Buildings sit on the ground. The ground level is measured on the terrain around
 *         the footprint (ignoring trees, plants and any earlier copy of the building) instead
 *         of the single centre column, which put a building on top of a tree or on the roof
 *         of its previous self. Floors and doorways are level with the ground outside (or
 *         one step up) and the spots registered for routines are places a councillor can
 *         actually stand and walk to.
 */
public class StructureManager {

    private final GreenPartyPlugin plugin;
    private final Gson gson = new GsonBuilder().setPrettyPrinting().create();
    private File dataFile;

    /** Fallback Y if ground scan fails (should rarely be used). */
    private static final int GROUND_Y_FALLBACK = 55;

    /**
     * Version of the buildings' layout (floor levels, doorways, interior spots). Structures
     * saved with an older version still work, but councillors may not be able to walk into
     * them until they are rebuilt.
     */
    static final int LAYOUT_VERSION = 2;

    /** Set while staggered build tasks are queued, so two rebuilds cannot overlap. */
    private boolean building;

    /**
     * Measures the ground level for a building: the median height of the natural terrain on a
     * ring just outside its footprint.
     *
     * <p>Only terrain blocks count (see {@link StructurePlacement#isTerrain}), so tree
     * trunks, leaves, flowers, composters and the walls or roof of an earlier build are looked
     * straight through. Taking the median of many samples keeps one odd column from lifting
     * or sinking the whole building.</p>
     *
     * @return the Y of the ground block; the building's floor replaces that block
     */
    private int findGroundY(World world, int cx, int cz, int rx, int rz) {
        List<Integer> samples = new ArrayList<>();
        int ox = rx + 3;
        int oz = rz + 3;
        for (int x = cx - ox; x <= cx + ox; x += 2) {
            addTerrainSample(samples, world, x, cz - oz);
            addTerrainSample(samples, world, x, cz + oz);
        }
        for (int z = cz - oz; z <= cz + oz; z += 2) {
            addTerrainSample(samples, world, cx - ox, z);
            addTerrainSample(samples, world, cx + ox, z);
        }
        if (samples.isEmpty()) {
            plugin.getLogger().warning("[Structures] Could not find the ground around " + cx + ", " + cz
                + " — using fallback Y=" + GROUND_Y_FALLBACK);
            return GROUND_Y_FALLBACK;
        }
        return StructurePlacement.median(samples);
    }

    private void addTerrainSample(List<Integer> samples, World world, int x, int z) {
        for (int y = world.getHighestBlockYAt(x, z); y >= world.getMinHeight(); y--) {
            if (StructurePlacement.isTerrain(world.getBlockAt(x, y, z).getType())) {
                samples.add(y);
                return;
            }
        }
    }

    /**
     * Clears the space a building is about to occupy: plants and trees standing on the site
     * and, when the building is being rebuilt at a different height, the old copy of it.
     *
     * @param height how many blocks above the ground the building reaches
     */
    private void prepareSite(World world, String id, int cx, int cy, int cz, int rx, int rz, int height) {
        int maxY = world.getMaxHeight() - 1;
        fillBlocks(world, cx - rx - 1, cy + 1, cz - rz - 1, cx + rx + 1, Math.min(maxY, cy + height), cz + rz + 1,
            Material.AIR);

        StructureInfo old = structures.get(id);
        if (old != null && old.x == cx && old.z == cz && old.y > cy) {
            plugin.getLogger().info("[Structures] Removing the old copy of " + id + " at Y=" + old.y
                + " (the ground is at Y=" + cy + ").");
            fillBlocks(world, cx - rx - 1, old.y, cz - rz - 1, cx + rx + 1, Math.min(maxY, old.y + height),
                cz + rz + 1, Material.AIR);
        }
    }

    /** Reads a structure's offset from the world spawn from {@code structures.offsets}. */
    private int offset(String key, String axis, int fallback) {
        return plugin.getConfig().getInt("structures.offsets." + key + "." + axis, fallback);
    }

    // Structure records
    private final Map<String, StructureInfo> structures = new LinkedHashMap<>();

    public static class StructureInfo {
        public String id;
        public String displayName;
        public int x, y, z;
        public String description;
        public boolean built;
        /** The {@link StructureManager#LAYOUT_VERSION} this structure was built with. */
        public int layoutVersion;
        public List<String> assignedNpcs = new ArrayList<>();

        public StructureInfo() {}

        public StructureInfo(String id, String displayName, int x, int y, int z, String description) {
            this.id = id;
            this.displayName = displayName;
            this.x = x;
            this.y = y;
            this.z = z;
            this.description = description;
            this.built = false;
        }

        public String locationString() {
            return "§8(" + x + ", " + y + ", " + z + ")";
        }
    }

    public StructureManager(GreenPartyPlugin plugin) {
        this.plugin = plugin;
        loadData();
    }

    // ─── Public API ───────────────────────────────────────────────────────────

    /**
     * Builds every structure that is not built yet, honouring {@code structures.enabled} and
     * {@code structures.auto-generate}.
     *
     * @param world      the Verdant Utopia world
     * @param onComplete run once the structures are in place (immediately if there is
     *                   nothing to build); may be {@code null}
     */
    public void initialiseStructures(World world, Runnable onComplete) {
        boolean wanted = plugin.getConfig().getBoolean("structures.enabled", true)
            && plugin.getConfig().getBoolean("structures.auto-generate", true);
        if (!wanted) {
            plugin.getLogger().info("[Structures] Generation is disabled in config.yml — nothing was built.");
            if (onComplete != null) onComplete.run();
            return;
        }
        buildMissingStructures(world, onComplete);
    }

    /**
     * Builds every structure that is not marked as built, regardless of the config switches.
     * Used on startup (through {@link #initialiseStructures}) and by {@code /structure rebuild}.
     *
     * @param world      the Verdant Utopia world
     * @param onComplete run once the structures are in place; may be {@code null}
     * @return {@code false} if a build is already in progress and nothing was queued
     */
    public boolean buildMissingStructures(World world, Runnable onComplete) {
        if (world == null) return false;
        if (building) return false;

        Location spawn = world.getSpawnLocation();
        int sx = spawn.getBlockX();
        int sz = spawn.getBlockZ();

        boolean anyUnbuilt = false;
        for (String name : new String[]{"council_chamber", "compost_plant", "tree_farm", "recycling_centre"}) {
            StructureInfo info = structures.get(name);
            if (info == null || !info.built) { anyUnbuilt = true; break; }
        }

        if (!anyUnbuilt) {
            plugin.getLogger().info("[Structures] All 4 structures already exist — skipping generation.");
            if (onComplete != null) onComplete.run();
            return true;
        }

        plugin.getLogger().info("[Structures] Generating Phase 4 structures. The planning committee approved this in record time (2 meetings).");
        building = true;

        // Build with staggered delays to reduce per-tick workload
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            buildCouncilChamber(world, sx, sz);
            saveData();
        }, 30L);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            buildCompostPlant(world, sx, sz);
            saveData();
        }, 60L);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            buildTreeFarm(world, sx, sz);
            saveData();
        }, 90L);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            try {
                buildRecyclingCentre(world, sx, sz);
                saveData();
                plugin.getLogger().info("[Structures] All 4 structures complete. The Verdant Utopia is now truly civilised.");
            } finally {
                building = false;
            }
            if (onComplete != null) onComplete.run();
        }, 120L);
        return true;
    }

    public StructureInfo getStructure(String id) {
        return structures.get(id.toLowerCase().replace(" ", "_"));
    }

    public Collection<StructureInfo> getAllStructures() {
        return structures.values();
    }

    public Location getStructureLocation(String id, World world) {
        StructureInfo info = getStructure(id);
        if (info == null || world == null) return null;
        return new Location(world, info.x, info.y, info.z);
    }

    // ─── Location Registry Integration ───────────────────────────────────────

    /**
     * Registers the spots inside and in front of each built structure with the routine
     * location registry, and checks that councillors can walk from each entrance to the
     * spots inside.
     *
     * <p>Every spot is moved onto the nearest cell a councillor can stand in, so a routine
     * never sends someone into a floor, a podium or a cauldron. Structures that float above
     * the ground or were built with an older layout are reported in the log with the command
     * that fixes them.</p>
     *
     * @param registry the shared registry
     * @param world    the Verdant Utopia world
     */
    public void registerLocations(LocationRegistry registry, World world) {
        if (registry == null || world == null) return;

        int registered = 0;

        // ── Council Chamber: floor level with the ground, open doorways north and south ──
        StructureInfo chamber = builtStructure("council_chamber", 9, 9, world);
        if (chamber != null) {
            registerSpot(registry, world, chamber, "council_entrance", 0, 1, 12);
            registerSpot(registry, world, chamber, "council_chamber",  0, 1,  5);  // open floor south of the podium
            registerSpot(registry, world, chamber, "chamber_presider", 0, 2,  1);  // on the podium, behind the lectern
            registerSpot(registry, world, chamber, "chamber_seat_1",   3, 2, -4);  // north row
            registerSpot(registry, world, chamber, "chamber_seat_2",  -3, 2, -4);  // north row
            registerSpot(registry, world, chamber, "chamber_seat_3",   4, 2,  3);  // east row
            registerSpot(registry, world, chamber, "chamber_seat_4",  -4, 2,  3);  // west row
            registerSpot(registry, world, chamber, "chamber_seat_5",   4, 2, -3);  // east row
            registerSpot(registry, world, chamber, "chamber_seat_6",  -4, 2, -3);  // west row
            registered += 9;
            verifyReachable(registry, world, chamber, "council_entrance", "council_chamber", "chamber_presider",
                "chamber_seat_1", "chamber_seat_2", "chamber_seat_3", "chamber_seat_4", "chamber_seat_5",
                "chamber_seat_6");
        }

        // ── Tree Farm: raised bed floor, one step up through the door ─────────
        StructureInfo farm = builtStructure("tree_farm", 10, 10, world);
        if (farm != null) {
            registerSpot(registry, world, farm, "tree_farm_entrance", 0, 1, -12);
            registerSpot(registry, world, farm, "tree_farm",          2, 2,   0);  // grass strip beside the centre bed
            registerSpot(registry, world, farm, "tree_farm_centre",   2, 2,   0);  // alias
            registerSpot(registry, world, farm, "tree_farm_oak",     -5, 2,   0);  // west bed
            registerSpot(registry, world, farm, "tree_farm_birch",    5, 2,   0);  // east bed
            registered += 5;
            verifyReachable(registry, world, farm, "tree_farm_entrance", "tree_farm", "tree_farm_oak",
                "tree_farm_birch");
        }

        // ── Compost Plant: floor level with the ground, door on the north side ─
        StructureInfo compost = builtStructure("compost_plant", 8, 6, world);
        if (compost != null) {
            registerSpot(registry, world, compost, "compost_entrance",   0, 1, -9);
            registerSpot(registry, world, compost, "compost_processing", 0, 1, -2);  // aisle between composter rows
            registered += 2;
            verifyReachable(registry, world, compost, "compost_entrance", "compost_processing");
        }

        // ── Recycling Centre: raised floor, one step up through the door ──────
        StructureInfo recycling = builtStructure("recycling_centre", 8, 7, world);
        if (recycling != null) {
            registerSpot(registry, world, recycling, "recycling_entrance", 1, 1, -10);
            registerSpot(registry, world, recycling, "recycling_centre",   4, 2,   0);  // east sorting hall
            registered += 2;
            verifyReachable(registry, world, recycling, "recycling_entrance", "recycling_centre");
        }

        plugin.getLogger().info("[LocationRegistry] Registered " + registered + " structure locations.");
    }

    /**
     * Returns a structure if it is built, after loading its chunks and reporting problems
     * with where or how it was built.
     */
    private StructureInfo builtStructure(String id, int rx, int rz, World world) {
        StructureInfo info = structures.get(id);
        if (info == null || !info.built) {
            plugin.getLogger().warning("[LocationRegistry] " + id + " is not built yet — skipping its locations.");
            return null;
        }

        // Make sure the building and the ring around it are loaded for the checks below.
        // These chunks already exist, so this is a plain load, a handful per structure.
        for (int chunkX = (info.x - rx - 4) >> 4; chunkX <= (info.x + rx + 4) >> 4; chunkX++) {
            for (int chunkZ = (info.z - rz - 13) >> 4; chunkZ <= (info.z + rz + 13) >> 4; chunkZ++) {
                world.getChunkAt(chunkX, chunkZ);
            }
        }

        int ground = findGroundY(world, info.x, info.z, rx, rz);
        if (info.y != ground) {
            plugin.getLogger().warning("[Structures] " + id + " stands at Y=" + info.y + " but the ground there is at Y="
                + ground + (info.y > ground ? " — it is floating." : " — it is sunk into the ground.")
                + " Run /structure rebuild " + id + " to rebuild it on the ground.");
        } else if (info.layoutVersion < LAYOUT_VERSION) {
            plugin.getLogger().warning("[Structures] " + id + " was built with an older layout that councillors"
                + " cannot always walk into. Run /structure rebuild " + id + " to update it"
                + " (anything players stored inside will be lost).");
        }
        return info;
    }

    private void registerSpot(LocationRegistry registry, World world, StructureInfo info, String name,
                              int dx, int dy, int dz) {
        Location wanted = new Location(world, info.x + dx + 0.5, info.y + dy, info.z + dz + 0.5);
        registry.register(name, RoutineManager.snapToStandable(wanted));
    }

    /**
     * Checks that a councillor can walk from a structure's entrance to its interior spots and
     * logs the ones that cannot be reached (they are still used: the councillor is placed
     * there directly instead of walking in).
     */
    private void verifyReachable(LocationRegistry registry, World world, StructureInfo info,
                                 String entranceName, String... spotNames) {
        Location entrance = registry.getLocation(entranceName);
        if (entrance == null) return;
        WorldWalkGrid grid = new WorldWalkGrid(world);
        PathNode start = grid.nearestStandable(entrance.getBlockX(), (int) Math.floor(entrance.getY() + 0.01),
            entrance.getBlockZ(), 2, 3);
        List<String> unreachable = new ArrayList<>();
        for (String spotName : spotNames) {
            Location spot = registry.getLocation(spotName);
            PathNode goal = spot == null ? null : grid.nearestStandable(spot.getBlockX(),
                (int) Math.floor(spot.getY() + 0.01), spot.getBlockZ(), 2, 3);
            if (start == null || goal == null || !Pathfinder.find(grid, start, goal, 6000).reachedGoal()) {
                unreachable.add(spotName);
            }
        }
        if (unreachable.isEmpty()) {
            plugin.getLogger().info("[Structures] " + info.id + ": all " + spotNames.length
                + " routine spots can be reached on foot from " + entranceName + ".");
        } else {
            plugin.getLogger().warning("[Structures] " + info.id + ": councillors cannot walk from " + entranceName
                + " to " + unreachable + ". They will be placed there directly. Rebuilding the structure"
                + " (/structure rebuild " + info.id + ") usually fixes this.");
        }
    }

    // ─── Sign helpers ─────────────────────────────────────────────────────────

    /**
     * Place a wall sign (OAK_WALL_SIGN) on the face of a block, attach it, and set its text lines.
     * The sign is placed at (x, y, z) facing the given direction (the face it's attached to is opposite).
     * Lines beyond the available 4 are silently ignored.
     */
    private void placeWallSign(World world, int x, int y, int z, BlockFace facing, String... lines) {
        Block block = world.getBlockAt(x, y, z);
        block.setType(Material.OAK_WALL_SIGN, false);

        // Set the facing on the block data
        org.bukkit.block.data.type.WallSign signData =
            (org.bukkit.block.data.type.WallSign) block.getBlockData();
        signData.setFacing(facing);
        block.setBlockData(signData, false);

        // Set text lines via the Sign tile entity
        if (block.getState() instanceof Sign sign) {
            SignSide front = sign.getSide(Side.FRONT);
            for (int i = 0; i < Math.min(lines.length, 4); i++) {
                front.line(i, Component.text(lines[i])
                    .color(NamedTextColor.DARK_GREEN)
                    .decoration(TextDecoration.BOLD, true));
            }
            sign.update(true, false);
        }
    }

    /**
     * Place a standing sign post (OAK_SIGN) at (x,y,z) facing the given direction.
     */
    private void placeStandingSign(World world, int x, int y, int z, BlockFace facing, String... lines) {
        Block block = world.getBlockAt(x, y, z);
        block.setType(Material.OAK_SIGN, false);

        org.bukkit.block.data.type.Sign signData =
            (org.bukkit.block.data.type.Sign) block.getBlockData();
        // OAK_SIGN rotation is set via WoodType sign — use yaw-based approach
        // Map BlockFace to 16-step rotation: S=0, W=4, N=8, E=12
        float yaw = switch (facing) {
            case NORTH -> 180f;
            case EAST  -> 270f;
            case SOUTH -> 0f;
            case WEST  -> 90f;
            default    -> 0f;
        };
        signData.setRotation(facing);
        block.setBlockData(signData, false);

        if (block.getState() instanceof Sign sign) {
            SignSide front = sign.getSide(Side.FRONT);
            for (int i = 0; i < Math.min(lines.length, 4); i++) {
                front.line(i, Component.text(lines[i])
                    .color(NamedTextColor.DARK_GREEN)
                    .decoration(TextDecoration.BOLD, true));
            }
            sign.update(true, false);
        }
    }

    // ─── Block direction helpers ──────────────────────────────────────────────

    /** Set a stair block with proper facing and half. */
    private void placeStairs(World world, int x, int y, int z, Material mat,
                              BlockFace facing, Stairs.Half half) {
        Block block = world.getBlockAt(x, y, z);
        block.setType(mat, false);
        if (block.getBlockData() instanceof Stairs stairs) {
            stairs.setFacing(facing);
            stairs.setHalf(half);
            block.setBlockData(stairs, false);
        }
    }

    /** Set a door block with proper facing and hinge. Places both lower and upper halves. */
    private void placeDoor(World world, int x, int y, int z, Material mat,
                            BlockFace facing, Door.Hinge hinge) {
        Block lower = world.getBlockAt(x, y, z);
        Block upper = world.getBlockAt(x, y + 1, z);
        lower.setType(mat, false);
        upper.setType(mat, false);
        if (lower.getBlockData() instanceof Door doorData) {
            doorData.setFacing(facing);
            doorData.setHinge(hinge);
            doorData.setHalf(Bisected.Half.BOTTOM);
            lower.setBlockData(doorData, false);
        }
        if (upper.getBlockData() instanceof Door doorData) {
            doorData.setFacing(facing);
            doorData.setHinge(hinge);
            doorData.setHalf(Bisected.Half.TOP);
            upper.setBlockData(doorData, false);
        }
    }

    /** Set a log/wood block with proper axis. */
    private void placeLog(World world, int x, int y, int z, Material mat, Axis axis) {
        Block block = world.getBlockAt(x, y, z);
        block.setType(mat, false);
        if (block.getBlockData() instanceof Orientable log) {
            log.setAxis(axis);
            block.setBlockData(log, false);
        }
    }

    /** Set a trapdoor with proper facing and half. */
    private void placeTrapdoor(World world, int x, int y, int z, Material mat,
                                BlockFace facing, Bisected.Half half, boolean open) {
        Block block = world.getBlockAt(x, y, z);
        block.setType(mat, false);
        if (block.getBlockData() instanceof TrapDoor td) {
            td.setFacing(facing);
            td.setHalf(half);
            td.setOpen(open);
            block.setBlockData(td, false);
        }
    }

    // ─── Structure: Council Chamber ───────────────────────────────────────────

    private void buildCouncilChamber(World world, int sx, int sz) {
        if (structures.containsKey("council_chamber") && structures.get("council_chamber").built) return;

        int cx = sx + offset("council-chamber", "x", 5);
        int cz = sz + offset("council-chamber", "z", 90);
        int cy = findGroundY(world, cx, cz, 9, 9);
        prepareSite(world, "council_chamber", cx, cy, cz, 9, 9, 14);

        plugin.getLogger().info("[Structures] Building Council Chamber at " + cx + ", " + cy + ", " + cz);

        // 19 wide × 11 tall × 19 deep grand council hall.
        // The floor replaces the ground block, so walking in from outside is level.
        fillBlocks(world, cx - 9, cy, cz - 9, cx + 9, cy, cz + 9, Material.MOSSY_COBBLESTONE);
        fillBlocks(world, cx - 8, cy, cz - 8, cx + 8, cy, cz + 8, Material.POLISHED_ANDESITE);

        // Outer walls (mossy cobblestone)
        buildWalls(world, cx - 9, cy + 1, cz - 9, cx + 9, cy + 9, cz + 9, Material.MOSSY_COBBLESTONE);

        // Ceiling (oak planks)
        fillBlocks(world, cx - 9, cy + 10, cz - 9, cx + 9, cy + 10, cz + 9, Material.OAK_PLANKS);

        // Clear interior
        fillBlocks(world, cx - 8, cy + 1, cz - 8, cx + 8, cy + 9, cz + 8, Material.AIR);

        // Oak log pillars at corners and intervals — vertical axis (Y)
        int[] pillarX = {cx - 7, cx - 3, cx + 3, cx + 7};
        int[] pillarZ = {cz - 7, cz - 3, cz + 3, cz + 7};
        for (int px : pillarX) {
            for (int pz : pillarZ) {
                for (int py = cy + 1; py <= cy + 9; py++) {
                    placeLog(world, px, py, pz, Material.OAK_LOG, Axis.Y);
                }
            }
        }

        // Green stained glass windows on all 4 walls
        setGlassWindows(world, cx - 6, cy + 3, cz - 9, cx + 6, cy + 7, cz - 9, Material.GREEN_STAINED_GLASS_PANE);
        setGlassWindows(world, cx - 6, cy + 3, cz + 9, cx + 6, cy + 7, cz + 9, Material.GREEN_STAINED_GLASS_PANE);
        setGlassWindows(world, cx + 9, cy + 3, cz - 6, cx + 9, cy + 7, cz + 6, Material.GREEN_STAINED_GLASS_PANE);
        setGlassWindows(world, cx - 9, cy + 3, cz - 6, cx - 9, cy + 7, cz + 6, Material.GREEN_STAINED_GLASS_PANE);

        // Emerald block accents above door arches
        world.getBlockAt(cx, cy + 9, cz - 9).setType(Material.EMERALD_BLOCK);
        world.getBlockAt(cx, cy + 9, cz + 9).setType(Material.EMERALD_BLOCK);
        world.getBlockAt(cx + 9, cy + 9, cz).setType(Material.EMERALD_BLOCK);
        world.getBlockAt(cx - 9, cy + 9, cz).setType(Material.EMERALD_BLOCK);

        // North and south entrances: open doorways three blocks high, with a plank lintel
        // above (it also gives the entrance signs something solid to hang on).
        for (int doorZ : new int[]{cz - 9, cz + 9}) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = 1; dy <= 3; dy++) {
                    world.getBlockAt(cx + dx, cy + dy, doorZ).setType(Material.AIR, false);
                }
                world.getBlockAt(cx + dx, cy + 4, doorZ).setType(Material.OAK_PLANKS, false);
            }
        }

        // Voting podium (centre): one block high so the presiding councillor can step up
        fillBlocks(world, cx - 2, cy + 1, cz - 2, cx + 2, cy + 1, cz + 2, Material.QUARTZ_BLOCK);
        world.getBlockAt(cx, cy + 2, cz).setType(Material.LECTERN);

        // Lantern accents on the podium corners
        for (int[] pos : new int[][]{{cx - 2, cz - 2}, {cx + 2, cz - 2}, {cx - 2, cz + 2}, {cx + 2, cz + 2}}) {
            world.getBlockAt(pos[0], cy + 2, pos[1]).setType(Material.SEA_LANTERN);
        }

        // Seating (oak stairs in rows around podium) — properly oriented
        buildSeatingRows(world, cx, cy + 1, cz);

        // Corner lanterns for ambiance
        for (int[] corner : new int[][]{{cx - 8, cz - 8}, {cx + 8, cz - 8}, {cx - 8, cz + 8}, {cx + 8, cz + 8}}) {
            world.getBlockAt(corner[0], cy + 10, corner[1]).setType(Material.GLOWSTONE);
            world.getBlockAt(corner[0], cy + 9, corner[1]).setType(Material.OAK_FENCE);
        }

        // Roof decoration - green terracotta pattern
        fillBlocks(world, cx - 4, cy + 11, cz - 4, cx + 4, cy + 11, cz + 4, Material.GREEN_TERRACOTTA);
        world.getBlockAt(cx, cy + 12, cz).setType(Material.EMERALD_BLOCK);

        // ── Entrance signs on the outside of both lintels, facing away from the hall ──
        placeWallSign(world, cx, cy + 4, cz - 10, BlockFace.NORTH, "COUNCIL", "CHAMBER");
        placeWallSign(world, cx, cy + 4, cz + 10, BlockFace.SOUTH, "COUNCIL", "CHAMBER");

        StructureInfo info = new StructureInfo("council_chamber", "§2Council Chamber",
            cx, cy, cz, "Seat of Green Party governance. 94 agenda items pending.");
        info.assignedNpcs.addAll(Arrays.asList("Councillor Wheatgrass", "Policy Officer Sedge"));
        info.layoutVersion = LAYOUT_VERSION;
        info.built = true;
        structures.put("council_chamber", info);

        plugin.getLogger().info("[Structures] Council Chamber built. The council is pleased. (They have already filed a planning dispute.)");
    }

    /**
     * Builds three tiers of seating in a U-shape around the podium, rising away from it, with
     * an aisle in line with the north door. {@code baseY} is the level of the lowest tier.
     */
    private void buildSeatingRows(World world, int cx, int baseY, int cz) {
        for (int row = 0; row < 3; row++) {
            int offset = 4 + row;
            int y = baseY + row;
            // North rows — stairs face SOUTH (toward podium); the aisle stays clear on every tier
            for (int x = cx - 6; x <= cx + 6; x++) {
                if (Math.abs(x - cx) > 2) {
                    placeSeat(world, x, baseY, y, cz - offset, BlockFace.SOUTH);
                }
            }
            // East rows — stairs face WEST (toward podium)
            for (int z = cz - 6; z <= cz + 6; z++) {
                if (Math.abs(z - cz) > 2 || row > 0) {
                    placeSeat(world, cx + offset, baseY, y, z, BlockFace.WEST);
                }
            }
            // West rows — stairs face EAST (toward podium)
            for (int z = cz - 6; z <= cz + 6; z++) {
                if (Math.abs(z - cz) > 2 || row > 0) {
                    placeSeat(world, cx - offset, baseY, y, z, BlockFace.EAST);
                }
            }
        }
    }

    /** Places one seat with planks underneath, so raised tiers do not hang in the air. */
    private void placeSeat(World world, int x, int baseY, int y, int z, BlockFace facing) {
        for (int supportY = baseY; supportY < y; supportY++) {
            world.getBlockAt(x, supportY, z).setType(Material.OAK_PLANKS, false);
        }
        placeStairs(world, x, y, z, Material.OAK_STAIRS, facing, Stairs.Half.BOTTOM);
    }

    // ─── Structure: Compost Processing Plant ─────────────────────────────────

    private void buildCompostPlant(World world, int sx, int sz) {
        if (structures.containsKey("compost_plant") && structures.get("compost_plant").built) return;

        int cx = sx + offset("compost-plant", "x", 90);
        int cz = sz + offset("compost-plant", "z", 10);
        int cy = findGroundY(world, cx, cz, 8, 6);
        prepareSite(world, "compost_plant", cx, cy, cz, 8, 6, 17);

        plugin.getLogger().info("[Structures] Building Compost Processing Plant at " + cx + ", " + cy + ", " + cz);

        // Main building: 17 wide × 10 tall × 13 deep (industrial)
        // Floor: smooth stone replacing the ground block, level with the outside
        fillBlocks(world, cx - 8, cy, cz - 6, cx + 8, cy, cz + 6, Material.SMOOTH_STONE);

        // Walls: stone bricks
        buildWalls(world, cx - 8, cy + 1, cz - 6, cx + 8, cy + 9, cz + 6, Material.STONE_BRICKS);

        // Ceiling: iron trapdoors (industrial grating look) — open flat, facing NORTH
        for (int x = cx - 7; x <= cx + 7; x++) {
            for (int z = cz - 5; z <= cz + 5; z++) {
                placeTrapdoor(world, x, cy + 9, z, Material.IRON_TRAPDOOR,
                    BlockFace.NORTH, Bisected.Half.TOP, false);
            }
        }

        // Clear interior
        fillBlocks(world, cx - 7, cy + 1, cz - 5, cx + 7, cy + 8, cz + 5, Material.AIR);

        // Iron bar windows (industrial)
        for (int x = cx - 6; x <= cx + 6; x += 3) {
            for (int y = cy + 3; y <= cy + 7; y++) {
                world.getBlockAt(x, y, cz - 6).setType(Material.IRON_BARS);
                world.getBlockAt(x, y, cz + 6).setType(Material.IRON_BARS);
            }
        }
        for (int z = cz - 5; z <= cz + 5; z += 3) {
            for (int y = cy + 3; y <= cy + 7; y++) {
                world.getBlockAt(cx - 8, y, z).setType(Material.IRON_BARS);
                world.getBlockAt(cx + 8, y, z).setType(Material.IRON_BARS);
            }
        }

        // Entrance doors (north wall, facing SOUTH so they open inward)
        for (int dx = -1; dx <= 1; dx++) {
            world.getBlockAt(cx + dx, cy + 1, cz - 6).setType(Material.AIR);
            world.getBlockAt(cx + dx, cy + 2, cz - 6).setType(Material.AIR);
        }

        // Compost processing rows (3 rows of composters with hoppers beneath)
        for (int row = 0; row < 3; row++) {
            int rowZ = cz - 4 + (row * 3);
            for (int x = cx - 6; x <= cx + 6; x += 2) {
                world.getBlockAt(x, cy + 1, rowZ).setType(Material.COMPOSTER);
                world.getBlockAt(x, cy + 2, rowZ).setType(Material.HOPPER);
                world.getBlockAt(x, cy + 3, rowZ).setType(Material.BARREL);
            }
        }

        // Central processing area: cauldrons and furnaces
        for (int x = cx - 2; x <= cx + 2; x++) {
            world.getBlockAt(x, cy + 1, cz).setType(Material.CAULDRON);
        }
        world.getBlockAt(cx - 4, cy + 1, cz).setType(Material.BLAST_FURNACE);
        world.getBlockAt(cx + 4, cy + 1, cz).setType(Material.BLAST_FURNACE);

        // Overhead pipe system (iron bars + chains)
        for (int x = cx - 6; x <= cx + 6; x++) {
            world.getBlockAt(x, cy + 8, cz - 3).setType(Material.IRON_BARS);
            world.getBlockAt(x, cy + 8, cz + 3).setType(Material.IRON_BARS);
        }
        for (int z = cz - 5; z <= cz + 5; z++) {
            world.getBlockAt(cx, cy + 8, z).setType(Material.CHAIN);
        }

        // Glowstone lighting
        for (int[] pos : new int[][]{{cx - 5, cz - 4}, {cx + 5, cz - 4}, {cx - 5, cz + 4}, {cx + 5, cz + 4}, {cx, cz}}) {
            world.getBlockAt(pos[0], cy + 8, pos[1]).setType(Material.GLOWSTONE);
        }

        // Chimney stacks on roof
        for (int[] chimney : new int[][]{{cx - 6, cz - 5}, {cx + 6, cz - 5}, {cx - 6, cz + 5}, {cx + 6, cz + 5}}) {
            for (int y = cy + 9; y <= cy + 14; y++) {
                world.getBlockAt(chimney[0], y, chimney[1]).setType(Material.COBBLESTONE_WALL);
            }
            world.getBlockAt(chimney[0], cy + 15, chimney[1]).setType(Material.CAMPFIRE);
        }

        // ── Entrance sign above the north doorway, on the outside of the wall ──
        world.getBlockAt(cx, cy + 3, cz - 6).setType(Material.STONE_BRICKS, false);
        placeWallSign(world, cx, cy + 3, cz - 7, BlockFace.NORTH,
            "COMPOST", "PROCESSING", "PLANT");

        StructureInfo info = new StructureInfo("compost_plant", "§aCompost Processing Plant",
            cx, cy, cz, "Industrial-scale composting facility. 17 active composters. The smell is intentional.");
        info.assignedNpcs.add("Elder Composting Sage Fern");
        info.layoutVersion = LAYOUT_VERSION;
        info.built = true;
        structures.put("compost_plant", info);

        plugin.getLogger().info("[Structures] Compost Processing Plant complete. Industrial efficiency meets sustainable living.");
    }

    // ─── Structure: Tree Farm ─────────────────────────────────────────────────

    private void buildTreeFarm(World world, int sx, int sz) {
        if (structures.containsKey("tree_farm") && structures.get("tree_farm").built) return;

        int cx = sx + offset("tree-farm", "x", -90);
        int cz = sz + offset("tree-farm", "z", 30);
        int cy = findGroundY(world, cx, cz, 10, 10);
        prepareSite(world, "tree_farm", cx, cy, cz, 10, 10, 11);

        plugin.getLogger().info("[Structures] Building Tree Farm at " + cx + ", " + cy + ", " + cz);

        // Large greenhouse: 21 wide × 8 tall × 17 deep
        // Frame: oak logs (vertical Y axis on corners)
        buildGreenhouse(world, cx, cy, cz, 10, 8, 10);

        // Interior: grass floor with water channels
        fillBlocks(world, cx - 9, cy + 1, cz - 9, cx + 9, cy + 1, cz + 9, Material.GRASS_BLOCK);

        // Water channels (4 channels for irrigation)
        for (int x = cx - 8; x <= cx + 8; x += 4) {
            fillBlocks(world, x, cy + 1, cz - 8, x, cy + 1, cz + 8, Material.WATER);
        }

        // Soil beds for saplings (between water channels)
        for (int bed = 0; bed < 3; bed++) {
            int bedX = cx - 6 + (bed * 6);
            fillBlocks(world, bedX - 1, cy + 1, cz - 8, bedX + 1, cy + 1, cz + 8, Material.DIRT);
            // Saplings planted in beds
            Material[] saplings = {Material.OAK_SAPLING, Material.BIRCH_SAPLING, Material.SPRUCE_SAPLING,
                Material.JUNGLE_SAPLING, Material.ACACIA_SAPLING, Material.CHERRY_SAPLING};
            int saplingIndex = bed * 2;
            for (int z = cz - 7; z <= cz + 7; z += 3) {
                world.getBlockAt(bedX, cy + 2, z).setType(saplings[saplingIndex % saplings.length]);
                world.getBlockAt(bedX, cy + 2, z + 1).setType(saplings[(saplingIndex + 1) % saplings.length]);
            }
        }

        // Multi-level platforms (oak slabs at y+3, y+5)
        for (int level = 0; level < 2; level++) {
            int py = cy + 3 + (level * 2);
            // Side platforms
            fillBlocks(world, cx - 9, py, cz - 4, cx - 7, py, cz + 4, Material.OAK_SLAB);
            fillBlocks(world, cx + 7, py, cz - 4, cx + 9, py, cz + 4, Material.OAK_SLAB);
            // Ladders to platforms (facing EAST on west side, WEST on east side)
            for (int y = cy + 2; y <= py; y++) {
                Block ladderW = world.getBlockAt(cx - 7, y, cz);
                ladderW.setType(Material.LADDER, false);
                if (ladderW.getBlockData() instanceof org.bukkit.block.data.type.Ladder ladder) {
                    ladder.setFacing(BlockFace.EAST);
                    ladderW.setBlockData(ladder, false);
                }
                Block ladderE = world.getBlockAt(cx + 7, y, cz);
                ladderE.setType(Material.LADDER, false);
                if (ladderE.getBlockData() instanceof org.bukkit.block.data.type.Ladder ladder) {
                    ladder.setFacing(BlockFace.WEST);
                    ladderE.setBlockData(ladder, false);
                }
            }
        }

        // Watering stations (cauldrons with water)
        for (int z = cz - 6; z <= cz + 6; z += 6) {
            world.getBlockAt(cx - 9, cy + 2, z).setType(Material.WATER_CAULDRON);
            world.getBlockAt(cx + 9, cy + 2, z).setType(Material.WATER_CAULDRON);
        }

        // Glow lighting via sea lanterns on ceiling
        for (int x = cx - 6; x <= cx + 6; x += 4) {
            for (int z = cz - 6; z <= cz + 6; z += 4) {
                world.getBlockAt(x, cy + 8, z).setType(Material.SEA_LANTERN);
            }
        }

        // Entrance (south side — cz - 10)
        for (int dx = -1; dx <= 1; dx++) {
            world.getBlockAt(cx + dx, cy + 2, cz - 10).setType(Material.AIR);
            world.getBlockAt(cx + dx, cy + 3, cz - 10).setType(Material.AIR);
        }

        // Composter stations in the corners, clear of the walkways along the end walls
        world.getBlockAt(cx - 9, cy + 2, cz - 9).setType(Material.COMPOSTER);
        world.getBlockAt(cx + 9, cy + 2, cz - 9).setType(Material.COMPOSTER);
        world.getBlockAt(cx - 9, cy + 2, cz + 9).setType(Material.COMPOSTER);
        world.getBlockAt(cx + 9, cy + 2, cz + 9).setType(Material.COMPOSTER);

        // ── Entrance sign on the outside of the glass above the doorway ────
        placeWallSign(world, cx, cy + 4, cz - 11, BlockFace.NORTH,
            "TREE FARM");

        StructureInfo info = new StructureInfo("tree_farm", "§2Tree Farm",
            cx, cy, cz, "Active reforestation greenhouse. 6 sapling varieties. 847 trees planned.");
        info.assignedNpcs.addAll(Arrays.asList("Protest Coordinator Meadow", "Recycling Evangelist Bramble"));
        info.layoutVersion = LAYOUT_VERSION;
        info.built = true;
        structures.put("tree_farm", info);

        plugin.getLogger().info("[Structures] Tree Farm built. The saplings are already filing motions to grow faster.");
    }

    private void buildGreenhouse(World world, int cx, int cy, int cz, int rx, int ry, int rz) {
        // Glass walls
        fillBlocks(world, cx - rx, cy + 1, cz - rz, cx + rx, cy + ry, cz - rz, Material.GLASS);
        fillBlocks(world, cx - rx, cy + 1, cz + rz, cx + rx, cy + ry, cz + rz, Material.GLASS);
        fillBlocks(world, cx - rx, cy + 1, cz - rz, cx - rx, cy + ry, cz + rz, Material.GLASS);
        fillBlocks(world, cx + rx, cy + 1, cz - rz, cx + rx, cy + ry, cz + rz, Material.GLASS);
        // Oak log frame corners — Y axis (vertical)
        for (int y = cy + 1; y <= cy + ry; y++) {
            placeLog(world, cx - rx, y, cz - rz, Material.OAK_LOG, Axis.Y);
            placeLog(world, cx + rx, y, cz - rz, Material.OAK_LOG, Axis.Y);
            placeLog(world, cx - rx, y, cz + rz, Material.OAK_LOG, Axis.Y);
            placeLog(world, cx + rx, y, cz + rz, Material.OAK_LOG, Axis.Y);
        }
        // Glass ceiling
        fillBlocks(world, cx - rx, cy + ry + 1, cz - rz, cx + rx, cy + ry + 1, cz + rz, Material.GLASS);
        // Base frame — X-axis logs along north/south edges, Z-axis logs along east/west edges
        for (int x = cx - rx; x <= cx + rx; x++) {
            placeLog(world, x, cy + 1, cz - rz, Material.OAK_LOG, Axis.X);
            placeLog(world, x, cy + 1, cz + rz, Material.OAK_LOG, Axis.X);
        }
        for (int z = cz - rz; z <= cz + rz; z++) {
            placeLog(world, cx - rx, cy + 1, z, Material.OAK_LOG, Axis.Z);
            placeLog(world, cx + rx, cy + 1, z, Material.OAK_LOG, Axis.Z);
        }
    }

    // ─── Structure: Recycling Centre ─────────────────────────────────────────

    private void buildRecyclingCentre(World world, int sx, int sz) {
        if (structures.containsKey("recycling_centre") && structures.get("recycling_centre").built) return;

        int cx = sx + offset("recycling-centre", "x", -10);
        int cz = sz + offset("recycling-centre", "z", -90);
        int cy = findGroundY(world, cx, cz, 8, 7);
        prepareSite(world, "recycling_centre", cx, cy, cz, 8, 7, 12);

        plugin.getLogger().info("[Structures] Building Recycling Centre at " + cx + ", " + cy + ", " + cz);

        // Sorting facility: 17 wide × 9 tall × 15 deep
        // Floor: polished blackstone (clean industrial)
        fillBlocks(world, cx - 8, cy, cz - 7, cx + 8, cy, cz + 7, Material.POLISHED_BLACKSTONE);

        // Walls: gray concrete + white concrete mix
        buildWalls(world, cx - 8, cy + 1, cz - 7, cx + 8, cy + 8, cz + 7, Material.GRAY_CONCRETE);

        // White concrete upper band
        for (int x = cx - 8; x <= cx + 8; x++) {
            world.getBlockAt(x, cy + 7, cz - 7).setType(Material.WHITE_CONCRETE);
            world.getBlockAt(x, cy + 8, cz - 7).setType(Material.WHITE_CONCRETE);
            world.getBlockAt(x, cy + 7, cz + 7).setType(Material.WHITE_CONCRETE);
            world.getBlockAt(x, cy + 8, cz + 7).setType(Material.WHITE_CONCRETE);
        }
        for (int z = cz - 7; z <= cz + 7; z++) {
            world.getBlockAt(cx - 8, cy + 7, z).setType(Material.WHITE_CONCRETE);
            world.getBlockAt(cx - 8, cy + 8, z).setType(Material.WHITE_CONCRETE);
            world.getBlockAt(cx + 8, cy + 7, z).setType(Material.WHITE_CONCRETE);
            world.getBlockAt(cx + 8, cy + 8, z).setType(Material.WHITE_CONCRETE);
        }

        // Flat white concrete roof
        fillBlocks(world, cx - 8, cy + 9, cz - 7, cx + 8, cy + 9, cz + 7, Material.WHITE_CONCRETE);

        // Clear interior
        fillBlocks(world, cx - 7, cy + 1, cz - 6, cx + 7, cy + 8, cz + 6, Material.AIR);

        // Smooth quartz interior floor
        fillBlocks(world, cx - 7, cy + 1, cz - 6, cx + 7, cy + 1, cz + 6, Material.SMOOTH_QUARTZ);

        // Window strips
        for (int x = cx - 6; x <= cx + 6; x += 4) {
            for (int y = cy + 3; y <= cy + 6; y++) {
                world.getBlockAt(x, y, cz - 7).setType(Material.CYAN_STAINED_GLASS_PANE);
                world.getBlockAt(x, y, cz + 7).setType(Material.CYAN_STAINED_GLASS_PANE);
            }
        }

        // Entrance (south — cz - 7)
        for (int dx = -1; dx <= 1; dx++) {
            world.getBlockAt(cx + dx, cy + 2, cz - 7).setType(Material.AIR);
            world.getBlockAt(cx + dx, cy + 3, cz - 7).setType(Material.AIR);
        }

        // SORTING STATIONS — 4 colour-coded zones
        // Green zone (organic)
        fillBlocks(world, cx - 6, cy + 2, cz - 5, cx - 2, cy + 2, cz - 5, Material.LIME_CONCRETE);
        for (int x = cx - 6; x <= cx - 2; x++) {
            world.getBlockAt(x, cy + 2, cz - 5).setType(Material.LIME_CONCRETE);
            world.getBlockAt(x, cy + 3, cz - 5).setType(Material.LIME_CONCRETE);
            world.getBlockAt(x, cy + 2, cz - 4).setType(Material.COMPOSTER);
        }

        // Yellow zone (glass/recyclable)
        fillBlocks(world, cx + 2, cy + 2, cz - 5, cx + 6, cy + 2, cz - 5, Material.YELLOW_CONCRETE);
        for (int x = cx + 2; x <= cx + 6; x++) {
            world.getBlockAt(x, cy + 3, cz - 5).setType(Material.YELLOW_CONCRETE);
            world.getBlockAt(x, cy + 2, cz - 4).setType(Material.BARREL);
        }

        // Blue zone (paper/cardboard)
        fillBlocks(world, cx - 6, cy + 2, cz + 4, cx - 2, cy + 2, cz + 4, Material.LIGHT_BLUE_CONCRETE);
        for (int x = cx - 6; x <= cx - 2; x++) {
            world.getBlockAt(x, cy + 3, cz + 4).setType(Material.LIGHT_BLUE_CONCRETE);
            world.getBlockAt(x, cy + 2, cz + 5).setType(Material.CHEST);
        }

        // Red zone (general waste — for chaos players)
        fillBlocks(world, cx + 2, cy + 2, cz + 4, cx + 6, cy + 2, cz + 4, Material.RED_CONCRETE);
        for (int x = cx + 2; x <= cx + 6; x++) {
            world.getBlockAt(x, cy + 3, cz + 4).setType(Material.RED_CONCRETE);
            world.getBlockAt(x, cy + 2, cz + 5).setType(Material.BARREL);
        }

        // Central conveyor belt (iron trapdoors in a line) — flat on top
        for (int z = cz - 5; z <= cz + 5; z++) {
            placeTrapdoor(world, cx,     cy + 2, z, Material.IRON_TRAPDOOR, BlockFace.NORTH, Bisected.Half.TOP, false);
            placeTrapdoor(world, cx - 1, cy + 2, z, Material.IRON_TRAPDOOR, BlockFace.NORTH, Bisected.Half.TOP, false);
            placeTrapdoor(world, cx + 1, cy + 2, z, Material.IRON_TRAPDOOR, BlockFace.NORTH, Bisected.Half.TOP, false);
        }
        // Hopper chain under conveyor
        for (int z = cz - 5; z <= cz + 5; z++) {
            world.getBlockAt(cx, cy + 1, z).setType(Material.HOPPER);
        }

        // Overhead lighting (sea lanterns)
        for (int x = cx - 5; x <= cx + 5; x += 3) {
            for (int z2 = cz - 5; z2 <= cz + 5; z2 += 3) {
                world.getBlockAt(x, cy + 8, z2).setType(Material.SEA_LANTERN);
            }
        }

        // Recycling bins around the exterior
        for (int i = -6; i <= 6; i += 3) {
            if (i != 0) { // keep the approach to the entrance clear
                world.getBlockAt(cx + i, cy + 1, cz - 8).setType(Material.BARREL);
            }
            world.getBlockAt(cx + i, cy + 1, cz + 8).setType(Material.BARREL);
        }

        // Logo on roof: emerald block pattern
        world.getBlockAt(cx, cy + 10, cz).setType(Material.EMERALD_BLOCK);
        world.getBlockAt(cx - 1, cy + 10, cz).setType(Material.EMERALD_BLOCK);
        world.getBlockAt(cx + 1, cy + 10, cz).setType(Material.EMERALD_BLOCK);
        world.getBlockAt(cx, cy + 10, cz - 1).setType(Material.EMERALD_BLOCK);
        world.getBlockAt(cx, cy + 10, cz + 1).setType(Material.EMERALD_BLOCK);

        // ── Entrance sign above the doorway, on the outside of the wall ─────
        placeWallSign(world, cx, cy + 4, cz - 8, BlockFace.NORTH,
            "RECYCLING", "CENTRE");

        StructureInfo info = new StructureInfo("recycling_centre", "§bRecycling Centre",
            cx, cy, cz, "4-zone sorting facility. Organic, recyclable, paper, and general waste. The council is very proud.");
        info.assignedNpcs.add("Recycling Evangelist Bramble");
        info.layoutVersion = LAYOUT_VERSION;
        info.built = true;
        structures.put("recycling_centre", info);

        plugin.getLogger().info("[Structures] Recycling Centre complete. 4 sorting zones operational. The bins are already overfull.");
    }

    // ─── Block Helpers ────────────────────────────────────────────────────────

    private void fillBlocks(World world, int x1, int y1, int z1, int x2, int y2, int z2, Material mat) {
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++) {
            for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++) {
                for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) {
                    world.getBlockAt(x, y, z).setType(mat, false);
                }
            }
        }
    }

    private void buildWalls(World world, int x1, int y1, int z1, int x2, int y2, int z2, Material mat) {
        for (int y = y1; y <= y2; y++) {
            for (int x = x1; x <= x2; x++) {
                world.getBlockAt(x, y, z1).setType(mat, false);
                world.getBlockAt(x, y, z2).setType(mat, false);
            }
            for (int z = z1; z <= z2; z++) {
                world.getBlockAt(x1, y, z).setType(mat, false);
                world.getBlockAt(x2, y, z).setType(mat, false);
            }
        }
    }

    private void setGlassWindows(World world, int x1, int y1, int z1, int x2, int y2, int z2, Material mat) {
        for (int x = x1; x <= x2; x++) {
            for (int y = y1; y <= y2; y++) {
                for (int z = z1; z <= z2; z++) {
                    Block b = world.getBlockAt(x, y, z);
                    if (b.getType() != Material.AIR) {
                        b.setType(mat, false);
                    }
                }
            }
        }
    }

    // ─── Persistence ─────────────────────────────────────────────────────────

    /**
     * Seeds the structures map with un-built placeholder entries for the 4 default
     * structures. Called before loadData() so that if structures.json doesn't exist
     * (fresh start or deleted file) the map is never empty, and initialiseStructures()
     * will find !info.built entries and proceed to generate them.
     *
     * Placeholder coordinates are (0, 0, 0) — they are overwritten by the real build
     * methods (which compute proper coordinates from spawn) before saving.
     */
    private void initializeDefaultStructures() {
        if (!structures.containsKey("council_chamber")) {
            structures.put("council_chamber", new StructureInfo(
                "council_chamber", "§2Council Chamber", 0, 0, 0,
                "Seat of Green Party governance. 94 agenda items pending."));
        }
        if (!structures.containsKey("compost_plant")) {
            structures.put("compost_plant", new StructureInfo(
                "compost_plant", "§aCompost Processing Plant", 0, 0, 0,
                "Industrial-scale composting facility. 17 active composters. The smell is intentional."));
        }
        if (!structures.containsKey("tree_farm")) {
            structures.put("tree_farm", new StructureInfo(
                "tree_farm", "§2Tree Farm", 0, 0, 0,
                "Active reforestation greenhouse. 6 sapling varieties. 847 trees planned."));
        }
        if (!structures.containsKey("recycling_centre")) {
            structures.put("recycling_centre", new StructureInfo(
                "recycling_centre", "§bRecycling Centre", 0, 0, 0,
                "4-zone sorting facility. Organic, recyclable, paper, and general waste. The council is very proud."));
        }
    }

    private void loadData() {
        // Seed defaults FIRST so the map is never empty on a fresh start.
        // Any persisted data loaded below will overwrite these placeholders.
        initializeDefaultStructures();

        dataFile = new File(plugin.getDataFolder(), "structures.json");
        if (!dataFile.exists()) return;

        try (Reader r = new FileReader(dataFile)) {
            Type t = new TypeToken<Map<String, StructureInfo>>() {}.getType();
            Map<String, StructureInfo> loaded = gson.fromJson(r, t);
            if (loaded != null) structures.putAll(loaded);
        } catch (IOException | RuntimeException e) {
            plugin.getLogger().warning("[Structures] Could not load structure data: " + e.getMessage());
        }
    }

    public void saveData() {
        try (Writer w = new AtomicFileWriter(dataFile)) {
            gson.toJson(structures, w);
        } catch (IOException e) {
            plugin.getLogger().warning("[Structures] Could not save structure data: " + e.getMessage());
        }
    }

    // ─── Player Info ──────────────────────────────────────────────────────────

    public void sendStructureInfo(Player player, String id) {
        StructureInfo info = getStructure(id);
        if (info == null) {
            player.sendMessage("§cUnknown structure: §7" + id);
            player.sendMessage("§7Known structures: §acouncil_chamber§7, §acompost_plant§7, §atree_farm§7, §arecycling_centre");
            return;
        }

        player.sendMessage("§2§l===== " + info.displayName + " §2§l=====");
        player.sendMessage("§7Location: " + info.locationString());
        player.sendMessage("§7Status: " + (info.built ? "§aBuilt ✓" : "§cPending construction"));
        player.sendMessage("§7Description: §f" + info.description);
        if (!info.assignedNpcs.isEmpty()) {
            player.sendMessage("§7Assigned NPCs: §a" + String.join("§7, §a", info.assignedNpcs));
        }
        player.sendMessage("§2§l" + "=".repeat(30));
    }
}
