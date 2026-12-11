package hmggvcmob.military;

import hmggvcmob.world.WorldSavedData_Flag;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.World;
import net.minecraft.world.WorldSavedData;

import java.util.LinkedHashMap;
import java.util.Map;

/** Persistent original civilizations and encounter budgets. Current control is derived from the site's occupation record. */
public final class MilitaryRegions extends WorldSavedData {
    private static final String NAME = "gvcoRegions";
    private static final long SALT = 0x6CC2EDE31B3FD79EL;
    // Real region X coordinates use fewer than 30 bits across the Minecraft world.
    private static final int NEW_GRID = 1 << 30;
    private static final int MAX_SURVEY_CACHE = 256;
    private final Map<Long, Region> regions = new LinkedHashMap<>();
    private final Map<Long, Region> surveys = new LinkedHashMap<Long, Region>(64, .75F, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<Long, Region> eldest) { return size() > MAX_SURVEY_CACHE; }
    };
    private int width, expansionWidth;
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
        if (data.expansionWidth == 0) {
            data.expansionWidth = MilitaryConfig.regionSize * 16;
            data.markDirty();
        }
        return data;
    }

    static boolean enabled(World world) {
        for (int dimension : MilitaryConfig.regionalDimensions) if (world.provider.dimensionId == dimension) return true;
        return false;
    }

    int width() { return width; }
    int width(long key) { return newGrid(key) ? expansionWidth : width; }
    int centerX(long key) { return x(key) * width(key) + width(key) / 2; }
    int centerZ(long key) { return z(key) * width(key) + width(key) / 2; }

    boolean siteSurveyed(int x, int z) { return surveyedSites.contains(key(x, z)); }

    boolean beginSite(int x, int z) {
        if (!surveyedSites.add(key(x, z))) return false;
        markDirty();
        return true;
    }

    long key(World world, int x, int z) {
        long original = gridKey(world, x, z, width, 0);
        if (width == expansionWidth || regions.containsKey(original)) return original;
        return gridKey(world, x, z, expansionWidth, NEW_GRID);
    }

    private static long gridKey(World world, int x, int z, int width, int namespace) {
        double phase = (world.getSeed() & 65535L) / 4096.0;
        double dx = warp(z, phase, width), dz = warp(x, phase + 7, width);
        return key((int)Math.floor((x + dx) / width) ^ namespace, (int)Math.floor((z + dz) / width));
    }

    private static double warp(int value, double phase, int width) {
        return width * (.09 * Math.sin(value / (width * .29) + phase) + .035 * Math.sin(value / (width * .10) + phase));
    }

    private static long key(int x, int z) { return ChunkCoordIntPair.chunkXZ2Int(x, z); }
    private static boolean newGrid(long key) {
        int rawX = (int)key;
        return ((rawX ^ (rawX >> 1)) & NEW_GRID) != 0;
    }

    static int x(long key) { return newGrid(key) ? (int)key ^ NEW_GRID : (int)key; }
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
        int width = width(key), cx = centerX(key), cz = centerZ(key);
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
            int center = MilitarySites.homelandAffinity(faction, core[4]);
            if (center == 0) continue;
            int affinity = center * 2;
            for (String biome : core) affinity += MilitarySites.homelandAffinity(faction, biome);
            for (String biome : neighbours) {
                affinity += MilitarySites.homelandAffinity(faction, biome) * MilitaryConfig.influenceStrength / 200;
            }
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

    int logistics(World world, long key, TerritorialInfluence.Power power) {
        int cx = centerX(key), cz = centerZ(key), reach = width(key) * 5 / 8 + 1;
        long now = world.getTotalWorldTime();
        Map<TerritorialInfluence.Power, Integer> support = new LinkedHashMap<>();
        for (Occupation site : WorldSavedData_Flag.get(world).inBounds(cx - reach, cz - reach, cx + reach, cz + reach)) {
            if (!site.isRegionalSite() || !site.occupied() || site.faction().isEmpty()
                    || site.occupiedSince > 0 && now - site.occupiedSince < 2400
                    || key(world, site.flagPos[0], site.flagPos[2]) != key) continue;
            TerritorialInfluence.Power holder = TerritorialInfluence.power(site);
            if (power == null || power.equals(holder)) support.merge(holder, site.logisticalValue(), Integer::sum);
        }
        int available = 0;
        for (int value : support.values()) available = Math.max(available, value);
        return available;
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
            int support = Math.min(8, logistics(world, key, null));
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

    @Override public void readFromNBT(NBTTagCompound root) {
        width = Math.max(192, Math.min(8192, root.getInteger("Width")));
        expansionWidth = root.hasKey("ExpansionWidth") ? Math.max(192, Math.min(8192, root.getInteger("ExpansionWidth"))) : 0;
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
        root.setInteger("ExpansionWidth", expansionWidth);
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
