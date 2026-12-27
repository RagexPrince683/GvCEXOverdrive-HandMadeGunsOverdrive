package hmggvcmob.military;

import hmggvcmob.world.WorldSavedData_Flag;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.MathHelper;

import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

final class NpcDialogue {
    private static final Map<EntityPlayer, Conversation> CONVERSATIONS = new WeakHashMap<>();
    private static Settings settings = new Settings();

    private NpcDialogue() {}

    static void load(Path directory) {
        settings = MilitarySites.read(directory, "dialogue.json", Settings.class, new Settings(), true);
        Settings voices = MilitarySites.read(directory, "national-dialogue.json", Settings.class, new Settings(), true);
        if (settings.pools != null && voices.pools != null) voices.pools.forEach(settings.pools::putIfAbsent);
        settings.talkCooldownTicks = MathHelper.clamp_int(settings.talkCooldownTicks, 20, 1200);
        clear();
    }

    static void clear() { CONVERSATIONS.clear(); }

    static boolean speak(EntityPlayer player, Entity npc) {
        net.minecraft.util.IChatComponent greeting = greeting(player, npc, true);
        if (greeting == null) return false;
        player.addChatMessage(new ChatComponentTranslation("gvc.dialogue.speaker", MilitaryQuests.providerName(npc), greeting));
        return true;
    }

    static net.minecraft.util.IChatComponent greeting(EntityPlayer player, Entity npc, boolean cooldown) {
        if (!settings.enabled || settings.pools == null || npc.worldObj.isRemote || !npc.isEntityAlive()
                || player.worldObj != npc.worldObj || !player.isEntityAlive() || player.getDistanceSqToEntity(npc) > 64
                || !player.canEntityBeSeen(npc)) return null;
        String faction = MilitaryQuests.faction(npc);
        if (!MilitaryRelations.available(faction)) return null;
        Conversation memory = CONVERSATIONS.computeIfAbsent(player, ignored -> new Conversation());
        long now = player.worldObj.getTotalWorldTime();
        if (cooldown && now < memory.next && now >= memory.next - settings.talkCooldownTicks) return null;

        String role = MilitaryQuests.role(npc);
        String group = npc instanceof EntityMilitaryTrader ? "trader" : npc instanceof EntityCivilian
                ? ((EntityCivilian)npc).isChild() ? "child" : "civilian" : "soldier";
        int x = MathHelper.floor_double(npc.posX), z = MathHelper.floor_double(npc.posZ);
        Occupation home = npc instanceof EntityCivilian ? ((EntityCivilian)npc).home() : npc instanceof EntityMilitaryTrader
                ? ((EntityMilitaryTrader)npc).post() : WorldSavedData_Flag.get(npc.worldObj).atOccupiedTerritory(x, z);
        boolean hostile = MilitaryRelations.hostileToPlayer(player.getUniqueID(), faction) || MilitaryRelations.hostile(npc, player);
        String climate = MilitarySites.biome(npc.worldObj, x, z);
        String layout = home == null ? "wilderness" : CivilianPopulation.layout(home).toLowerCase(java.util.Locale.ROOT);
        String controller = home == null ? faction : home.faction();
        List<String> enemies = MilitaryRelations.opponents(faction);
        String opposing = !faction.equals(controller) && MilitaryRelations.atWar(faction, controller) ? controller
                : enemies.isEmpty() ? "" : enemies.get(npc.worldObj.rand.nextInt(enemies.size()));
        boolean conflict = home != null && home.attacked || npc instanceof EntityMilitaryUnit
                && ((EntityMilitaryUnit)npc).getAttackTarget() != null || npc instanceof EntityCivilian && ((EntityCivilian)npc).inDanger();

        List<String> lines = new ArrayList<>();
        if (hostile) {
            add(lines, faction, role, group, "hostile");
        } else if (conflict) {
            add(lines, faction, role, group, "conflict");
        } else {
            int quest = MilitaryQuests.markerState(player, npc);
            if (quest == 1) add(lines, faction, role, group, "quest");
            if (quest == 2) add(lines, faction, role, group, "ready");
            if (lines.isEmpty()) {
                if (!controller.isEmpty() && !faction.equals(controller)) add(lines, faction, role, group, "occupied");
                if (!npc.worldObj.isDaytime()) add(lines, faction, role, group, "night");
                if (npc instanceof EntityMilitaryTrader && MilitaryRelations.permitsTrade(player, faction)) {
                    add(lines, faction, role, group, "trade");
                }
                add(lines, faction, role, group, "place." + layout);
                add(lines, faction, role, group, "climate." + climate);
                if ("soldier".equals(group) && !opposing.isEmpty()) add(lines, faction, role, group, "rival_border");
                add(lines, faction, role, group, MilitaryRelations.playerRelation(player, faction) > 0 ? "friendly" : "neutral");
                add(lines, faction, role, group, "daily");
            }
        }
        if (lines.isEmpty()) return null;
        String line = choose(lines, memory, npc);
        memory.next = now + settings.talkCooldownTicks;
        memory.recent.addLast(line);
        if (memory.recent.size() > 4) memory.recent.removeFirst();
        return new ChatComponentTranslation(line, TerritoryAtlas.powerName(faction, faction.equals(controller) && home != null ? home.owner : null),
                TerritoryAtlas.powerName(controller, home == null ? null : home.owner),
                new ChatComponentTranslation("gvc.dialogue.place." + placeKey(layout)), MilitaryRelations.displayName(opposing));
    }

    private static String placeKey(String layout) {
        switch (layout) {
            case "farm": case "lodge": case "market": case "regional_town": case "supply_town": case "forward_base": case "wilderness":
            case "urban_district":
                return layout;
            default: return "settlement";
        }
    }

    private static void add(List<String> lines, String faction, String role, String group, String context) {
        if (append(lines, "faction." + faction + "." + role + "." + context)) return;
        if ("child".equals(group)) {
            append(lines, "child." + context);
            return;
        }
        if (append(lines, "faction." + faction + "." + context)) return;
        if (append(lines, role + "." + context) || append(lines, group + "." + context)) return;
        append(lines, context);
    }

    private static boolean append(List<String> lines, String pool) {
        String[] entries = settings.pools.get(pool);
        if (entries == null) return false;
        int before = lines.size();
        for (int i = 0; i < Math.min(entries.length, 20); i++) {
            String entry = entries[i];
            if (entry != null && entry.startsWith("gvc.dialogue.") && entry.length() <= 120 && !lines.contains(entry)) lines.add(entry);
        }
        return lines.size() > before;
    }

    private static String choose(List<String> lines, Conversation memory, Entity speaker) {
        int start = speaker.worldObj.rand.nextInt(lines.size());
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get((start + i) % lines.size());
            if (!memory.recent.contains(line)) return line;
        }
        String last = memory.recent.peekLast();
        return lines.size() > 1 && lines.get(start).equals(last) ? lines.get((start + 1) % lines.size()) : lines.get(start);
    }

    private static final class Conversation {
        long next;
        final ArrayDeque<String> recent = new ArrayDeque<>();
    }

    private static final class Settings {
        boolean enabled = true;
        int talkCooldownTicks = 55;
        Map<String, String[]> pools = new LinkedHashMap<>();
    }
}
