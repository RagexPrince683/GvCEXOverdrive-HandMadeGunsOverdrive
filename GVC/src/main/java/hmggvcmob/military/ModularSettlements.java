package hmggvcmob.military;

import cpw.mods.fml.common.FMLLog;
import hmggvcmob.block.GVCBlockFlag;
import hmggvcmob.tile.TileEntityFlag;
import hmggvcmob.world.WorldSavedData_Flag;
import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.World;
import net.minecraft.world.WorldSavedData;
import net.minecraft.world.chunk.Chunk;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

import static hmggvcmob.military.ModularBuildings.Family;
import static hmggvcmob.military.ModularBuildings.Placement;
import static hmggvcmob.military.ModularSiteLayout.*;

/** Settlement plans and construction progress, separate from the authoritative conquest registry. */
public final class ModularSettlements extends WorldSavedData {
    private static final String NAME = "gvco_modular_settlements";
    static final int MAX_REACH = 2;
    private static final int WAITING = 0, PLANNED = 1, BUILT = 2, REJECTED = 3;
    // Ordered outward from the core. Every later district has an earlier cardinal neighbor.
    private static final int[][] DISTRICTS = {{0,0},{0,1},{1,0},{0,-1},{-1,0},{1,1},{1,-1},{-1,-1},{-1,1},
            {0,2},{2,0},{0,-2},{-2,0},{1,2},{2,1},{2,-1},{1,-2},{-1,-2},{-2,-1},{-2,1},{-1,2},
            {2,2},{2,-2},{-2,-2},{-2,2}};
    private static final int[][] STREET_DISTRICTS = {
            {0,0},{1,0},{-1,0},{0,1},{0,-1},{1,1},{-1,1},{-1,-1},{1,-1},{2,0},{-2,0},
            {0,2},{0,-2},{2,1},{-2,1},{1,2},{-1,2},{1,-2},{-1,-2},{2,-1},{-2,-1},
            {2,2},{-2,2},{2,-2},{-2,-2}
    };
    private static final int[][] COAST_DISTRICTS = {
            {0,0},{0,1},{1,0},{-1,0},{1,1},{0,2},{-1,1},{-1,2},{0,-1},{1,-1},{-1,-1},
            {2,0},{2,1},{2,2},{-2,0},{-2,1},{-2,2},{0,-2},{1,2},{1,-2},{-1,-2},{2,-1},
            {-2,-1},{2,-2},{-2,-2}
    };
    private static final int[][] AIRFIELD_DISTRICTS = {{0,0},{0,1},{0,-1},{-1,0},{-1,1},{-1,-1},{0,2},{0,-2},
            {-1,2},{-1,-2},{-2,0},{1,0},{1,1},{1,-1},{1,2},{1,-2}};
    private final Map<Long, Site> sites = new LinkedHashMap<>();
    private final Map<Long, Site> byChunk = new HashMap<>();
    private final Map<UUID, Site> bySettlement = new HashMap<>();
    private final Set<Site> scheduled = new LinkedHashSet<>();
    private final Map<Long, int[]> undecorated = new LinkedHashMap<Long, int[]>(128, .75F, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<Long, int[]> oldest) { return size() > 512; }
    };

    public ModularSettlements(String name) { super(name); }

    static ModularSettlements get(World world) {
        ModularSettlements plans = (ModularSettlements) world.perWorldStorage.loadData(ModularSettlements.class, NAME);
        if (plans == null) {
            plans = new ModularSettlements(NAME);
            world.perWorldStorage.setData(NAME, plans);
        }
        return plans;
    }

    static void chunkLoaded(World world, Chunk chunk) {
        if (world.perWorldStorage == null || !chunk.isTerrainPopulated) return;
        ModularSettlements plans = get(world);
        Site site = plans.byChunk.get(key(chunk.xPosition, chunk.zPosition));
        if (site != null && site.needsWork()) plans.scheduled.add(site);
    }

    static void beforePopulation(World world, int cx, int cz) {
        if (world.perWorldStorage == null || !MilitaryConfig.regionalSites || !MilitaryRegions.enabled(world)
                || MilitarySites.isShowcase(world)) return;
        ModularSettlements plans = get(world);
        // Population can decorate the south and east neighbors. Capture their surfaces before its first write.
        for (int x = cx; x <= cx + 1; x++) for (int z = cz; z <= cz + 1; z++) {
            long id = key(x, z);
            if (plans.undecorated.containsKey(id)) continue;
            Chunk chunk = MilitarySites.residentChunk(world, x, z);
            if (chunk != null && (!chunk.isTerrainPopulated || x == cx && z == cz)) {
                plans.undecorated.put(id, ModularSiteLayout.sample(world, chunk, 0));
            }
        }
    }

    static void tick(World world) {
        if (world.perWorldStorage == null) return;
        ModularSettlements plans = get(world);
        for (int budget = 0; budget < 2 && !plans.scheduled.isEmpty(); budget++) {
            Site next = plans.scheduled.iterator().next();
            plans.scheduled.remove(next);
            if (plans.advance(world, next, null, 2)) plans.scheduled.add(next);
        }
    }

    boolean surveyExisting(World world, Chunk chunk) {
        Site site = byChunk.get(key(chunk.xPosition, chunk.zPosition));
        if (site == null) return false;
        survey(world, site, chunk);
        return true;
    }

    boolean start(World world, Chunk chunk, int x, int z, int rotation, MilitarySites.Definition definition, String faction) {
        int cx = x >> 4, cz = z >> 4;
        long id = key(cx, cz);
        Site site = sites.get(id);
        if (site == null) {
            Random random = MilitarySites.random(world, x, z, 0x21A308D2D45B3CFAL);
            String climate = MilitarySites.biome(world, x, z);
            int coastDirection = shoreDirection(world, x, z, "ocean");
            int inlandDirection = shoreDirection(world, x, z, "inland");
            SettlementArchetype archetype = SettlementArchetype.select(definition, climate,
                    coastDirection >= 0, coastDirection >= 0 || inlandDirection >= 0, random);
            if (archetype == SettlementArchetype.NAVAL_BASE || archetype == SettlementArchetype.COASTAL_CITY
                    || archetype == SettlementArchetype.FISHING_VILLAGE) {
                int shore = coastDirection >= 0 ? coastDirection : inlandDirection;
                if (shore >= 0) rotation = (shore + 2) & 3;
            }
            site = new Site(cx, cz, rotation, definition, faction, climate, archetype, random);
            if (site.plot(chunk.xPosition, chunk.zPosition) == null) return false;
            for (Plot plot : site.plots) if (byChunk.containsKey(key(plot.cx, plot.cz))) return false;
            indexSite(site);
            markDirty();
        }
        if (site.plot(chunk.xPosition, chunk.zPosition) == null) return false;
        survey(world, site, chunk);
        return true;
    }

    private static int shoreDirection(World world, int x, int z, String kind) {
        for (int dir = 0; dir < 4; dir++) {
            int ax = DX[dir], az = DZ[dir];
            int hits = 0;
            for (int range : new int[]{12, 24, 38, 52}) for (int offset : new int[]{-8, 0, 8}) {
                int sx = x + ax * range + az * offset, sz = z + az * range + ax * offset;
                if ("ocean".equals(kind) ? kind.equals(MilitarySites.biome(world, sx, sz))
                        : "river".equals(MilitarySites.biome(world, sx, sz))) hits++;
            }
            if (hits >= ("ocean".equals(kind) ? 5 : 4)) return dir;
        }
        return -1;
    }

    private void survey(World world, Site site, Chunk chunk) {
        Plot plot = site.plot(chunk.xPosition, chunk.zPosition);
        if (plot.status == WAITING && plot.survey.length == 0) {
            int[] raw = undecorated.remove(key(plot.cx, plot.cz));
            plot.survey = raw == null ? ModularSiteLayout.sample(world, chunk, site.rotation) : rotateSurvey(raw, site.rotation);
            markDirty();
        }
        if (advance(world, site, chunk, 1)) scheduled.add(site);
    }

    /** Resolve only plots whose terrain has been supplied by Forge. Construct only in resident chunks. */
    private boolean advance(World world, Site site, Chunk current, int budget) {
        MilitarySites.Definition definition = MilitarySites.definition(site.type);
        if (definition == null || !site.needsWork()) return false;
        site.approachesChanged = false;
        for (int i = 0; i < site.plots.size(); i++) {
            Plot plot = site.plots.get(i);
            if (plot.status >= BUILT) continue;
            Plot parent = i == 0 ? null : site.plots.get(plot.parent);
            if (parent != null && parent.status == REJECTED) {
                reject(site, plot, "No buildable access from the preceding district");
                continue;
            }
            if (plot.status != WAITING) continue;
            if (plot.requested.runway() && site.runwayGrade == 0 && !site.surveyRunway()) continue;
            if (parent != null && parent.status == WAITING) continue;
            if (parent != null && (parent.status == REJECTED || parent.lengths[plot.direction] != edge(plot.direction))) {
                reject(site, plot, "No buildable access from the preceding district");
            } else if (plot.survey.length != 0) {
                plan(world, site, plot, parent, definition, true);
            }
        }
        int built = 0;
        boolean more = false;
        if (current != null) {
            Plot plot = site.plot(current.xPosition, current.zPosition);
            if (canConstruct(site, plot)) { build(world, site, plot, current, definition); built++; }
        }
        for (Plot plot : site.plots) {
            if (!canConstruct(site, plot)) continue;
            Chunk chunk = MilitarySites.residentChunk(world, plot.cx, plot.cz);
            if (chunk == null || !chunk.isTerrainPopulated) continue;
            if (built >= budget) { more = true; break; }
            build(world, site, plot, chunk, definition);
            built++;
        }
        for (Plot plot : site.plots) if (plot.status < BUILT && plot.parent >= 0 && site.plots.get(plot.parent).status == REJECTED) {
            reject(site, plot, "No buildable access from the preceding district");
        }
        finalizeSite(world, site, definition, current == null);
        Plot root = site.plots.get(0);
        return more || site.approachesChanged || current != null && root.status == BUILT && !site.preview && !site.staffed
                && MilitarySites.loadedChunk(world, root.cx, root.cz) != null;
    }

    private static boolean canConstruct(Site site, Plot plot) {
        return plot.status == PLANNED && (plot.parent < 0 || site.plots.get(plot.parent).status == BUILT);
    }

    private void plan(World world, Site site, Plot plot, Plot parent, MilitarySites.Definition definition, boolean allowRunway) {
        boolean root = parent == null;
        int worldX = plot.cx * 16 + 8, worldZ = plot.cz * 16 + 8;
        if (!MilitarySites.proceduralAt(world, worldX, worldZ)) { reject(site, plot, "Excluded by an authored region"); return; }
        if (world.villageCollectionObj != null && world.villageCollectionObj.findNearestVillage(worldX,
                surface(plot.survey[index(8, 8)]), worldZ, 10) != null) {
            reject(site, plot, "Vanilla village"); return;
        }
        for (Occupation other : WorldSavedData_Flag.get(world).near(worldX, worldZ, 65)) {
            if (other.id.equals(site.settlement)) continue;
            if (other.bounds().stream().anyMatch(b -> b.minX <= worldX + 7 && b.maxX >= worldX - 8
                    && b.minZ <= worldZ + 7 && b.maxZ >= worldZ - 8)) {
                reject(site, plot, "Existing settlement footprint"); return;
            }
        }
        int parentDirection = parent == null ? -1 : opposite(plot.direction);
        int[] fixed = {-1, -1, -1, -1};
        if (parent != null) fixed[parentDirection] = parent.routes[16 * plot.direction + edge(plot.direction)];
        int branches = 0;
        for (Plot child : site.plots) if (child.parent >= 0 && site.plots.get(child.parent) == plot) branches |= 1 << child.direction;
        List<Family> options = new ArrayList<>();
        if (!plot.requested.runway() || allowRunway && site.runwayGrade > 0) options.add(plot.requested);
        options.addAll(SettlementArchetype.substitutes(plot.requested, definition.category(), root));
        for (Family family : options) {
            if (family != plot.requested && site.disabled.contains(family.id())) continue;
            for (int turn = 0; turn < 2; turn++) {
                boolean west = ((plot.variant + turn) & 1) != 0;
                if (family.runway()) west = false;
                int floor = family.runway() ? site.runwayGrade : grade(plot.survey, family, west, site.adaptation, world.getActualHeight());
                if (floor < 0) continue;
                Placement building = placement(plot.cx, plot.cz, site.rotation, floor, family, plot.variant, west, site.revisedArchitecture);
                int required = root ? 0 : 1 << parentDirection;
                for (int mask : new int[]{15, 7, 11, 13, 14, 3, 5, 6, 9, 10, 12, 1, 2, 4, 8, 0}) {
                    if ((mask & ~(branches | required)) != 0 || (mask & required) != required) continue;
                    int[] lengths = new int[4];
                    int frontLane = west ? 2 : 1;
                    lengths[frontLane] = family.runway() ? 1 : 5 + (10 - family.width) / 2
                            + (west ? family.width - 1 - family.width / 2 : family.width / 2) - HUB;
                    for (int dir = 0; dir < 4; dir++) if ((mask & (1 << dir)) != 0) lengths[dir] = edge(dir);
                    int[] routes = routes(plot.survey, building, west, fixed, lengths, site.adaptation, site.roads);
                    if (routes == null || root && !objectiveSpace(plot.survey, routes[0], site.adaptation)) continue;
                    plot.family = family;
                    plot.west = west;
                    plot.floor = floor;
                    plot.lengths = lengths;
                    plot.routes = routes;
                    plot.status = PLANNED;
                    markDirty();
                    return;
                }
            }
        }
        reject(site, plot, "No safe foundation and connected entrance");
    }

    private static boolean objectiveSpace(int[] survey, int y, int adaptation) {
        for (int z = 1; z <= HUB; z++) for (int x = 1; x <= HUB; x++) {
            int cell = survey[index(x, z)];
            if (cell == 0 || (cell & 0xff00) != 0 || Math.abs(surface(cell) - y) > adaptation) return false;
        }
        return true;
    }

    private void reject(Site site, Plot plot, String reason) {
        plot.status = REJECTED;
        plot.reason = reason;
        plot.survey = new int[0];
        markDirty();
        if (MilitaryConfig.diagnostics && plot.parent < 0) FMLLog.info("[GVCO generation] %s at %d %d declined: %s",
                site.type, plot.cx * 16 + 8, plot.cz * 16 + 8, reason);
    }

    private void build(World world, Site site, Plot plot, Chunk chunk, MilitarySites.Definition definition) {
        Placement building = plot.building(site.rotation, site.revisedArchitecture);
        int[] terrain = ModularSiteLayout.sample(world, chunk, site.rotation);
        boolean root = plot.parent < 0;
        if (!compatible(terrain, building, plot.cx, plot.cz, site.rotation, plot.routes, plot.lengths,
                site.adaptation, site.roads, root)) {
            // Decoration can expose rock or add a pool after the initial survey. Refit that plot before committing it.
            plot.survey = terrain;
            Plot parent = root ? null : site.plots.get(plot.parent);
            plan(world, site, plot, parent, definition, false);
            if (plot.status != PLANNED) return;
            building = plot.building(site.rotation, site.revisedArchitecture);
            if (!compatible(terrain, building, plot.cx, plot.cz, site.rotation, plot.routes, plot.lengths,
                    site.adaptation, site.roads, root)) {
                reject(site, plot, "Terrain changed after survey");
                return;
            }
            invalidateApproaches(site, plot);
        }
        // Foundations use the live rock or soil level even when ordinary decoration changed the surface slightly.
        ModularSiteLayout.prepare(world, chunk, site.rotation, terrain, building, site.style);
        if (site.stock == null) site.stock = new MilitaryLoot.SiteStock(definition, site.faction);
        ModularBuildings.build(world, building, site.style, site.stock, root, site.revisedArchitecture ? site.faction : null);
        Block paving = site.paving(definition.category());
        ModularSiteLayout.road(world, chunk, site.rotation, terrain, plot.routes, plot.lengths, building,
                site.roads, paving, site.military(definition.category()), site.walls, root, site.revisedArchitecture);
        plot.status = BUILT;
        plot.survey = new int[0];
        site.changed = true;
        chunk.setChunkModified();
        markDirty();
    }

    private static void invalidateApproaches(Site site, Plot plot) {
        boolean[] affected = new boolean[site.plots.size()];
        affected[site.plots.indexOf(plot)] = true;
        for (int i = 1; i < affected.length; i++) {
            Plot child = site.plots.get(i);
            if (!affected[child.parent]) continue;
            if (child.status == PLANNED) {
                child.status = WAITING;
                child.routes = new int[0];
                child.lengths = new int[0];
                site.approachesChanged = true;
            }
            affected[i] = true;
        }
    }

    private void finalizeSite(World world, Site site, MilitarySites.Definition definition, boolean staffNow) {
        Plot root = site.plots.get(0);
        if (root.status != BUILT || site.preview) return;
        int[] anchor = point(root.cx, root.cz, site.rotation, 1, root.routes[0] + 1, 1);
        WorldSavedData_Flag records = WorldSavedData_Flag.get(world);
        UUID id = WorldSavedData_Flag.anchorId(world, anchor[0], anchor[1], anchor[2]);
        Occupation post = records.byId(id);
        if (post == null) {
            if (MilitarySites.residentChunk(world, root.cx, root.cz) == null) return;
            post = Occupation.generated(id, anchor[0], anchor[1], anchor[2], site.faction, definition,
                    world.getTotalWorldTime(), Math.max(definition.radius, site.radius()));
            post.modular(site.archetype.id(), Math.min(definition.garrison, site.personnel),
                    Math.min(definition.patrol, site.personnel), site.faction);
            MilitarySites.configureRegion(world, post);
            site.applyFacilities(post);
            post.setGeography("modular", site.footprints());
            post.entrance = point(root.cx, root.cz, site.rotation, HUB, root.routes[0] + 1, HUB);
            post.approach = site.rotation;
            if (!records.register(post)) return;
            world.setBlock(anchor[0], anchor[1], anchor[2], post.campObj.campsBlock,
                    post.hasBeaconService() ? 0 : GVCBlockFlag.SITE_MARKER, 2);
            TileEntity tile = world.getTileEntity(anchor[0], anchor[1], anchor[2]);
            if (tile instanceof TileEntityFlag) ((TileEntityFlag) tile).designate(post);
            FactionStandard.place(world, post, site.rotation, point(root.cx, root.cz, site.rotation, 2, anchor[1], 1),
                    point(root.cx, root.cz, site.rotation, 1, anchor[1], 2));
            if (post.classification() == Occupation.Classification.SETTLEMENT) {
                FactionStandard.placeBanner(world, post, site.rotation, point(root.cx, root.cz, site.rotation, -2, anchor[1], 1),
                        point(root.cx, root.cz, site.rotation, -1, anchor[1], 2));
            }
            if (MilitaryConfig.diagnostics) FMLLog.info("[GVCO generation] Registered modular %s / %s at %d %d %d (%s)",
                    site.type, site.archetype.id(), anchor[0], anchor[1], anchor[2], post.id);
        } else if (site.changed) {
            site.applyFacilities(post);
            records.updateGeography(post, "modular", site.footprints());
        }
        if (!id.equals(site.settlement)) {
            site.settlement = id;
            bySettlement.put(id, site);
            markDirty();
        }
        site.changed = false;
        if (!staffNow || MilitarySites.loadedChunk(world, root.cx, root.cz) == null) return;
        if (!site.staffed) {
            MilitaryOccupation.populate(world, post);
            site.staffed = true;
            markDirty();
            records.markDirty();
        }
        int slots = 0;
        for (Plot plot : site.plots) {
            if (plot.status != BUILT || !plot.family.parking()) continue;
            if (++slots > site.vehicles || plot.vehiclePlaced || MilitarySites.loadedChunk(world, plot.cx, plot.cz) == null
                    || post.attacked) continue;
            MilitaryVehicles.placeModular(world, post, plot.building(site.rotation, site.revisedArchitecture));
            plot.vehiclePlaced = true;
            markDirty();
        }
    }

    static boolean matches(World world, Occupation post, String filter) {
        if (world.perWorldStorage == null || !"modular".equals(post.registrationSource())) return false;
        Site site = get(world).bySettlement.get(post.id);
        return site != null && (site.archetype.id().equals(filter)
                || site.plots.stream().anyMatch(plot -> plot.status == BUILT && plot.family.id().equals(filter)));
    }

    static Set<String> vehicleCapabilities(World world, Occupation post) {
        Set<String> result = new LinkedHashSet<>();
        Site site = get(world).bySettlement.get(post.id);
        if (site != null) for (Plot plot : site.plots) if (plot.status == BUILT) {
            if (plot.family.parking()) result.add("ground");
            switch (plot.family) {
                case HELIPAD: result.add("helicopter"); break;
                case RUNWAY: case DIRT_STRIP: if (site.completeRunway()) result.add("aircraft"); break;
                case NAVAL_DOCK: result.add("naval"); break;
                default: break;
            }
        }
        return result;
    }

    static void chart(World world, List<Occupation> visible, NBTTagList roads) {
        ModularSettlements plans = get(world);
        for (Occupation post : visible) {
            Site site = plans.bySettlement.get(post.id);
            if (site == null || !site.roads) continue;
            for (Plot plot : site.plots) if (plot.status == BUILT) for (int dir = 0; dir < 4; dir++) {
                if (roads.tagCount() >= 96) return;
                int length = plot.lengths[dir];
                if (length == 0) continue;
                int join = length == edge(dir) && site.connected(plot, dir) ? 1 : 0;
                int[] a = point(plot.cx, plot.cz, site.rotation, HUB, 0, HUB);
                int[] b = point(plot.cx, plot.cz, site.rotation, HUB + (length + join) * DX[dir], 0, HUB + (length + join) * DZ[dir]);
                NBTTagCompound row = new NBTTagCompound();
                row.setIntArray("Ends", new int[]{a[0], a[2], b[0], b[2]});
                roads.appendTag(row);
            }
        }
    }

    static List<String> describe(World world, int x, int z) {
        ModularSettlements plans = get(world);
        Site site = plans.byChunk.get(key(x >> 4, z >> 4));
        List<String> lines = new ArrayList<>();
        if (site == null) { lines.add("No modular settlement plan at that chunk."); return lines; }
        int built = 0, rejected = 0;
        for (Plot plot : site.plots) { if (plot.status == BUILT) built++; else if (plot.status == REJECTED) rejected++; }
        lines.add(site.type + " | " + site.archetype.id() + " | " + site.climate + " | " + site.faction
                + " | " + built + " built / " + rejected + " omitted / " + site.plots.size() + " planned");
        for (Plot plot : site.plots) lines.add((plot.cx * 16 + 8) + ", " + (plot.cz * 16 + 8) + " "
                + plot.family.id() + " | " + (plot.status == BUILT ? "built at Y " + plot.floor : plot.status == PLANNED
                ? "ready" : plot.status == REJECTED ? plot.reason : plot.survey.length == 0 ? "awaiting generation" : "awaiting access survey"));
        return lines;
    }

    static List<String> preview(World world, String type, SettlementArchetype archetype, int x, int z) {
        ModularSettlements plans = get(world);
        MilitarySites.Definition definition = MilitarySites.definition(type);
        if (definition == null) return java.util.Collections.singletonList("Unknown settlement definition " + type);
        int cx = x >> 4, cz = z >> 4;
        Site site = plans.byChunk.get(key(cx, cz));
        if (site == null) {
            site = new Site(cx, cz, 0, definition, definition.faction, MilitarySites.biome(world, x, z), archetype,
                    MilitarySites.random(world, x, z, 0x21A308D2D45B3CFAL));
            for (Plot plot : site.plots) if (plans.byChunk.containsKey(key(plot.cx, plot.cz))) {
                return java.util.Collections.singletonList("Preview overlaps a reserved plan.");
            }
            site.preview = true;
            plans.indexSite(site);
        }
        if (!site.preview || !type.equals(site.type) || site.archetype != archetype) {
            return java.util.Collections.singletonList("This chunk is reserved for another plan.");
        }
        for (Plot plot : site.plots) if (plot.status == WAITING && plot.survey.length == 0) {
            Chunk chunk = MilitarySites.loadedChunk(world, plot.cx, plot.cz);
            if (chunk != null && chunk.isTerrainPopulated) plot.survey = ModularSiteLayout.sample(world, chunk, site.rotation);
        }
        plans.markDirty();
        plans.scheduled.add(site);
        return java.util.Collections.singletonList("Preview scheduled in loaded chunks. Use /militaryadmin structure plan to inspect progress.");
    }

    private void indexSite(Site site) {
        sites.put(key(site.cx, site.cz), site);
        for (Plot plot : site.plots) byChunk.put(key(plot.cx, plot.cz), site);
        if (site.settlement != null) bySettlement.put(site.settlement, site);
    }

    @Override public void readFromNBT(NBTTagCompound tag) {
        NBTTagList rows = tag.getTagList("Plans", 10);
        for (int i = 0; i < rows.tagCount(); i++) {
            try { indexSite(new Site(rows.getCompoundTagAt(i))); }
            catch (IllegalArgumentException malformed) { FMLLog.warning("[GVCO generation] Invalid settlement plan at entry %d: %s", i, malformed.getMessage()); }
        }
    }

    @Override public void writeToNBT(NBTTagCompound tag) {
        NBTTagList rows = new NBTTagList();
        for (Site site : sites.values()) rows.appendTag(site.save());
        tag.setTag("Plans", rows);
    }

    private static long key(int x, int z) { return ChunkCoordIntPair.chunkXZ2Int(x, z); }

    private static final class Site {
        final int cx, cz, rotation, adaptation, personnel, vehicles;
        final String type, faction, climate;
        final SettlementArchetype archetype;
        final ModularBuildings.Style style;
        final boolean roads, walls, revisedArchitecture;
        final Set<String> disabled;
        final List<Plot> plots = new ArrayList<>();
        UUID settlement;
        boolean staffed, changed, preview, approachesChanged;
        int runwayGrade;
        MilitaryLoot.SiteStock stock;

        Site(int cx, int cz, int rotation, MilitarySites.Definition definition, String faction, String climate,
             SettlementArchetype archetype, Random random) {
            this.cx = cx; this.cz = cz; this.rotation = rotation; this.type = definition.id; this.faction = faction;
            this.climate = climate; this.archetype = archetype;
            revisedArchitecture = true;
            style = ModularBuildings.Style.design(faction, climate);
            roads = MilitaryConfig.modularRoads; walls = MilitaryConfig.modularDefenses;
            adaptation = MilitaryConfig.modularGrade; personnel = MilitaryConfig.modularPersonnel; vehicles = MilitaryConfig.modularVehicles;
            disabled = new LinkedHashSet<>(MilitaryConfig.modularDisabledFamilies);
            int count = plotLimit(definition, random);
            List<Family> modules = archetype.buildings(count, MilitaryConfig.modularVariation, random);
            int[][] districts;
            switch (archetype) {
                case COMMERCIAL_CITY: case INDUSTRIAL_CITY: case GARRISON_CITY: case MARKET_TOWN:
                    districts = STREET_DISTRICTS; break;
                case COASTAL_CITY: case FISHING_VILLAGE: case NAVAL_BASE:
                    districts = COAST_DISTRICTS; break;
                default: districts = DISTRICTS; break;
            }
            if (archetype == SettlementArchetype.AIRFIELD && count >= 6) {
                districts = AIRFIELD_DISTRICTS;
                Family strip = climate.equals("plains") && random.nextBoolean() ? Family.RUNWAY : Family.DIRT_STRIP;
                if (!disabled.contains(strip.id())) {
                    // Reserve an elongated strip independently of its support facilities. Survey every segment before grading any.
                    while (modules.size() < 11) modules.add(Family.TRAINING_YARD);
                    for (int i = 0; i < 5; i++) modules.add(strip);
                }
            }
            for (int i = 0; i < modules.size(); i++) {
                int dx = districts[i][0], dz = districts[i][1];
                int x = cx + MilitarySiteLayout.rotateX(dx, dz, rotation), z = cz + MilitarySiteLayout.rotateZ(dx, dz, rotation);
                int parent = -1, direction = -1;
                for (int p = 0; p < i && parent < 0; p++) for (int d = 0; d < 4; d++) {
                    if (modules.get(i).runway() && i > 11 && p < 11) continue;
                    if (districts[p][0] + DX[d] == dx && districts[p][1] + DZ[d] == dz) { parent = p; direction = d; break; }
                }
                plots.add(new Plot(x, z, parent, direction, modules.get(i), MilitaryConfig.modularVariation ? random.nextInt(12) : 0));
            }
        }

        boolean surveyRunway() {
            int low = 1, high = 245;
            for (Plot plot : plots) if (plot.requested.runway()) {
                if (plot.survey.length == 0) return false;
                int[] range = runwayRange(plot.survey, plot.requested, revisedArchitecture);
                low = Math.max(low, range[0]);
                high = Math.min(high, range[1]);
            }
            runwayGrade = low <= high ? (low + high) / 2 : -1;
            return true;
        }

        boolean completeRunway() {
            int pieces = 0;
            for (Plot plot : plots) if (plot.requested.runway()) {
                if (plot.status != BUILT || !plot.family.runway()) return false;
                pieces++;
            }
            return pieces >= 5;
        }

        private static int plotLimit(MilitarySites.Definition def, Random random) {
            int base;
            switch (def.category()) {
                case CITY: base = MilitaryConfig.modularCityMin + random.nextInt(1 + MilitaryConfig.modularCityMax - MilitaryConfig.modularCityMin); break;
                case TOWN: base = def.width > 32 ? 10 : 6; break;
                case SMALL_FORTIFIED_POSITION: base = def.width < 15 ? 1 : 4; break;
                default: base = def.width < 22 ? 6 : 14; break;
            }
            return Math.max(1, base * MilitaryConfig.modularDensity / 100);
        }

        Plot plot(int x, int z) {
            for (Plot plot : plots) if (plot.cx == x && plot.cz == z) return plot;
            return null;
        }

        int radius() {
            int extent = 1;
            for (Plot plot : plots) extent = Math.max(extent, Math.max(Math.abs(plot.cx - cx), Math.abs(plot.cz - cz)));
            return extent * 16 + 16;
        }

        boolean connected(Plot plot, int dir) {
            int x = plot.cx + MilitarySiteLayout.rotateX(DX[dir], DZ[dir], rotation);
            int z = plot.cz + MilitarySiteLayout.rotateZ(DX[dir], DZ[dir], rotation);
            Plot neighbor = plot(x, z);
            return neighbor != null && neighbor.status == BUILT && neighbor.lengths[opposite(dir)] == edge(opposite(dir));
        }

        boolean needsWork() {
            if (plots.get(0).status == REJECTED) return false;
            if (!preview && (!staffed || settlement == null)) return true;
            int parking = 0;
            for (Plot plot : plots) {
                if (plot.status < BUILT) return true;
                if (plot.status == BUILT && plot.family.parking() && ++parking <= vehicles && !plot.vehiclePlaced) return true;
            }
            return false;
        }

        boolean military(SettlementCategory category) { return category != SettlementCategory.TOWN && category != SettlementCategory.CITY; }

        Block paving(SettlementCategory category) {
            if (!roads) return Blocks.gravel;
            if (archetype == SettlementArchetype.FARM_TOWN) return Blocks.dirt;
            if (revisedArchitecture && (category == SettlementCategory.CITY || archetype == SettlementArchetype.MARKET_TOWN
                    || archetype == SettlementArchetype.AIRFIELD || archetype == SettlementArchetype.ARMORED_BASE
                    || archetype == SettlementArchetype.LOGISTICS_DEPOT)) return ArchitectureMaterials.ASPHALT;
            if (category == SettlementCategory.CITY) return Blocks.stonebrick;
            if (archetype == SettlementArchetype.FISHING_VILLAGE) return Blocks.planks;
            if (archetype == SettlementArchetype.AIRFIELD || archetype == SettlementArchetype.ARMORED_BASE
                    || archetype == SettlementArchetype.PERMANENT_BASE || archetype == SettlementArchetype.LOGISTICS_DEPOT) return MilitaryMaterials.TREADWAY;
            return Blocks.gravel;
        }

        List<SettlementFootprint> footprints() {
            List<SettlementFootprint> footprints = new ArrayList<>();
            for (Plot plot : plots) if (plot.status == BUILT) {
                footprints.add(plot.building(rotation, revisedArchitecture).bounds(adaptation));
                footprints.addAll(roadBounds(plot.cx, plot.cz, rotation, plot.routes, plot.lengths, roads));
            }
            int[] a = point(cx, cz, rotation, 1, plots.get(0).routes[0], 1), b = point(cx, cz, rotation, 3, 0, 3);
            footprints.add(new SettlementFootprint(Math.min(a[0], b[0]), a[1], Math.min(a[2], b[2]),
                    Math.max(a[0], b[0]), a[1] + 3, Math.max(a[2], b[2])));
            return footprints;
        }

        void applyFacilities(Occupation post) {
            List<int[]> activities = new ArrayList<>(), residences = new ArrayList<>();
            post.initialDefensivePosts.clear();
            post.modularParking = false;
            int size = 7;
            for (int i = 0; i < plots.size(); i++) {
                Plot plot = plots.get(i);
                if (plot.status != BUILT) continue;
                if (vehicles > 0 && plot.family.parking()) post.modularParking = true;
                size = Math.max(size, 15 + 16 * Math.max(Math.abs(plot.cx - cx), Math.abs(plot.cz - cz)));
                Placement building = plot.building(rotation, revisedArchitecture);
                if (plot.family.guard()) {
                    if (plot.family == Family.TRENCH || plot.family == Family.COVERED_TRENCH) {
                        post.initialDefensivePosts.add(building.point((building.width - 1) / 2 + 1, -1, building.depth - 3));
                    }
                    post.initialDefensivePosts.add(building.entrance());
                }
                if (plot.family.residential()) residences.add(building.station());
                if (plot.family == Family.PARK || plot.family == Family.MARKET || plot.family.residential()) activities.add(building.entrance());
                String role = plot.family.service();
                if (i == 0 && !faction.isEmpty()) role = "quartermaster";
                if (!role.isEmpty() && post.traders().size() < 8 && !MilitaryRelations.permanentlyHostile(post.faction()) && !faction.isEmpty()) {
                    String key = i == 0 ? "main" : "district_" + i;
                    if (post.trader(key) == null) {
                        Occupation.TraderLocation station = new Occupation.TraderLocation(key, role);
                        station.position((plot.family == Family.TRENCH || plot.family == Family.COVERED_TRENCH)
                                ? building.entrance() : building.station());
                        post.addTrader(station);
                    }
                }
            }
            post.footprint = size;
            post.civilianActivities = points(activities);
            post.civilianShelters = points(residences);
            post.modularHousing = residences.size() * 3;
        }

        private static int[] points(List<int[]> source) {
            int[] points = new int[Math.min(10, source.size()) * 3];
            for (int i = 0; i < points.length / 3; i++) System.arraycopy(source.get(i), 0, points, i * 3, 3);
            return points;
        }

        Site(NBTTagCompound row) {
            int[] origin = row.getIntArray("Origin");
            if (origin.length != 3 || origin[2] < 0 || origin[2] > 3) throw new IllegalArgumentException("origin");
            cx = origin[0]; cz = origin[1]; rotation = origin[2];
            type = row.getString("Type"); faction = row.getString("Faction"); climate = row.getString("Climate");
            style = ModularBuildings.Style.valueOf(row.getString("Style"));
            archetype = SettlementArchetype.valueOf(row.getString("Archetype"));
            roads = row.getBoolean("Roads"); walls = row.getBoolean("Walls");
            revisedArchitecture = row.getBoolean("RevisedArchitecture");
            adaptation = row.getInteger("Grade"); personnel = row.getInteger("Personnel"); vehicles = row.getInteger("Vehicles");
            disabled = new LinkedHashSet<>(Arrays.asList(row.getString("Disabled").split(",")));
            settlement = MilitaryEconomy.parseUuid(row.getString("Settlement"));
            staffed = row.getBoolean("Staffed"); preview = row.getBoolean("Preview"); changed = true;
            runwayGrade = row.getInteger("RunwayGrade");
            NBTTagList list = row.getTagList("Plots", 10);
            for (int i = 0; i < Math.min(DISTRICTS.length, list.tagCount()); i++) {
                Plot plot = new Plot(list.getCompoundTagAt(i));
                if (Math.abs(plot.cx - cx) > MAX_REACH || Math.abs(plot.cz - cz) > MAX_REACH || plot.parent >= i
                        || i == 0 && plot.parent != -1 || i > 0 && (plot.parent < 0 || plot.direction < 0 || plot.direction > 3)) {
                    throw new IllegalArgumentException("plot coordinates");
                }
                plots.add(plot);
            }
            if (plots.isEmpty()) throw new IllegalArgumentException("missing core plot");
        }

        NBTTagCompound save() {
            NBTTagCompound row = new NBTTagCompound();
            row.setIntArray("Origin", new int[]{cx, cz, rotation});
            row.setString("Type", type); row.setString("Faction", faction); row.setString("Climate", climate);
            row.setString("Style", style.name()); row.setString("Archetype", archetype.name());
            row.setBoolean("RevisedArchitecture", revisedArchitecture);
            row.setBoolean("Roads", roads); row.setBoolean("Walls", walls); row.setInteger("Grade", adaptation);
            row.setInteger("Personnel", personnel); row.setInteger("Vehicles", vehicles);
            row.setString("Disabled", String.join(",", disabled));
            if (settlement != null) row.setString("Settlement", settlement.toString());
            row.setBoolean("Staffed", staffed);
            if (preview) row.setBoolean("Preview", true);
            row.setInteger("RunwayGrade", runwayGrade);
            NBTTagList list = new NBTTagList();
            for (Plot plot : plots) list.appendTag(plot.save());
            row.setTag("Plots", list);
            return row;
        }
    }

    private static final class Plot {
        final int cx, cz, parent, direction, variant;
        final Family requested;
        Family family;
        int status, floor;
        int[] survey = {}, routes = {}, lengths = {};
        boolean west, vehiclePlaced;
        String reason = "";

        Plot(int cx, int cz, int parent, int direction, Family requested, int variant) {
            this.cx = cx; this.cz = cz; this.parent = parent; this.direction = direction;
            this.variant = variant; this.requested = requested; this.family = requested;
        }

        Placement building(int rotation, boolean revised) { return placement(cx, cz, rotation, floor, family, variant, west, revised); }

        Plot(NBTTagCompound tag) {
            int[] data = tag.getIntArray("Location");
            if (data.length != 6) throw new IllegalArgumentException("plot location");
            cx = data[0]; cz = data[1]; parent = data[2]; direction = data[3]; variant = data[4]; floor = data[5];
            requested = Family.valueOf(tag.getString("Requested")); family = Family.valueOf(tag.getString("Family"));
            west = tag.getBoolean("West"); vehiclePlaced = tag.getBoolean("VehiclePlaced");
            status = tag.getInteger("Status"); reason = tag.getString("Reason");
            survey = tag.getIntArray("Terrain"); routes = tag.getIntArray("Routes"); lengths = tag.getIntArray("Lengths");
            if (status < WAITING || status > REJECTED || survey.length != 0 && survey.length != 256
                    || status == PLANNED && survey.length != 256 || (status == BUILT || status == PLANNED)
                    && (routes.length != 64 || lengths.length != 4 || Arrays.stream(lengths).anyMatch(i -> i < 0 || i > 12))) {
                throw new IllegalArgumentException("terrain or road data");
            }
        }

        NBTTagCompound save() {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setIntArray("Location", new int[]{cx, cz, parent, direction, variant, floor});
            tag.setString("Requested", requested.name()); tag.setString("Family", family.name());
            tag.setInteger("Status", status); tag.setString("Reason", reason);
            tag.setBoolean("West", west); tag.setBoolean("VehiclePlaced", vehiclePlaced);
            if (survey.length != 0) tag.setIntArray("Terrain", survey);
            if (routes.length != 0) { tag.setIntArray("Routes", routes); tag.setIntArray("Lengths", lengths); }
            return tag;
        }
    }
}
