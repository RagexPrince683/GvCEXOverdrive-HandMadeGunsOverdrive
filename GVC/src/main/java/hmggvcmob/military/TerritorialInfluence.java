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

    public static final class Area {
        public final Power controller;
        public final Map<Power, Integer> influence;
        public final boolean contested, friendlyOverlap, isolated;

        private Area(Power controller, Map<Power, Integer> influence, boolean contested, boolean friendlyOverlap, boolean isolated) {
            this.controller = controller;
            this.influence = Collections.unmodifiableMap(influence);
            this.contested = contested;
            this.friendlyOverlap = friendlyOverlap;
            this.isolated = isolated;
        }
    }

    public static Area at(World world, int x, int z) {
        MilitaryRegions regions = MilitaryRegions.enabled(world) ? MilitaryRegions.get(world) : null;
        String homeland = regions == null ? "" : regions.original(world, regions.key(world, x, z)).civilization;
        return at(world, x, z, homeland);
    }

    static Area at(World world, int x, int z, String homeland) {
        WorldSavedData_Flag registry = WorldSavedData_Flag.get(world);
        Occupation local = registry.atOccupiedTerritory(x + .5, z + .5);
        Power direct = local != null && projects(local) ? power(local) : null;
        Map<Power, Integer> influence = new LinkedHashMap<>();
        Map<Power, Integer> control = new LinkedHashMap<>();
        Map<Power, Integer> positions = new LinkedHashMap<>();
        for (Occupation site : registry.influenceCandidates(x, z, maximumReach())) {
            if (!projects(site)) continue;
            int base = radius(site);
            int radius = homeland.equals(site.faction()) ? base
                    : base * MilitaryRelations.definition(site.faction()).frontierReachPercent / 100;
            long dx = (long)x - site.flagPos[0], dz = (long)z - site.flagPos[2];
            long distance = dx * dx + dz * dz;
            if (radius == 0 || distance >= (long)radius * radius) continue;
            Power power = power(site);
            double fraction = Math.sqrt(distance) / radius;
            int score = Math.max(1, (int)Math.round(weight(site) * (1 - fraction)));
            influence.merge(power, score, Integer::sum);
            positions.merge(power, 1, Integer::sum);
            int controlReach = Math.min(base, radius) / 2;
            if (distance <= (long)controlReach * controlReach) control.merge(power, score, Integer::sum);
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
        Power controller = direct;
        if (!contested && controller == null) {
            int highest = 0;
            for (Map.Entry<Power, Integer> entry : control.entrySet()) {
                int strength = entry.getValue();
                if (strength > highest) controller = entry.getKey();
                else if (strength == highest) controller = null;
                highest = Math.max(highest, strength);
            }
        }
        return new Area(controller, influence, contested, friendly, controller != null && !friendly && !contested);
    }

    static Power power(Occupation site) { return new Power(site.faction(), site.owner); }

    private static boolean projects(Occupation site) {
        return site.occupied() && MilitaryRelations.available(site.faction())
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
