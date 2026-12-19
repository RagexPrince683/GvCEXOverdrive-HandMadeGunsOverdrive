package hmggvcmob.military;

import handmadeguns.items.HMGItemAttachmentBase;
import handmadeguns.items.HMGItemBullet_with_Internal_Bullet;
import handmadeguns.items.HMGItemCustomMagazine;
import handmadeguns.items.guns.HMGItem_Unified_Guns;
import hmggvcmob.world.WorldSavedData_Flag;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.oredict.OreDictionary;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import hmggvcmob.military.GroundVehicleRoster.Entry;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

final class MilitaryCommerce {
    public static final int MAX_BATCH_LINES = 64;
    static final int BATCH_PAYLOAD_LIMIT = 832;
    private static final String[] CATEGORIES = {"all", "firearms", "ammunition", "attachments", "equipment", "supplies", "resources"};
    private static final Map<String, Listing> BUY = new LinkedHashMap<>();
    private static final Map<String, Listing> CONFIGURED = new HashMap<>();
    private static final Map<String, Rule> ORES = new HashMap<>();
    private static Settings settings = new Settings();

    private MilitaryCommerce() {}

    static void load(Path directory) {
        settings = MilitarySites.read(directory, "commerce.json", Settings.class, new Settings(), true);
        BUY.clear();
        CONFIGURED.clear();
        ORES.clear();
        settings.maxQuantity = Math.max(1, Math.min(256, settings.maxQuantity));
        settings.discountCap = Math.max(0, Math.min(50, settings.discountCap));
        settings.saleBonus = Math.max(0, Math.min(100, settings.saleBonus));
        settings.restockTicks = Math.max(200, settings.restockTicks);
        settings.rotationRestocks = Math.max(1, Math.min(128, settings.rotationRestocks));
        settings.assortmentSize = Math.max(8, Math.min(60, settings.assortmentSize));
        settings.specialOfferChance = Math.max(0, Math.min(100, settings.specialOfferChance));
        if (settings.roles == null) settings.roles = new HashMap<>();
        if (settings.items == null) settings.items = new HashMap<>();
        if (settings.blacklist == null) settings.blacklist = new String[0];
        settings.roles.entrySet().removeIf(entry -> !MilitaryRelations.validId(entry.getKey())
                || entry.getValue() == null || !entry.getValue().valid());
        settings.roles.putIfAbsent("vehicles", Role.specialty("equipment", "supplies"));
        settings.roles.putIfAbsent("specialist", Role.specialty("attachments", "firearms", "equipment"));
        settings.roles.forEach((profession, role) -> role.profession = profession);

        for (Map.Entry<String, Rule> entry : settings.items.entrySet()) {
            String id = entry.getKey();
            Rule rule = entry.getValue();
            if (rule == null || !rule.valid() || id.length() > 120) continue;
            if (id.startsWith("ore:")) {
                ORES.put(id.substring(4), rule);
                continue;
            }
            ItemStack stack = UnitPresets.Preset.item(id);
            if (stack == null || !validStack(stack)) continue;
            Listing listing = new Listing(id(stack), stack, rule);
            CONFIGURED.put(listing.id, listing);
        }
        for (Object entry : Item.itemRegistry) {
            if (!(entry instanceof Item)) continue;
            ItemStack stack = new ItemStack((Item)entry);
            Listing listing = automatic(stack);
            if (listing != null && listing.rule.buy > 0) BUY.put(listing.id, listing);
        }
        for (Listing listing : CONFIGURED.values()) {
            if (listing.rule.buy == 0) BUY.remove(listing.id);
            else BUY.put(listing.id, listing);
        }
        TradeSearch.indexWeaponCompatibility();
    }

    static boolean enabled(String role, boolean sell) {
        Role definition = settings.roles.get(role);
        return settings.enabled && definition != null && (sell ? definition.sellsTo : definition.sellsFrom)
                && (definition.categories.length > 0 || definition.items.length > 0);
    }

    static boolean recruits(String role) {
        Role definition = settings.roles.get(role);
        return definition != null && definition.recruit != null ? definition.recruit
                : "quartermaster".equals(role) || "recruitment".equals(role) || "contract".equals(role);
    }

    static boolean offersQuests(String role) {
        Role definition = settings.roles.get(role);
        return definition == null || definition.quests;
    }

    private static boolean validStack(ItemStack stack) {
        if (stack == null || stack.getItem() == null || stack.stackSize <= 0 || stack.stackSize > stack.getMaxStackSize()
                || stack.getItemDamage() < 0 || MilitarySupplies.coinIndex(stack) >= 0) return false;
        return !stack.isItemStackDamageable() || stack.getItemDamage() <= stack.getMaxDamage();
    }

    private static String id(ItemStack stack) {
        return Item.itemRegistry.getNameForObject(stack.getItem()) + (stack.getHasSubtypes() ? "@" + stack.getItemDamage() : "");
    }

    private static Listing automatic(ItemStack stack) {
        Item item = stack.getItem();
        String id = id(stack);
        Rule rule = new Rule();
        if (item instanceof HMGItem_Unified_Guns) {
            String kind = WeaponCatalog.classification((HMGItem_Unified_Guns)item);
            rule.category = "firearms";
            rule.buy = "LAUNCHER".equals(kind) ? 170 : "MACHINE_GUN".equals(kind) || "SNIPER_RIFLE".equals(kind) ? 115
                    : "SHOTGUN".equals(kind) ? 70 : 84;
            rule.sell = rule.buy / 4;
            rule.stock = 3;
            rule.reputation = rule.buy > 100 ? 100 : -99;
        } else if (item instanceof HMGItemCustomMagazine || item instanceof HMGItemBullet_with_Internal_Bullet) {
            rule.category = "ammunition";
            rule.buy = 6;
            rule.sell = 1;
            rule.stock = 48;
        } else if (item instanceof HMGItemAttachmentBase) {
            rule.category = "attachments";
            rule.buy = 28;
            rule.sell = 6;
            rule.stock = 6;
        } else if ((id.startsWith("GVCMob:") || id.startsWith("GVCGuns:")) && (item instanceof ItemArmor || item instanceof ItemFood)) {
            rule.category = item instanceof ItemFood ? "supplies" : "equipment";
            rule.buy = item instanceof ItemFood ? 6 : 40;
            rule.sell = item instanceof ItemFood ? 1 : 8;
        } else {
            String vehicle = MilitaryVehicles.saleCategory(item);
            if (vehicle == null) return null;
            rule.category = "equipment";
            rule.stock = 1;
            switch (vehicle) {
                case "civilian": rule.buy = 180; rule.reputation = 0; break;
                case "military_transport": case "truck": case "agricultural": rule.buy = 400; rule.reputation = 100; break;
                case "industrial": rule.buy = 620; rule.reputation = 180; break;
                case "technical": case "armored_car": case "emplacement": rule.buy = 700; rule.reputation = 300; break;
                case "apc": case "ifv": case "light_tank": case "legacy_tank": case "static_artillery": rule.buy = 1200; rule.reputation = 600; break;
                default: rule.buy = 2200; rule.reputation = 1000; break;
            }
        }
        return new Listing(id, stack, rule);
    }

    private static Listing selling(ItemStack stack) {
        if (!validStack(stack)) return null;
        String id = id(stack);
        Listing result = CONFIGURED.get(id);
        if (result == null) result = BUY.get(id);
        if (result == null && settings.oreDictionary) {
            int[] ids = OreDictionary.getOreIDs(stack);
            for (int code : ids) {
                Rule rule = ORES.get(OreDictionary.getOreName(code));
                if (rule != null && (result == null || result.rule.sell < rule.sell)) {
                    result = new Listing(id, stack, rule);
                }
            }
        }
        return result;
    }

    private static boolean permitted(Listing listing, String faction, Role role, Occupation post, boolean sell) {
        if (listing == null || role == null || Arrays.asList(settings.blacklist).contains(listing.id)
                || Arrays.asList(settings.blacklist).contains(Item.itemRegistry.getNameForObject(listing.stack.getItem()))
                || Arrays.asList(role.blacklist).contains(listing.id)) return false;
        if (sell && !settings.vanillaResources && listing.id.startsWith("minecraft:") && "resources".equals(listing.rule.category)) return false;
        boolean explicit = Arrays.asList(role.items).contains(listing.id);
        if (!explicit && !Arrays.asList(role.categories).contains(listing.rule.category)) return false;
        String vehicle = MilitaryVehicles.saleCategory(listing.stack.getItem());
        if (vehicle != null && !enabledVehicle(faction, role, listing, explicit)) return false;
        if (sell || "resources".equals(listing.rule.category) || "supplies".equals(listing.rule.category)) return true;
        MilitaryRelations.Faction profile = MilitaryRelations.definition(faction);
        String[] equipment = !MilitaryRelations.dynamic(faction) && post.equipment.length > 0 ? post.equipment : profile.equipment;
        if (equipment.length > 0) return Arrays.asList(equipment).contains(listing.id);
        if (explicit || !(listing.stack.getItem() instanceof HMGItem_Unified_Guns) || profile.firearmClasses.length == 0) return true;
        String classification = WeaponCatalog.classification((HMGItem_Unified_Guns)listing.stack.getItem());
        return classification.isEmpty() || Arrays.asList(profile.firearmClasses).contains(classification);
    }

    private static boolean enabledVehicle(String faction, Role role, Listing listing, boolean explicit) {
        Entry entry = MilitaryVehicles.marketEntry(faction, listing.stack.getItem());
        if (entry == null) return false;
        if (explicit) return true;
        if ("general".equals(role.profession)) return GroundVehicleRoster.nonCombat(entry.category);
        return !Arrays.asList("weapons", "ammunition", "resources", "specialist").contains(role.profession);
    }

    private static int price(Listing listing, ItemStack stack, String faction, Role role, Occupation post, EntityPlayer player, boolean sell) {
        int discount = Math.min(settings.discountCap, MilitaryRelations.discount(player.getUniqueID(), faction));
        int factionPrice = MilitaryRelations.definition(faction).price;
        if (!sell) {
            int calculated = (int)(((long)listing.rule.buy * factionPrice * role.price * post.pricePercent()
                    * (100 - discount) + 99999999) / 100000000);
            Entry vehicle = MilitaryVehicles.marketEntry(faction, stack.getItem());
            if (vehicle != null) calculated = (int)Math.min(Integer.MAX_VALUE, (calculated * (long)vehicle.tier.pricePercent + 99) / 100);
            return Math.max((listing.rule.buy + 2) / 3, calculated);
        }
        int bestSale = listing.rule.sell * (100 + Math.min(settings.saleBonus, discount)) / 100;
        if (stack.isItemStackDamageable() && !(stack.getItem() instanceof HMGItem_Unified_Guns) && stack.getMaxDamage() > 0) {
            bestSale = bestSale * (stack.getMaxDamage() - stack.getItemDamage()) / stack.getMaxDamage();
        }
        Listing purchase = BUY.get(listing.id);
        if (purchase != null) {
            bestSale = Math.min(bestSale, (purchase.rule.buy + 2) / 3 - 1);
        }
        return Math.max(0, bestSale);
    }

    static VehiclePrice recruitmentVehiclePrice(EntityPlayer player, EntityMilitaryTrader trader, ItemStack stack) {
        Listing listing = BUY.get(id(stack));
        Role role = settings.roles.getOrDefault(trader.location().role, new Role());
        if (listing == null || Arrays.asList(settings.blacklist).contains(listing.id)
                || Arrays.asList(settings.blacklist).contains(Item.itemRegistry.getNameForObject(stack.getItem()))
                || Arrays.asList(role.blacklist).contains(listing.id)) return null;
        String[] equipment = trader.post().equipment;
        if (equipment.length == 0 || MilitaryRelations.dynamic(trader.faction())) equipment = MilitaryRelations.definition(trader.faction()).equipment;
        if (equipment.length > 0 && !Arrays.asList(equipment).contains(listing.id)) return null;
        Entry vehicle = MilitaryVehicles.marketEntry(trader.faction(), stack.getItem());
        if (vehicle == null) return null;
        return new VehiclePrice(price(listing, stack, trader.faction(), role, trader.post(), player, false), required(listing, vehicle));
    }

    private static int required(Listing listing, Entry vehicle) {
        if (vehicle == null || vehicle.tier == GroundVehicleRoster.Tier.LEGACY) return listing.rule.reputation;
        int scale = Math.min(100, vehicle.tier.pricePercent);
        return Math.max(listing.rule.reputation * scale / 100, vehicle.tier.reputation);
    }

    static int vehicleCrewRequirement(Entry vehicle) {
        Listing listing = BUY.get(id(new ItemStack(vehicle.item)));
        return listing == null ? vehicle.tier.reputation : required(listing, vehicle);
    }

    static boolean vehicleAllegiance(EntityPlayer player, String faction, Entry vehicle) {
        return vehicle == null || vehicle.tier != GroundVehicleRoster.Tier.EXCEPTIONAL
                || faction.equals(MilitaryRelations.serviceFaction(player.getUniqueID()))
                || MilitaryRelations.member(player.getUniqueID(), faction);
    }

    static final class VehiclePrice {
        final int coins, reputation;

        VehiclePrice(int coins, int reputation) {
            this.coins = coins;
            this.reputation = reputation;
        }
    }

    static String transact(EntityPlayer player, EntityMilitaryTrader trader, Quote quote, int revision, String request) {
        MilitarySystem.requireServerThread();
        if (quote == null || quote.revision != revision) return "trade_changed";
        Occupation.TraderLocation location = trader.location();
        Occupation post = trader.post();
        String faction = trader.faction();
        long epoch = epoch(player);
        if (location == null || post == null || !quote.faction.equals(faction)
                || epoch != quote.epoch || !MilitaryRecruitment.permitted(player, trader, post)) return "trade_changed";

        Map<Integer, Integer> quantities = quantities(request, quote.bids.size());
        if (quantities.isEmpty()) return "trade_invalid";
        Role role = settings.roles.get(location.role);
        Assortment market = assortment(trader, epoch);
        MilitaryEconomy economy = MilitaryEconomy.get();
        MilitaryEconomy.Account account = economy.account(player.getUniqueID());
        MilitaryInventory inventory = new MilitaryInventory(player.inventory);
        Map<String, Integer> purchases = new LinkedHashMap<>();
        long buyTotal = 0, sellTotal = 0;
        int reputation = MilitaryRelations.personalReputation(player.getUniqueID(), faction);

        for (Map.Entry<Integer, Integer> line : quantities.entrySet()) {
            Bid bid = quote.bids.get(line.getKey());
            int quantity = line.getValue();
            if (!enabled(location.role, bid.sell)) return "trade_invalid";
            ItemStack stack = bid.sell ? player.inventory.getStackInSlot(bid.slot) : bid.stack;
            Listing listing = bid.sell ? selling(stack) : BUY.get(bid.id);
            if (!permitted(listing, faction, role, post, bid.sell)) return "trade_invalid";
            if (bid.sell) {
                if (!ItemStack.areItemStacksEqual(bid.stack, stack) || stack.stackSize < quantity) return "trade_changed";
            } else {
                if (!market.offers.contains(listing)) return "trade_changed";
                Entry vehicle = MilitaryVehicles.marketEntry(faction, listing.stack.getItem());
                if (!vehicleAllegiance(player, faction, vehicle)) return "allegiance_locked";
                if (reputation < required(listing, vehicle)) return "reputation_locked";
                if (quantity > available(location, listing, epoch, market)) return "trade_stock";
            }
            int price = tradePrice(listing, stack, faction, role, post, player, bid.sell, market);
            if (price <= 0 || price != bid.price || quantity > bid.maximum) return "trade_changed";
            if (bid.sell) {
                inventory.takeSlot(bid.slot, quantity);
                sellTotal += (long)price * quantity;
            } else {
                purchases.put(bid.id, quantity);
                buyTotal += (long)price * quantity;
            }
        }

        if (role.liquidity > 0 && sellTotal > liquidity(location, role, epoch)) return "trade_liquidity";
        long net = sellTotal - buyTotal;
        if (net < -account.currency) return "funds";
        if (net > MilitaryEconomy.MAX_BALANCE - account.currency) return "trade_balance_full";
        for (Map.Entry<String, Integer> line : purchases.entrySet()) {
            if (!inventory.add(BUY.get(line.getKey()).stack, line.getValue())) return "trade_inventory";
        }

        // All requests are drained on the server thread. The copies and totals above
        // must pass before any inventory slot, stock counter or balance is changed.
        if (location.commerceEpoch != epoch) {
            location.commerceEpoch = epoch;
            location.liquidityUsed = 0;
            location.stockUsed.clear();
        }
        inventory.commit();
        account.currency += net;
        if (role.liquidity > 0) location.liquidityUsed += sellTotal;
        for (Map.Entry<String, Integer> line : purchases.entrySet()) {
            if (BUY.get(line.getKey()).rule.stock > 0) location.stockUsed.merge(line.getKey(), line.getValue(), Integer::sum);
        }
        economy.changed(account);
        WorldSavedData_Flag.get(player.worldObj).markDirty();
        boolean equipment = purchases.keySet().stream().map(BUY::get).anyMatch(listing ->
                "equipment".equals(listing.rule.category) || "firearms".equals(listing.rule.category));
        CampaignProgress.trade(player, buyTotal, sellTotal, equipment, account.currency);
        if (!purchases.isEmpty() && player instanceof net.minecraft.entity.player.EntityPlayerMP)
            QuestTraining.event((net.minecraft.entity.player.EntityPlayerMP)player, "trade");
        return "trade_complete";
    }

    private static Map<Integer, Integer> quantities(String request, int size) {
        if (request.isEmpty() || request.length() > BATCH_PAYLOAD_LIMIT) return Collections.emptyMap();
        String[] lines = request.split(",", -1);
        if (lines.length > MAX_BATCH_LINES) return Collections.emptyMap();
        Map<Integer, Integer> quantities = new LinkedHashMap<>();
        for (String line : lines) {
            int split = line.indexOf(':');
            if (split < 1 || split > 3 || line.length() - split < 2 || line.length() - split > 4) return Collections.emptyMap();
            try {
                int key = Integer.parseInt(line.substring(0, split));
                int quantity = Integer.parseInt(line.substring(split + 1));
                if (key < 0 || key >= size || quantity <= 0 || quantity > settings.maxQuantity
                        || quantities.put(key, quantity) != null) return Collections.emptyMap();
            } catch (NumberFormatException failure) {
                return Collections.emptyMap();
            }
        }
        return quantities;
    }

    static long epoch(EntityPlayer player) { return player.worldObj.getTotalWorldTime() / settings.restockTicks; }

    private static int available(Occupation.TraderLocation location, Listing listing, long epoch, Assortment market) {
        return listing.rule.stock <= 0 ? settings.maxQuantity : Math.max(0, listing.rule.stock
                + market.surplus.getOrDefault(listing.id, 0)
                - (location.commerceEpoch == epoch ? location.stockUsed.getOrDefault(listing.id, 0) : 0));
    }

    private static long liquidity(Occupation.TraderLocation location, Role role, long epoch) {
        if (role.liquidity == 0) return Long.MAX_VALUE;
        return Math.max(0, role.liquidity - (location.commerceEpoch == epoch ? location.liquidityUsed : 0));
    }

    private static int tradePrice(Listing listing, ItemStack stack, String faction, Role role, Occupation post,
                                  EntityPlayer player, boolean sell, Assortment market) {
        int ordinary = price(listing, stack, faction, role, post, player, sell);
        int discount = sell ? 0 : market.discounts.getOrDefault(listing.id, 0);
        // Keep the same floor used to cap resale value, including cross-merchant resale.
        return discount == 0 ? ordinary : Math.max((listing.rule.buy + 2) / 3,
                (int)((ordinary * (100L - discount) + 99) / 100));
    }

    static Quote snapshot(NBTTagCompound snapshot, EntityPlayer player, EntityMilitaryTrader trader, int revision) {
        Occupation.TraderLocation location = trader.location();
        String faction = trader.faction();
        if (location == null || !MilitaryRelations.available(faction)) return null;
        Role role = settings.roles.get(location.role);
        long epoch = epoch(player);
        Quote quote = new Quote(revision, faction, epoch);
        snapshot.setInteger("TradeRevision", revision);
        if (role == null) return quote;
        Occupation post = trader.post();
        Assortment market = assortment(trader, epoch);
        long liquidity = liquidity(location, role, epoch);
        snapshot.setLong("TradeCapacity", liquidity == Long.MAX_VALUE ? -1 : liquidity);
        NBTTagList carried = new NBTTagList();
        if (enabled(location.role, true)) for (int slot = 0; slot < player.inventory.mainInventory.length; slot++) {
            ItemStack stack = player.inventory.mainInventory[slot];
            Listing listing = selling(stack);
            if (!permitted(listing, faction, role, post, true)) continue;
            int price = tradePrice(listing, stack, faction, role, post, player, true, market);
            if (price == 0) continue;
            int maximum = Math.min(settings.maxQuantity, stack.stackSize);
            int capacity = (int)Math.min(maximum, liquidity / price);
            Bid bid = new Bid(listing, stack.copy(), true, slot, price, capacity, listing.rule.reputation);
            NBTTagCompound row = new NBTTagCompound();
            row.setInteger("Count", stack.stackSize);
            writeBid(row, quote, bid);
            carried.appendTag(row);
        }
        NBTTagList rows = new NBTTagList();
        int reputation = MilitaryRelations.personalReputation(player.getUniqueID(), faction);
        if (enabled(location.role, false)) for (Listing listing : market.offers) {
            Entry vehicle = MilitaryVehicles.marketEntry(faction, listing.stack.getItem());
            int requirement = required(listing, vehicle);
            int stock = available(location, listing, epoch, market);
            boolean eligible = reputation >= requirement && vehicleAllegiance(player, faction, vehicle);
            Bid bid = new Bid(listing, listing.stack, false, -1,
                    tradePrice(listing, listing.stack, faction, role, post, player, false, market),
                    eligible ? Math.min(settings.maxQuantity, stock) : 0, requirement);
            NBTTagCompound row = item(listing.stack);
            row.setInteger("Stock", stock);
            row.setBoolean("Unlimited", listing.rule.stock == 0);
            row.setBoolean("Allegiance", vehicleAllegiance(player, faction, vehicle));
            row.setInteger("Offer", market.discounts.getOrDefault(listing.id, 0));
            row.setInteger("Surplus", market.surplus.getOrDefault(listing.id, 0));
            if (listing.rule.aliases.length > 0) row.setString("Aliases", String.join(" ", listing.rule.aliases));
            writeBid(row, quote, bid);
            rows.appendTag(row);
        }
        snapshot.setTag("TradeRows", rows);
        snapshot.setTag("TradeSales", carried);
        return quote;
    }

    private static void writeBid(NBTTagCompound row, Quote quote, Bid bid) {
        row.setInteger("Bid", quote.bids.size());
        quote.bids.add(bid);
        row.setString("Id", bid.id);
        row.setInteger("Slot", bid.slot);
        row.setString("Category", bid.category);
        row.setInteger("Price", bid.price);
        row.setInteger("Max", bid.maximum);
        row.setInteger("Reputation", bid.reputation);
    }

    private static Assortment assortment(EntityMilitaryTrader trader, long restock) {
        Occupation.TraderLocation station = trader.location();
        Occupation settlement = trader.post();
        String faction = trader.faction();
        long rotation = settings.rotatingStock ? restock / settings.rotationRestocks : 0;
        Assortment cached = station.assortment;
        if (cached != null && cached.settings == settings && cached.rotation == rotation && faction.equals(cached.faction)) return cached;

        long serviceSeed = settlement.id.getMostSignificantBits() ^ settlement.id.getLeastSignificantBits()
                ^ ((long)station.key.hashCode() << 32) ^ faction.hashCode();
        Random random = new Random(serviceSeed + rotation * 0x9E3779B97F4A7C15L);
        Role role = settings.roles.get(station.role);
        List<Entry> vehicles = MilitaryVehicles.marketStock(trader, rotation);
        Set<Item> familiar = rosterEquipment(faction);
        Map<String, List<Listing>> pools = new LinkedHashMap<>();
        List<Listing> candidates = new ArrayList<>(BUY.values());
        candidates.sort(Comparator.comparing(listing -> listing.id));
        Collections.shuffle(candidates, random);
        for (Listing listing : candidates) {
            if (!permitted(listing, faction, role, settlement, false)) continue;
            Entry vehicle = MilitaryVehicles.marketEntry(faction, listing.stack.getItem());
            if (vehicle != null && !vehicles.contains(vehicle)) continue;
            pools.computeIfAbsent(displayCategory(listing), key -> new ArrayList<>()).add(listing);
        }
        List<Listing> offers = new ArrayList<>();
        Set<Listing> added = new HashSet<>();
        for (List<Listing> pool : pools.values()) {
            // Give the faction's actual issued equipment an advantage while still cycling related stock.
            pool.sort(Comparator.comparing(listing -> !familiar.contains(listing.stack.getItem())));
            if (!pool.isEmpty()) appendOffer(offers, added, pool.get(0));
        }
        int scale = assortmentCapacity(settlement, role);
        for (int round = 0; offers.size() < scale; round++) {
            int previous = offers.size();
            for (Map.Entry<String, List<Listing>> group : pools.entrySet()) {
                List<Listing> pool = group.getValue();
                if (round < pool.size()) appendOffer(offers, added, pool.get(round));
                if (offers.size() >= scale) break;
            }
            if (offers.size() == previous && round > 0) break;
        }

        Map<String, Integer> discounts = new HashMap<>();
        Map<String, Integer> surplus = new HashMap<>();
        if (settings.rotatingStock && !offers.isEmpty() && random.nextInt(100) < settings.specialOfferChance) {
            List<Listing> specials = new ArrayList<>(offers);
            specials.removeIf(listing -> listing.rule.buy < 6 || MilitaryVehicles.isVehicleItem(listing.stack.getItem()));
            Collections.shuffle(specials, random);
            for (int i = 0; i < Math.min(specials.size(), scale >= 28 ? 2 : 1); i++) {
                Listing special = specials.get(i);
                discounts.put(special.id, 10 + random.nextInt(4) * 5);
                if (special.rule.stock >= 4 && ("ammunition".equals(special.rule.category) || "supplies".equals(special.rule.category))) {
                    surplus.put(special.id, special.rule.stock / 2);
                }
            }
        }
        offers.sort(Comparator.<Listing, Boolean>comparing(listing -> !discounts.containsKey(listing.id))
                .thenComparing(MilitaryCommerce::displayCategory).thenComparing(listing -> listing.id));
        return station.assortment = new Assortment(settings, faction, rotation, offers, discounts, surplus);
    }

    private static int assortmentCapacity(Occupation settlement, Role role) {
        if (role == null) return 0;
        int capacity = settings.assortmentSize * (role.assortmentPercent > 0 ? role.assortmentPercent : 100) / 100;
        SettlementCategory category = settlement.category();
        if (category == SettlementCategory.CITY || "command".equals(settlement.hierarchy)) capacity += 8;
        else if (category == SettlementCategory.TOWN || "regional".equals(settlement.hierarchy)) capacity += 3;
        else if (category == SettlementCategory.SMALL_FORTIFIED_POSITION) capacity -= 4;
        if (settlement.pricePercent() < 100) capacity += 2;
        if (settlement.pricePercent() > 110) capacity -= 2;
        return Math.min(72, Math.max(8, capacity));
    }

    private static Set<Item> rosterEquipment(String faction) {
        Set<Item> result = new HashSet<>();
        for (UnitPresets.Preset preset : UnitPresets.all()) {
            if (!faction.equals(preset.faction)) continue;
            for (String id : Arrays.asList(preset.primary, preset.secondary)) {
                ItemStack stack = UnitPresets.Preset.item(id);
                if (stack == null) continue;
                result.add(stack.getItem());
                if (!(stack.getItem() instanceof HMGItem_Unified_Guns)) continue;
                HMGItem_Unified_Guns gun = (HMGItem_Unified_Guns)stack.getItem();
                if (gun.gunInfo.magazine != null) Collections.addAll(result, gun.gunInfo.magazine);
            }
        }
        return result;
    }

    private static void appendOffer(List<Listing> offers, Set<Listing> added, Listing listing) {
        if (added.add(listing)) offers.add(listing);
    }

    static final class Assortment {
        final Settings settings;
        final String faction;
        final long rotation;
        final List<Listing> offers;
        final Map<String, Integer> discounts, surplus;

        Assortment(Settings settings, String faction, long rotation, List<Listing> offers,
                   Map<String, Integer> discounts, Map<String, Integer> surplus) {
            this.settings = settings;
            this.faction = faction;
            this.rotation = rotation;
            this.offers = offers;
            this.discounts = discounts;
            this.surplus = surplus;
        }
    }

    static final class Quote {
        final int revision;
        final String faction;
        final long epoch;
        final List<Bid> bids = new ArrayList<>();

        Quote(int revision, String faction, long epoch) {
            this.revision = revision;
            this.faction = faction;
            this.epoch = epoch;
        }
    }

    private static String displayCategory(Listing listing) {
        Item item = listing.stack.getItem();
        if (MilitaryVehicles.isVehicleItem(item)) return "vehicles";
        if (item instanceof ItemArmor) return "armor";
        String category = listing.rule.category;
        return "equipment".equals(category) || "resources".equals(category) ? "misc" : category;
    }

    private static NBTTagCompound item(ItemStack stack) {
        NBTTagCompound row = new NBTTagCompound();
        ItemStack icon = new ItemStack(stack.getItem(), 1, stack.getItemDamage());
        row.setTag("Stack", icon.writeToNBT(new NBTTagCompound()));
        row.setInteger("Count", stack.stackSize);
        if (stack.hasDisplayName()) {
            String display = stack.getDisplayName();
            row.setString("CustomName", display.substring(0, Math.min(96, display.length())));
        }
        return row;
    }

    static final class Bid {
        final String id, category;
        final ItemStack stack;
        final boolean sell;
        final int slot, price, maximum, reputation;

        Bid(Listing listing, ItemStack stack, boolean sell, int slot, int price, int maximum, int reputation) {
            id = listing.id;
            category = displayCategory(listing);
            this.reputation = reputation;
            this.stack = stack;
            this.sell = sell;
            this.slot = slot;
            this.price = price;
            this.maximum = maximum;
        }
    }

    private static final class Listing {
        final String id;
        final ItemStack stack;
        final Rule rule;

        Listing(String id, ItemStack stack, Rule rule) {
            this.id = id;
            this.stack = stack;
            this.rule = rule;
        }
    }

    private static final class Settings {
        boolean enabled = true, vanillaResources = true, oreDictionary = false, rotatingStock = true;
        int maxQuantity = 64, discountCap = 30, saleBonus = 20, restockTicks = 12000;
        int rotationRestocks = 3, assortmentSize = 24, specialOfferChance = 35;
        String[] blacklist = {};
        Map<String, Rule> items = new LinkedHashMap<>();
        Map<String, Role> roles = new LinkedHashMap<>();
    }

    private static final class Role {
        String[] categories = {}, items = {}, blacklist = {};
        int price = 100, liquidity, assortmentPercent;
        transient String profession = "";
        Boolean recruit;
        boolean sellsFrom = true, sellsTo = true, quests = true;

        static Role specialty(String... categories) {
            Role role = new Role();
            role.categories = categories;
            return role;
        }

        boolean valid() {
            return categories != null && items != null && blacklist != null && price >= 25 && price <= 400
                    && liquidity >= 0 && liquidity <= 1000000 && assortmentPercent >= 0 && assortmentPercent <= 200;
        }
    }

    private static final class Rule {
        String category = "resources";
        String[] aliases = {};
        int buy, sell, stock = 32, reputation = -100;
        boolean valid() {
            return aliases != null && aliases.length <= 12
                    && Arrays.stream(aliases).allMatch(alias -> alias != null && alias.length() <= 64)
                    && String.join(" ", aliases).getBytes(StandardCharsets.UTF_8).length <= 192
                    && Arrays.asList(CATEGORIES).contains(category) && buy >= 0 && buy <= 100000 && sell >= 0
                    && sell <= 100000 && stock >= 0 && stock <= 10000 && reputation == MilitaryRelations.clamp(reputation);
        }
    }
}
