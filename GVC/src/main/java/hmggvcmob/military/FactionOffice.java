package hmggvcmob.military;

import cpw.mods.fml.common.FMLLog;
import hmggvcmob.world.WorldSavedData_Flag;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;

import java.util.Arrays;
import java.util.UUID;

/** Server-side founding and management of profiles in the shared MilitaryRelations registry. */
final class FactionOffice {
    static final String[] EMBLEMS = {"independent", "defense", "insurgents", "company", "boreal", "northline", "orkhon", "dune", "cooperative"};
    static final String[] UNIFORMS = {"free_company", "maritime", "insurgency", "boreal", "northline", "orkhon", "dunewatch"};

    private FactionOffice() {}

    static String id(UUID founder) { return founder == null ? "" : "player_" + founder.toString().replace("-", ""); }

    static String founded(UUID founder) {
        String id = id(founder);
        return MilitaryRelations.dynamic(id) ? id : "";
    }

    static boolean controls(UUID player, Occupation site) {
        return MilitaryRelations.member(player, site.faction()) || player.equals(site.owner);
    }

    static boolean validName(String name, String except) {
        if (name == null || name.length() < 3 || name.length() > 40 || !name.matches("[\\p{L}\\p{N}][\\p{L}\\p{N} ._'-]*")) return false;
        for (String id : MilitaryRelations.factions()) {
            if (!id.equals(except) && (name.equalsIgnoreCase(MilitaryRelations.displayName(id)) || name.equalsIgnoreCase(id))) return false;
        }
        return true;
    }

    static String found(UUID owner, String name, int color, int accent, String emblem, String uniform,
                        String doctrineId, MilitaryRelations.CivilianPolicy policy, boolean admin) {
        MilitaryEconomy data = MilitaryEconomy.get();
        MilitaryEconomy.Account account = data.account(owner);
        FactionDoctrine doctrine = FactionDoctrine.byId(doctrineId);
        if (!founded(owner).isEmpty()) return "faction_exists";
        if (!MilitaryRelations.allegiance(owner).isEmpty()) return "faction_leave_first";
        if (!validName(name, "") || doctrine == null || color < 0 || color > 0xFFFFFF || accent < 0 || accent > 0xFFFFFF
                || !Arrays.asList(EMBLEMS).contains(emblem) || !Arrays.asList(UNIFORMS).contains(uniform)
                || policy == null) return "faction_invalid";
        if (!admin && account.currency < MilitaryConfig.factionFoundingCost) return "funds";
        MilitaryRelations.Faction faction = profile(owner, name, color, accent, emblem, uniform, doctrine);
        faction.civilianPolicy = policy;
        if (!MilitaryRelations.addPlayerFaction(faction)) return "faction_limit";
        faction.equipment = doctrine.equipment(faction.id);
        for (String other : MilitaryRelations.factions()) {
            if (other.equals(faction.id) || MilitaryRelations.permanentlyHostile(other) || MilitaryRelations.INDEPENDENT.equals(other)) continue;
            int personal = MilitaryRelations.reputation(owner, other);
            int inherited = personal > 0 ? Math.min(60, (int)Math.ceil(personal / 10D)) : Math.max(-100, personal);
            MilitaryRelations.setRelation(faction.id, other, inherited);
        }
        if (!admin) account.currency -= MilitaryConfig.factionFoundingCost;
        join(data, account, faction.id, "");
        for (WorldServer world : DimensionManager.getWorlds()) {
            if (world != null) WorldSavedData_Flag.get(world).migratePersonalHoldings(world, owner);
        }
        FMLLog.info("[GVCO factions] Founded %s (%s) for %s", faction.name, faction.id, owner);
        return "faction_founded";
    }

    private static MilitaryRelations.Faction profile(UUID founder, String name, int color, int accent,
            String emblem, String uniform, FactionDoctrine doctrine) {
        MilitaryRelations.Faction value = new MilitaryRelations.Faction();
        value.id = id(founder);
        value.name = name;
        value.founder = founder;
        value.color = color;
        value.secondaryColor = value.accentColor = accent;
        value.insignia = emblem;
        value.uniform = uniform;
        value.regionalWeight = 0;
        value.pledging = false;
        value.description = "Player-founded faction";
        value.doctrineId = doctrine.name();
        value.doctrine = doctrine.label;
        return value;
    }

    private static void join(MilitaryEconomy data, MilitaryEconomy.Account account, String faction, String notice) {
        if (MilitaryRelations.dynamic(faction)) {
            account.notices.remove(faction);
            account.noticeDetails.remove(faction);
        }
        account.allegiance = faction;
        account.pledgeRequest = "";
        account.factionNotice = notice;
        data.changed(account);
        EntityPlayerMP player = online(account.owner);
        if (player != null) {
            deliverNotice(player, account);
            MilitaryNetwork.syncAllegiance(player);
        }
    }

    static String apply(EntityPlayer player, String faction) {
        if (!MilitaryRelations.dynamic(faction) || !MilitaryRelations.allegiance(player.getUniqueID()).isEmpty()) return "faction_leave_first";
        MilitaryEconomy data = MilitaryEconomy.get();
        MilitaryEconomy.Account account = data.account(player.getUniqueID());
        if (faction.equals(account.pledgeRequest)) return "faction_pending";
        account.pledgeRequest = faction;
        data.changed(account);
        EntityPlayerMP founder = online(MilitaryRelations.definition(faction).founder);
        if (founder != null) founder.addChatMessage(new ChatComponentTranslation("gvc.faction.office.application", player.getCommandSenderName()));
        return "faction_pending";
    }

    static String decide(UUID actor, String faction, UUID target, String action, boolean admin) {
        if (!MilitaryRelations.dynamic(faction) || target == null) return "faction_invalid";
        MilitaryRelations.Faction profile = MilitaryRelations.definition(faction);
        if (!admin && !profile.founder.equals(actor) || profile.founder.equals(target)) return "faction_authority";
        MilitaryEconomy data = MilitaryEconomy.get();
        MilitaryEconomy.Account candidate = admin ? data.account(target) : data.findAccount(target);
        if (candidate == null) return "faction_invalid";
        if ("remove".equals(action)) {
            if (!MilitaryRelations.member(target, faction)) return "faction_invalid";
            join(data, candidate, "", "faction_removed");
            return "faction_saved";
        }
        if (!admin && !faction.equals(candidate.pledgeRequest)) return "faction_invalid";
        if ("reject".equals(action)) {
            candidate.pledgeRequest = "";
            candidate.factionNotice = "faction_rejected";
            data.changed(candidate);
            EntityPlayerMP player = online(target);
            if (player != null) deliverNotice(player, candidate);
            return "faction_saved";
        }
        if (!"accept".equals(action) || !MilitaryRelations.allegiance(target).isEmpty()) return "faction_leave_first";
        join(data, candidate, faction, "faction_accepted");
        return "faction_saved";
    }

    static String adminPledge(UUID target, String faction) {
        if (!founded(target).isEmpty() || MilitaryRelations.permanentlyHostile(faction) || MilitaryRelations.INDEPENDENT.equals(faction)) {
            return "faction_authority";
        }
        MilitaryEconomy data = MilitaryEconomy.get();
        join(data, data.account(target), faction, "");
        return "faction_saved";
    }

    static String leave(EntityPlayer player) {
        UUID id = player.getUniqueID();
        MilitaryEconomy data = MilitaryEconomy.get();
        MilitaryEconomy.Account account = data.account(id);
        if (!founded(id).isEmpty()) return "faction_founder";
        join(data, account, "", "");
        return "renounced";
    }

    static String rename(UUID actor, String faction, String name, boolean admin) {
        if (!validName(name, faction)) return "faction_invalid";
        MilitaryRelations.Faction profile = MilitaryRelations.definition(faction);
        if (!MilitaryRelations.dynamic(faction) || !admin && !profile.founder.equals(actor)) return "faction_authority";
        profile.name = name;
        MilitaryEconomy.get().markDirty();
        return "faction_saved";
    }

    static MilitaryRelations.CivilianPolicy civilianPolicy(String value) {
        try { return MilitaryRelations.CivilianPolicy.valueOf(value.toUpperCase(java.util.Locale.ROOT)); }
        catch (IllegalArgumentException invalid) { return null; }
    }

    static String policy(UUID actor, String faction, String rule, boolean admin) {
        MilitaryRelations.CivilianPolicy policy = civilianPolicy(rule);
        if (policy == null) return "faction_invalid";
        if (!MilitaryRelations.dynamic(faction)) return admin ? "faction_invalid" : "faction_authority";
        MilitaryRelations.Faction profile = MilitaryRelations.definition(faction);
        if (!admin && !profile.founder.equals(actor)) return "faction_authority";
        long now = MilitaryEconomy.now();
        if (!admin && profile.policyAfter > now) return "faction_policy_wait";
        if (profile.civilianPolicy == policy) return "faction_saved";
        profile.civilianPolicy = policy;
        profile.policyAfter = now + 1200;
        MilitaryEconomy.get().markDirty();
        return "faction_saved";
    }

    static String diplomacy(UUID actor, String faction, String other, int score, boolean admin) {
        if (!MilitaryRelations.available(faction) || !MilitaryRelations.available(other) || faction.equals(other)
                || MilitaryRelations.permanentlyHostile(faction) || MilitaryRelations.permanentlyHostile(other)
                || MilitaryRelations.INDEPENDENT.equals(faction) || MilitaryRelations.INDEPENDENT.equals(other)
                || score < -100 || score > 100) return "faction_invalid";
        int before = MilitaryRelations.factionRelation(faction, other);
        if (!admin && (!MilitaryRelations.dynamic(faction) || !MilitaryRelations.definition(faction).founder.equals(actor)
                || score > before || score > -10)) return "faction_authority";
        MilitaryRelations.setRelation(faction, other, score);
        MilitaryEconomy data = MilitaryEconomy.get();
        if (!MilitaryRelations.dynamic(faction) && !MilitaryRelations.dynamic(other)) {
            data.diplomaticOverrides.setInteger(faction + "/" + other, score);
            data.diplomaticOverrides.removeTag(other + "/" + faction);
        }
        data.markDirty();
        FMLLog.info("[GVCO factions] %s set %s / %s from %d to %d", actor, faction, other, before, score);
        return "faction_saved";
    }

    static void conduct(UUID actor, EntityLivingBase victim, String defeated) {
        String faction = MilitaryRelations.allegiance(actor);
        if (!MilitaryRelations.dynamic(faction) || !MilitaryRelations.available(defeated)
                || MilitaryRelations.permanentlyHostile(defeated)) return;
        boolean civilian = victim instanceof EntityCivilian;
        if (!faction.equals(defeated)) {
            int penalty = civilian ? 8 : victim instanceof EntityMilitaryTrader ? 6 : 4;
            if (civilian && MilitaryRelations.definition(defeated).civilianPolicy == MilitaryRelations.CivilianPolicy.DISALLOWED) penalty += 4;
            change(faction, defeated, -penalty);
        }
    }

    static void change(String faction, String other, int delta) {
        if (!MilitaryRelations.dynamic(faction) || faction.equals(other) || !MilitaryRelations.available(other)
                || MilitaryRelations.permanentlyHostile(other) || MilitaryRelations.INDEPENDENT.equals(other)) return;
        int before = MilitaryRelations.factionRelation(faction, other);
        MilitaryRelations.setRelation(faction, other, before + delta);
        MilitaryEconomy.get().markDirty();
    }

    static void login(EntityPlayerMP player) {
        MilitaryEconomy data = MilitaryEconomy.get();
        MilitaryEconomy.Account account = data.account(player.getUniqueID());
        if (!player.getCommandSenderName().equals(account.knownName)) {
            account.knownName = player.getCommandSenderName();
            data.changed(account);
        }
        deliverNotice(player, account);
        String faction = founded(account.owner);
        if (!faction.isEmpty()) for (MilitaryEconomy.Account candidate : data.accounts()) {
            if (faction.equals(candidate.pledgeRequest)) {
                player.addChatMessage(new ChatComponentTranslation("gvc.faction.office.application_waiting"));
                break;
            }
        }
    }

    private static EntityPlayerMP online(UUID player) {
        for (Object entry : MinecraftServer.getServer().getConfigurationManager().playerEntityList) {
            EntityPlayerMP online = (EntityPlayerMP)entry;
            if (online.getUniqueID().equals(player)) return online;
        }
        return null;
    }

    private static void deliverNotice(EntityPlayerMP player, MilitaryEconomy.Account account) {
        if (account.factionNotice.isEmpty()) return;
        player.addChatMessage(new ChatComponentTranslation("gvc.faction.office." + account.factionNotice));
        account.factionNotice = "";
        MilitaryEconomy.get().markDirty();
    }

    static void read(MilitaryEconomy economy, NBTTagCompound tag) {
        economy.revisedDiplomacy = tag.getBoolean("RevisedDiplomacy");
        MilitaryRelations.useWorldRelations(economy.revisedDiplomacy);
        NBTTagList profiles = tag.getTagList("PlayerFactions", 10);
        for (int i = 0; i < profiles.tagCount(); i++) {
            NBTTagCompound row = profiles.getCompoundTagAt(i);
            UUID founder = MilitaryEconomy.parseUuid(row.getString("Founder"));
            FactionDoctrine doctrine = FactionDoctrine.byId(row.getString("Doctrine"));
            if (founder == null || doctrine == null) continue;
            MilitaryRelations.Faction profile = profile(founder, row.getString("Name"), row.getInteger("Color") & 0xFFFFFF,
                    row.getInteger("Accent") & 0xFFFFFF, row.getString("Insignia"), row.getString("Uniform"), doctrine);
            MilitaryRelations.CivilianPolicy policy = civilianPolicy(row.getString("CivilianPolicy"));
            profile.civilianPolicy = policy == null ? MilitaryRelations.CivilianPolicy.DISALLOWED : policy;
            profile.policyAfter = row.getLong("PolicyAfter");
            if (MilitaryRelations.addPlayerFaction(profile)) profile.equipment = doctrine.equipment(profile.id);
        }
        for (int i = 0; i < profiles.tagCount(); i++) {
            NBTTagCompound row = profiles.getCompoundTagAt(i);
            String faction = founded(MilitaryEconomy.parseUuid(row.getString("Founder")));
            if (faction.isEmpty()) continue;
            NBTTagCompound relations = row.getCompoundTag("Relations");
            for (Object key : relations.func_150296_c()) MilitaryRelations.setRelation(faction, (String)key, relations.getInteger((String)key));
        }
        NBTTagCompound overrides = tag.getCompoundTag("DiplomaticOverrides");
        for (Object key : overrides.func_150296_c()) {
            String relation = (String)key;
            String[] sides = relation.split("/", -1);
            if (sides.length != 2 || !MilitaryRelations.available(sides[0]) || !MilitaryRelations.available(sides[1])) continue;
            int score = overrides.getInteger(relation);
            economy.diplomaticOverrides.setInteger(relation, score);
            MilitaryRelations.setRelation(sides[0], sides[1], score);
        }
    }

    static void write(MilitaryEconomy economy, NBTTagCompound tag) {
        tag.setBoolean("RevisedDiplomacy", economy.revisedDiplomacy);
        NBTTagList profiles = new NBTTagList();
        for (String id : MilitaryRelations.factions()) {
            if (!MilitaryRelations.dynamic(id)) continue;
            MilitaryRelations.Faction profile = MilitaryRelations.definition(id);
            NBTTagCompound row = identity(profile);
            row.setString("Founder", profile.founder.toString());
            row.setLong("PolicyAfter", profile.policyAfter);
            NBTTagCompound relations = new NBTTagCompound();
            MilitaryRelations.diplomacy(id).forEach(relations::setInteger);
            row.setTag("Relations", relations);
            profiles.appendTag(row);
        }
        tag.setTag("PlayerFactions", profiles);
        tag.setTag("DiplomaticOverrides", economy.diplomaticOverrides.copy());
    }

    private static NBTTagCompound identity(MilitaryRelations.Faction faction) {
        NBTTagCompound row = new NBTTagCompound();
        row.setString("Id", faction.id);
        row.setString("Name", faction.name);
        row.setString("Doctrine", faction.doctrineId);
        row.setString("Uniform", faction.uniform);
        MilitaryRelations.describeIdentity(row, faction.id);
        row.setInteger("Color", faction.color);
        row.setInteger("Accent", faction.accentColor);
        row.setString("CivilianPolicy", faction.civilianPolicy.name());
        return row;
    }

    static void send(EntityPlayerMP player, String result, boolean catalog) {
        MilitaryEconomy economy = MilitaryEconomy.get();
        UUID owner = player.getUniqueID();
        String allegiance = MilitaryRelations.allegiance(owner);
        String founded = founded(owner);
        NBTTagCompound screen = new NBTTagCompound();
        screen.setString("Result", result);
        screen.setString("Allegiance", allegiance);
        screen.setString("Request", economy.account(owner).pledgeRequest);
        screen.setBoolean("Founder", !founded.isEmpty());
        screen.setInteger("Cost", MilitaryConfig.factionFoundingCost);
        NBTTagList factions = new NBTTagList(), members = new NBTTagList();
        for (String id : MilitaryRelations.factions()) {
            if (MilitaryRelations.dynamic(id)) factions.appendTag(identity(MilitaryRelations.definition(id)));
        }
        if (!founded.isEmpty()) for (MilitaryEconomy.Account account : economy.accounts()) {
            boolean pending = founded.equals(account.pledgeRequest);
            if (!pending && !founded.equals(account.allegiance)) continue;
            NBTTagCompound member = new NBTTagCompound();
            member.setString("Id", account.owner.toString());
            member.setString("Name", account.knownName.isEmpty() ? account.owner.toString() : account.knownName);
            member.setBoolean("Pending", pending);
            member.setBoolean("Founder", owner.equals(account.owner));
            members.appendTag(member);
        }
        screen.setTag("Factions", factions);
        screen.setTag("Members", members);
        NBTTagList sources = new NBTTagList();
        String crewType = MilitaryVehicles.crewType(MilitaryVehicles.lookedAt(player));
        screen.setString("CrewType", crewType);
        if (!crewType.isEmpty()) for (String source : MilitaryVehicles.availableCrewSources(player)) {
            NBTTagCompound choice = new NBTTagCompound();
            choice.setString("Id", source);
            choice.setString("Name", MilitaryRelations.displayName(source));
            choice.setInteger("Color", MilitaryRelations.color(source));
            MilitaryRelations.describeIdentity(choice, source);
            sources.appendTag(choice);
        }
        screen.setTag("CrewSources", sources);
        NBTTagList diplomacy = new NBTTagList();
        if (!founded.isEmpty()) for (String other : MilitaryRelations.factions()) {
            if (founded.equals(other) || MilitaryRelations.INDEPENDENT.equals(other) || !MilitaryRelations.available(other)) continue;
            NBTTagCompound row = new NBTTagCompound();
            row.setString("Id", other);
            row.setString("Name", MilitaryRelations.displayName(other));
            row.setInteger("Color", MilitaryRelations.color(other));
            MilitaryRelations.describeIdentity(row, other);
            row.setString("State", MilitaryRelations.disposition(founded, other));
            diplomacy.appendTag(row);
        }
        screen.setTag("Diplomacy", diplomacy);
        if (catalog) {
            NBTTagList doctrines = new NBTTagList();
            for (FactionDoctrine doctrine : FactionDoctrine.values()) doctrines.appendTag(doctrine.preview());
            screen.setTag("Doctrines", doctrines);
        }
        MilitaryNetwork.send(player, MilitaryNetwork.FACTION_WINDOW, screen);
    }

    static void action(EntityPlayerMP player, String wire) {
        if (wire.isEmpty()) { send(player, "", true); return; }
        String[] fields = wire.split("\\|", -1);
        UUID playerId = player.getUniqueID();
        String faction = founded(playerId), result = "faction_invalid";
        if (fields.length == 8 && "found".equals(fields[0])) {
            try {
                result = found(playerId, fields[1].trim(), Integer.parseInt(fields[2], 16), Integer.parseInt(fields[3], 16),
                        fields[4], fields[5], fields[6], civilianPolicy(fields[7]), false);
            } catch (NumberFormatException invalid) { result = "faction_invalid"; }
        } else if (fields.length == 2) {
            if ("apply".equals(fields[0])) result = apply(player, fields[1]);
            else if ("policy".equals(fields[0])) result = policy(playerId, faction, fields[1], false);
            else if ("rename".equals(fields[0])) result = rename(playerId, faction, fields[1].trim(), false);
            else if ("crew".equals(fields[0]) && MilitaryVehicles.availableCrewSources(player).contains(fields[1])) {
                result = MilitaryVehicles.hire(player, MilitaryVehicles.crewType(MilitaryVehicles.lookedAt(player)), fields[1]);
            }
            else result = decide(playerId, faction, MilitaryEconomy.parseUuid(fields[1]), fields[0], false);
        } else if (fields.length == 3 && "stance".equals(fields[0]) && ("war".equals(fields[2]) || "hostile".equals(fields[2]))) {
            result = diplomacy(playerId, faction, fields[1], "war".equals(fields[2]) ? -60 : -10, false);
        } else if (fields.length == 1 && "leave".equals(fields[0])) result = leave(player);
        send(player, result, false);
    }
}
