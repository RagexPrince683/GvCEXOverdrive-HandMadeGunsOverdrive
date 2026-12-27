package hmggvcmob.military;

import net.minecraft.world.World;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraft.entity.EntityLiving;
import net.minecraft.util.MathHelper;

import java.util.UUID;

/** Saved wardrobe context. Portrait bits and gameplay roles retain their existing owners. */
public final class NpcAppearance {
    public static final int TEMPERATE = 0, COLD = 1, ARID = 2, TROPICAL = 3, MOUNTAIN = 4, NETHER = 5;
    public static final int RURAL = 0, URBAN = 1, FARM = 2, INDUSTRIAL = 3, MARKET = 4, GARRISON = 5, WATERFRONT = 6;
    public static final String TAG = "WardrobeContext";
    public static final int SERVICE_WATCHER = 24;
    private static final int INITIALIZED = 1 << 15, COAST = 1 << 7;

    private NpcAppearance() {}

    // Saved wire IDs, independent of the campaign roster order. Zero is the original portrait.
    public static final String PORTRAIT_TAG = "BirthPortrait";
    public static final int PORTRAIT_MASK = 0x7fffff;

    public static boolean outdoors(String job) {
        return "farmer".equals(job) || "worker".equals(job) || "mechanic".equals(job);
    }

    public static int portrait(UUID identity, String homeland, boolean outdoor) {
        int region;
        switch (homeland == null ? "" : homeland) {
            case "maritime": region = 1; break;
            case "boreal": region = 2; break;
            case "insurgency": region = 3; break;
            case "orkhon": region = 4; break;
            case "northline": region = 5; break;
            case "free_company": region = 6; break;
            case "crossroads": region = 7; break;
            case "dunewatch": region = 8; break;
            case "cinder_raiders": region = 9; break;
            case "maharlika": region = 10; break;
            case "qadir": region = 11; break;
            default: region = 12;
        }
        return FactionUniforms.appearanceDetails(identity) | region << 16
                | (identity.hashCode() & 3) << 20 | (outdoor ? 1 << 22 : 0);
    }

    public static int birthRegion(int details) { return details >>> 16 & 15; }


    // Weather is 0..5. Bit 3 was clear in all existing WardrobeContext values.
    private static final int AFFLUENT = 1 << 3;

    public static int climate(int context) { return context & 7; }
    public static boolean affluent(int context) { return (context & AFFLUENT) != 0; }
    public static int place(int context) { return context >>> 4 & 7; }
    public static boolean coast(int context) { return (context & COAST) != 0; }
    public static int region(int context) { return context >>> 8 & 127; }
    public static int draw(int context, int salt, int bound) {
        int bits = (context >>> 16) + salt * 0x9e3779b9;
        bits = (bits ^ bits >>> 16) * 0x7feb352d;
        bits = (bits ^ bits >>> 15) * 0x846ca68b;
        return Math.floorMod(bits ^ bits >>> 16, bound);
    }

    static int atHome(World world, Occupation post, UUID person) {
        String layout = CivilianPopulation.layout(post);
        SiteSignificance significance = SiteSignificance.of(post);
        if (significance == SiteSignificance.PORT) layout = "PORT";
        if (significance == SiteSignificance.INDUSTRY) layout = "DEPOT";
        if (layout.isEmpty()) layout = post.archetype();
        int context = at(world, post.flagPos[0], post.flagPos[1], post.flagPos[2], person, post.id, layout);
        // A snapshot of local productive capacity, independent of the owner's balance,
        // tax settings and temporary sieges. Clothing remains stable on deployment.
        int infrastructure = Math.min(16, post.modularHousing) + Math.min(12, post.serviceRoles().size() * 2)
                + Math.min(6, post.logisticalValue());
        return infrastructure >= 16 ? context | AFFLUENT : context;
    }

    private static int at(World world, int x, int y, int z, UUID person, UUID settlement, String layout) {
        BiomeGenBase biome = world.getChunkProvider().chunkExists(x >> 4, z >> 4)
                ? world.getBiomeGenForCoords(x, z)
                : world.getWorldChunkManager().getBiomeGenAt(x, z);
        String kind = MilitarySites.classify(biome);
        float temperature = biome == null ? .7F : biome.getFloatTemperature(x, y, z);
        boolean coast = "coast".equals(kind) || "ocean".equals(kind);
        int climate;
        if (world.provider.dimensionId == -1) climate = NETHER;
        else if ("snow".equals(kind) || temperature <= .23F) climate = COLD;
        else if ("desert".equals(kind) || "mesa".equals(kind) || "savanna".equals(kind)) climate = ARID;
        else if ("jungle".equals(kind) || "swamp".equals(kind) && temperature >= .75F || coast && temperature >= .8F) climate = TROPICAL;
        else if ("hills".equals(kind) || "taiga".equals(kind)) climate = MOUNTAIN;
        else climate = TEMPERATE;
        int place;
        switch (layout) {
            case "URBAN_DISTRICT": case "REGIONAL_TOWN": case "DISTRICT": place = URBAN; break;
            case "FARM": place = FARM; break;
            case "DEPOT": case "SUPPLY_TOWN": place = INDUSTRIAL; break;
            case "MARKET": place = MARKET; break;
            case "FORWARD_BASE": case "FORTRESS": case "BARRACKS": case "HEADQUARTERS":
            case "BREACH": case "AIRFIELD": place = GARRISON; break;
            case "PORT": case "NAVAL_BASE": case "RIG": place = WATERFRONT; break;
            default: place = coast ? WATERFRONT : RURAL;
        }
        // A beach biome is a recreation candidate. An ocean, harbor or working waterfront is not.
        boolean beach = "coast".equals(kind) && place != GARRISON && place != INDUSTRIAL
                && !"PORT".equals(layout) && !"NAVAL_BASE".equals(layout);
        int district = settlement == null ? (x >> 8) * 31 + (z >> 8) : settlement.hashCode();
        return pack(person, climate, place, beach, district);
    }

    static int pack(UUID person, int climate, int place, boolean beach, int district) {
        long seed = person.getMostSignificantBits() * 0x9e3779b97f4a7c15L ^ person.getLeastSignificantBits();
        int mixed = Long.hashCode(seed);
        return mixed << 16 | INITIALIZED | (district & 127) << 8 | (beach ? COAST : 0) | place << 4 | climate;
    }

    public static int serviceContext(EntityLiving entity) {
        return entity.getDataWatcher().getWatchableObjectInt(SERVICE_WATCHER);
    }

    public static void initializeService(EntityLiving entity) {
        if (entity.worldObj.isRemote) return;
        if (serviceContext(entity) == 0) {
            entity.getDataWatcher().updateObject(SERVICE_WATCHER, at(entity.worldObj,
                    MathHelper.floor_double(entity.posX), MathHelper.floor_double(entity.posY),
                    MathHelper.floor_double(entity.posZ), entity.getUniqueID(), null,
                    entity instanceof EntityMilitaryUnit ? "" : "FORWARD_BASE"));
        }
        FieldAppearance.initializeLegacy(entity, serviceContext(entity));
    }

    static int atPosition(EntityLiving entity) {
        return at(entity.worldObj, MathHelper.floor_double(entity.posX), MathHelper.floor_double(entity.posY),
                MathHelper.floor_double(entity.posZ), entity.getUniqueID(), null, "");
    }

    public static int legacyDetails(int context) {
        return (context >>> 16) * 0x45d9f3b & 0xffff;
    }
}
