package hmggvcmob.military;

import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IChatComponent;
import net.minecraftforge.event.ServerChatEvent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

public final class AlignmentTitles {
    static final int[] DEFAULT_THRESHOLDS = {-1000, -350, -100, -1, 0, 1, 25, 75, 175, 350, 700, 1500};
    private static int[] thresholds = DEFAULT_THRESHOLDS;
    static final String[] LEVELS = {"nemesis", "outlaw", "hostile", "distrusted", "outsider", "recognized",
            "trusted", "friend", "ally", "defender", "hero", "legend"};
    private static final int FIRST_EARNED = 5, ALLY = 8, PAGE_SIZE = 28;
    private static final String CAMPAIGN_PREFIX = "achievement/";
    private static final int CAMPAIGN_COLOR = 0xE2C77E;

    private AlignmentTitles() {}

    static void configure(int[] values) {
        thresholds = DEFAULT_THRESHOLDS;
        if (values.length != LEVELS.length || values[4] != 0 || values[5] != 1) return;
        for (int i = 1; i < values.length; i++) if (values[i] <= values[i - 1]) return;
        thresholds = values;
    }

    static String key(String faction, int score) {
        if (MilitaryRelations.permanentlyHostile(faction)) return "gvc.alignment.cinder_raiders.nemesis";
        return prefix(faction) + LEVELS[tier(score)];
    }

    private static int tier(int score) {
        int tier = thresholds.length - 1;
        while (tier > 0 && score < thresholds[tier]) tier--;
        return tier;
    }

    static int next(int score) {
        for (int threshold : thresholds) if (threshold > score) return threshold;
        return score;
    }

    private static String prefix(String faction) {
        switch (faction) {
            case "maritime": case "insurgency": case "free_company": case "crossroads": case "dunewatch":
            case "northline": case "boreal": case "orkhon": case "maharlika": case "qadir": case "independent": return "gvc.alignment." + faction + ".";
            default: return "gvc.alignment.generic.";
        }
    }

    static ChatComponentTranslation chat(String faction, int score) { return new ChatComponentTranslation(key(faction, score)); }

    static boolean record(MilitaryEconomy.Account account, String faction, int score) {
        int earnedTier = tier(score);
        if (earnedTier < FIRST_EARNED || !MilitaryRelations.isFaction(faction) || MilitaryRelations.permanentlyHostile(faction)) return false;
        EarnedFaction previous = account.earnedTitles.get(faction);
        if (previous != null && previous.highestTier >= earnedTier) return false;
        account.earnedTitles.put(faction, new EarnedFaction(earnedTier, MilitaryRelations.displayName(faction), MilitaryRelations.color(faction)));
        return true;
    }

    static void read(MilitaryEconomy.Account account, NBTTagCompound tag) {
        NBTTagList history = tag.getTagList("EarnedAlignmentTitles", 10);
        for (int index = 0; index < history.tagCount(); index++) {
            NBTTagCompound entry = history.getCompoundTagAt(index);
            String faction = entry.getString("Faction");
            int highest = entry.getInteger("Tier");
            if (!MilitaryRelations.validId(faction) || highest < FIRST_EARNED || highest >= LEVELS.length) continue;
            account.earnedTitles.put(faction, new EarnedFaction(highest, entry.getString("Name"), entry.getInteger("Color")));
        }
        if (!tag.hasKey("EarnedAlignmentTitles", 9)) account.relations.forEach((faction, score) -> record(account, faction, score));
        account.equippedTitle = tag.getString("EquippedTitle");
    }

    static void write(MilitaryEconomy.Account account, NBTTagCompound tag) {
        NBTTagList history = new NBTTagList();
        account.earnedTitles.forEach((faction, earned) -> {
            NBTTagCompound entry = new NBTTagCompound();
            entry.setString("Faction", faction);
            entry.setInteger("Tier", earned.highestTier);
            entry.setString("Name", earned.name);
            entry.setInteger("Color", earned.color);
            history.appendTag(entry);
        });
        tag.setTag("EarnedAlignmentTitles", history);
        if (!account.equippedTitle.isEmpty()) tag.setString("EquippedTitle", account.equippedTitle);
    }

    static void request(EntityPlayerMP player, int page, String selection, boolean equip) {
        MilitaryEconomy economy = MilitaryEconomy.get();
        MilitaryEconomy.Account account = economy.account(player.getUniqueID());
        String response = "";
        if (equip) {
            if (selection.isEmpty() || eligible(account, selection)) {
                account.equippedTitle = selection;
                economy.markDirty();
                response = selection.isEmpty() ? "removed" : "equipped";
            } else response = "ineligible";
        }
        clearIneligible(economy, account);
        MilitaryNetwork.send(player, MilitaryNetwork.TITLES_WINDOW, snapshot(player, account, page, response));
    }

    private static boolean eligible(MilitaryEconomy.Account account, String id) {
        if (id.startsWith(CAMPAIGN_PREFIX)) {
            CampaignAchievements.Definition definition = CampaignAchievements.get(id.substring(CAMPAIGN_PREFIX.length()));
            return definition != null && definition.title && CampaignProgress.has(account, definition.id);
        }
        int split = id.lastIndexOf(':');
        if (split < 1) return false;
        String faction = id.substring(0, split);
        EarnedFaction earned = account.earnedTitles.get(faction);
        if (earned == null) return false;
        for (int tier = FIRST_EARNED; tier <= earned.highestTier; tier++) {
            if (id.substring(split + 1).equals(LEVELS[tier])) return eligible(account, faction, tier);
        }
        return false;
    }

    private static boolean eligible(MilitaryEconomy.Account account, String faction, int tier) {
        if (tier != ALLY) return true;
        // These titles imply an active relationship. "Honored by" titles are historical honors.
        if ("orkhon".equals(faction) || "boreal".equals(faction) || "dunewatch".equals(faction)) return true;
        return MilitaryRelations.available(faction) && MilitaryRelations.personalReputation(account.owner, faction) >= thresholds[tier];
    }

    private static void clearIneligible(MilitaryEconomy economy, MilitaryEconomy.Account account) {
        if (account.equippedTitle.isEmpty() || eligible(account, account.equippedTitle)) return;
        account.equippedTitle = "";
        economy.markDirty();
    }

    private static NBTTagCompound snapshot(EntityPlayerMP player, MilitaryEconomy.Account account, int page, String response) {
        NBTTagCompound data = new NBTTagCompound();
        data.setInteger("Dimension", player.dimension);
        data.setString("Result", response);
        data.setBoolean("Chat", MilitaryConfig.chatTitles);
        if (!account.equippedTitle.isEmpty()) data.setString("Equipped", titleKey(account.equippedTitle));
        List<Map.Entry<String, EarnedFaction>> factions = new ArrayList<>(account.earnedTitles.entrySet());
        factions.sort(Comparator.comparing((Map.Entry<String, EarnedFaction> entry) -> entry.getValue().name)
                .thenComparing(Map.Entry::getKey));
        int count = factions.stream().mapToInt(entry -> entry.getValue().highestTier - FIRST_EARNED + 1).sum();
        List<String> campaign = new ArrayList<>();
        for (CampaignAchievements.Definition definition : CampaignAchievements.all()) {
            if (definition.title && CampaignProgress.has(account, definition.id)) campaign.add(CAMPAIGN_PREFIX + definition.id);
        }
        count += campaign.size();
        int pages = Math.max(1, (count + PAGE_SIZE - 1) / PAGE_SIZE);
        page = Math.max(0, Math.min(pages - 1, page));
        data.setInteger("Page", page);
        data.setInteger("Pages", pages);
        int first = page * PAGE_SIZE, index = 0;
        NBTTagList rows = new NBTTagList();
        for (String id : campaign) {
            if (index++ < first || rows.tagCount() >= PAGE_SIZE) continue;
            NBTTagCompound row = new NBTTagCompound();
            row.setString("Id", id);
            row.setString("Title", titleKey(id));
            row.setString("FactionKey", "gvc.campaign.title_source");
            row.setInteger("Color", CAMPAIGN_COLOR);
            row.setBoolean("Eligible", true);
            row.setBoolean("Equipped", id.equals(account.equippedTitle));
            rows.appendTag(row);
        }
        for (Map.Entry<String, EarnedFaction> entry : factions) {
            String faction = entry.getKey();
            EarnedFaction earned = entry.getValue();
            boolean available = MilitaryRelations.available(faction);
            for (int tier = earned.highestTier; tier >= FIRST_EARNED; tier--, index++) {
                if (index < first || rows.tagCount() >= PAGE_SIZE) continue;
                String id = faction + ":" + LEVELS[tier];
                NBTTagCompound row = new NBTTagCompound();
                row.setString("Id", id);
                row.setString("Title", prefix(faction) + LEVELS[tier]);
                row.setString("Faction", available ? MilitaryRelations.displayName(faction) : earned.name);
                row.setInteger("Color", available ? MilitaryRelations.color(faction) : earned.color);
                row.setBoolean("Eligible", eligible(account, faction, tier));
                row.setBoolean("Equipped", id.equals(account.equippedTitle));
                if (available) row.setString("Alignment", key(faction, MilitaryRelations.personalReputation(account.owner, faction)));
                rows.appendTag(row);
            }
            if (rows.tagCount() >= PAGE_SIZE) break;
        }
        data.setTag("Titles", rows);
        return data;
    }

    private static String titleKey(String id) {
        if (id.startsWith(CAMPAIGN_PREFIX)) return "gvc.campaign.achievement." + id.substring(CAMPAIGN_PREFIX.length()) + ".title";
        int split = id.lastIndexOf(':');
        return prefix(id.substring(0, split)) + id.substring(split + 1);
    }

    static final class EarnedFaction {
        final int highestTier;
        final String name;
        final int color;

        EarnedFaction(int highestTier, String name, int color) {
            this.highestTier = highestTier;
            this.name = name;
            this.color = color;
        }
    }

    public static final class Chat {
        // Favor readable chat colors on the transparent chat background.
        private static final EnumChatFormatting[] COLORS = {EnumChatFormatting.GOLD, EnumChatFormatting.GRAY,
                EnumChatFormatting.BLUE, EnumChatFormatting.GREEN, EnumChatFormatting.AQUA, EnumChatFormatting.RED,
                EnumChatFormatting.LIGHT_PURPLE, EnumChatFormatting.YELLOW, EnumChatFormatting.WHITE};
        private static final int[] RGB = {0xFFAA00, 0xAAAAAA, 0x5555FF, 0x55FF55, 0x55FFFF, 0xFF5555, 0xFF55FF, 0xFFFF55, 0xFFFFFF};

        @SubscribeEvent(priority = EventPriority.LOWEST)
        public void format(ServerChatEvent event) {
            if (!MilitaryConfig.chatTitles || !MilitarySystem.onServerThread() || event.component == null
                    || !"chat.type.text".equals(event.component.getKey())) return;
            MilitaryEconomy economy = MilitaryEconomy.get();
            MilitaryEconomy.Account account = economy.findAccount(event.player.getUniqueID());
            if (account == null) return;
            clearIneligible(economy, account);
            String id = account.equippedTitle;
            if (id.isEmpty()) return;
            Object[] arguments = event.component.getFormatArgs().clone();
            if (arguments.length != 2) return;
            Object name = arguments[0];
            if (name instanceof ChatComponentTranslation && "gvc.titles.chat.name".equals(((ChatComponentTranslation)name).getKey())) return;
            int color = CAMPAIGN_COLOR;
            if (!id.startsWith(CAMPAIGN_PREFIX)) {
                String faction = id.substring(0, id.lastIndexOf(':'));
                color = MilitaryRelations.available(faction) ? MilitaryRelations.color(faction) : account.earnedTitles.get(faction).color;
            }
            IChatComponent label = new ChatComponentTranslation(titleKey(id));
            ChatComponentTranslation prefix = new ChatComponentTranslation("gvc.titles.chat.prefix", label);
            prefix.getChatStyle().setColor(closest(color));
            if (name instanceof IChatComponent) name = ((IChatComponent)name).createCopy();
            if (arguments[1] instanceof IChatComponent) arguments[1] = ((IChatComponent)arguments[1]).createCopy();
            arguments[0] = new ChatComponentTranslation("gvc.titles.chat.name", prefix, name);
            ChatComponentTranslation message = new ChatComponentTranslation(event.component.getKey(), arguments);
            message.setChatStyle(event.component.getChatStyle().createShallowCopy());
            for (Object sibling : event.component.getSiblings()) message.appendSibling(((IChatComponent)sibling).createCopy());
            event.component = message;
        }

        private static EnumChatFormatting closest(int color) {
            int index = 0, best = Integer.MAX_VALUE;
            for (int i = 0; i < RGB.length; i++) {
                int red = (color >> 16 & 255) - (RGB[i] >> 16 & 255);
                int green = (color >> 8 & 255) - (RGB[i] >> 8 & 255);
                int blue = (color & 255) - (RGB[i] & 255);
                int distance = red * red + green * green + blue * blue;
                if (distance < best) {
                    index = i;
                    best = distance;
                }
            }
            return COLORS[index];
        }
    }
}
