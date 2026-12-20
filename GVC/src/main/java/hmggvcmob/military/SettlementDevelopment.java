package hmggvcmob.military;

import net.minecraft.world.World;
import net.minecraftforge.common.config.Configuration;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

import static hmggvcmob.military.ModularBuildings.Family;

/** Geographic development uses the founding regions, independently of current political influence. */
final class SettlementDevelopment {
    enum Zone { FRONTIER, TRANSITION, INTERIOR, HEARTLAND }
    enum District { CIVIC, MARKET, ROWS, COURTS, GARDENS, CAMPUS, WORKS, FREIGHT, FARMS,
        ADMIN, BARRACKS, MOTOR, AIR, WATER, COMMON, FORT, BUSINESS, SUBURB, TRANSPORT }
    enum Grammar { BRICK, BOARD, TIMBER, IMPERIAL, SHADE, GALLERY, REGIONAL, FRAME, BASTION,
        AZHAR, QADIR, LIANSHENG, MAHARLIKA }

    static int scale = 100, extent = 288, exceptions = 8, detail = 2, furnishing = 2, landscape = 2, work = 2;
    static int earthworkWidth = 6, earthworkLimit = 12;
    static int networkExtent = 640;
    private static int frontierDepth = 12, transitionDepth = 25, heartlandDepth = 38;
    private static int remoteRuins = 16, frontierRuins = 3, interiorRuins = 1;
    private static final Map<String, Profile> profiles = new LinkedHashMap<>();
    private static final Profile fallback = new Profile(Grammar.REGIONAL, 100, 100, 100, 100, 100,
            "CIVIC,MARKET,GARDENS,WORKS", "", "");

    static void load(Configuration config) {
        String section = "Military.Settlements.Development";
        frontierDepth = config.getInt("frontierDepthPercent", section, 12, 0, 25, "Distance to a land boundary, as a percentage of homeland width.");
        transitionDepth = config.getInt("transitionDepthPercent", section, 25, frontierDepth, 40, "Outer limit of transitional development.");
        heartlandDepth = config.getInt("heartlandDepthPercent", section, 38, transitionDepth, 60, "Minimum regional depth for concentrated development.");
        remoteRuins = config.getInt("unclaimedDevelopmentPercent", section, 16, 0, 100, "Chance to retain a development candidate in unclaimed territory.");
        frontierRuins = config.getInt("frontierRuinsPercent", section, 3, 0, 100, "Chance for a new frontier installation candidate to be abandoned.");
        interiorRuins = config.getInt("interiorRuinsPercent", section, 1, 0, 100, "Chance for a new interior installation candidate to be abandoned.");
        scale = config.getInt("ordinaryScalePercent", section, 100, 75, 125, "Changes district dimensions and available building footprints.");
        extent = config.getInt("maximumExtentBlocks", section, 288, 96, 384, "Maximum ordinary or exceptional settlement extent, outside authored placements.");
        networkExtent = config.getInt("maximumNetworkExtentBlocks", section, 640, 96, 1024,
                "Maximum connected civilian development extent. Individual district and facility grading remains limited by maximumExtentBlocks.");
        exceptions = config.getInt("exceptionalBuildingPercent", section, 8, 0, 100, "Chance for a suitably large parcel to carry an exceptional building.");
        detail = config.getInt("exteriorDetail", section, 2, 0, 2, "Exterior component detail for new buildings.");
        furnishing = config.getInt("furnishingDetail", section, 2, 0, 2, "Interior fixture detail for new buildings.");
        landscape = config.getInt("landscapeDetail", section, 2, 0, 2, "Landscaping detail for new parcels.");
        earthworkWidth = config.getInt("earthworkTransitionBlocks", section, 6, 0, 12,
                "Maximum terrain transition around a new developed surface. Zero selects the prior grading behavior.");
        earthworkLimit = config.getInt("earthworkCutFillBlocks", section, 12, 4, 20,
                "Maximum vertical cut or fill for engineered terraces and specialized pavement.");
        work = config.getInt("constructionChunksPerTick", section, 2, 1, 8, "Maximum architectural chunk slices constructed per world tick.");
        profiles.clear();
        profile(config, section, "maritime", Grammar.BRICK, 108, 120, 90, 175, 65,
                "MARKET,ROWS,WATER,COURTS,FREIGHT,CIVIC", "COASTAL_CITY=260,FISHING_VILLAGE=160,NAVAL_BASE=180",
                "WATERFRONT_MARKET=200,MIXED_USE=145,WAREHOUSE=150");
        profile(config, section, "boreal", Grammar.BOARD, 110, 118, 115, 75, 110,
                "COURTS,WORKS,CAMPUS,GARDENS,CIVIC,FREIGHT", "INDUSTRIAL_CITY=235,GARRISON_CITY=145",
                "APARTMENTS=190,FACTORY=180,FREIGHT_YARD=135,TOWNHOUSE=45");
        profile(config, section, "northline", Grammar.TIMBER, 90, 75, 92, 120, 115,
                "GARDENS,ROWS,COMMON,WORKS,CIVIC,FARMS", "HAMLET=140,FISHING_VILLAGE=140,COMMERCIAL_CITY=75",
                "COTTAGE=145,LIBRARY=140,TOWER_BLOCK=0,APARTMENTS=65");
        profile(config, section, "orkhon", Grammar.IMPERIAL, 105, 125, 123, 55, 115,
                "CIVIC,COURTS,ADMIN,GARDENS,FARMS,MARKET", "GARRISON_CITY=200,FARM_TOWN=135,NAVAL_BASE=40",
                "TOWN_HALL=180,HEADQUARTERS=170,TOWER_BLOCK=35");
        profile(config, section, "dunewatch", Grammar.SHADE, 104, 100, 100, 70, 70,
                "COURTS,ROWS,MARKET,CIVIC,GARDENS,COMMON", "MARKET_TOWN=150,FARM_TOWN=55,COMMERCIAL_CITY=155",
                "MARKET=145,TOWNHOUSE=140,TOWER_BLOCK=35");
        profile(config, section, "crossroads", Grammar.GALLERY, 101, 110, 83, 105, 130,
                "MARKET,FREIGHT,ROWS,GARDENS,FARMS,CIVIC", "COMMERCIAL_CITY=170,MARKET_TOWN=165,LOGISTICS_DEPOT=160",
                "MARKET=170,MIXED_USE=140,WAREHOUSE=150");
        profile(config, section, "insurgency", Grammar.REGIONAL, 90, 65, 118, 55, 145,
                "GARDENS,FARMS,MARKET,WORKS,COMMON,ROWS", "FRONTIER_TOWN=190,FARM_TOWN=160,FORWARD_BASE=180,AIRFIELD=45",
                "FARMHOUSE=155,WORKSHOP=155,TOWER_BLOCK=0");
        profile(config, section, "free_company", Grammar.FRAME, 98, 84, 130, 90, 68,
                "WORKS,FREIGHT,MARKET,MOTOR,ROWS,CAMPUS", "INDUSTRIAL_CITY=170,LOGISTICS_DEPOT=210,ARMORED_BASE=165",
                "GARAGE=175,WORKSHOP=170,OFFICE=140");
        profile(config, section, "cinder_raiders", Grammar.BASTION, 105, 0, 155, 0, 0,
                "FORT,WORKS,MOTOR,BARRACKS,ADMIN", "AIRFIELD=0,HELICOPTER_BASE=0,NAVAL_BASE=0,ENCAMPMENT=55,FORTIFIED_COMPLEX=250",
                "BUNKER=180,ARMORY=160,FACTORY=180");
        profile(config, section, "azhar", Grammar.AZHAR, 100, 100, 100, 70, 85,
                "COURTS,MARKET,CIVIC,GARDENS,WORKS", "", "TOWNHOUSE=145,MARKET=150");
        profile(config, section, "qadir", Grammar.QADIR, 100, 100, 100, 95, 75,
                "MARKET,ROWS,CIVIC,ADMIN,WORKS", "", "STORE=140,INN=145,HEADQUARTERS=140");
        profile(config, section, "meridian", Grammar.BRICK, 108, 120, 90, 165, 70,
                "ROWS,BUSINESS,FREIGHT,WATER,WORKS", "INDUSTRIAL_PORT=180,COMMERCIAL_CITY=145",
                "TOWNHOUSE=185,MIXED_USE=165,OFFICE_TOWER=130,WAREHOUSE=155");
        profile(config, section, "liansheng", Grammar.LIANSHENG, 100, 110, 100, 100, 95,
                "CAMPUS,COURTS,ROWS,WORKS,CIVIC", "", "COMMUNITY_HALL=145,SCHOOL=140,MARKET=145");
        profile(config, section, "maharlika", Grammar.MAHARLIKA, 100, 100, 100, 130, 100,
                "ROWS,GARDENS,MARKET,WATER,CIVIC", "", "FARMHOUSE=140,WATERFRONT_MARKET=145,OFFICE=125");
        for (String entry : config.getStringList("profileAliases", section, new String[0],
                "Reuse a founding culture's development profile for a custom faction with custom_faction=founding_faction.")) {
            String[] pair = entry.trim().split("=", 2);
            if (pair.length != 2) continue;
            String faction = pair[0].trim(), origin = pair[1].trim();
            if (MilitaryRelations.validId(faction) && !profiles.containsKey(faction) && profiles.containsKey(origin))
                profiles.put(faction, profiles.get(origin));
        }
    }

    private static void profile(Configuration config, String section, String id, Grammar grammar,
                                int scale, int urban, int military, int coastal, int rural,
                                String districts, String archetypes, String families) {
        section += "." + id;
        profiles.put(id, new Profile(grammar,
                config.getInt("scalePercent", section, scale, 65, 135, "Typical building and district scale."),
                config.getInt("urbanWeight", section, urban, 0, 250, "Relative city development weight."),
                config.getInt("militaryWeight", section, military, 0, 250, "Relative installation and fort development weight."),
                config.getInt("coastalWeight", section, coastal, 0, 250, "Relative coastal development weight."),
                config.getInt("ruralWeight", section, rural, 0, 250, "Relative agricultural and rural development weight."),
                config.getString("districts", section, districts, "Ordered optional districts. Entries can use name=weight, with zero excluding a district."),
                config.getString("archetypeWeights", section, archetypes, "Comma separated archetype=weight overrides. Zero excludes an archetype."),
                config.getString("buildingWeights", section, families, "Comma separated building family=weight overrides. Zero excludes optional buildings.")));
    }

    static Profile profile(String homeland) { return profiles.getOrDefault(homeland, fallback); }

    static Zone zone(World world, MilitaryRegions regions, long key, String faction, int x, int z) {
        int width = regions.width(key);
        int reach = Math.min(width * heartlandDepth / 100, 768);
        int step = Math.max(5, Math.min(24, width / 40));
        int depth = reach;
        for (int az = -1; az <= 1; az++) for (int ax = -1; ax <= 1; ax++) {
            if (ax == 0 && az == 0) continue;
            double distanceFactor = ax != 0 && az != 0 ? Math.sqrt(2) : 1;
            for (int radius = step; radius * distanceFactor < depth; radius += step) {
                int sx = x + ax * radius, sz = z + az * radius;
                long other = regions.key(world, sx, sz);
                if (other == key) continue;
                String biome = MilitarySites.biome(world, sx, sz);
                if ("ocean".equals(biome)) break;
                if ("river".equals(biome)) continue;
                if (!faction.isEmpty() && faction.equals(regions.original(world, other).civilization)) break;
                depth = (int) (radius * distanceFactor);
                break;
            }
        }
        int normalized = depth == reach ? heartlandDepth : depth * 100 / width;
        if (normalized < frontierDepth) return Zone.FRONTIER;
        if (normalized < transitionDepth) return Zone.TRANSITION;
        if (normalized < heartlandDepth) return Zone.INTERIOR;
        return Zone.HEARTLAND;
    }

    static int ruins(Zone zone, boolean unclaimed) {
        if (unclaimed) return remoteRuins;
        return zone == Zone.FRONTIER || zone == Zone.TRANSITION ? frontierRuins : interiorRuins;
    }

    static final class Profile {
        final Grammar grammar;
        final int scale, urban, military, coastal, rural;
        final Map<District, Integer> districts = new LinkedHashMap<>();
        final Map<SettlementArchetype, Integer> archetypes = new EnumMap<>(SettlementArchetype.class);
        final Map<Family, Integer> families = new EnumMap<>(Family.class);

        Profile(Grammar grammar, int scale, int urban, int military, int coastal, int rural,
                String districts, String archetypes, String families) {
            this.grammar = grammar;
            this.scale = scale; this.urban = urban; this.military = military; this.coastal = coastal; this.rural = rural;
            weights(this.districts, District.class, districts);
            weights(this.archetypes, SettlementArchetype.class, archetypes);
            weights(this.families, Family.class, families);
        }

        int family(Family family) {
            return MilitaryConfig.modularDisabledFamilies.contains(family.id()) ? 0 : families.getOrDefault(family, 100);
        }

        District district(Random random, java.util.Set<District> placed) {
            int total = 0;
            for (Map.Entry<District, Integer> row : districts.entrySet()) if (!placed.contains(row.getKey())) total += row.getValue();
            if (total == 0) return District.GARDENS;
            int roll = random.nextInt(total);
            for (Map.Entry<District, Integer> row : districts.entrySet()) {
                if (!placed.contains(row.getKey()) && (roll -= row.getValue()) < 0) return row.getKey();
            }
            return District.GARDENS;
        }

        SettlementArchetype select(Random random, SettlementArchetype fallback, Object... weights) {
            int total = 0;
            for (int i = 0; i < weights.length; i += 2) total += archetypeWeight(weights, i);
            if (total == 0) return fallback;
            int roll = random.nextInt(total);
            for (int i = 0; i < weights.length; i += 2) {
                if ((roll -= archetypeWeight(weights, i)) < 0) return (SettlementArchetype) weights[i];
            }
            return fallback;
        }

        private int archetypeWeight(Object[] weights, int i) {
            return (Integer) weights[i + 1] * archetypes.getOrDefault((SettlementArchetype) weights[i], 100) / 100;
        }
    }

    private static <E extends Enum<E>> void weights(Map<E, Integer> output, Class<E> type, String value) {
        for (String entry : value.split(",")) {
            String[] parts = entry.trim().split("=", 2);
            try {
                E key = Enum.valueOf(type, parts[0].trim().toUpperCase(Locale.ROOT));
                output.put(key, parts.length == 1 ? 100 : Math.max(0, Math.min(300, Integer.parseInt(parts[1].trim()))));
            } catch (IllegalArgumentException ignored) {
                // A stale entry can remain in a pack's configuration after a family is renamed.
            }
        }
    }
}
