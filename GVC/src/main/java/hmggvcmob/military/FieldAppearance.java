package hmggvcmob.military;

import cpw.mods.fml.common.FMLLog;
import hmggvcmob.GVCMobPlus;
import hmggvcmob.entity.friend.EntityPMCBase;
import hmggvcmob.entity.friend.EntitySoBase;
import hmggvcmob.entity.friend.GVCEntityPMC;
import hmggvcmob.entity.friend.GVCEntitySoldier;
import hmggvcmob.entity.guerrilla.EntityGBase;
import hmggvcmob.entity.guerrilla.GVCEntityGuerrilla;
import net.minecraft.entity.EntityLiving;
import net.minecraftforge.common.config.Configuration;

import java.util.LinkedHashMap;
import java.util.Map;

import static hmggvcmob.military.NpcAppearance.*;

/** Server-selected cosmetic equipment. The packed component IDs are also the save format. */
public final class FieldAppearance {
    public static final int WATCHER = 22;
    public static final String TAG = "FieldAppearance";
    private static final int SELECTED = 1 << 30, OUTFIT_FORMAT = 1 << 28;
    public static final int GLOVES = 1, GOGGLES = 2, HEADSET = 4, PACK = 8, RADIO = 16;

    // Append IDs to these lists. Saved entities store the ordinals, including the issued defaults.
    public enum Top { ISSUED, LIGHT, JACKET, HOODIE, KNIT, SURPLUS, TACTICAL, SOFTSHELL, REGIONAL, PARKA }
    public enum Pants { ISSUED, LIGHT, CARGO, JEANS, CHINOS, SURPLUS, COMBAT }
    public enum Hat { NONE, ISSUED, PATROL, BERET, HELMET, HIGH_CUT, BOONIE, BASEBALL, WRAP, HOOD, KNIT, WINTER_HELMET, NAVAL, FUR, CREW, VISOR }
    public enum Face { NONE, SCARF, FACE_SCARF, CLOTH_MASK, BALACLAVA, GAITER, RESPIRATOR, DUST_WRAP }
    public enum Kit { NONE, HARNESS, RIG, CARRIER, HEAVY, ISSUED }

    private enum Doctrine {
        STANDARD("ISSUED HELMET HELMET", "SCARF GAITER", "SCARF BALACLAVA GAITER",
                "ISSUED CARRIER", "ISSUED HARNESS"),
        MODERATE("ISSUED HELMET", "SCARF FACE_SCARF GAITER", "SCARF FACE_SCARF BALACLAVA",
                "ISSUED RIG CARRIER", "NONE HARNESS RIG"),
        IRREGULAR("HELMET ISSUED HIGH_CUT", "CLOTH_MASK FACE_SCARF SCARF GAITER",
                "SCARF FACE_SCARF BALACLAVA CLOTH_MASK", "RIG CARRIER", "NONE NONE HARNESS RIG"),
        CONTRACTOR("HIGH_CUT HIGH_CUT HELMET", "GAITER RESPIRATOR SCARF",
                "GAITER BALACLAVA SCARF", "CARRIER CARRIER HEAVY RIG", "NONE RIG HARNESS");

        final Hat[] helmets;
        final Face[] face, winterFace;
        final Kit[] armor, lightKit;

        Doctrine(String helmets, String face, String winterFace, String armor, String lightKit) {
            this.helmets = pool(Hat.class, helmets);
            this.face = pool(Face.class, face);
            this.winterFace = pool(Face.class, winterFace);
            this.armor = pool(Kit.class, armor);
            this.lightKit = pool(Kit.class, lightKit);
        }
    }

    private static final Map<String, Profile> PROFILES = new LinkedHashMap<>();
    static {
        profile("qadir", Doctrine.IRREGULAR, 94, 14, 58, 18);
        profile("maharlika", Doctrine.STANDARD, 8, 68, 9, 54);
        profile("maritime", Doctrine.STANDARD, 4, 48, 10, 42);
        profile("boreal", Doctrine.STANDARD, 3, 61, 14, 49);
        profile("orkhon", Doctrine.STANDARD, 11, 54, 11, 45);
        profile("northline", Doctrine.MODERATE, 27, 51, 17, 37);
        profile("dunewatch", Doctrine.MODERATE, 47, 36, 38, 27);
        profile("crossroads", Doctrine.STANDARD, 6, 62, 16, 61);
        profile("insurgency", Doctrine.STANDARD, 19, 53, 12, 31);
        profile("free_company", Doctrine.CONTRACTOR, 81, 40, 33, 55);
        profile("independent", Doctrine.MODERATE, 55, 30, 23, 32);
    }

    private FieldAppearance() {}

    static void load(Configuration config) {
        for (Map.Entry<String, Profile> entry : PROFILES.entrySet()) {
            String category = "Military.Appearance." + entry.getKey();
            Profile p = entry.getValue();
            String doctrine = config.getString("doctrine", category, p.doctrine.name(),
                    "Wardrobe distribution for newly selected appearances.", new String[]{"STANDARD", "MODERATE", "IRREGULAR", "CONTRACTOR"});
            try {
                p.doctrine = Doctrine.valueOf(doctrine.trim().toUpperCase(java.util.Locale.ROOT));
            } catch (IllegalArgumentException invalid) {
                FMLLog.warning("[GVC appearance] Unknown doctrine '%s' for %s. Using %s.", doctrine,
                        entry.getKey(), p.doctrine.name());
            }
            p.personal = config.getInt("personalClothing", category, p.personal, 0, 100, "Base chance for alternate clothing cuts.");
            p.helmet = config.getInt("helmetWeight", category, p.helmet, 0, 100, "Base helmet probability before role and climate adjustments.");
            p.cover = config.getInt("faceCoverWeight", category, p.cover, 0, 100, "Base probability of face and neck coverings.");
            p.armor = config.getInt("protectiveKitWeight", category, p.armor, 0, 100, "Base probability of a cosmetic protective vest.");
        }
    }

    private static void profile(String faction, Doctrine doctrine, int personal, int helmet, int cover, int armor) {
        PROFILES.put(faction, new Profile(doctrine, personal, helmet, cover, armor));
    }

    static void initializeUnit(EntityMilitaryUnit unit) {
        if (serviceContext(unit) == 0) return;
        String faction = unit.faction();
        MilitaryRelations.Faction definition = MilitaryRelations.definition(faction);
        if (faction.startsWith("player_") && definition != null) faction = definition.uniform;
        int previous = unit.getDataWatcher().getWatchableObjectInt(WATCHER);
        int role = unit.assignedUniformRole(), rank = unit.appearanceRank();
        if (current(previous) && FieldWardrobes.matches(outfitId(previous), faction, role, rank)) return;
        unit.getDataWatcher().updateObject(WATCHER, select(faction, serviceContext(unit), role, rank,
                unit.troopSkill().ordinal()));
    }

    static void initializeLegacy(EntityLiving npc, int context) {
        if (npc instanceof EntityMilitaryUnit || current(npc.getDataWatcher().getWatchableObjectInt(WATCHER))) return;
        String faction;
        Class<?> type = npc.getClass();
        int role = 2;
        if (npc instanceof EntityPMCBase) {
            faction = "free_company";
            if (type == GVCEntityPMC.class) role = 0;
        } else if (npc instanceof EntitySoBase || type == GVCEntityGuerrilla.class && !GVCMobPlus.cfg_modeGorC) {
            faction = "maritime";
            if (type == GVCEntitySoldier.class || type == GVCEntityGuerrilla.class) role = 0;
        } else if (npc instanceof EntityGBase) {
            faction = "insurgency";
            if (type == GVCEntityGuerrilla.class) role = 0;
        } else return;
        npc.getDataWatcher().updateObject(WATCHER, select(faction, context, role, 0, 1));
    }

    public static boolean selected(int bits) { return (bits & SELECTED) != 0; }
    public static boolean dress(int bits) { return (bits & 1 << 29) != 0; }
    public static Top top(int bits) { return TOPS[bits & 15]; }
    public static Pants pants(int bits) { return TROUSERS[bits >>> 4 & 7]; }
    public static Hat hat(int bits) { return HATS[bits >>> 7 & 15]; }
    public static Face face(int bits) { return FACES[bits >>> 11 & 7]; }
    public static Kit kit(int bits) { return KITS[bits >>> 14 & 7]; }
    public static int extras(int bits) { return bits >>> 17 & 31; }
    public static int pigment(int bits) { return bits >>> 22 & 7; }
    public static boolean current(int bits) { return (bits & (SELECTED | OUTFIT_FORMAT)) == (SELECTED | OUTFIT_FORMAT)
            && outfitId(bits) < FieldWardrobes.count(); }
    public static int outfitId(int bits) { return bits & 127; }

    private static final Top[] TOPS = Top.values();
    private static final Pants[] TROUSERS = Pants.values();
    private static final Hat[] HATS = Hat.values();
    private static final Face[] FACES = Face.values();
    private static final Kit[] KITS = Kit.values();

    /** Older component records are kept until the server assigns the new outfit using the saved context. */
    public static int saved(int bits) {
        if ((bits & OUTFIT_FORMAT) != 0) return current(bits) && (bits >>> 14 & 7) < KITS.length ? bits : 0;
        if (!selected(bits) || (bits & 15) >= TOPS.length || (bits >>> 4 & 7) >= TROUSERS.length
                || (bits >>> 7 & 15) >= 12 || (bits >>> 11 & 7) >= 6
                || (bits >>> 14 & 7) >= KITS.length) return 0;
        return bits;
    }

    public static int select(String faction, int context, int role, int rank, int experience) {
        Profile p = PROFILES.getOrDefault(faction, PROFILES.get("independent"));
        FieldWardrobes.Outfit outfit = FieldWardrobes.choose(faction, context, role, rank, p.personal);
        int climate = climate(context);
        boolean cold = climate == COLD;
        boolean arid = climate == ARID;
        boolean hot = arid || climate == TROPICAL || climate == NETHER;
        boolean pig = "cinder_raiders".equals(faction);
        boolean field = outfit.assignment.equals("field");
        boolean crew = outfit.assignment.equals("crew");
        boolean hooded = outfit.flags.contains("hood");
        boolean bulky = outfit.hem != 0 || outfit.flags.contains("parka");
        boolean urban = place(context) == URBAN || place(context) == INDUSTRIAL;
        int expertise = Math.max(0, experience - 1);

        Hat hat = outfit.hats.get(draw(context, 208, outfit.hats.size()));
        if (!pig && field && chance(context, 205, p.helmet + (urban ? 10 : 0) - (hot ? 18 : 0))) {
            hat = cold ? Hat.WINTER_HELMET : pick(p.doctrine.helmets, context, 206);
        }

        Face face = Face.NONE;
        if (!pig && field && chance(context, 209, p.cover + (cold ? 42 : arid ? 20 : 0))) {
            face = arid && "dunewatch".equals(faction) ? Face.DUST_WRAP
                    : pick(cold ? p.doctrine.winterFace : p.doctrine.face, context, 210);
            if (hot && face == Face.BALACLAVA) face = Face.GAITER;
        }
        Kit kit = outfit.issuedKit;
        if (field && kit != Kit.NONE && !pig) {
            boolean protective = chance(context, 211, p.armor + (urban ? 10 : 0) - (hot ? 10 : 0));
            if (protective) kit = pick(p.doctrine.armor, context, 212);
            else if (!"issued".equals(outfit.kind)) kit = pick(p.doctrine.lightKit, context, 212);
            if ((bulky || hot) && kit == Kit.HEAVY) kit = Kit.CARRIER;
        }

        int extras = 0;
        if (!pig && chance(context, 213, cold ? 88 : crew ? 60 : 17)) extras |= GLOVES;
        if (field && !pig && hat != Hat.HOOD && hat != Hat.VISOR && face != Face.RESPIRATOR
                && chance(context, 214, arid ? 30 : p.doctrine == Doctrine.CONTRACTOR ? 26 : 4)) extras |= GOGGLES;
        if (!pig && (hat == Hat.NONE || hat == Hat.HIGH_CUT || hat == Hat.BASEBALL || hat == Hat.KNIT)
                && chance(context, 215, crew ? 85 : p.doctrine == Doctrine.CONTRACTOR ? 35 : 4)) extras |= HEADSET;
        if (field && kit != Kit.HEAVY && !hooded && !bulky && chance(context, 216, 16)) extras |= PACK;
        if (field && kit != Kit.NONE && !pig && face != Face.RESPIRATOR && chance(context, 217, 10 + expertise * 4)) extras |= RADIO;
        int pigment = !pig && !"issued".equals(outfit.kind) && !"ceremonial".equals(outfit.kind)
                && chance(context, 218, p.personal) ? 1 + draw(context, 221, 7) : 0;
        return SELECTED | OUTFIT_FORMAT | outfit.id() | hat.ordinal() << 7 | face.ordinal() << 11
                | kit.ordinal() << 14 | extras << 17 | pigment << 22;
    }

    private static boolean chance(int context, int salt, int percentage) {
        return draw(context, salt, 100) < percentage;
    }

    private static <T extends Enum<T>> T pick(T[] options, int context, int salt) {
        return options[draw(context, salt, options.length)];
    }

    private static <T extends Enum<T>> T[] pool(Class<T> type, String entries) {
        String[] names = entries.split(" ");
        T[] options = java.util.Arrays.copyOf(type.getEnumConstants(), names.length);
        for (int i = 0; i < names.length; i++) options[i] = Enum.valueOf(type, names[i]);
        return options;
    }

    private static final class Profile {
        Doctrine doctrine;
        int personal, helmet, cover, armor;

        Profile(Doctrine doctrine, int personal, int helmet, int cover, int armor) {
            this.doctrine = doctrine;
            this.personal = personal;
            this.helmet = helmet;
            this.cover = cover;
            this.armor = armor;
        }
    }
}
