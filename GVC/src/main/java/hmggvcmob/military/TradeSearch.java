package hmggvcmob.military;

import cpw.mods.fml.common.registry.LanguageRegistry;
import handmadeguns.items.HMGItemCustomMagazine;
import handmadeguns.items.guns.HMGItem_Unified_Guns;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/** Search text is indexed once per list, in the player's language. */
public final class TradeSearch {
    private static final Pattern MARKS = Pattern.compile("\\p{M}+");
    private static final Pattern WORD_BREAK = Pattern.compile("[^\\p{L}\\p{N}.]+");
    private static final Pattern SEPARATOR_DOT = Pattern.compile("(?<!\\d)\\.|\\.(?!\\d)");
    private static final Pattern CARTRIDGE = Pattern.compile("(\\d(?:[.,]\\d+)?)\\s*(?:mm\\s*)?[xX\\u00d7]\\s*(\\d{2,3})\\s*(?:mm)?");
    private static final Pattern DECIMAL_COMMA = Pattern.compile("(?<=\\d),(?=\\d)");
    private static final Map<String, String[]> ALIASES = new LinkedHashMap<>();
    private static final Map<Item, List<Item>> MAGAZINE_WEAPONS = new IdentityHashMap<>();

    static {
        ALIASES.put("5.56x45", new String[]{"5.56 NATO"});
        ALIASES.put("7.62x51", new String[]{"7.62 NATO"});
        ALIASES.put("9x19", new String[]{"9mm Luger", "9mm Parabellum"});
        ALIASES.put("7.62x39", new String[]{"7.62 Soviet"});
        ALIASES.put("12 gauge", new String[]{"12ga", "12 bore"});
        ALIASES.put("magazine", new String[]{"mag"});
    }

    private TradeSearch() {}

    static void indexWeaponCompatibility() {
        MAGAZINE_WEAPONS.clear();
        for (Object item : Item.itemRegistry) {
            if (!(item instanceof HMGItem_Unified_Guns)) continue;
            HMGItem_Unified_Guns gun = (HMGItem_Unified_Guns)item;
            if (gun.gunInfo.magazine == null) continue;
            for (Item magazine : gun.gunInfo.magazine) {
                if (magazine == null) continue;
                List<Item> weapons = MAGAZINE_WEAPONS.computeIfAbsent(magazine, key -> new ArrayList<>());
                if (!weapons.contains(gun)) weapons.add(gun);
            }
        }
    }

    public static String item(ItemStack stack, String extra) {
        StringBuilder text = new StringBuilder(extra);
        append(text, stack);
        Item item = stack.getItem();
        if (item instanceof HMGItem_Unified_Guns) {
            HMGItem_Unified_Guns gun = (HMGItem_Unified_Guns)item;
            text.append(' ').append(WeaponCatalog.classification(gun));
            if (gun.gunInfo.magazine != null) for (Item magazine : gun.gunInfo.magazine) {
                if (magazine != null) append(text, new ItemStack(magazine));
            }
        } else if (item instanceof HMGItemCustomMagazine) {
            HMGItemCustomMagazine magazine = (HMGItemCustomMagazine)item;
            if (magazine.bulletItemName != null) text.append(' ').append(magazine.bulletItemName);
            List<Item> weapons = MAGAZINE_WEAPONS.get(item);
            if (weapons != null) for (Item weapon : weapons) append(text, new ItemStack(weapon));
        }
        return indexed(text.toString());
    }

    private static String indexed(String metadata) {
        String source = normalize(metadata);
        StringBuilder indexed = new StringBuilder(source);
        for (Map.Entry<String, String[]> entry : ALIASES.entrySet()) {
            boolean matched = (" " + source + " ").contains(" " + entry.getKey() + " ");
            if (!matched) for (String synonym : entry.getValue()) {
                if ((" " + source + " ").contains(" " + normalize(synonym) + " ")) {
                    matched = true;
                    break;
                }
            }
            if (!matched) continue;
            indexed.append(' ').append(entry.getKey());
            for (String synonym : entry.getValue()) indexed.append(' ').append(normalize(synonym));
        }
        return indexed.toString();
    }

    private static void append(StringBuilder output, ItemStack stack) {
        Item item = stack.getItem();
        String key = item.getUnlocalizedName(stack);
        output.append(' ').append(Item.itemRegistry.getNameForObject(item))
                .append(' ').append(stack.getDisplayName());
        String fallback = LanguageRegistry.instance().getStringLocalization(key + ".name", "en_US");
        if (fallback != null && !fallback.isEmpty()) output.append(' ').append(fallback);
    }

    public static String[] terms(String query) {
        return normalize(query).split(" +");
    }

    public static boolean matches(String indexed, String[] terms) {
        for (String term : terms) if (!indexed.contains(term)) return false;
        return true;
    }

    private static String normalize(String text) {
        String value = MARKS.matcher(Normalizer.normalize(
                EnumChatFormatting.getTextWithoutFormattingCodes(text), Normalizer.Form.NFKD)).replaceAll("");
        value = DECIMAL_COMMA.matcher(value).replaceAll(".");
        value = CARTRIDGE.matcher(value).replaceAll("$1x$2");
        value = SEPARATOR_DOT.matcher(value).replaceAll(" ");
        return WORD_BREAK.matcher(value.toLowerCase(Locale.ROOT)).replaceAll(" ").trim();
    }
}
