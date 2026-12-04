package hmggvcmob.military;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import cpw.mods.fml.common.FMLLog;
import net.minecraft.item.Item;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.function.Function;

final class GroundVehicleRoster {
    enum Tier {
        LEGACY(100, Integer.MIN_VALUE), COMMON(85, 0), STANDARD(100, 0),
        ADVANCED(140, 1200), RESERVE(70, 0), EXCEPTIONAL(190, 2800);

        final int pricePercent, reputation;
        Tier(int pricePercent, int reputation) {
            this.pricePercent = pricePercent;
            this.reputation = reputation;
        }

        boolean regional() { return this != ADVANCED && this != EXCEPTIONAL; }
        boolean available(boolean command) { return command || regional(); }
    }

    static final class Entry {
        final String id, category;
        final Tier tier;
        final int weight;
        final Item item;

        Entry(String id, String category, Tier tier, int weight, Item item) {
            this.id = id;
            this.category = category;
            this.tier = tier;
            this.weight = weight;
            this.item = item;
        }
    }

    final Map<String, List<Entry>> categories = new LinkedHashMap<>();
    private final Map<Item, Entry> byItem = new LinkedHashMap<>();

    void load(String faction, String category, JsonElement value, Function<String, String> nativeCategory,
              Function<String, Item> nativeItem) {
        if (value == null || value.isJsonNull()) return;
        Iterable<JsonElement> options = value.isJsonArray() ? value.getAsJsonArray() : Collections.singletonList(value);
        List<Entry> entries = new ArrayList<>();
        for (JsonElement option : options) {
            String id = "";
            try {
                Tier tier = Tier.LEGACY;
                int weight = 1;
                if (option.isJsonObject()) {
                    JsonObject details = option.getAsJsonObject();
                    id = details.get("id").getAsString();
                    tier = details.has("tier") ? Tier.valueOf(details.get("tier").getAsString().toUpperCase(Locale.ROOT)) : Tier.STANDARD;
                    weight = details.has("weight") ? details.get("weight").getAsInt() : 1;
                } else if (option.isJsonPrimitive() && option.getAsJsonPrimitive().isString()) {
                    id = option.getAsString();
                }
                String expected = nonCombat(category) ? "civilian" : category;
                String actual = validId(id) && weight > 0 && weight <= 1000 ? nativeCategory.apply(id) : "";
                Item item = expected.equals(actual) ? nativeItem.apply(id) : null;
                if (item == null) {
                    FMLLog.warning("[GVC military] Ignored ground vehicle '%s' for %s/%s (content category: %s)",
                            id, faction, category, actual.isEmpty() ? "missing, invalid or unsupported" : actual);
                } else {
                    String vehicleId = id;
                    if (entries.stream().noneMatch(entry -> entry.id.equals(vehicleId))) {
                        entries.add(new Entry(id, category, tier, weight, item));
                    }
                }
            } catch (RuntimeException invalid) {
                FMLLog.warning("[GVC military] Ignored invalid ground vehicle '%s' for %s/%s: %s",
                        id, faction, category, invalid.getMessage());
            }
        }
        if (!entries.isEmpty()) {
            categories.put(category, Collections.unmodifiableList(entries));
            for (Entry entry : entries) byItem.putIfAbsent(entry.item, entry);
        }
    }

    static boolean validId(String id) { return id != null && id.matches("[a-z0-9][a-z0-9_. /-]{0,95}"); }

    static boolean nonCombat(String category) {
        return "civilian".equals(category) || "agricultural".equals(category) || "industrial".equals(category);
    }

    List<Entry> entries(String category) { return categories.getOrDefault(category, Collections.emptyList()); }

    Entry find(Item item) { return byItem.get(item); }

    static Entry choose(List<Entry> entries, Random random) { return choose(entries, random, false); }

    static Entry choose(List<Entry> entries, Random random, boolean salvage) {
        if (entries.isEmpty()) return null;
        int pick = random.nextInt(entries.stream().mapToInt(entry -> weight(entry, salvage)).sum());
        for (Entry entry : entries) if ((pick -= weight(entry, salvage)) < 0) return entry;
        throw new IllegalStateException("Empty weighted ground vehicle roster");
    }

    private static int weight(Entry entry, boolean salvage) {
        return salvage && entry.tier == Tier.EXCEPTIONAL ? Math.max(1, entry.weight / 2) : entry.weight;
    }
}
