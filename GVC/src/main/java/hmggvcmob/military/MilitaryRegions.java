package hmggvcmob.military;

import hmggvcmob.world.WorldSavedData_Flag;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.World;
import net.minecraft.world.WorldSavedData;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** Persistent original civilizations and encounter budgets. Current control is derived from the site's occupation record. */
public final class MilitaryRegions extends WorldSavedData {
    private static final String NAME = "gvcoRegions";
    private static final long SALT = 0x6CC2EDE31B3FD79EL;
    private static final int MAX_SURVEY_CACHE = 256;
    private final Map<Long, Region> regions = new LinkedHashMap<>();
    private final Map<Long, Region> surveys = new LinkedHashMap<Long, Region>(64, .75F, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<Long, Region> eldest) { return size() > MAX_SURVEY_CACHE; }
    };
    private int width;
    private final java.util.Set<Long> surveyedSites = new java.util.HashSet<>();

    public MilitaryRegions(String name) { super(name); }

    static MilitaryRegions get(World world) {
        MilitaryRegions data = (MilitaryRegions) world.perWorldStorage.loadData(MilitaryRegions.class, NAME);
        if (data == null) {
            data = new MilitaryRegions(NAME);
            world.perWorldStorage.setData(NAME, data);
        }
        if (data.width == 0) {
            data.width = MilitaryConfig.regionSize * 16;
            data.markDirty();
        }
        return data;
    }

    static boolean enabled(World world) {
        for (int dimension : MilitaryConfig.regionalDimensions) if (world.provider.dimensionId == dimension) return true;
        return false;
    }

    int width() { return width; }

    boolean siteSurveyed(int x, int z) { return surveyedSites.contains(key(x, z)); }

    boolean beginSite(int x, int z) {
        if (!surveyedSites.add(key(x, z))) return false;
        markDirty();
        return true;
    }

    long key(World world, int x, int z) {
        double phase = (world.getSeed() & 65535L) / 4096.0;
        double dx = warp(z, phase), dz = warp(x, phase + 7);
        return key((int)Math.floor((x + dx) / width), (int)Math.floor((z + dz) / width));
    }

    private double warp(int value, double phase) {
        return width * (.09 * Math.sin(value / (width * .29) + phase) + .035 * Math.sin(value / (width * .10) + phase));
    }

    java.util.Set<Long> within(World world, int x, int z, int radius) {
        java.util.Set<Long> found = new java.util.HashSet<>();
        double phase = (world.getSeed() & 65535L) / 4096.0;
        intersect(x, z, (long)radius * radius, x - radius, z - radius, x + radius, z + radius, phase, found);
        return found;
    }

    private void intersect(int x, int z, long distance, int x0, int z0, int x1, int z1, double phase,
                           java.util.Set<Long> found) {
        int nearX = Math.max(x0, Math.min(x1, x)), nearZ = Math.max(z0, Math.min(z1, z));
        long dx = nearX - x, dz = nearZ - z;
        if (dx * dx + dz * dz > distance) return;
        // Bound the warped coordinates with the maximum slope of both sine terms.
        int cx = x0 + (x1 - x0) / 2, cz = z0 + (z1 - z0) / 2;
        double wx = warp(cz, phase), wz = warp(cx, phase + 7);
        double rx = .661 * (z1 - cz), rz = .661 * (x1 - cx);
        int firstX = (int)Math.floor((x0 + wx - rx) / width), lastX = (int)Math.floor((x1 + wx + rx) / width);
        int firstZ = (int)Math.floor((z0 + wz - rz) / width), lastZ = (int)Math.floor((z1 + wz + rz) / width);
        if (firstX == lastX && firstZ == lastZ) {
            found.add(key(firstX, firstZ));
            return;
        }
        boolean complete = true;
        for (int ix = firstX; ix <= lastX && complete; ix++) for (int iz = firstZ; iz <= lastZ; iz++) {
            if (!found.contains(key(ix, iz))) { complete = false; break; }
        }
        if (complete) return;
        if (x1 - x0 >= z1 - z0) {
            intersect(x, z, distance, x0, z0, cx, z1, phase, found);
            intersect(x, z, distance, cx + 1, z0, x1, z1, phase, found);
        } else {
            intersect(x, z, distance, x0, z0, x1, cz, phase, found);
            intersect(x, z, distance, x0, cz + 1, x1, z1, phase, found);
        }
    }

    private static long key(int x, int z) { return ChunkCoordIntPair.chunkXZ2Int(x, z); }
    static int x(long key) { return (int)key; }
    static int z(long key) { return (int)(key >>> 32); }

    Region original(World world, long key) {
        Region existing = regions.get(key);
        return existing == null ? surveys.computeIfAbsent(key, id -> survey(world, id)) : existing;
    }

    Region establish(World world, long key) {
        Region existing = regions.get(key);
        if (existing != null) return existing;
        Region region = original(world, key);
        regions.put(key, region);
        surveys.remove(key);
        markDirty();
        return region;
    }

    private Region survey(World world, long key) {
        int cx = x(key) * width + width / 2, cz = z(key) * width + width / 2;
        String[] core = new String[9];
        int index = 0;
        for (int ox = -1; ox <= 1; ox++) for (int oz = -1; oz <= 1; oz++) {
            core[index++] = MilitarySites.biome(world, cx + ox * width / 3, cz + oz * width / 3);
        }
        String[] neighbours = {
                MilitarySites.biome(world, cx - width, cz), MilitarySites.biome(world, cx + width, cz),
                MilitarySites.biome(world, cx, cz - width), MilitarySites.biome(world, cx, cz + width)
        };
        String first = "", second = "";
        int best = 0, runnerUp = 0;
        for (String id : MilitaryRelations.factions()) {
            MilitaryRelations.Faction faction = MilitaryRelations.definition(id);
            if (!faction.enabled || faction.regionalWeight == 0 || MilitaryRelations.INDEPENDENT.equals(id)
                    || MilitaryRelations.permanentlyHostile(id) && MilitarySites.protectedStartingArea(cx, cz)) continue;
            java.util.List<String> biomes = Arrays.asList(faction.biomes);
            int affinity = 0;
            for (String biome : core) {
                if (biomes.contains(biome)) affinity += 12;
                else if (MilitarySites.eligible(id, biome)) affinity += 2;
            }
            if (affinity == 0) continue;
            for (String biome : neighbours) if (biomes.contains(biome)) affinity += MilitaryConfig.influenceStrength / 16;
            int roll = 65 + MilitarySites.random(world, x(key), z(key), SALT ^ id.hashCode()).nextInt(81);
            if (MilitaryRelations.permanentlyHostile(id)
                    && MilitarySites.random(world, x(key), z(key), ~SALT).nextInt(13) == 0) roll *= 7;
            int score = affinity * faction.regionalWeight * roll;
            if (score > best) {
                second = first;
                runnerUp = best;
                first = id;
                best = score;
            } else if (score > runnerUp) {
                second = id;
                runnerUp = score;
            }
        }
        String authored = MilitarySites.authoredFaction(world, cx, cz);
        if (authored != null) first = authored;
        return new Region(first, second, core[4]);
    }

    Control control(World world, long key) {
        Region region = original(world, key);
        Map<Power, Integer> influence = new LinkedHashMap<>();
        Map<Power, Integer> logistics = new LinkedHashMap<>();
        Power nativePower = new Power(region.civilization, null);
        if (!nativePower.faction.isEmpty()) influence.put(nativePower, 8);
        int cx = x(key) * width + width / 2, cz = z(key) * width + width / 2, radius = width * 5 / 8 + 1;
        boolean contested = false;
        for (Occupation site : WorldSavedData_Flag.get(world).inBounds(cx - radius, cz - radius, cx + radius, cz + radius)) {
            if (!site.isRegionalSite() || key(world, site.flagPos[0], site.flagPos[2]) != key) continue;
            contested |= site.attacked;
            if (!site.occupied() || site.faction().isEmpty()) continue;
            Power power = new Power(site.faction(), site.owner);
            int strength = site.regionalValue();
            if (site.occupiedSince > 0 && world.getTotalWorldTime() - site.occupiedSince < 2400) strength = Math.max(1, strength / 2);
            else logistics.merge(power, site.logisticalValue(), Integer::sum);
            influence.merge(power, strength, Integer::sum);
        }
        Power controller = nativePower;
        int highest = influence.getOrDefault(controller, 0);
        for (Map.Entry<Power, Integer> entry : influence.entrySet()) {
            int strength = entry.getValue();
            if (strength > highest || strength == highest && entry.getKey().sortKey().compareTo(controller.sortKey()) < 0
                    && !controller.equals(nativePower)) {
                controller = entry.getKey();
                highest = strength;
            }
        }
        for (Map.Entry<Power, Integer> entry : influence.entrySet()) {
            if (!entry.getKey().equals(controller) && entry.getValue() * 2 >= highest && controller.opposes(entry.getKey())) contested = true;
        }
        return new Control(region, controller, influence, contested, logistics.getOrDefault(controller, 0));
    }

    boolean spend(World world, long key, int amount) {
        Region region = establish(world, key);
        long now = world.getTotalWorldTime();
        int budget = populationLimit(world, key);
        if (region.lastSupply < 0) {
            region.lastSupply = now;
            region.manpower = budget;
            markDirty();
        } else if (now - region.lastSupply >= 100) {
            int support = Math.min(8, control(world, key).logistics);
            int spacing = Math.max(40, MilitaryConfig.regionalSupplyInterval * 8 / (8 + support));
            long credits = (now - region.lastSupply) / spacing;
            if (credits > 0) {
                region.manpower = (int)Math.min(budget, region.manpower + credits);
                region.lastSupply += credits * spacing;
                markDirty();
            }
        }
        if (region.manpower < amount) return false;
        region.manpower -= amount;
        markDirty();
        return true;
    }

    int populationLimit(World world, long key) {
        return populationLimit(original(world, key));
    }

    private static int populationLimit(Region region) {
        int limit = MilitaryConfig.regionalPopulation;
        return MilitaryRelations.CINDER.equals(region.civilization) ? Math.min(192, limit + limit / 2) : limit;
    }

    void restoreManpower(long key, int amount) {
        if (amount <= 0) return;
        Region region = regions.get(key);
        region.manpower = Math.min(populationLimit(region), region.manpower + amount);
        markDirty();
    }

    static final class Region {
        final String civilization, neighbour, biome;
        long lastSupply = -1, nextPatrol, nextRaid, nextVehicle;
        int manpower;
        Region(String civilization, String neighbour, String biome) {
            this.civilization = civilization;
            this.neighbour = neighbour;
            this.biome = biome;
        }
    }

    static final class Power {
        final String faction;
        final UUID owner;
        Power(String faction, UUID owner) { this.faction = faction; this.owner = owner; }
        String sortKey() { return faction + (owner == null ? "" : owner.toString()); }
        boolean opposes(Power other) {
            if (MilitaryRelations.atWar(faction, other.faction)) return true;
            if (owner != null && other.owner != null) return !owner.equals(other.owner);
            return owner != null && MilitaryRelations.hostileToPlayer(owner, other.faction)
                    || other.owner != null && MilitaryRelations.hostileToPlayer(other.owner, faction);
        }
        @Override public int hashCode() { return 31 * faction.hashCode() + (owner == null ? 0 : owner.hashCode()); }
        @Override public boolean equals(Object other) {
            return other instanceof Power && faction.equals(((Power)other).faction) && java.util.Objects.equals(owner, ((Power)other).owner);
        }
    }

    static final class Control {
        final Region original;
        final Power controller;
        final Map<Power, Integer> influence;
        final boolean contested;
        final int logistics;
        Control(Region original, Power controller, Map<Power, Integer> influence, boolean contested, int logistics) {
            this.original = original;
            this.controller = controller;
            this.influence = influence;
            this.contested = contested;
            this.logistics = logistics;
        }
    }

    @Override public void readFromNBT(NBTTagCompound root) {
        width = Math.max(192, Math.min(8192, root.getInteger("Width")));
        regions.clear();
        surveys.clear();
        surveyedSites.clear();
        int[] sites = root.getIntArray("Sites");
        for (int i = 0; i + 1 < sites.length; i += 2) surveyedSites.add(key(sites[i], sites[i + 1]));
        NBTTagList entries = root.getTagList("Regions", 10);
        for (int i = 0; i < entries.tagCount(); i++) {
            NBTTagCompound tag = entries.getCompoundTagAt(i);
            Region region = new Region(tag.getString("Civilization"), tag.getString("Neighbour"), tag.getString("Biome"));
            region.lastSupply = tag.hasKey("LastSupply") ? tag.getLong("LastSupply") : -1;
            region.manpower = tag.getInteger("Manpower");
            region.nextPatrol = tag.getLong("NextPatrol");
            region.nextRaid = tag.getLong("NextRaid");
            region.nextVehicle = tag.getLong("NextVehicle");
            regions.put(tag.getLong("Key"), region);
        }
    }

    @Override public void writeToNBT(NBTTagCompound root) {
        root.setInteger("Width", width);
        int[] sites = new int[surveyedSites.size() * 2];
        int i = 0;
        for (long key : surveyedSites) {
            sites[i++] = x(key);
            sites[i++] = z(key);
        }
        root.setIntArray("Sites", sites);
        NBTTagList entries = new NBTTagList();
        for (Map.Entry<Long, Region> entry : regions.entrySet()) {
            Region region = entry.getValue();
            NBTTagCompound tag = new NBTTagCompound();
            tag.setLong("Key", entry.getKey());
            tag.setString("Civilization", region.civilization);
            tag.setString("Neighbour", region.neighbour);
            tag.setString("Biome", region.biome);
            tag.setLong("LastSupply", region.lastSupply);
            tag.setInteger("Manpower", region.manpower);
            tag.setLong("NextPatrol", region.nextPatrol);
            tag.setLong("NextRaid", region.nextRaid);
            tag.setLong("NextVehicle", region.nextVehicle);
            entries.appendTag(tag);
        }
        root.setTag("Regions", entries);
    }
}
