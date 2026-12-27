package hmggvcmob.military.client;

import hmggvcmob.military.EntityCivilian;
import hmggvcmob.military.EntityMilitaryTrader;
import hmggvcmob.military.EntityMilitaryUnit;
import hmggvcmob.military.FieldAppearance;
import hmggvcmob.military.NpcAppearance;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.IReloadableResourceManager;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.client.resources.IResourceManagerReloadListener;
import net.minecraft.entity.EntityLiving;
import net.minecraft.util.ResourceLocation;
import org.apache.logging.log4j.LogManager;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.WeakHashMap;

final class NpcTextures implements IResourceManagerReloadListener {
    static final NpcTextures INSTANCE = new NpcTextures();
    private static final int TEXTURE_LIMIT = 512;
    private static final String[] MARITIME = {"020", "222", "020", "121", "222"};
    private static final String[] INSURGENCY = {"022", "210", "020", "202", "222"};
    private static final String[] COMPANY = {"220", "022", "200", "122", "021"};
    private static final String[] COOPERATIVE = {"020", "212", "202", "222", "202"};
    private static final String[] DUNE = {"210", "222", "012", "020", "222"};
    private static final String[] NORTH = {"202", "222", "101", "222", "202"};
    private static final String[] BOARD = {"222", "101", "212", "212", "222"};
    private static final String[] CROWN = {"020", "222", "121", "121", "020"};
    private static final String[] CINDER = {"020", "210", "222", "121", "222"};
    private static final String[] CHARTER = {"222", "212", "212", "222", ".2."};

    private final Map<EntityLiving, Person> people = new WeakHashMap<>();
    private final Map<String, ResourceLocation> textures = new LinkedHashMap<String, ResourceLocation>(192, .75F, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, ResourceLocation> eldest) {
            if (size() <= TEXTURE_LIMIT) return false;
            Minecraft.getMinecraft().getTextureManager().deleteTexture(eldest.getValue());
            return true;
        }
    };
    private Wardrobe wardrobe;
    private Map<String, Tile[]> tiles;
    private BufferedImage portraits;

    private NpcTextures() {
        ((IReloadableResourceManager)Minecraft.getMinecraft().getResourceManager()).registerReloadListener(this);
    }

    Person resident(EntityCivilian npc) {
        return person(npc, npc.faction(), npc.faction(), npc.occupation(), npc.wardrobeContext(),
                npc.category(), npc.face(), npc.appearanceDetails(), -1, 0, 0, true, 0);
    }

    Person trader(EntityMilitaryTrader npc) {
        String role = npc.displayRole();
        String faction = npc.displayFaction();
        boolean merchant = "general".equals(role) || "resources".equals(role);
        String origin = merchant && !npc.culturalOrigin().isEmpty() ? npc.culturalOrigin() : faction;
        int coat = merchant ? -1 : "quartermaster".equals(role) || "logistics".equals(role) ? Wardrobe.QUARTERMASTER
                : "medical".equals(role) ? Wardrobe.MEDICAL : "weapons".equals(role) || "ammunition".equals(role)
                ? Wardrobe.ARMORER : Wardrobe.RECRUITMENT;
        return person(npc, faction, origin, merchant ? "shopkeeper" : role, npc.wardrobeContext(),
                npc.femaleAppearance() ? 1 : 0, npc.appearance(), npc.appearanceDetails(), coat, 0, 0, false, 0);
    }

    Person service(EntityLiving npc, String faction, String style, int role, int tint) {
        int context = NpcAppearance.serviceContext(npc);
        int details = NpcAppearance.legacyDetails(context);
        int face = context >>> 19 & 7;
        int category = context >>> 23 & 1;
        int rank = 0;
        if (npc instanceof EntityMilitaryUnit) {
            EntityMilitaryUnit unit = (EntityMilitaryUnit)npc;
            face = unit.appearance();
            details = unit.appearanceDetails();
            category = unit.femaleAppearance() ? 1 : 0;
            rank = unit.appearanceRank();
        }
        int selection = npc.getDataWatcher().getWatchableObjectInt(FieldAppearance.WATCHER);
        if (selection == 0 && npc instanceof EntityMilitaryUnit && ((EntityMilitaryUnit)npc).usesPreviewPalette()) {
            selection = FieldAppearance.select(style, context, role, rank, 1);
        }
        return person(npc, faction, style, "", context, category, face, details, role, rank, tint, false, selection);
    }

    private Person person(EntityLiving npc, String faction, String style, String occupation, int context,
                          int category, int face, int details, int role, int rank, int tint, boolean allowSlim, int selection) {
        Person cached = people.get(npc);
        if (cached != null && cached.context == context && cached.category == category && cached.face == face
                && cached.details == details && cached.role == role && cached.rank == rank
                && cached.selection == selection && cached.tint == tint && cached.faction.equals(faction)
                && cached.style.equals(style) && cached.occupation.equals(occupation)) return cached;
        Wardrobe.Look look = role < 0 ? wardrobe.resident(style, occupation, category, context, allowSlim)
                : wardrobe.field(style, role, context, selection);
        Person person = new Person(context, category, face, details, role, rank, tint, faction, style, occupation, look, selection);
        people.put(npc, person);
        return person;
    }

    ResourceLocation texture(Person person) {
        return textures.computeIfAbsent(person.key, ignored ->
                Minecraft.getMinecraft().getTextureManager().getDynamicTextureLocation("gvco_person",
                        new DynamicTexture(paint(person))));
    }

    private BufferedImage paint(Person person) {
        BufferedImage sprite = new BufferedImage(NpcClothing.WIDTH, NpcClothing.HEIGHT, BufferedImage.TYPE_INT_ARGB);
        boolean child = person.category >= 2;
        NpcPortrait portrait = new NpcPortrait(person.category, person.face, person.details & ~7 | person.hairCut,
                person.role >= 0, person.flair, person.population);
        int skin = person.pig ? CinderPortrait.hide(person.details) : portrait.skin;
        FieldAppearance.Face covering = FieldAppearance.face(person.look.field);
        String loweredMask = "field_" + covering.name().toLowerCase(java.util.Locale.ROOT);
        compose(sprite, "body", person.look.colors, skin, child);
        for (String piece : person.look.pieces) {
            String cut = person.category == 1 && piece.equals(loweredMask) && tiles.containsKey(piece + "_low") ? piece + "_low" : piece;
            compose(sprite, cut, person.look.colors, skin, child);
        }
        if (person.pig) CinderPortrait.paint(sprite, person.category == 1, person.face, person.details);
        else if (NpcPortrait.valid(portraits)) portrait.paint(sprite, portraits, person.look.head == 2 || person.look.head == 3
                || person.look.head == 7 || person.look.head == 8 || person.look.head == 9 || person.look.head >= 10
                || covering == FieldAppearance.Face.BALACLAVA,
                person.look.hoodDown && (!child || person.look.head == 0 && !person.look.pack));
        if (person.population != null) person.population.paint(sprite, person.look, person.category);
        if (person.role >= 0) badge(sprite, person);
        if (person.category == 1 && !person.pig) NpcChest.texture(sprite);
        if (person.look.slim) NpcClothing.slimArms(sprite);
        return sprite;
    }

    private void compose(BufferedImage sprite, String piece, int[] pigments, int skin, boolean child) {
        Tile[] sizes = tiles.get(piece);
        if (sizes == null) return;
        Tile tile = sizes[child ? 1 : 0];
        for (int index = 0; index < tile.ink.length; index++) {
            int ink = tile.ink[index];
            int offset = tile.offsets[index];
            int channel = ink >>> 8 & 255;
            if ((ink >>> 16 & 255) == 250 && channel <= 5) {
                ink = NpcPortrait.tone(channel == 5 ? skin : pigments[channel], (ink & 255) - 128);
            }
            sprite.setRGB(offset % NpcClothing.WIDTH, offset / NpcClothing.WIDTH, ink);
        }
    }

    private static final String[] MAHARLIKA = {"202", "020", "022", "121", "222"};

    private static final String[] QADIR = {"020", "222", "121", "222", "020"};

    private static void badge(BufferedImage image, Person person) {
        String[] symbol;
        switch (person.faction) {
            case "maritime": symbol = MARITIME; break;
            case "insurgency": symbol = INSURGENCY; break;
            case "free_company": symbol = COMPANY; break;
            case "crossroads": symbol = COOPERATIVE; break;
            case "dunewatch": symbol = DUNE; break;
            case "northline": symbol = NORTH; break;
            case "boreal": symbol = BOARD; break;
            case "orkhon": symbol = CROWN; break;
            case "cinder_raiders": symbol = CINDER; break;
            case "maharlika": symbol = MAHARLIKA; break;
            case "qadir": symbol = QADIR; break;
            default: symbol = CHARTER;
        }
        boolean dress = Wardrobe.serviceDress(person.role);
        int[] colors = person.look.colors;
        int ground = NpcPortrait.tone(colors[3], -6);
        int light = person.tint != 0 ? 0xff000000 | person.tint
                : NpcPortrait.tone(dress ? colors[2] : NpcClothing.tint(colors[2], colors[0], 6), 28);
        int shade = NpcPortrait.tone(dress ? colors[4] : colors[1], 18);
        // The outer surface of the left sleeve uses its own modern UV island.
        for (int y = 0; y < 5; y++) {
            for (int x = 0; x < 3; x++) {
                char ink = symbol[y].charAt(x);
                image.setRGB(57 + x, 53 + y, ink == '2' ? light : ink == '1' ? shade : ground);
            }
        }
        if (dress) {
            for (int x = 0; x < 3; x++) image.setRGB(23 + x, 41, light);
            if (person.look.head == 1) {
                image.setRGB(168, 10, light);
                image.setRGB(169, 10, light);
            }
        }
        for (int stripe = 0; stripe < Math.min(3, person.rank); stripe++) {
            image.setRGB(41, 44 + stripe, light);
            image.setRGB(42, 44 + stripe, light);
        }
    }

    @Override public void onResourceManagerReload(IResourceManager manager) {
        for (ResourceLocation texture : textures.values()) Minecraft.getMinecraft().getTextureManager().deleteTexture(texture);
        textures.clear();
        people.clear();
        try {
            Wardrobe definitions = Wardrobe.load(manager);
            BufferedImage atlas = read(manager, "appearance/components.png");
            BufferedImage faces = read(manager, "textures/mob/civilians/portraits.png");
            Map<String, Tile[]> components = new HashMap<>();
            for (Map.Entry<String, Integer> part : definitions.tiles.entrySet()) {
                int index = part.getValue();
                components.put(part.getKey(), new Tile[]{new Tile(atlas, index, false), new Tile(atlas, index, true)});
            }
            if (!components.containsKey("body") || !NpcPortrait.valid(faces)) {
                throw new IOException("Invalid body or portrait atlas");
            }
            wardrobe = definitions;
            tiles = components;
            portraits = faces;
        } catch (IOException | RuntimeException failure) {
            LogManager.getLogger("GVCO").error("Could not load the NPC wardrobe", failure);
            if (wardrobe == null || tiles == null) throw new IllegalStateException("Missing GVCO NPC appearance resources", failure);
        }
    }

    private static BufferedImage read(IResourceManager manager, String path) throws IOException {
        try (InputStream stream = manager.getResource(new ResourceLocation("gvcmob", path)).getInputStream()) {
            return ImageIO.read(stream);
        }
    }

    static final class Person {
        final int context, category, face, details, role, rank, tint, anatomy, flair, selection, hairCut;
        final String faction, style, occupation, key;
        final Wardrobe.Look look;
        final boolean pig;
        final PopulationLook population;

        Person(int context, int category, int face, int details, int role, int rank, int tint, String faction,
               String style, String occupation, Wardrobe.Look look, int selection) {
            this.context = context;
            this.category = category;
            this.face = face;
            this.details = details;
            this.role = role;
            this.rank = rank;
            this.tint = tint;
            this.faction = faction;
            this.style = style;
            this.occupation = occupation;
            this.look = look;
            this.selection = selection;
            int birthplace = NpcAppearance.birthRegion(details);
            population = birthplace > 0 && birthplace <= 12
                    ? new PopulationLook(details, category, role, occupation, look) : null;
            pig = population != null ? population.pig : "cinder_raiders".equals(style) || "cinder_raiders".equals(faction);
            anatomy = (details & 1) | ((category == 1 ? details >>> 2 & 1 : 1 ^ details >>> 2 & 1) << 1);
            flair = population != null ? population.flags(look) : pig ? 0 : NpcPortrait.flair(category, role >= 0, context);
            int originalCut = details & 7;
            hairCut = category == 3 && look.pack && (originalCut == 3 || originalCut == 4 || originalCut == 6)
                    ? 7 : originalCut;
            key = look.key + "/" + category + "/" + face + "/" + details + "/" + flair + "/" + anatomy
                    + (role < 0 ? "" : "/" + faction + "/" + role + "/" + rank + "/" + tint);
        }
    }

    private static final class Tile {
        final int[] offsets, ink;

        Tile(BufferedImage atlas, int index, boolean child) {
            int w = NpcClothing.WIDTH, h = NpcClothing.HEIGHT;
            int[] pixels = atlas.getRGB(index % 4 * w, (index / 4 * 2 + (child ? 1 : 0)) * h, w, h, null, 0, w);
            int count = 0;
            for (int pixel : pixels) if (pixel >>> 24 != 0) count++;
            offsets = new int[count];
            ink = new int[count];
            int out = 0;
            for (int offset = 0; offset < pixels.length; offset++) {
                if (pixels[offset] >>> 24 == 0) continue;
                offsets[out] = offset;
                ink[out++] = pixels[offset];
            }
        }
    }
}
