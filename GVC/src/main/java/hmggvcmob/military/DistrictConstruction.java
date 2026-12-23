package hmggvcmob.military;

import cpw.mods.fml.common.FMLLog;
import hmggvcmob.block.GVCBlockFlag;
import hmggvcmob.tile.TileEntityFlag;
import hmggvcmob.world.WorldSavedData_Flag;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.AnvilChunkLoader;
import net.minecraft.world.gen.ChunkProviderServer;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static hmggvcmob.military.DistrictPlan.*;
import static hmggvcmob.military.ModularBuildings.Family;

/** Owns the versioned plans for new architecture. The existing world registry owns occupation and capture. */
final class DistrictConstruction {
    private static final int[] UNAVAILABLE = {};
    private final ModularSettlements storage;
    private final Map<Long, DistrictPlan> sites = new LinkedHashMap<>();
    private final Map<Long, DistrictPlan> proposals = new LinkedHashMap<Long, DistrictPlan>(32, .75F, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<Long, DistrictPlan> oldest) { return size() > 64; }
    };
    private final Map<Long, DistrictPlan> byChunk = new HashMap<>();
    private final Map<UUID, DistrictPlan> byId = new HashMap<>();
    private final Set<DistrictPlan> pending = new LinkedHashSet<>();
    private int measuredSlices;
    private long measuredConstruction;

    DistrictConstruction(ModularSettlements storage) { this.storage = storage; }

    boolean accepts(long key) { return byChunk.containsKey(key); }

    void populationComplete(int cx, int cz) {
        for (int z = cz; z <= cz + 1; z++) for (int x = cx; x <= cx + 1; x++) {
            long key = key(x, z);
            DistrictPlan plan = byChunk.get(key);
            if (plan != null && needsWork(plan, key)) pending.add(plan);
        }
    }

    void protectEdit(long key) {
        DistrictPlan plan = byChunk.get(key);
        if (plan == null || plan.version < 3 || plan.preview) return;
        if (plan.districts.stream().anyMatch(a -> a.chunks.contains(key) && a.status != OMITTED && !a.done.contains(key))
                && plan.protectedChunks.add(key)) {
            pending.add(plan);
            storage.markDirty();
        }
    }

    boolean protectsLake(int cx, int cz) {
        Box feature = new Box(cx << 4, cz << 4, 31, 31);
        for (int z = cz; z <= cz + 1; z++) for (int x = cx; x <= cx + 1; x++) {
            long key = key(x, z);
            DistrictPlan plan = byChunk.get(key);
            if (plan == null || plan.preview) continue;
            for (Area area : plan.districts) if (area.status != OMITTED && area.chunks.contains(key)
                    && (area.done.contains(key) || plan.survey.containsKey(key))
                    && (DistrictEarthworks.touchesWork(plan, area, feature)
                    || area.access != null && area.access.touches(key, feature))) return true;
        }
        return false;
    }

    boolean start(World world, Chunk chunk, int x, int z, int rotation, MilitarySites.Definition definition,
                  String homeland, SettlementDevelopment.Zone zone, boolean lowerTier) {
        DistrictPlan plan = sites.get(key(x >> 4, z >> 4));
        long current = key(chunk.xPosition, chunk.zPosition);
        if (plan == null) {
            long anchor = key(x >> 4, z >> 4);
            plan = proposals.computeIfAbsent(anchor, ignored -> DistrictPlanner.create(world, x, z, rotation, definition, homeland, zone, null));
            if (!plan.reserved.contains(current)) return false;
            if (lowerTier) {
                MilitarySites.reserveTownPriority(world, plan, this);
                if (accepts(current)) return survey(world, chunk);
            }
            if (!reserve(world, plan)) return false;
            proposals.remove(anchor);
        }
        return byChunk.get(current) == plan && survey(world, chunk);
    }

    boolean reservePriority(World world, DistrictPlan lower, int x, int z, int rotation, MilitarySites.Definition definition,
                            String homeland, SettlementDevelopment.Zone zone) {
        long center = key(x >> 4, z >> 4);
        if (sites.containsKey(center) || accepts(center) || storage.hasLegacyPlan(center)) return false;
        DistrictPlan priority = proposals.computeIfAbsent(center, ignored ->
                DistrictPlanner.create(world, x, z, rotation, definition, homeland, zone, null));
        if (!priority.type.equals(definition.id) || java.util.Collections.disjoint(lower.reserved, priority.reserved)
                || !reserve(world, priority)) return false;
        proposals.remove(center);
        pending.add(priority);
        return true;
    }

    private boolean reserve(World world, DistrictPlan plan) {
        int gap = plan.preview ? 0 : MilitaryConfig.modularSpacing;
        int searchGap = gap + (minor(plan) ? MilitaryConfig.minorSiteClearance : 0);
        WorldSavedData_Flag data = WorldSavedData_Flag.get(world);
        int reach = Math.max(192, DistrictPlanner.reach(MilitarySites.definition(plan.type))) + 96 + searchGap;
        List<Occupation> nearby = data.inBounds(plan.x - reach, plan.z - reach, plan.x + reach, plan.z + reach);
        for (Area area : plan.districts) {
            String conflict = conflict(world, plan, area, nearby, gap, searchGap);
            if (conflict == null) continue;
            if (area.access == null) return reservationRejected(plan, conflict);
            DistrictTerrain.omit(area, conflict);
        }
        index(plan);
        storage.markDirty();
        if (MilitaryConfig.diagnostics) FMLLog.info("[GVCO generation] reserved %d,%d %s %s (%d chunks)",
                plan.x, plan.z, plan.type, plan.requested.id(), plan.reserved.size());
        return true;
    }

    private String conflict(World world, DistrictPlan plan, Area area, List<Occupation> nearby, int gap, int searchGap) {
            if (area.parent >= 0 && plan.districts.get(area.parent).status == OMITTED) return "parent district reservation failed";
            for (long key : area.chunks) if (accepts(key) || storage.hasLegacyPlan(key) || MilitaryRoads.claimed(world, key))
                return "reserved construction chunk";
            Box b = plan.world(area.box);
            int minX = b.x - gap, minZ = b.z - gap, maxX = b.endX() - 1 + gap, maxZ = b.endZ() - 1 + gap;
            if (MilitarySites.fixedOverlap(world, minX, minZ, maxX, maxZ)) return "fixed site";
            Box envelope = new Box(minX, minZ, maxX - minX + 1, maxZ - minZ + 1);
            for (int cz = (b.z - searchGap) >> 4; cz <= (b.endZ() - 1 + searchGap) >> 4; cz++)
                for (int cx = (b.x - searchGap) >> 4; cx <= (b.endX() - 1 + searchGap) >> 4; cx++) {
                DistrictPlan other = byChunk.get(key(cx, cz));
                if (other == null) continue;
                Box separation = searchGap > gap && minor(other)
                        ? new Box(b.x - searchGap, b.z - searchGap, b.w + 2 * searchGap, b.d + 2 * searchGap) : envelope;
                for (Area reserved : other.districts) if (ownsTerrain(reserved) && other.world(reserved.box).intersects(separation))
                    return "clearance from reserved district";
            }
            for (Occupation other : nearby) for (SettlementFootprint part : other.bounds()) {
                if (intersects(b, part, gap)) return "existing settlement footprint";
                if (area.access != null && area.access.overlaps(part)) return "existing development across district approach";
            }
            return null;
    }

    private static boolean minor(DistrictPlan plan) {
        return !plan.preview && plan.districts.size() == 1 && plan.districts.get(0).box.w <= 40;
    }

    private static boolean reservationRejected(DistrictPlan plan, String reason) {
        if (MilitaryConfig.diagnostics && !reason.equals(plan.reservationRejection)) {
            plan.reservationRejection = reason;
            FMLLog.info("[GVCO generation] reservation %d,%d rejected %s", plan.x, plan.z, reason);
        }
        return false;
    }

    private static boolean intersects(Box bounds, SettlementFootprint part, int gap) {
        return bounds.x - gap <= part.maxX && bounds.endX() + gap > part.minX
                && bounds.z - gap <= part.maxZ && bounds.endZ() + gap > part.minZ;
    }

    void loaded(World world, Chunk chunk) {
        long key = key(chunk.xPosition, chunk.zPosition);
        DistrictPlan plan = byChunk.get(key);
        if (plan == null) return;
        if (needsSurvey(plan, key) && !plan.survey.containsKey(key)) {
            // A disk-loaded populated chunk which predates a reservation must not be redeveloped.
            plan.survey.put(key, populationSample(world, plan, chunk, key));
            storage.markDirty();
        }
        if (needsWork(plan, key)) pending.add(plan);
    }

    boolean survey(World world, Chunk chunk) {
        long key = key(chunk.xPosition, chunk.zPosition);
        DistrictPlan plan = byChunk.get(key);
        if (plan == null) return false;
        if (needsSurvey(plan, key) && (!plan.survey.containsKey(key) || plan.survey.get(key).length == 0)) {
            plan.survey.put(key, populationSample(world, plan, chunk, key));
            storage.markDirty();
        }
        if (needsWork(plan, key)) pending.add(plan);
        return true;
    }

    private int[] populationSample(World world, DistrictPlan plan, Chunk chunk, long key) {
        int[] raw = storage.takeSurvey(key);
        if (plan.preview) return ModularSiteLayout.sample(world, chunk, 0);
        if (plan.version < 3 && raw != null) return raw;
        if (storage.freshlyPopulated(key) && !storage.editedDuringPopulation(key) && !plan.protectedChunks.contains(key))
            return ModularSiteLayout.sample(world, chunk, 0);
        return UNAVAILABLE;
    }

    private static boolean needsSurvey(DistrictPlan plan, long key) {
        for (Area a : plan.districts) if (a.status == WAITING && a.chunks.contains(key)) return true;
        return false;
    }

    private static boolean needsWork(DistrictPlan plan, long key) {
        if (plan.change != 0 || plan.settlement != null && !plan.staffed) return true;
        for (Area a : plan.districts) if (a.status != OMITTED && !a.done.contains(key) && a.chunks.contains(key)) return true;
        if (plan.vehicles > 0) for (Area a : plan.districts) {
            if (a.complete() && !a.vehicle && a.pieces.stream().anyMatch(p -> !p.omitted && p.family != null && p.family.parking())) return true;
        }
        return false;
    }

    void tick(World world) {
        int budget = SettlementDevelopment.work;
        int[] reloads = {budget};
        int inspect = Math.min(pending.size(), Math.max(4, budget * 2));
        while (inspect-- > 0 && !pending.isEmpty() && budget > 0) {
            DistrictPlan plan = pending.iterator().next();
            pending.remove(plan);
            MilitarySites.Definition definition = MilitarySites.definition(plan.type);
            if (definition == null) continue;
            if (!architectureAvailable(plan)) continue;
            collectResidentSurveys(world, plan);
            resolve(world, plan, definition);
            Area root = plan.districts.get(0);
            if (root.status == OMITTED) {
                discardUsedSurveys(plan);
                continue;
            }
            if (plan.version < 5 && plan.special >= 0 && plan.districts.get(plan.special).status == WAITING) continue;
            long started = MilitaryConfig.diagnostics ? System.nanoTime() : 0;
            int now = construct(world, plan, definition, budget, reloads);
            if (started != 0 && now != 0) {
                measuredConstruction += System.nanoTime() - started;
                measuredSlices += now;
            }
            budget -= now;
            if (!plan.preview) finish(world, plan, definition, reloads);
            if (budget == 0 || reloads[0] == 0) pending.add(plan);
            discardUsedSurveys(plan);
        }
        if (MilitaryConfig.diagnostics && measuredSlices > 0 && world.getTotalWorldTime() % 160 == 0)
            FMLLog.info("[GVCO generation] construction totals: %d slices, %.3f ms", measuredSlices, measuredConstruction / 1e6D);
    }

    private void collectResidentSurveys(World world, DistrictPlan plan) {
        for (long key : plan.reserved) {
            if (plan.survey.containsKey(key) || !needsSurvey(plan, key)) continue;
            Chunk chunk = MilitarySites.residentChunk(world, cx(key), cz(key));
            if (chunk == null || !chunk.isTerrainPopulated) continue;
            loaded(world, chunk);
        }
        pending.remove(plan);
    }

    private static boolean architectureAvailable(DistrictPlan plan) {
        if (plan.version < DistrictPlan.LIBRARY_ARCHITECTURE) return true;
        for (Area area : plan.districts) if (area.status != OMITTED) for (Piece p : area.pieces) {
            if (p.omitted || p.architecture.isEmpty() || ArchitectureLibrary.get(p) != null) continue;
            if (!plan.missingArchitectureLogged) FMLLog.warning(
                    "[GVCO architecture] Paused plan at %d,%d. Restore unmodified %s@%d and restart.",
                    plan.x, plan.z, p.architecture, p.revision);
            plan.missingArchitectureLogged = true;
            return false;
        }
        return true;
    }

    private void resolve(World world, DistrictPlan plan, MilitarySites.Definition definition) {
        for (int i = 0; i < plan.districts.size(); i++) {
            Area area = plan.districts.get(i);
            if (!area.complete() && area.status != OMITTED && area.chunks.stream().anyMatch(plan.protectedChunks::contains)) {
                DistrictTerrain.omit(area, "edited by a player before construction completed");
                storage.markDirty();
                continue;
            }
            if (area.parent >= 0) {
                int prior = plan.districts.get(area.parent).status;
                if (prior == OMITTED && area.status != OMITTED && !area.complete()) {
                    DistrictTerrain.omit(area, "no connection to completed planning district");
                    storage.markDirty();
                    continue;
                }
                if (prior == WAITING) continue;
            }
            if (area.status != WAITING) continue;
            if (!plan.survey.keySet().containsAll(area.chunks)) continue;
            int x = plan.wx(area.box.midX(), area.box.midZ()), z = plan.wz(area.box.midX(), area.box.midZ());
            if (!plan.preview && world.villageCollectionObj != null
                    && world.villageCollectionObj.findNearestVillage(x, surface(plan.terrain(area.box.midX(), area.box.midZ())),
                    z, Math.max(area.box.w, area.box.d) / 2) != null) {
                DistrictTerrain.omit(area, "existing village");
            } else {
                plan.parcelWater = new ParcelWater(world, plan);
                try {
                    DistrictTerrain.resolve(world, plan, area, i);
                } finally {
                    plan.parcelWater = null;
                }
            }
            if (area.status == READY && area.access != null) {
                int[] points = area.access.alignment();
                int start = gatewayGrade(plan, plan.districts.get(area.parent), points[0], points[1]);
                int end = gatewayGrade(plan, area, points[points.length - 2], points[points.length - 1]);
                DevelopmentRoad road = start == 0 || end == 0 ? null : DevelopmentRoad.grade(area.access.kind, points,
                        (wx, wz) -> plan.terrain(plan.u(wx, wz), plan.v(wx, wz)), start, end);
                if (road == null) DistrictTerrain.omit(area, "district approach exceeds grade or water crossing budget");
                else area.access = road;
            } else if (area.status == READY && area.parent >= 0 && i != plan.special
                    && plan.districts.get(area.parent).contours.length != 0 && !connectedToReadyDistrict(plan, area, i)) {
                DistrictTerrain.omit(area, "no usable street at the terraced district boundary");
            }
            if (i == plan.special && area.status == OMITTED && (plan.version < 5 || definition.category() != SettlementCategory.MILITARY_INSTALLATION)) {
                SettlementCategory category = definition.category();
                plan.archetype = category == SettlementCategory.CITY ? SettlementArchetype.COMMERCIAL_CITY
                        : category == SettlementCategory.TOWN ? SettlementArchetype.MARKET_TOWN : SettlementArchetype.PERMANENT_BASE;
            }
            if (MilitaryConfig.diagnostics) FMLLog.info("[GVCO generation] %s %s %s at %d,%d%s", plan.homeland,
                    plan.archetype.id(), area.district, x, z, area.status == READY ? " ready" : " omitted: " + area.reason);
            storage.markDirty();
        }
        releaseOmitted(plan);
    }

    private static int gatewayGrade(DistrictPlan plan, Area area, int x, int z) {
        int u = plan.u(x, z), v = plan.v(x, z);
        for (Piece p : area.pieces) if (!p.omitted && DistrictTerrain.road(p.use) && p.box.contains(u, v))
            return DistrictTerrain.level(plan, area, p, u, v);
        return 0;
    }

    private static boolean ownsTerrain(Area area) { return area.status != OMITTED || !area.done.isEmpty(); }

    private void releaseOmitted(DistrictPlan plan) {
        for (Area area : plan.districts) if (!ownsTerrain(area)) for (long key : area.chunks) {
            if (plan.districts.stream().noneMatch(other -> ownsTerrain(other) && other.chunks.contains(key)))
                byChunk.remove(key, plan);
        }
    }

    private static boolean connectedToReadyDistrict(DistrictPlan plan, Area area, int index) {
        Box b = area.box;
        for (int i = 0; i < index; i++) {
            Area neighbor = plan.districts.get(i);
            if (neighbor.status != READY || !touches(b, neighbor.box)) continue;
            for (Piece a : area.pieces) {
                if (a.omitted || a.use != Use.STREET && a.use != Use.LOCAL) continue;
                for (Piece p : neighbor.pieces) {
                    if (!p.omitted && (p.use == Use.STREET || p.use == Use.LOCAL) && touches(a.box, p.box)) return true;
                }
            }
        }
        return false;
    }

    private static boolean touches(Box a, Box b) {
        return (a.endX() == b.x || b.endX() == a.x) && a.z < b.endZ() && b.z < a.endZ()
                || (a.endZ() == b.z || b.endZ() == a.z) && a.x < b.endX() && b.x < a.endX();
    }

    private int construct(World world, DistrictPlan plan, MilitarySites.Definition definition, int budget, int[] reloads) {
        int built = 0;
        for (Area area : plan.districts) {
            if (area.status != READY || area.complete()) continue;
            if (area.access != null && !plan.districts.get(area.parent).complete()) continue;
            for (long key : area.chunks) {
                if (area.done.contains(key)) continue;
                Box chunkBox = new Box(cx(key) << 4, cz(key) << 4, 16, 16);
                if (!DistrictEarthworks.touchesWork(plan, area, chunkBox)
                        && (area.access == null || !area.access.chunks().contains(key))) {
                    area.done.add(key);
                    if (plan.version >= 5 && area.complete()) plan.change++;
                    storage.markDirty();
                    continue;
                }
                if (built >= budget) return built;
                if (!plan.preview && !storage.populationSafe(world, key)) continue;
                Chunk chunk = MilitarySites.residentChunk(world, cx(key), cz(key));
                boolean reopened = chunk == null;
                if (reopened) {
                    int[] surveyed = plan.survey.get(key);
                    if (plan.preview || surveyed == null || surveyed.length == 0) continue;
                    chunk = reopen(world, key, reloads);
                }
                if (chunk == null) continue;
                try {
                    if (!chunk.isTerrainPopulated) continue;
                    if (plan.stock == null) plan.stock = new MilitaryLoot.SiteStock(definition, plan.homeland);
                    new DistrictBlocks(world, chunk, plan, area, plan.stock).build();
                    area.done.add(key);
                    if (plan.version < 5 || area.complete()) plan.change++;
                    built++;
                    storage.markDirty();
                } finally {
                    if (reopened) release(world, key);
                }
            }
        }
        return built;
    }

    /** Recover stored work after a pregenerator evicts the surveyed chunks. Never request new terrain. */
    private static Chunk reopen(World world, long key, int[] budget) {
        if (budget[0] == 0 || !(world.getChunkProvider() instanceof ChunkProviderServer)) return null;
        ChunkProviderServer provider = (ChunkProviderServer) world.getChunkProvider();
        if (!(provider.currentChunkLoader instanceof AnvilChunkLoader)
                || !((AnvilChunkLoader) provider.currentChunkLoader).chunkExists(world, cx(key), cz(key))) return null;
        budget[0]--;
        return provider.loadChunk(cx(key), cz(key));
    }

    private static void release(World world, long key) {
        ((ChunkProviderServer) world.getChunkProvider()).unloadChunksIfNotNearSpawn(cx(key), cz(key));
    }

    private void discardUsedSurveys(DistrictPlan plan) {
        if (plan.survey.keySet().removeIf(key -> {
            for (Area a : plan.districts) if (a.status != OMITTED && a.chunks.contains(key) && !a.done.contains(key)) return false;
            return true;
        })) storage.markDirty();
    }

    private void finish(World world, DistrictPlan plan, MilitarySites.Definition definition, int[] reloads) {
        Area root = plan.districts.get(0);
        if (!root.complete()) return;
        if (plan.version >= 3 && plan.settlement == null) {
            if (plan.special >= 0) {
                Area special = plan.districts.get(plan.special);
                if (plan.version >= 5 && special.status == OMITTED && definition.category() == SettlementCategory.MILITARY_INSTALLATION) return;
                if (special.status != OMITTED && !special.complete()) return;
            }
            if (definition.category() == SettlementCategory.CITY && !cityCoreComplete(plan)) return;
        }
        int[] marker = plan.point(-4, markerGrade(plan) + 1, 0);
        WorldSavedData_Flag registry = WorldSavedData_Flag.get(world);
        UUID id = WorldSavedData_Flag.anchorId(world, marker[0], marker[1], marker[2]);
        Occupation post = registry.byId(id);
        long key = key(marker[0] >> 4, marker[2] >> 4);
        Chunk anchor = MilitarySites.residentChunk(world, cx(key), cz(key));
        boolean reopened = anchor == null && plan.settlement == null && post == null && plan.version >= 3;
        if (reopened) anchor = reopen(world, key, reloads);
        try {
            registerAndStaff(world, plan, definition, marker, registry, id, post, anchor);
        } finally {
            if (reopened && anchor != null) release(world, key);
        }
    }

    private void registerAndStaff(World world, DistrictPlan plan, MilitarySites.Definition definition, int[] marker,
                                  WorldSavedData_Flag registry, UUID id, Occupation post, Chunk anchor) {
        if (post == null) {
            if (plan.settlement != null || anchor == null) return;
            post = Occupation.generated(id, marker[0], marker[1], marker[2], plan.homeland, definition,
                    world.getTotalWorldTime(), definition.radius);
            post.modular(plan.archetype.id(), Math.min(definition.garrison, plan.personnel),
                    Math.min(definition.patrol, plan.personnel), plan.homeland);
            if (plan.downgradedCity) post.downgradeCity();
            MilitarySites.configureRegion(world, post);
            applyFacilities(plan, post);
            post.setGeography("modular", footprints(plan));
            post.entrance = plan.point(0, DistrictPlanner.streetLevel(plan, plan.districts.get(0), 0, 2) + 1, 2);
            post.approach = plan.turn;
            if (plan.version >= 3) roadGateways(plan, post);
            if (!registry.register(post)) return;
            world.setBlock(marker[0], marker[1] - 1, marker[2], Blocks.stonebrick, 0, 2);
            world.setBlock(marker[0], marker[1], marker[2], post.campObj.campsBlock,
                    post.hasBeaconService() ? 0 : GVCBlockFlag.SITE_MARKER, 2);
            TileEntity tile = world.getTileEntity(marker[0], marker[1], marker[2]);
            if (tile instanceof TileEntityFlag) ((TileEntityFlag) tile).designate(post);
            FactionStandard.place(world, post, plan.turn, plan.point(-5, marker[1], 0), plan.point(-4, marker[1], -1));
            MilitaryRoads.siteRegistered(world, post);
            if (MilitaryConfig.diagnostics) FMLLog.info("[GVCO generation] Registered district settlement %s %s at %s,%s",
                    plan.archetype.id(), id, marker[0], marker[2]);
        } else if (plan.change > 0) {
            boolean hadGate = post.roadEntrance.length == 4;
            applyFacilities(plan, post);
            if (plan.version >= 3) roadGateways(plan, post);
            registry.updateGeography(post, "modular", footprints(plan));
            if (!hadGate && post.roadEntrance.length == 4) MilitaryRoads.siteRegistered(world, post);
        }
        if (plan.settlement == null) {
            plan.settlement = id;
            byId.put(id, plan);
            storage.markDirty();
        }
        plan.change = 0;
        if (!plan.staffed && anchor != null && anchor.isChunkLoaded) {
            MilitaryOccupation.populate(world, post);
            plan.staffed = true;
            storage.markDirty();
            registry.markDirty();
        }
        deploy(world, plan, post);
    }

    private boolean cityCoreComplete(DistrictPlan plan) {
        if (plan.corporate()) return corporateCore(plan);
        if (plan.version >= 5) return distributedCityCore(plan);
        int supportedDistricts = 0;
        for (Area area : plan.districts) {
            if (area.district != SettlementDevelopment.District.MARKET && area.district != SettlementDevelopment.District.ROWS
                    && area.district != SettlementDevelopment.District.COURTS) continue;
            if (area.status != OMITTED && !area.complete()) return false;
            if (area.complete() && area.pieces.stream().anyMatch(p -> p.use == Use.BUILDING && !p.omitted)) supportedDistricts++;
        }
        if (supportedDistricts < 2) {
            plan.downgradedCity = true;
            plan.archetype = SettlementArchetype.MARKET_TOWN;
            storage.markDirty();
        }
        return true;
    }

    private boolean corporateCore(DistrictPlan plan) {
        boolean completedWork = false, completedQuarters = false;
        boolean pendingWork = false, pendingQuarters = false;
        for (Area area : plan.districts) {
            if (area.status == OMITTED) continue;
            boolean work = area.district == SettlementDevelopment.District.WORKS
                    || area.district == SettlementDevelopment.District.FREIGHT;
            boolean quarters = area.district == SettlementDevelopment.District.BARRACKS;
            if (!work && !quarters) continue;
            if (!area.complete()) {
                pendingWork |= work;
                pendingQuarters |= quarters;
                continue;
            }
            if (work) completedWork |= area.pieces.stream().anyMatch(p -> !p.omitted
                    && (p.family == Family.FACTORY || p.family == Family.WAREHOUSE));
            if (quarters) completedQuarters |= area.pieces.stream().anyMatch(p -> !p.omitted
                    && (p.family == Family.BARRACKS || p.family == Family.FIELD_BARRACKS));
        }
        if (!completedWork && pendingWork || !completedQuarters && pendingQuarters) return false;
        if (!completedWork || !completedQuarters) {
            plan.downgradedCity = true;
            plan.archetype = SettlementArchetype.LOGISTICS_DEPOT;
            storage.markDirty();
        }
        return true;
    }

    private boolean distributedCityCore(DistrictPlan plan) {
        boolean commerce = false, housing = false, pendingCommerce = false, pendingHousing = false;
        for (Area area : plan.districts) {
            if (area.status == OMITTED) continue;
            boolean market = area.district == SettlementDevelopment.District.MARKET;
            boolean homes = area.district == SettlementDevelopment.District.ROWS || area.district == SettlementDevelopment.District.COURTS;
            if (!market && !homes) continue;
            if (area.complete()) {
                if (market) commerce |= area.pieces.stream().anyMatch(p -> !p.omitted && p.family == Family.MARKET);
                if (homes) housing |= area.pieces.stream().anyMatch(p -> !p.omitted && p.family != null && p.family.residential());
            } else {
                pendingCommerce |= market;
                pendingHousing |= homes;
            }
        }
        if ((!commerce && pendingCommerce) || (!housing && pendingHousing)) return false;
        if (!commerce || !housing) {
            plan.downgradedCity = true;
            plan.archetype = SettlementArchetype.MARKET_TOWN;
            storage.markDirty();
        }
        return true;
    }

    private static void roadGateways(DistrictPlan plan, Occupation post) {
        if (post.roadEntrance.length == 4 && post.roadExit.length == 4) return;
        for (int side : new int[]{-1, 1}) for (Area area : plan.districts) {
            if (!area.complete() || area.box.x > 0 || area.box.endX() <= 0) continue;
            int edge = side < 0 ? area.box.z : area.box.endZ() - 1;
            if (plan.districts.stream().anyMatch(other -> ownsTerrain(other) && other.box.contains(0, edge + side))) continue;
            for (Piece p : area.pieces) if (!p.omitted && DistrictTerrain.road(p.use) && p.box.contains(0, edge)) {
                int direction = (plan.turn + (side < 0 ? 0 : 2)) & 3;
                int[] entrance = {plan.wx(0, edge), DistrictTerrain.level(plan, area, p, 0, edge) + 1,
                        plan.wz(0, edge), direction};
                if (post.roadEntrance.length == 0) post.roadEntrance = entrance;
                else if (post.roadEntrance[3] != direction) post.roadExit = entrance;
                break;
            }
        }
    }

    private static boolean complete(DistrictPlan plan, Area a, Piece p) {
        if (p.omitted || a.status != READY) return false;
        if (a.complete()) return true;
        Box b = plan.world(p.box);
        for (int cx = b.x >> 4; cx <= (b.endX() - 1) >> 4; cx++) for (int cz = b.z >> 4; cz <= (b.endZ() - 1) >> 4; cz++) {
            if (!a.done.contains(key(cx, cz))) return false;
        }
        return true;
    }

    private static void applyFacilities(DistrictPlan plan, Occupation post) {
        post.initialDefensivePosts.clear();
        post.modularParking = false;
        int housing = 0;
        List<int[]> activities = new ArrayList<>(), residences = new ArrayList<>();
        for (int i = 0; i < plan.districts.size(); i++) {
            Area a = plan.districts.get(i);
            for (int n = 0; n < a.pieces.size(); n++) {
                Piece p = a.pieces.get(n);
                Family f = p.family;
                if (f == null || !complete(plan, a, p)) continue;
                int entryY = p.elevation + 1;
                int[] entry = p.point(plan, p.width() / 2, entryY, 0);
                int[] station = p.point(plan, p.width() / 2, entryY, 2);
                ArchitectureLibrary.Asset asset = plan.version >= DistrictPlan.LIBRARY_ARCHITECTURE
                        ? ArchitectureLibrary.get(p) : null;
                if (asset != null) station = asset.station(plan, p, "npc");
                if (f == Family.TRENCH || f == Family.COVERED_TRENCH) station[1]--;
                if (f.parking() && plan.vehicles > 0) post.modularParking = true;
                if (f.guard() && post.initialDefensivePosts.size() < 32) post.initialDefensivePosts.add(station);
                if (f.residential()) {
                    residences.add(station);
                    housing += DistrictBlocks.design(plan, a, p, null).housing();
                }
                if (f == Family.PARK || f == Family.MARKET || f == Family.SQUARE || f.residential())
                    activities.add(p.use == Use.BUILDING ? entry : p.point(plan, p.width() / 2, entryY, 1));
                boolean main = i == 0 && a.core() == p;
                String role = main && plan.version < 5 ? "quartermaster" : f.service();
                if (role.isEmpty() || post.traders().size() >= 8 || plan.homeland.isEmpty()
                        || MilitaryRelations.permanentlyHostile(plan.homeland) || MilitaryRelations.permanentlyHostile(post.faction())) continue;
                String key = main ? "main" : "district_" + i + "_" + n;
                if (post.trader(key) != null) continue;
                Occupation.TraderLocation location = new Occupation.TraderLocation(key, role);
                location.position(asset == null ? station : asset.station(plan, p, "trader"));
                post.addTrader(location);
            }
        }
        post.footprint = Math.max(plan.districts.get(0).box.w / 2, post.footprint);
        post.civilianActivities = points(activities);
        post.civilianShelters = points(residences);
        post.modularHousing = Math.min(72, housing);
        post.developmentCenters = plan.districts.stream().filter(a -> a.access != null && a.complete())
                .flatMapToInt(a -> java.util.stream.IntStream.of(plan.wx(a.box.midX(), a.box.midZ()),
                        plan.wz(a.box.midX(), a.box.midZ()))).toArray();
    }

    private static int[] points(List<int[]> list) {
        int[] result = new int[3 * Math.min(10, list.size())];
        for (int i = 0; i < result.length / 3; i++) System.arraycopy(list.get(i), 0, result, 3 * i, 3);
        return result;
    }

    private void deploy(World world, DistrictPlan plan, Occupation post) {
        if (plan.vehicles == 0 || post.attacked) return;
        int slots = 0;
        for (Area area : plan.districts) for (Piece p : area.pieces) {
            if (p.family == null || !p.family.parking() || !complete(plan, area, p)) continue;
            if (++slots > plan.vehicles) return;
            if (area.vehicle) break;
            Box b = plan.world(p.box);
            boolean loaded = true;
            for (int cx = b.x >> 4; cx <= (b.endX() - 1) >> 4; cx++) for (int cz = b.z >> 4; cz <= (b.endZ() - 1) >> 4; cz++)
                if (MilitarySites.loadedChunk(world, cx, cz) == null) loaded = false;
            if (!loaded) continue;
            int[] origin = p.point(plan, 0, p.elevation + 1, 0);
            MilitaryVehicles.placeModular(world, post, new ModularBuildings.Placement(origin[0], origin[1], origin[2],
                    (p.face + plan.turn) & 3, p.width(), p.depth(), p.family, p.variant));
            area.vehicle = true;
            storage.markDirty();
            break;
        }
    }

    private static List<SettlementFootprint> footprints(DistrictPlan plan) {
        List<SettlementFootprint> bounds = new ArrayList<>();
        for (Area a : plan.districts) if (a.status == READY) for (Piece p : a.pieces) {
            if (p.omitted) continue;
            Box b = plan.world(p.box);
            int y = Math.max(0, p.elevation - plan.gradeLimit - 4);
            int height = p.use == Use.BUILDING ? DistrictBlocks.design(plan, a, p, null).height() : 8;
            int top = Math.min(255, p.elevation + height);
            if (complete(plan, a, p)) {
                bounds.add(new SettlementFootprint(b.x, y, b.z, b.endX() - 1, top, b.endZ() - 1));
            } else for (long key : a.done) {
                int x = cx(key) << 4, z = cz(key) << 4;
                int x1 = Math.max(x, b.x), z1 = Math.max(z, b.z);
                int x2 = Math.min(x + 15, b.endX() - 1), z2 = Math.min(z + 15, b.endZ() - 1);
                if (x1 <= x2 && z1 <= z2) bounds.add(new SettlementFootprint(x1, y, z1, x2, top, z2));
            }
        }
        int[] anchor = plan.point(-4, markerGrade(plan), 0);
        bounds.add(new SettlementFootprint(anchor[0], anchor[1], anchor[2], anchor[0], anchor[1] + 3, anchor[2]));
        return bounds;
    }

    private static int markerGrade(DistrictPlan plan) {
        Area root = plan.districts.get(0);
        return plan.version < 3 && root.contours.length == 0 ? plan.datum : DistrictPlanner.streetLevel(plan, root, -4, 0);
    }

    Boolean matches(Occupation post, String filter) {
        DistrictPlan plan = byId.get(post.id);
        if (plan == null) return null;
        if (plan.archetype.id().equals(filter)) return true;
        for (Area a : plan.districts) for (Piece p : a.pieces)
            if (p.family != null && p.family.id().equals(filter) && complete(plan, a, p)) return true;
        return false;
    }

    Set<String> capabilities(Occupation post) {
        DistrictPlan plan = byId.get(post.id);
        if (plan == null) return null;
        Set<String> result = new LinkedHashSet<>();
        for (Area a : plan.districts) for (Piece p : a.pieces) if (complete(plan, a, p)) {
            if (p.family != null && p.family.parking()) result.add("ground");
            if (p.family == Family.NAVAL_DOCK) result.add("naval");
            if (p.use == Use.RUNWAY && a.complete()) result.add("aircraft");
            if (p.use == Use.HELIPAD && a.complete()) result.add("helicopter");
        }
        return result;
    }

    void chart(List<Occupation> visible, NBTTagList roads) {
        for (Occupation post : visible) {
            DistrictPlan plan = byId.get(post.id);
            if (plan == null || !plan.streets) continue;
            for (Area area : plan.districts) if (area.access != null && area.complete()) area.access.chart(roads, 64);
        }
        for (Occupation post : visible) {
            DistrictPlan plan = byId.get(post.id);
            if (plan == null || !plan.streets) continue;
            for (Area a : plan.districts) for (Piece p : a.pieces) {
                if (roads.tagCount() >= 96) return;
                if ((!DistrictTerrain.road(p.use) && p.use != Use.QUAY) || !complete(plan, a, p)) continue;
                Box b = p.box;
                boolean across = b.w > b.d;
                int u1 = across ? b.x : b.midX(), u2 = across ? b.endX() - 1 : b.midX();
                int v1 = across ? b.midZ() : b.z, v2 = across ? b.midZ() : b.endZ() - 1;
                NBTTagCompound row = new NBTTagCompound();
                row.setIntArray("Ends", new int[]{plan.wx(u1, v1), plan.wz(u1, v1), plan.wx(u2, v2), plan.wz(u2, v2)});
                roads.appendTag(row);
            }
        }
    }

    List<String> describe(int x, int z) {
        long anchor = key(x >> 4, z >> 4);
        DistrictPlan plan = byChunk.get(anchor);
        if (plan == null) plan = sites.get(anchor);
        if (plan == null) return null;
        List<String> lines = new ArrayList<>();
        lines.add(plan.type + " | " + plan.archetype.id() + " | " + plan.homeland + " | " + plan.climate
                + " | " + plan.zone.name().toLowerCase(Locale.ROOT) + " | architecture v" + plan.version);
        if (plan.archetype != plan.requested) lines.add("Replanned from " + plan.requested.id());
        for (Area a : plan.districts) {
            Box b = plan.world(a.box);
            lines.add(a.district.name().toLowerCase(Locale.ROOT) + " at " + b.midX() + ", " + b.midZ() + " | "
                    + b.w + " x " + b.d + " | " + a.done.size() + "/" + a.chunks.size() + " chunks, "
                    + a.pieces.stream().filter(p -> p.family != null && !p.omitted).count() + " facilities | "
                    + (a.status == OMITTED ? a.reason : a.status == READY ? "grade " + a.level
                    + (a.reason.isEmpty() ? "" : ", " + a.reason) : "awaiting survey"));
        }
        return lines;
    }

    List<String> preview(World world, MilitarySites.Definition def, SettlementArchetype archetype, int x, int z) {
        long origin = key(x >> 4, z >> 4);
        DistrictPlan plan = byChunk.get(origin);
        if (plan == null) {
            plan = DistrictPlanner.create(world, x, z, 0, def, def.faction, SettlementDevelopment.Zone.INTERIOR, archetype);
            if (!reserve(world, plan)) return Collections.singletonList("Preview overlaps a reserved or established settlement.");
        }
        if (!plan.preview || plan.requested != archetype || !plan.type.equals(def.id))
            return Collections.singletonList("This chunk is reserved for another plan.");
        pending.add(plan);
        return Collections.singletonList("District preview scheduled. Survey its chunks and use /militaryadmin structure plan to inspect progress.");
    }

    List<String> architecturePreview(World world, MilitarySites.Definition def, ArchitectureLibrary.Asset asset,
                                     int x, int z, int turn) {
        DistrictPlan plan = new DistrictPlan(x, z, turn, def, def.faction, MilitarySites.biome(world, x, z),
                SettlementDevelopment.Zone.INTERIOR, true, SettlementArchetype.MARKET_TOWN,
                SettlementDevelopment.profile(def.faction).grammar);
        int left = -asset.width / 2;
        Box plot = new Box(left, 0, asset.width, asset.depth);
        Area area = new Area(new Box(left, -4, asset.width, asset.depth + 4), SettlementDevelopment.District.CIVIC, -1, 0);
        Piece piece = new Piece(Use.BUILDING, plot, asset.family, 0, 0, 0, true, asset.joined);
        asset.pin(piece);
        DistrictPlanner.addSurface(area, Use.WALK, -1, -4, 3, 4, true);
        area.pieces.add(piece);
        plan.districts.add(area);
        plan.index();
        if (sites.containsKey(key(x >> 4, z >> 4)) || !reserve(world, plan))
            return Collections.singletonList("Architecture preview overlaps a reserved or established settlement.");
        pending.add(plan);
        return Collections.singletonList("Architecture preview scheduled for " + asset.id + "@" + asset.revision + ".");
    }

    private void index(DistrictPlan plan) {
        sites.put(key(plan.x >> 4, plan.z >> 4), plan);
        for (Area area : plan.districts) if (ownsTerrain(area)) for (long key : area.chunks) byChunk.put(key, plan);
        if (plan.settlement != null) byId.put(plan.settlement, plan);
    }

    void read(NBTTagList rows) {
        for (int i = 0; i < rows.tagCount(); i++) {
            try {
                DistrictPlan plan = new DistrictPlan(rows.getCompoundTagAt(i));
                if (plan.districts.stream().filter(DistrictConstruction::ownsTerrain).flatMap(area -> area.chunks.stream())
                        .anyMatch(key -> accepts(key) || storage.hasLegacyPlan(key)))
                    throw new IllegalArgumentException("saved reservation intersects another construction plan");
                if (sites.containsKey(key(plan.x >> 4, plan.z >> 4))) throw new IllegalArgumentException("duplicate plan anchor");
                index(plan);
                if (!plan.preview && plan.version >= 3 && (plan.districts.stream().anyMatch(area -> area.status == READY && !area.complete())
                        || plan.settlement == null && plan.districts.get(0).complete()))
                    pending.add(plan);
            } catch (IllegalArgumentException malformed) {
                FMLLog.warning("[GVCO generation] Invalid district plan at entry %d: %s", i, malformed.getMessage());
            }
        }
    }

    NBTTagList save() {
        NBTTagList rows = new NBTTagList();
        for (DistrictPlan plan : sites.values()) rows.appendTag(plan.save());
        return rows;
    }
}
