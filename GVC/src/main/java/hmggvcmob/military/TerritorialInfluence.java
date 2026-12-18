package hmggvcmob.military;

import hmggvcmob.world.WorldSavedData_Flag;
import net.minecraft.world.World;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** Operational territory derived from the world's registered settlements. Query on the server thread. */
public final class TerritorialInfluence {
    private TerritorialInfluence() {}

    public static final class Power {
        public final String faction;
        public final UUID owner;

        public Power(String faction, UUID owner) {
            this.faction = faction;
            this.owner = MilitaryRelations.INDEPENDENT.equals(faction) ? owner : null;
        }

        public boolean opposes(Power other) {
            if (equals(other)) return false;
            if (MilitaryRelations.atWar(faction, other.faction)) return true;
            if (owner != null && other.owner != null) return true;
            return owner != null && MilitaryRelations.hostileToPlayer(owner, other.faction)
                    || other.owner != null && MilitaryRelations.hostileToPlayer(other.owner, faction);
        }

        boolean friendly(Power other) {
            return equals(other) || !opposes(other) && MilitaryRelations.factionRelation(faction, other.faction) > 0;
        }

        @Override public int hashCode() { return 31 * faction.hashCode() + (owner == null ? 0 : owner.hashCode()); }
        @Override public boolean equals(Object other) {
            if (!(other instanceof Power)) return false;
            Power power = (Power)other;
            return faction.equals(power.faction) && java.util.Objects.equals(owner, power.owner);
        }
    }

    /** Political status and lawful routine jurisdiction, independent of available military resources. */
    public static class Political {
        public final Power sovereignty;
        public final Power controller;
        public final Power jurisdiction;
        public final boolean noMansLand;
        public final Occupation site;

        private Political(Power sovereignty, Power controller, boolean noMansLand, Occupation site) {
            this.sovereignty = sovereignty;
            this.controller = controller;
            jurisdiction = controller == null ? sovereignty : controller;
            this.noMansLand = noMansLand;
            this.site = site;
        }
    }

    public static final class Area extends Political {
        public final Map<Power, Integer> influence;
        public final boolean contested, friendlyOverlap, isolated;
        public final Occupation support;

        private Area(Political political, Map<Power, Integer> influence, boolean contested, boolean friendlyOverlap, Occupation support) {
            super(political.sovereignty, political.controller, political.noMansLand, political.site);
            this.influence = Collections.unmodifiableMap(influence);
            this.contested = contested;
            this.friendlyOverlap = friendlyOverlap;
            this.isolated = political.controller != null && !friendlyOverlap && !contested;
            this.support = support;
        }
    }

    public static Area at(World world, int x, int z) {
        return at(world, x, z, MilitaryRegions.enabled(world) ? MilitaryRegions.sovereignty(world, x, z) : null);
    }

    static Area at(World world, int x, int z, MilitaryRegions.Sovereignty sovereignty) {
        boolean physical = world.provider.dimensionId == 0 && AtlasTerrain.get(world).noMansLand(x, z);
        return at(world, x, z, sovereignty, physical, true);
    }

    static Political political(World world, int x, int z, MilitaryRegions.Sovereignty region, boolean physicalNoMansLand) {
        Occupation local = occupiedSite(world, x, z);
        Power direct = local == null ? null : power(local);
        boolean neutral = NoMansLand.physicalAt(world, x, z, physicalNoMansLand)
                || region != null && NoMansLand.separator(world, MilitaryRegions.get(world), x, z, region.key, region.civilization);
        return new Political(neutral || region == null ? null : region.authority, direct, neutral, local);
    }

    static boolean permitsPatrol(World world, long origin, Power patrol, UUID pocket, int x, int z) {
        MilitaryRegions regions = MilitaryRegions.get(world);
        long key = regions.key(world, x, z);
        if (pocket == null && key != origin) return false;
        if (!MilitaryRegions.enabled(world)) return true;
        Occupation local = occupiedSite(world, x, z);
        if (pocket != null) return local != null && pocket.equals(local.id) && patrol.equals(power(local));
        if (local != null) return patrol.equals(power(local));
        MilitaryRegions.Region original = regions.original(world, key);
        return !NoMansLand.contestedAt(world, x, z) && !NoMansLand.separator(world, regions, x, z, key, original.civilization)
                && patrol.equals(regions.authority(world, key, original));
    }

    private static Occupation occupiedSite(World world, int x, int z) {
        return WorldSavedData_Flag.get(world).atOccupiedFootprint(x + .5, z + .5, TerritorialInfluence::projects);
    }

    static Area at(World world, int x, int z, MilitaryRegions.Sovereignty region, boolean physicalNoMansLand, boolean includeSupport) {
        Political political = political(world, x, z, region, physicalNoMansLand);
        String homeland = region == null ? "" : region.civilization;
        WorldSavedData_Flag registry = WorldSavedData_Flag.get(world);
        Map<Power, Integer> influence = new LinkedHashMap<>();
        Map<Power, Integer> positions = new LinkedHashMap<>();
        for (Occupation site : registry.influenceCandidates(x, z, maximumReach() + 544)) {
            if (!projects(site)) continue;
            int base = radius(site);
            int radius = homeland.equals(site.faction()) ? base
                    : base * MilitaryRelations.definition(site.faction()).frontierReachPercent / 100;
            long distance = site.developmentDistance(x, z);
            if (radius == 0 || distance >= (long)radius * radius) continue;
            Power power = power(site);
            double fraction = Math.sqrt(distance) / radius;
            int score = Math.max(1, (int)Math.round(weight(site) * (1 - fraction)));
            influence.merge(power, score, Integer::sum);
            positions.merge(power, 1, Integer::sum);
        }
        boolean contested = false, friendly = false;
        for (Map.Entry<Power, Integer> entry : positions.entrySet()) {
            friendly |= entry.getValue() > 1;
            for (Power other : positions.keySet()) {
                if (entry.getKey().equals(other)) continue;
                contested |= entry.getKey().opposes(other);
                friendly |= entry.getKey().friendly(other);
            }
        }
        Occupation support = null;
        if (includeSupport && political.jurisdiction != null) {
            MilitaryRegions regions = MilitaryRegions.get(world);
            if (political.site != null && regions.stationSupportsPatrol(world, political.site)) support = political.site;
            else if (region != null) support = regions.patrolSource(world, region.key, x, z,
                    political.jurisdiction, political.jurisdiction.equals(region.authority));
        }
        return new Area(political, influence, contested, friendly, support);
    }

    static Power power(Occupation site) { return new Power(site.faction(), site.owner); }

    private static boolean projects(Occupation site) {
        return site.occupied() && !site.campObj.isRaidType && !site.campObj.isOneTime && MilitaryRelations.available(site.faction())
                && (!MilitaryRelations.INDEPENDENT.equals(site.faction()) || site.owner != null);
    }

    private static int radius(Occupation site) {
        switch (site.category()) {
            case CITY: return MilitaryConfig.cityInfluence;
            case TOWN: return MilitaryConfig.townInfluence;
            case LARGE_FORTIFIED_POSITION: return MilitaryConfig.largeFortInfluence;
            case SMALL_FORTIFIED_POSITION: return MilitaryConfig.smallFortInfluence;
            default:
                switch (SiteSignificance.of(site)) {
                    case PORT: case BASE: return MilitaryConfig.majorInstallationInfluence;
                    case FOB: case INDUSTRY: return MilitaryConfig.installationInfluence;
                    default: return MilitaryConfig.minorInstallationInfluence;
                }
        }
    }

    private static int weight(Occupation site) {
        switch (site.category()) {
            case CITY: return 32;
            case TOWN: return 20;
            case MILITARY_INSTALLATION: return 24;
            case LARGE_FORTIFIED_POSITION: return 16;
            default: return 8;
        }
    }

    private static int maximumReach() {
        return 2 * Math.max(Math.max(MilitaryConfig.smallFortInfluence, MilitaryConfig.largeFortInfluence),
                Math.max(Math.max(MilitaryConfig.townInfluence, MilitaryConfig.cityInfluence),
                        Math.max(MilitaryConfig.minorInstallationInfluence,
                                Math.max(MilitaryConfig.installationInfluence, MilitaryConfig.majorInstallationInfluence))));
    }

}
