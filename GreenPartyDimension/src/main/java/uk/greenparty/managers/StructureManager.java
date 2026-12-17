package uk.greenparty.managers;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import uk.greenparty.GreenPartyPlugin;
import uk.greenparty.routines.LocationRegistry;
import uk.greenparty.routines.RoutineManager;
import uk.greenparty.routines.pathing.PathNode;
import uk.greenparty.routines.pathing.Pathfinder;
import uk.greenparty.routines.pathing.WorldWalkGrid;
import uk.greenparty.structures.StructureBlueprint;
import uk.greenparty.structures.StructureBlueprint.Emitter;
import uk.greenparty.structures.StructureBlueprint.Spot;
import uk.greenparty.structures.StructureBlueprints;
import uk.greenparty.structures.StructureBlueprints.LegacyLayout;
import uk.greenparty.structures.WorldBlockCanvas;
import uk.greenparty.util.AtomicFileWriter;

import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * StructureManager — builds and looks after the four landmark buildings.
 *
 * <p>Each building is described by a {@link StructureBlueprint} (its blocks and the named
 * spots councillors use). This class decides where a blueprint goes, draws it into the world,
 * remembers it across restarts, registers its spots with the routine engine, lays paths from
 * the world spawn to each entrance and runs a little ambience around the buildings.</p>
 *
 * <p>Buildings sit on the ground: the ground level is measured on the terrain around the
 * footprint (ignoring trees, plants and any earlier copy of the building), and the floor
 * replaces the ground block so that walking in from outside is level.</p>
 */
public class StructureManager {

    private final GreenPartyPlugin plugin;
    private final Gson gson = new GsonBuilder().setPrettyPrinting().create();
    private final Random random = new Random();
    private File dataFile;

    /** Fallback Y if ground scan fails (should rarely be used). */
    private static final int GROUND_Y_FALLBACK = 55;

    /**
     * Version of the buildings' layout (floor levels, doorways, interior spots). Structures
     * saved with an older version keep working with the spots of their own layout, but only
     * get the new buildings, paths and ambience once they are rebuilt.
     */
    static final int LAYOUT_VERSION = 3;

    /** How far above its ground a building of a previous layout could reach. */
    private static final int LEGACY_HEIGHT = 18;

    /** A path never starts closer than this to the world spawn point. */
    private static final int PATH_SPAWN_CLEARANCE = 3;

    /** Distance along a path between two lamp posts. */
    private static final int LAMP_SPACING = 8;

    /** Players further than this from a building do not get its ambience. */
    private static final double AMBIENCE_RANGE = 48.0;

    private static final Set<Material> PATH_SURFACES =
        EnumSet.of(Material.DIRT_PATH, Material.GRAVEL, Material.COARSE_DIRT);

    private static final Map<String, Sound[]> AMBIENT_SOUNDS = Map.of(
        "council_chamber", new Sound[]{Sound.ITEM_BOOK_PAGE_TURN, Sound.BLOCK_BELL_USE},
        "compost_plant", new Sound[]{Sound.BLOCK_COMPOSTER_FILL, Sound.BLOCK_COMPOSTER_READY},
        "tree_farm", new Sound[]{Sound.ENTITY_BEE_POLLINATE, Sound.BLOCK_GRASS_STEP},
        "recycling_centre", new Sound[]{Sound.BLOCK_PISTON_EXTEND, Sound.BLOCK_IRON_TRAPDOOR_CLOSE});

    /** Set while staggered build tasks are queued, so two rebuilds cannot overlap. */
    private boolean building;

    private BukkitTask ambienceTask;

    // Structure records
    private final Map<String, StructureInfo> structures = new LinkedHashMap<>();

    /** What is saved about one building. */
    public static class StructureInfo {
        public String id;
        public String displayName;
        public int x, y, z;
        public String description;
        public boolean built;
        /** The {@link StructureManager#LAYOUT_VERSION} this structure was built with. */
        public int layoutVersion;
        /** Whether the path from the world spawn to this building has been laid. */
        public boolean pathBuilt;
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

    // ─── Ground and site ──────────────────────────────────────────────────────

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
        int y = terrainY(world, x, z);
        if (y != Integer.MIN_VALUE) {
            samples.add(y);
        }
    }

    /** Returns the Y of the topmost terrain block in a column, or {@code Integer.MIN_VALUE}. */
    private int terrainY(World world, int x, int z) {
        for (int y = world.getHighestBlockYAt(x, z); y >= world.getMinHeight(); y--) {
            if (StructurePlacement.isTerrain(world.getBlockAt(x, y, z).getType())) {
                return y;
            }
        }
        return Integer.MIN_VALUE;
    }

    /**
     * Clears the space a building is about to occupy: plants and trees standing on the site,
     * the previous copy of the building and, when that stood higher, the part of it above.
     */
    private void prepareSite(World world, StructureBlueprint blueprint, int cx, int cy, int cz) {
        int rx = blueprint.radiusX() + 1;
        int rz = blueprint.radiusZ() + 1;
        int reach = Math.max(blueprint.height() + 2, LEGACY_HEIGHT);
        int maxY = world.getMaxHeight() - 1;
        fillBlocks(world, cx - rx, cy + 1, cz - rz, cx + rx, Math.min(maxY, cy + reach), cz + rz, Material.AIR);

        StructureInfo old = structures.get(blueprint.id());
        if (old != null && old.x == cx && old.z == cz && old.y > cy) {
            plugin.getLogger().info("[Structures] Removing the old copy of " + blueprint.id() + " at Y=" + old.y
                + " (the ground is at Y=" + cy + ").");
            fillBlocks(world, cx - rx, old.y, cz - rz, cx + rx, Math.min(maxY, old.y + reach), cz + rz,
                Material.AIR);
        }
    }

    /** Reads a structure's offset from the world spawn from {@code structures.offsets}. */
    private int offset(String key, String axis, int fallback) {
        return plugin.getConfig().getInt("structures.offsets." + key + "." + axis, fallback);
    }

    private void fillBlocks(World world, int x1, int y1, int z1, int x2, int y2, int z2, Material mat) {
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++) {
            for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++) {
                for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) {
                    world.getBlockAt(x, y, z).setType(mat, false);
                }
            }
        }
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
     * Builds every structure that is not marked as built, regardless of the config switches,
     * then lays any missing path from the world spawn to a building. Used on startup (through
     * {@link #initialiseStructures}) and by {@code /structure rebuild}.
     *
     * @param world      the Verdant Utopia world
     * @param onComplete run once the structures are in place; may be {@code null}
     * @return {@code false} if a build is already in progress and nothing was queued
     */
    public boolean buildMissingStructures(World world, Runnable onComplete) {
        if (world == null) return false;
        if (building) return false;

        List<StructureBlueprint> missing = new ArrayList<>();
        for (StructureBlueprint blueprint : StructureBlueprints.all()) {
            StructureInfo info = structures.get(blueprint.id());
            if (info == null || !info.built) {
                missing.add(blueprint);
            }
        }

        if (missing.isEmpty()) {
            plugin.getLogger().info("[Structures] All " + StructureBlueprints.all().size()
                + " structures already exist — skipping generation.");
            layMissingPaths(world);
            if (onComplete != null) onComplete.run();
            return true;
        }

        plugin.getLogger().info("[Structures] Generating " + missing.size()
            + " structure(s). The planning committee approved this in record time (2 meetings).");
        building = true;

        // One building every 30 ticks, to spread the block changes over several ticks.
        long delay = 30L;
        for (int i = 0; i < missing.size(); i++) {
            StructureBlueprint blueprint = missing.get(i);
            boolean last = i == missing.size() - 1;
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                try {
                    build(world, blueprint);
                    saveData();
                } catch (RuntimeException e) {
                    plugin.getLogger().warning("[Structures] Building " + blueprint.id() + " failed: " + e);
                } finally {
                    if (last) building = false;
                }
                if (last) {
                    plugin.getLogger().info("[Structures] Construction complete. The Verdant Utopia is now truly civilised.");
                    layMissingPaths(world);
                    if (onComplete != null) onComplete.run();
                }
            }, delay);
            delay += 30L;
        }
        return true;
    }

    /** Draws one blueprint into the world, on the ground, and records it. */
    private void build(World world, StructureBlueprint blueprint) {
        Location spawn = world.getSpawnLocation();
        int cx = spawn.getBlockX() + offset(blueprint.configKey(), "x", blueprint.defaultOffsetX());
        int cz = spawn.getBlockZ() + offset(blueprint.configKey(), "z", blueprint.defaultOffsetZ());
        int cy = findGroundY(world, cx, cz, blueprint.radiusX(), blueprint.radiusZ());
        prepareSite(world, blueprint, cx, cy, cz);

        plugin.getLogger().info("[Structures] Building " + blueprint.id() + " at " + cx + ", " + cy + ", " + cz);

        WorldBlockCanvas canvas = new WorldBlockCanvas(world, cx, cy, cz);
        blueprint.build(canvas);
        canvas.finish();

        StructureInfo info = new StructureInfo(blueprint.id(), blueprint.displayName(), cx, cy, cz,
            blueprint.description());
        info.assignedNpcs.addAll(blueprint.assignedNpcs());
        info.layoutVersion = LAYOUT_VERSION;
        info.built = true;
        structures.put(blueprint.id(), info);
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

    /** Whether a structure stands in the world with the current layout. */
    private static boolean isCurrent(StructureInfo info) {
        return info != null && info.built && info.layoutVersion >= LAYOUT_VERSION;
    }

    // ─── Location Registry Integration ───────────────────────────────────────

    /**
     * Registers the spots inside and in front of each built structure with the routine
     * location registry, and checks that councillors can walk from each entrance to the
     * spots inside.
     *
     * <p>The spots come from the building's {@link StructureBlueprint}; a structure that was
     * built with a previous layout and not rebuilt yet gets the spots of that layout instead.
     * Every spot is moved onto the nearest cell a councillor can stand in. Structures that
     * float above the ground or still have an older layout are reported in the log with the
     * command that fixes them.</p>
     *
     * @param registry the shared registry
     * @param world    the Verdant Utopia world
     */
    public void registerLocations(LocationRegistry registry, World world) {
        if (registry == null || world == null) return;

        int registered = 0;
        for (StructureBlueprint blueprint : StructureBlueprints.all()) {
            StructureInfo info = structures.get(blueprint.id());
            if (info == null || !info.built) {
                plugin.getLogger().warning("[LocationRegistry] " + blueprint.id()
                    + " is not built yet — skipping its locations.");
                continue;
            }

            List<Spot> spots = blueprint.spots();
            String entrance = blueprint.entranceSpot();
            int rx = blueprint.radiusX();
            int rz = blueprint.radiusZ();
            LegacyLayout legacy = isCurrent(info) ? null : StructureBlueprints.legacyLayout(blueprint.id());
            if (legacy != null) {
                spots = legacy.spots();
                entrance = legacy.entrance();
                rx = legacy.radiusX();
                rz = legacy.radiusZ();
            }

            checkSite(world, info, rx, rz);
            List<String> interior = new ArrayList<>();
            for (Spot spot : spots) {
                Location wanted = new Location(world, info.x + spot.dx() + 0.5, info.y + spot.dy(),
                    info.z + spot.dz() + 0.5);
                registry.register(spot.name(), RoutineManager.snapToStandable(wanted));
                registered++;
                if (!spot.name().equals(entrance)) {
                    interior.add(spot.name());
                }
            }
            verifyReachable(registry, world, info, entrance, interior);
        }

        plugin.getLogger().info("[LocationRegistry] Registered " + registered + " structure locations.");
    }

    /**
     * Loads a built structure's chunks and reports problems with where or how it was built.
     */
    private void checkSite(World world, StructureInfo info, int rx, int rz) {
        // Make sure the building, the ring around it and its entrance are loaded for the
        // checks below. These chunks already exist, so this is a plain load.
        for (int chunkX = (info.x - rx - 6) >> 4; chunkX <= (info.x + rx + 6) >> 4; chunkX++) {
            for (int chunkZ = (info.z - rz - 6) >> 4; chunkZ <= (info.z + rz + 6) >> 4; chunkZ++) {
                world.getChunkAt(chunkX, chunkZ);
            }
        }

        int ground = findGroundY(world, info.x, info.z, rx, rz);
        if (info.y != ground) {
            plugin.getLogger().warning("[Structures] " + info.id + " stands at Y=" + info.y
                + " but the ground there is at Y=" + ground
                + (info.y > ground ? " — it is floating." : " — it is sunk into the ground.")
                + " Run /structure rebuild " + info.id + " to rebuild it on the ground.");
        } else if (info.layoutVersion < LAYOUT_VERSION) {
            plugin.getLogger().warning("[Structures] " + info.id + " still has the previous design. It keeps"
                + " working, but run /structure rebuild " + info.id + " (or /structure rebuild-all) to get the"
                + " new building, its extra routine spots and the path to it"
                + " (anything players stored inside will be lost).");
        }
    }

    /**
     * Checks that a councillor can walk from a structure's entrance to its other spots and
     * logs the ones that cannot be reached (they are still used: the councillor is placed
     * there directly instead of walking in).
     */
    private void verifyReachable(LocationRegistry registry, World world, StructureInfo info,
                                 String entranceName, List<String> spotNames) {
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
            if (start == null || goal == null || !Pathfinder.find(grid, start, goal, 8000).reachedGoal()) {
                unreachable.add(spotName);
            }
        }
        if (unreachable.isEmpty()) {
            plugin.getLogger().info("[Structures] " + info.id + ": all " + spotNames.size()
                + " routine spots can be reached on foot from " + entranceName + ".");
        } else {
            plugin.getLogger().warning("[Structures] " + info.id + ": councillors cannot walk from " + entranceName
                + " to " + unreachable + ". They will be placed there directly. Rebuilding the structure"
                + " (/structure rebuild " + info.id + ") usually fixes this.");
        }
    }

    // ─── Paths ────────────────────────────────────────────────────────────────

    /**
     * Lays the path from the world spawn to every building that does not have one yet, and
     * puts up the signpost at the spawn. Does nothing if {@code structures.paths} is off.
     * Buildings that still have a previous layout are skipped until they are rebuilt.
     */
    private void layMissingPaths(World world) {
        if (!plugin.getConfig().getBoolean("structures.paths", true)) return;

        boolean changed = false;
        for (StructureBlueprint blueprint : StructureBlueprints.all()) {
            StructureInfo info = structures.get(blueprint.id());
            if (!isCurrent(info) || info.pathBuilt) continue;
            try {
                layPath(world, info, blueprint);
                info.pathBuilt = true;
                changed = true;
            } catch (RuntimeException e) {
                plugin.getLogger().warning("[Structures] Could not lay the path to " + info.id + ": " + e);
            }
        }
        if (changed) {
            try {
                placeSignpost(world);
            } catch (RuntimeException e) {
                plugin.getLogger().warning("[Structures] Could not put up the spawn signpost: " + e);
            }
            saveData();
        }
    }

    /**
     * Lays a three-wide path from the world spawn to a building's entrance: one straight leg,
     * a corner and a second leg that arrives square on to the door, with a lamp post every
     * few blocks.
     */
    private void layPath(World world, StructureInfo info, StructureBlueprint blueprint) {
        Spot entrance = blueprint.spot(blueprint.entranceSpot());
        if (entrance == null) return;
        Location spawn = world.getSpawnLocation();
        int sx = spawn.getBlockX();
        int sz = spawn.getBlockZ();
        int ex = info.x + entrance.dx();
        int ez = info.z + entrance.dz();

        // The last leg runs along the axis the door faces, so the path meets it head on.
        boolean lastLegAlongZ = Math.abs(entrance.dz()) >= Math.abs(entrance.dx());
        int cornerX = lastLegAlongZ ? ex : sx;
        int cornerZ = lastLegAlongZ ? sz : ez;

        int step = 0;
        step = layLeg(world, sx, sz, cornerX, cornerZ, step);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                layColumn(world, cornerX + dx, cornerZ + dz, dx != 0 || dz != 0, sx, sz);
            }
        }
        layLeg(world, cornerX, cornerZ, ex, ez, step);
        plugin.getLogger().info("[Structures] Laid the path from the spawn to " + info.id + ".");
    }

    /** Lays one straight leg of a path and returns the running step count (for lamp spacing). */
    private int layLeg(World world, int x1, int z1, int x2, int z2, int step) {
        Location spawn = world.getSpawnLocation();
        int sx = spawn.getBlockX();
        int sz = spawn.getBlockZ();
        boolean alongX = z1 == z2;
        int length = Math.abs(alongX ? x2 - x1 : z2 - z1);
        int dirX = Integer.signum(x2 - x1);
        int dirZ = Integer.signum(z2 - z1);
        for (int i = 0; i <= length; i++, step++) {
            int x = x1 + dirX * i;
            int z = z1 + dirZ * i;
            for (int w = -1; w <= 1; w++) {
                layColumn(world, alongX ? x : x + w, alongX ? z + w : z, w != 0, sx, sz);
            }
            if (step % LAMP_SPACING == LAMP_SPACING / 2) {
                int side = (step / LAMP_SPACING) % 2 == 0 ? 2 : -2;
                placeLampPost(world, alongX ? x : x + side, alongX ? z + side : z, sx, sz);
            }
        }
        return step;
    }

    /** Whether a column lies inside the footprint of any built structure. */
    private boolean insideAnyFootprint(int x, int z) {
        for (StructureBlueprint blueprint : StructureBlueprints.all()) {
            StructureInfo info = structures.get(blueprint.id());
            if (info == null || !info.built) continue;
            int rx = blueprint.radiusX();
            int rz = blueprint.radiusZ();
            LegacyLayout legacy = isCurrent(info) ? null : StructureBlueprints.legacyLayout(blueprint.id());
            if (legacy != null) {
                rx = legacy.radiusX() + 1;
                rz = legacy.radiusZ() + 1;
            }
            if (Math.abs(x - info.x) <= rx && Math.abs(z - info.z) <= rz) {
                return true;
            }
        }
        return false;
    }

    /**
     * Returns the ground Y of a column if it is free for path work: terrain, with nothing but
     * air or loose vegetation in the {@code clearance} blocks above it. Otherwise returns
     * {@code Integer.MIN_VALUE} (a tree trunk, a building, the spawn platform, water).
     */
    private int freeGroundY(World world, int x, int z, int clearance, int sx, int sz) {
        if (Math.max(Math.abs(x - sx), Math.abs(z - sz)) < PATH_SPAWN_CLEARANCE) return Integer.MIN_VALUE;
        if (insideAnyFootprint(x, z)) return Integer.MIN_VALUE;
        int y = terrainY(world, x, z);
        if (y == Integer.MIN_VALUE || y + clearance >= world.getMaxHeight()) return Integer.MIN_VALUE;
        for (int dy = 1; dy <= clearance; dy++) {
            Material above = world.getBlockAt(x, y + dy, z).getType();
            if (!above.isAir() && !StructurePlacement.isClearableVegetation(above)) {
                return Integer.MIN_VALUE;
            }
        }
        return y;
    }

    /** Turns one column into path: clears loose vegetation and resurfaces the ground block. */
    private void layColumn(World world, int x, int z, boolean edge, int sx, int sz) {
        int y = freeGroundY(world, x, z, 3, sx, sz);
        if (y == Integer.MIN_VALUE) return;
        for (int dy = 3; dy >= 1; dy--) {
            world.getBlockAt(x, y + dy, z).setType(Material.AIR, false);
        }
        world.getBlockAt(x, y, z).setType(StructurePlacement.pathMaterial(x, z, edge), false);
    }

    /** Puts up a lamp post beside a path, if the column is free and not part of a path. */
    private void placeLampPost(World world, int x, int z, int sx, int sz) {
        int y = freeGroundY(world, x, z, 4, sx, sz);
        if (y == Integer.MIN_VALUE || PATH_SURFACES.contains(world.getBlockAt(x, y, z).getType())) return;
        WorldBlockCanvas canvas = new WorldBlockCanvas(world, x, y, z);
        canvas.set(0, 1, 0, Material.COBBLESTONE_WALL);
        canvas.set(0, 2, 0, Material.OAK_FENCE);
        canvas.set(0, 3, 0, Material.OAK_FENCE);
        canvas.set(0, 4, 0, Material.LANTERN);
        canvas.finish();
    }

    /**
     * Puts up (or refreshes) the signpost beside the world spawn. Each sign is read while
     * facing its building and gives the distance.
     */
    private void placeSignpost(World world) {
        Location spawn = world.getSpawnLocation();
        int sx = spawn.getBlockX();
        int sz = spawn.getBlockZ();
        int px = sx + 3;
        int pz = sz + 3;
        int y = terrainY(world, px, pz);
        if (y == Integer.MIN_VALUE || insideAnyFootprint(px, pz)) return;
        // Only on free ground, or on top of the signpost that is already there.
        for (int dy = 1; dy <= 3; dy++) {
            Material above = world.getBlockAt(px, y + dy, pz).getType();
            if (!above.isAir() && !StructurePlacement.isClearableVegetation(above)
                    && above != Material.STRIPPED_OAK_LOG) {
                return;
            }
        }

        WorldBlockCanvas canvas = new WorldBlockCanvas(world, px, y, pz);
        for (int dy = 1; dy <= 3; dy++) {
            canvas.set(0, dy, 0, Material.STRIPPED_OAK_LOG);
        }
        Map<BlockFace, Integer> used = new java.util.EnumMap<>(BlockFace.class);
        for (StructureBlueprint blueprint : StructureBlueprints.all()) {
            StructureInfo info = structures.get(blueprint.id());
            if (!isCurrent(info)) continue;
            int dx = info.x - sx;
            int dz = info.z - sz;
            BlockFace towards = Math.abs(dx) > Math.abs(dz)
                ? (dx > 0 ? BlockFace.EAST : BlockFace.WEST)
                : (dz > 0 ? BlockFace.SOUTH : BlockFace.NORTH);
            // The sign hangs on the side away from the building, so its reader faces the building.
            BlockFace face = towards.getOppositeFace();
            int level = used.merge(face, 1, Integer::sum);
            if (level > 2) continue;
            int distance = (int) Math.round(Math.sqrt((double) dx * dx + (double) dz * dz));
            String[] name = blueprint.displayName().replaceAll("§.", "").split(" ", 2);
            canvas.sign(face.getModX(), 4 - level, face.getModZ(), face,
                name[0], name.length > 1 ? name[1] : "", distance + " blocks", "straight ahead");
        }
        canvas.finish();
    }

    // ─── Ambience ─────────────────────────────────────────────────────────────

    /**
     * Starts the ambient effects around the buildings (specks over the composters, falling
     * blossom in the tree farm, the odd sound), shown only while a player is near. Does
     * nothing if {@code structures.ambience} is off or the effects are already running.
     */
    public void startAmbience() {
        if (ambienceTask != null || !plugin.getConfig().getBoolean("structures.ambience", true)) return;
        ambienceTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickAmbience, 100L, 40L);
    }

    /** Stops the ambient effects. Safe to call when they are not running. */
    public void stopAmbience() {
        if (ambienceTask != null) {
            ambienceTask.cancel();
            ambienceTask = null;
        }
    }

    private void tickAmbience() {
        World world = plugin.getDimensionManager().getVerdantWorld();
        if (world == null) return;
        List<Player> players = world.getPlayers();
        if (players.isEmpty()) return;

        for (StructureBlueprint blueprint : StructureBlueprints.all()) {
            StructureInfo info = structures.get(blueprint.id());
            if (!isCurrent(info) || blueprint.emitters().isEmpty()) continue;
            if (!world.isChunkLoaded(info.x >> 4, info.z >> 4)) continue;

            boolean audience = false;
            for (Player player : players) {
                Location at = player.getLocation();
                double dx = at.getX() - info.x;
                double dz = at.getZ() - info.z;
                if (dx * dx + dz * dz <= AMBIENCE_RANGE * AMBIENCE_RANGE) {
                    audience = true;
                    break;
                }
            }
            if (!audience) continue;

            for (Emitter emitter : blueprint.emitters()) {
                int x = info.x + emitter.dx();
                int z = info.z + emitter.dz();
                if (!world.isChunkLoaded(x >> 4, z >> 4)) continue; // never load a chunk for an effect
                double px = x + 0.5;
                double py = info.y + emitter.dy() + 0.5;
                double pz = z + 0.5;
                switch (emitter.kind()) {
                    case COMPOST -> world.spawnParticle(Particle.COMPOSTER, px, py, pz, 6, 0.4, 0.3, 0.4, 0.0);
                    case LEAVES -> world.spawnParticle(Particle.CHERRY_LEAVES, px, py, pz, 4, 1.5, 0.3, 1.5, 0.0);
                    case SPARKLE -> world.spawnParticle(Particle.WAX_ON, px, py, pz, 3, 0.5, 0.5, 0.5, 0.0);
                    case GROWTH -> world.spawnParticle(Particle.HAPPY_VILLAGER, px, py, pz, 2, 0.8, 0.4, 0.8, 0.0);
                }
            }

            Sound[] sounds = AMBIENT_SOUNDS.get(blueprint.id());
            if (sounds != null && random.nextInt(8) == 0) {
                Emitter source = blueprint.emitters().get(0);
                // The first sound is the everyday one; the others are occasional.
                Sound sound = random.nextInt(5) == 0 ? sounds[random.nextInt(sounds.length)] : sounds[0];
                world.playSound(new Location(world, info.x + source.dx() + 0.5, info.y + source.dy(),
                    info.z + source.dz() + 0.5), sound, 0.5f, 0.9f + random.nextFloat() * 0.2f);
            }
        }
    }

    // ─── Persistence ─────────────────────────────────────────────────────────

    /**
     * Seeds the structures map with un-built placeholder entries for every blueprint. Called
     * before the saved data is read so that on a fresh start (or after structures.json was
     * deleted) the map is never empty and the buildings get generated.
     *
     * <p>Placeholder coordinates are (0, 0, 0); the real ones are worked out from the world
     * spawn when the building is built.</p>
     */
    private void initializeDefaultStructures() {
        for (StructureBlueprint blueprint : StructureBlueprints.all()) {
            structures.putIfAbsent(blueprint.id(), new StructureInfo(blueprint.id(), blueprint.displayName(),
                0, 0, 0, blueprint.description()));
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
        if (info.built && info.layoutVersion < LAYOUT_VERSION) {
            player.sendMessage("§7Design: §eprevious version §8(/structure rebuild " + info.id + " for the new one)");
        }
        player.sendMessage("§7Description: §f" + info.description);
        if (!info.assignedNpcs.isEmpty()) {
            player.sendMessage("§7Assigned NPCs: §a" + String.join("§7, §a", info.assignedNpcs));
        }
        player.sendMessage("§2§l" + "=".repeat(30));
    }
}
