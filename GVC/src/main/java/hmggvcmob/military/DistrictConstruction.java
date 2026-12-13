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

    DistrictConstruction(ModularSettlements storage) { this.storage = storage; }

    boolean accepts(long key) { return byChunk.containsKey(key); }

    boolean start(World world, Chunk chunk, int x, int z, int rotation, MilitarySites.Definition definition,
                  String homeland, SettlementDevelopment.Zone zone) {
        DistrictPlan plan = sites.get(key(x >> 4, z >> 4));
        long current = key(chunk.xPosition, chunk.zPosition);
        if (plan == null) {
            long anchor = key(x >> 4, z >> 4);
            plan = proposals.computeIfAbsent(anchor, ignored -> DistrictPlanner.create(world, x, z, rotation, definition, homeland, zone, null));
            if (!plan.reserved.contains(current) || !reserve(world, plan)) return false;
            proposals.remove(anchor);
        }
        return survey(world, chunk);
    }

    private boolean reserve(World world, DistrictPlan plan) {
        for (long key : plan.reserved) if (accepts(key) || storage.hasLegacyPlan(key)) return false;
        WorldSavedData_Flag data = WorldSavedData_Flag.get(world);
        for (Occupation other : data.inBounds(plan.x - 384, plan.z - 384, plan.x + 384, plan.z + 384)) {
            for (SettlementFootprint part : other.bounds()) {
                for (Area area : plan.districts) if (intersects(plan.world(area.box), part)) return false;
            }
        }
        index(plan);
        storage.markDirty();
        return true;
    }

    private static boolean intersects(Box bounds, SettlementFootprint part) {
        return bounds.x <= part.maxX && bounds.endX() > part.minX && bounds.z <= part.maxZ && bounds.endZ() > part.minZ;
    }

    void loaded(World world, Chunk chunk) {
        long key = key(chunk.xPosition, chunk.zPosition);
        DistrictPlan plan = byChunk.get(key);
        if (plan == null) return;
        if (needsSurvey(plan, key) && !plan.survey.containsKey(key)) {
            // A disk-loaded populated chunk which predates a reservation must not be redeveloped.
            int[] raw = storage.takeSurvey(key);
            plan.survey.put(key, plan.preview && raw == null ? ModularSiteLayout.sample(world, chunk, 0)
                    : raw == null ? UNAVAILABLE : raw);
            storage.markDirty();
        }
        if (needsWork(plan, key)) pending.add(plan);
    }

    boolean survey(World world, Chunk chunk) {
        long key = key(chunk.xPosition, chunk.zPosition);
        DistrictPlan plan = byChunk.get(key);
        if (plan == null) return false;
        if (needsSurvey(plan, key) && (!plan.survey.containsKey(key) || plan.survey.get(key).length == 0)) {
            int[] raw = storage.takeSurvey(key);
            plan.survey.put(key, raw == null ? ModularSiteLayout.sample(world, chunk, 0) : raw);
            storage.markDirty();
        }
        if (needsWork(plan, key)) pending.add(plan);
        return true;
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
        int inspect = Math.min(pending.size(), Math.max(4, budget * 2));
        while (inspect-- > 0 && !pending.isEmpty() && budget > 0) {
            DistrictPlan plan = pending.iterator().next();
            pending.remove(plan);
            MilitarySites.Definition definition = MilitarySites.definition(plan.type);
            if (definition == null) continue;
            collectResidentSurveys(world, plan);
            resolve(world, plan, definition);
            if (plan.districts.get(0).status == OMITTED) {
                discardUsedSurveys(plan);
                continue;
            }
            if (plan.special >= 0 && plan.districts.get(plan.special).status == WAITING) continue;
            int now = construct(world, plan, definition, budget);
            budget -= now;
            if (!plan.preview) finish(world, plan, definition);
            if (now > 0 && budget == 0) pending.add(plan);
            discardUsedSurveys(plan);
        }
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

    private void resolve(World world, DistrictPlan plan, MilitarySites.Definition definition) {
        for (int i = 0; i < plan.districts.size(); i++) {
            Area area = plan.districts.get(i);
            if (area.status != WAITING) continue;
            if (area.parent >= 0) {
                int prior = plan.districts.get(area.parent).status;
                if (prior == WAITING) continue;
                if (prior == OMITTED) {
                    DistrictTerrain.omit(area, "no connection to completed planning district");
                    storage.markDirty();
                    continue;
                }
            }
            if (!plan.survey.keySet().containsAll(area.chunks)) continue;
            int x = plan.wx(area.box.midX(), area.box.midZ()), z = plan.wz(area.box.midX(), area.box.midZ());
            if (!plan.preview && world.villageCollectionObj != null
                    && world.villageCollectionObj.findNearestVillage(x, surface(plan.terrain(area.box.midX(), area.box.midZ())),
                    z, Math.max(area.box.w, area.box.d) / 2) != null) {
                DistrictTerrain.omit(area, "existing village");
            } else {
                DistrictTerrain.resolve(world, plan, area, i);
            }
            if (area.status == READY && area.parent >= 0 && i != plan.special
                    && plan.districts.get(area.parent).contours.length != 0 && !connectedToReadyDistrict(plan, area, i)) {
                DistrictTerrain.omit(area, "no usable street at the terraced district boundary");
            }
            if (i == plan.special && area.status == OMITTED) {
                SettlementCategory category = definition.category();
                plan.archetype = category == SettlementCategory.CITY ? SettlementArchetype.COMMERCIAL_CITY
                        : category == SettlementCategory.TOWN ? SettlementArchetype.MARKET_TOWN : SettlementArchetype.PERMANENT_BASE;
            }
            if (MilitaryConfig.diagnostics) FMLLog.info("[GVCO generation] %s %s %s at %d,%d%s", plan.homeland,
                    plan.archetype.id(), area.district, x, z, area.status == READY ? " ready" : " omitted: " + area.reason);
            storage.markDirty();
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

    private int construct(World world, DistrictPlan plan, MilitarySites.Definition definition, int budget) {
        int built = 0;
        for (Area area : plan.districts) {
            if (area.status != READY || area.complete()) continue;
            for (long key : area.chunks) {
                if (area.done.contains(key)) continue;
                Box chunkBox = new Box(cx(key) << 4, cz(key) << 4, 16, 16);
                if (!DistrictEarthworks.touchesWork(plan, area, chunkBox)) {
                    area.done.add(key);
                    storage.markDirty();
                    continue;
                }
                Chunk chunk = MilitarySites.residentChunk(world, cx(key), cz(key));
                if (chunk == null || !chunk.isTerrainPopulated) continue;
                if (built >= budget) return built;
                if (plan.stock == null) plan.stock = new MilitaryLoot.SiteStock(definition, plan.homeland);
                new DistrictBlocks(world, chunk, plan, area, plan.stock).build();
                area.done.add(key);
                plan.change++;
                built++;
                storage.markDirty();
            }
        }
        return built;
    }

    private void discardUsedSurveys(DistrictPlan plan) {
        if (plan.survey.keySet().removeIf(key -> {
            for (Area a : plan.districts) if (a.status != OMITTED && a.chunks.contains(key) && !a.done.contains(key)) return false;
            return true;
        })) storage.markDirty();
    }

    private void finish(World world, DistrictPlan plan, MilitarySites.Definition definition) {
        Area root = plan.districts.get(0);
        if (!root.complete()) return;
        int[] marker = plan.point(-4, markerGrade(plan) + 1, 0);
        WorldSavedData_Flag registry = WorldSavedData_Flag.get(world);
        UUID id = WorldSavedData_Flag.anchorId(world, marker[0], marker[1], marker[2]);
        Occupation post = registry.byId(id);
        Chunk anchor = MilitarySites.residentChunk(world, marker[0] >> 4, marker[2] >> 4);
        if (post == null) {
            if (plan.settlement != null || anchor == null) return;
            post = Occupation.generated(id, marker[0], marker[1], marker[2], plan.homeland, definition,
                    world.getTotalWorldTime(), definition.radius);
            post.modular(plan.archetype.id(), Math.min(definition.garrison, plan.personnel),
                    Math.min(definition.patrol, plan.personnel), plan.homeland);
            MilitarySites.configureRegion(world, post);
            applyFacilities(plan, post);
            post.setGeography("modular", footprints(plan));
            post.entrance = plan.point(0, DistrictPlanner.streetLevel(plan, root, 0, 2) + 1, 2);
            post.approach = plan.turn;
            if (!registry.register(post)) return;
            world.setBlock(marker[0], marker[1] - 1, marker[2], Blocks.stonebrick, 0, 2);
            world.setBlock(marker[0], marker[1], marker[2], post.campObj.campsBlock,
                    post.hasBeaconService() ? 0 : GVCBlockFlag.SITE_MARKER, 2);
            TileEntity tile = world.getTileEntity(marker[0], marker[1], marker[2]);
            if (tile instanceof TileEntityFlag) ((TileEntityFlag) tile).designate(post);
            FactionStandard.place(world, post, plan.turn, plan.point(-5, marker[1], 0), plan.point(-4, marker[1], -1));
            if (MilitaryConfig.diagnostics) FMLLog.info("[GVCO generation] Registered district settlement %s %s at %s,%s",
                    plan.archetype.id(), id, marker[0], marker[2]);
        } else if (plan.change > 0) {
            applyFacilities(plan, post);
            registry.updateGeography(post, "modular", footprints(plan));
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
                if (f == Family.TRENCH || f == Family.COVERED_TRENCH) station[1]--;
                if (f.parking() && plan.vehicles > 0) post.modularParking = true;
                if (f.guard() && post.initialDefensivePosts.size() < 32) post.initialDefensivePosts.add(station);
                if (f.residential()) {
                    residences.add(station);
                    housing += DistrictBlocks.design(plan, p, null).housing();
                }
                if (f == Family.PARK || f == Family.MARKET || f == Family.SQUARE || f.residential())
                    activities.add(p.use == Use.BUILDING ? entry : p.point(plan, p.width() / 2, entryY, 1));
                boolean main = i == 0 && a.core() == p;
                String role = main ? "quartermaster" : f.service();
                if (role.isEmpty() || post.traders().size() >= 8 || plan.homeland.isEmpty()
                        || MilitaryRelations.permanentlyHostile(plan.homeland) || MilitaryRelations.permanentlyHostile(post.faction())) continue;
                String key = main ? "main" : "district_" + i + "_" + n;
                if (post.trader(key) != null) continue;
                Occupation.TraderLocation location = new Occupation.TraderLocation(key, role);
                location.position(station);
                post.addTrader(location);
            }
        }
        post.footprint = Math.max(plan.districts.get(0).box.w / 2, post.footprint);
        post.civilianActivities = points(activities);
        post.civilianShelters = points(residences);
        post.modularHousing = Math.min(72, housing);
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
            int height = p.use == Use.BUILDING ? DistrictBlocks.design(plan, p, null).height() : 8;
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
        return root.contours.length == 0 ? plan.datum : DistrictPlanner.streetLevel(plan, root, -4, 0);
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
        DistrictPlan plan = byChunk.get(key(x >> 4, z >> 4));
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

    private void index(DistrictPlan plan) {
        sites.put(key(plan.x >> 4, plan.z >> 4), plan);
        for (long key : plan.reserved) byChunk.put(key, plan);
        if (plan.settlement != null) byId.put(plan.settlement, plan);
    }

    void read(NBTTagList rows) {
        for (int i = 0; i < rows.tagCount(); i++) {
            try {
                DistrictPlan plan = new DistrictPlan(rows.getCompoundTagAt(i));
                if (plan.reserved.stream().anyMatch(key -> accepts(key) || storage.hasLegacyPlan(key)))
                    throw new IllegalArgumentException("saved reservation intersects another construction plan");
                index(plan);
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
