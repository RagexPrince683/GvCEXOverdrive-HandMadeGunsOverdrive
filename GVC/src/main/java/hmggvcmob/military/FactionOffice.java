package hmggvcmob.military;

import cpw.mods.fml.common.FMLLog;
import hmggvcmob.world.WorldSavedData_Flag;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Server-side founding and management of profiles in the shared MilitaryRelations registry. */
final class FactionOffice {
    static final String[] EMBLEMS = {"independent", "defense", "insurgents", "company", "boreal", "northline", "orkhon", "dune", "cooperative", "maharlika", "qadir"};
    static final String[] UNIFORMS = {"free_company", "maritime", "insurgency", "boreal", "northline", "orkhon", "dunewatch",
            "crossroads", "maharlika", "qadir"};
    private static final Map<UUID, Confirmation> confirmations = new HashMap<>();

    private FactionOffice() {}

    static String id(UUID founder) { return founder == null ? "" : "player_" + founder.toString().replace("-", ""); }

    static String founded(UUID founder) {
        if (founder == null) return "";
        for (String faction : MilitaryRelations.factions()) {
            if (MilitaryRelations.dynamic(faction) && founder.equals(MilitaryRelations.definition(faction).founder)) return faction;
        }
        return "";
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
        if (FactionDissolution.pending()) return "faction_delete_storage";
        FactionDoctrine doctrine = FactionDoctrine.byId(doctrineId);
        if (!founded(owner).isEmpty()) return "faction_exists";
        if (!MilitaryRelations.allegiance(owner).isEmpty()) return "faction_leave_first";
        if (!validName(name, "") || doctrine == null || color < 0 || color > 0xFFFFFF || accent < 0 || accent > 0xFFFFFF
                || !Arrays.asList(EMBLEMS).contains(emblem) || !Arrays.asList(UNIFORMS).contains(uniform)
                || policy == null) return "faction_invalid";
        if (!admin && account.currency < MilitaryConfig.factionFoundingCost) return "funds";
        MilitaryRelations.Faction faction = profile(id(UUID.randomUUID()), owner, name, color, accent, emblem, uniform, doctrine);
        faction.civilianPolicy = policy;
        if (!MilitaryRelations.addPlayerFaction(faction)) return "faction_limit";
        faction.equipment = doctrine.equipment(faction.id);
        for (String other : MilitaryRelations.factions()) {
            if (other.equals(faction.id) || MilitaryRelations.permanentlyHostile(other) || MilitaryRelations.INDEPENDENT.equals(other)) continue;
            int personal = MilitaryRelations.reputation(owner, other);
            int inherited = personal > 0 ? Math.min(MilitaryRelations.ALLIED - 1, (int)Math.ceil(personal / 10D)) : Math.max(-100, personal);
            MilitaryRelations.setRelation(faction.id, other, inherited);
        }
        if (!admin) account.currency -= MilitaryConfig.factionFoundingCost;
        join(data, account, faction.id, "");
        if (!admin) CampaignProgress.allegiance(online(owner), faction.id, true);
        MilitaryReputation.evaluateAlliances(data, owner);
        for (WorldServer world : DimensionManager.getWorlds()) {
            if (world != null) WorldSavedData_Flag.get(world).migratePersonalHoldings(world, owner);
        }
        FMLLog.info("[GVCO factions] Founded %s (%s) for %s", faction.name, faction.id, owner);
        return "faction_founded";
    }

    private static MilitaryRelations.Faction profile(String id, UUID founder, String name, int color, int accent,
            String emblem, String uniform, FactionDoctrine doctrine) {
        MilitaryRelations.Faction value = new MilitaryRelations.Faction();
        value.id = id;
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

    static void join(MilitaryEconomy data, MilitaryEconomy.Account account, String faction, String notice) {
        if (MilitaryRelations.dynamic(faction)) {
            account.notices.remove(faction);
            account.noticeDetails.remove(faction);
        }
        account.allegiance = faction;
        data.revenue.allegianceChanged(account.owner, null);
        account.pledgeRequest = "";
        account.pledgeConsent = false;
        account.pledgeSovereign = "";
        account.factionNotice = notice;
        data.changed(account);
        EntityPlayerMP player = online(account.owner);
        if (player != null) {
            deliverNotice(player, account);
            MilitaryNetwork.syncAllegiance(player);
        }
    }

    static String apply(EntityPlayer player, String faction) {
        MilitaryEconomy data = MilitaryEconomy.get();
        MilitaryEconomy.Account account = data.account(player.getUniqueID());
        String sovereign = MilitaryRelations.sovereign(faction);
        if (faction.equals(account.pledgeRequest) && account.pledgeConsent && sovereign.equals(account.pledgeSovereign)) return "faction_pending";
        account.pledgeRequest = faction;
        account.pledgeConsent = true;
        account.pledgeSovereign = sovereign;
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
            candidate.pledgeConsent = false;
            candidate.pledgeSovereign = "";
            candidate.factionNotice = "faction_rejected";
            data.changed(candidate);
            EntityPlayerMP player = online(target);
            if (player != null) deliverNotice(player, candidate);
            return "faction_saved";
        }
        if (!"accept".equals(action)) return "faction_invalid";
        if (!faction.equals(candidate.pledgeRequest) || !candidate.pledgeConsent) return "faction_pledge_consent";
        String result = FactionSubmission.approve(candidate.owner, faction);
        return "pledged".equals(result) || "faction_submitted".equals(result) ? "faction_saved" : result;
    }

    static String adminPledge(UUID target, String faction) {
        if (!founded(target).isEmpty() || MilitaryRelations.permanentlyHostile(faction) || MilitaryRelations.INDEPENDENT.equals(faction)) {
            return "faction_authority";
        }
        if (!faction.isEmpty()) return "faction_pledge_consent";
        String result = FactionSubmission.renounce(target);
        return "renounced".equals(result) ? "faction_saved" : result;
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
        if (!MilitaryRelations.sovereign(faction).equals(faction) || !MilitaryRelations.sovereign(other).equals(other)) return "faction_suzerain";
        int before = MilitaryRelations.factionRelation(faction, other);
        if (!admin && (!MilitaryRelations.dynamic(faction) || !MilitaryRelations.definition(faction).founder.equals(actor)
                || score > before || score > -10)) return "faction_authority";
        MilitaryRelations.setRelation(faction, other, score);
        MilitaryEconomy data = MilitaryEconomy.get();
        data.diplomaticOverrides.setInteger(faction + "/" + other, score);
        data.diplomaticOverrides.removeTag(other + "/" + faction);
        data.markDirty();
        FMLLog.info("[GVCO factions] %s set %s / %s from %d to %d", actor, faction, other, before, score);
        return "faction_saved";
    }

    static boolean explicitDiplomacy(MilitaryEconomy data, String faction, String other) {
        return data.diplomaticOverrides.hasKey(faction + "/" + other, 99)
                || data.diplomaticOverrides.hasKey(other + "/" + faction, 99);
    }

    static void change(String faction, String other, int delta) {
        if (!MilitaryRelations.sovereign(faction).equals(faction)) return;
        other = MilitaryRelations.sovereign(other);
        if (delta == 0 || !MilitaryRelations.dynamic(faction) || faction.equals(other) || !MilitaryRelations.available(other)
                || MilitaryRelations.permanentlyHostile(other) || MilitaryRelations.INDEPENDENT.equals(other)) return;
        MilitaryEconomy data = MilitaryEconomy.get();
        if (explicitDiplomacy(data, faction, other)) return;
        int before = MilitaryRelations.factionRelation(faction, other);
        int after = Math.max(-100, Math.min(100, before + delta));
        if (after == before) return;
        MilitaryRelations.setRelation(faction, other, after);
        data.markDirty();
    }

    static void login(EntityPlayerMP player) {
        MilitaryEconomy data = MilitaryEconomy.get();
        MilitaryEconomy.Account account = data.account(player.getUniqueID());
        if (!player.getCommandSenderName().equals(account.knownName)) {
            account.knownName = player.getCommandSenderName();
            data.changed(account);
        }
        deliverNotice(player, account);
        MilitaryReputation.deliverAllianceNotices(player, account);
        data.restitution.login(player);
        String faction = founded(account.owner);
        if (!faction.isEmpty()) for (MilitaryEconomy.Account candidate : data.accounts()) {
            if (faction.equals(candidate.pledgeRequest)) {
                player.addChatMessage(new ChatComponentTranslation("gvc.faction.office.application_waiting"));
                break;
            }
        }
    }

    static EntityPlayerMP online(UUID player) {
        for (Object entry : MinecraftServer.getServer().getConfigurationManager().playerEntityList) {
            EntityPlayerMP online = (EntityPlayerMP)entry;
            if (online.getUniqueID().equals(player)) return online;
        }
        return null;
    }

    static void deliverNotice(EntityPlayerMP player, MilitaryEconomy.Account account) {
        if (account.factionNotice.isEmpty()) return;
        player.addChatMessage(new ChatComponentTranslation("gvc.faction.office." + account.factionNotice));
        account.factionNotice = "";
        MilitaryEconomy.get().markDirty();
    }

    static void read(MilitaryEconomy economy, NBTTagCompound tag) {
        economy.diplomacyVersion = tag.hasKey("DiplomacyVersion", 3) ? tag.getInteger("DiplomacyVersion")
                : tag.getBoolean("RevisedDiplomacy") ? 2 : 1;
        MilitaryRelations.useWorldRelations(economy.diplomacyVersion);
        NBTTagList profiles = tag.getTagList("PlayerFactions", 10);
        for (int i = 0; i < profiles.tagCount(); i++) {
            NBTTagCompound row = profiles.getCompoundTagAt(i);
            UUID founder = MilitaryEconomy.parseUuid(row.getString("Founder"));
            FactionDoctrine doctrine = FactionDoctrine.byId(row.getString("Doctrine"));
            if (founder == null || doctrine == null || !founded(founder).isEmpty()) continue;
            String faction = row.hasKey("Id", 8) ? row.getString("Id") : id(founder);
            if (!faction.matches("player_[0-9a-f]{32}")) continue;
            MilitaryRelations.Faction profile = profile(faction, founder, row.getString("Name"), row.getInteger("Color") & 0xFFFFFF,
                    row.getInteger("Accent") & 0xFFFFFF, row.getString("Insignia"), row.getString("Uniform"), doctrine);
            MilitaryRelations.CivilianPolicy policy = civilianPolicy(row.getString("CivilianPolicy"));
            profile.civilianPolicy = policy == null ? MilitaryRelations.CivilianPolicy.DISALLOWED : policy;
            profile.policyAfter = row.getLong("PolicyAfter");
            if (MilitaryRelations.addPlayerFaction(profile)) profile.equipment = doctrine.equipment(profile.id);
        }
        for (int i = 0; i < profiles.tagCount(); i++) {
            NBTTagCompound row = profiles.getCompoundTagAt(i);
            String faction = founded(MilitaryEconomy.parseUuid(row.getString("Founder")));
            if (faction.isEmpty() || row.hasKey("Id", 8) && !faction.equals(row.getString("Id"))) continue;
            NBTTagCompound relations = row.getCompoundTag("Relations");
            for (Object key : relations.func_150296_c()) MilitaryRelations.setRelation(faction, (String)key, relations.getInteger((String)key));
            NBTTagList alliances = row.getTagList("AutomaticAlliances", 8);
            for (int j = 0; j < alliances.tagCount(); j++) {
                String other = alliances.getStringTagAt(j);
                if (MilitaryReputation.allianceCandidate(other)) MilitaryRelations.definition(faction).automaticAlliances.add(other);
            }
        }
        for (int i = 0; i < profiles.tagCount(); i++) {
            NBTTagCompound row = profiles.getCompoundTagAt(i);
            String faction = founded(MilitaryEconomy.parseUuid(row.getString("Founder")));
            String suzerain = row.getString("Suzerain");
            if (faction.isEmpty() || suzerain.isEmpty() || row.hasKey("Id", 8) && !faction.equals(row.getString("Id"))) continue;
            if (!MilitaryRelations.setSuzerain(faction, suzerain)) economy.markDirty();
            MilitaryRelations.discardSovereignDiplomacy(faction);
        }
        NBTTagCompound overrides = tag.getCompoundTag("DiplomaticOverrides");
        for (Object key : overrides.func_150296_c()) {
            String relation = (String)key;
            String[] sides = relation.split("/", -1);
            if (sides.length != 2 || !MilitaryRelations.available(sides[0]) || !MilitaryRelations.available(sides[1])
                    || !MilitaryRelations.sovereign(sides[0]).equals(sides[0]) || !MilitaryRelations.sovereign(sides[1]).equals(sides[1])) {
                economy.markDirty();
                continue;
            }
            int score = overrides.getInteger(relation);
            economy.diplomaticOverrides.setInteger(relation, score);
            MilitaryRelations.setRelation(sides[0], sides[1], score);
        }
    }

    static void write(MilitaryEconomy economy, NBTTagCompound tag) {
        tag.setBoolean("RevisedDiplomacy", economy.diplomacyVersion >= 2);
        tag.setInteger("DiplomacyVersion", economy.diplomacyVersion);
        NBTTagList profiles = new NBTTagList();
        for (String id : MilitaryRelations.factions()) {
            if (!MilitaryRelations.dynamic(id)) continue;
            MilitaryRelations.Faction profile = MilitaryRelations.definition(id);
            NBTTagCompound row = identity(profile);
            row.setString("Founder", profile.founder.toString());
            row.setLong("PolicyAfter", profile.policyAfter);
            if (!profile.suzerain.isEmpty()) row.setString("Suzerain", profile.suzerain);
            NBTTagCompound relations = new NBTTagCompound();
            MilitaryRelations.diplomacy(id).forEach(relations::setInteger);
            row.setTag("Relations", relations);
            NBTTagList alliances = new NBTTagList();
            for (String other : profile.automaticAlliances) alliances.appendTag(new NBTTagString(other));
            row.setTag("AutomaticAlliances", alliances);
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
        if (catalog) {
            QuestTraining.event(player, "office");
        }
        send(player, result, catalog, null, false);
    }

    private static void send(EntityPlayerMP player, String result, boolean catalog, NBTTagCompound confirmation, boolean openService) {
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
        if (openService) screen.setBoolean("OpenService", true);
        if (confirmation != null) screen.setTag("Confirmation", confirmation);
        writeService(screen, economy.account(owner), allegiance);
        if (MilitaryRegions.enabled(player.worldObj)) {
            MilitaryRegions.Sovereignty regional = MilitaryRegions.sovereignty(player.worldObj,
                    net.minecraft.util.MathHelper.floor_double(player.posX), net.minecraft.util.MathHelper.floor_double(player.posZ));
            TerritoryAtlas.describeRegion(player, economy.account(owner), regional, screen);
        }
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
        screen.setTag("Restitution", economy.restitution.snapshot(owner));
        if (catalog) {
            NBTTagList doctrines = new NBTTagList();
            for (FactionDoctrine doctrine : FactionDoctrine.values()) doctrines.appendTag(doctrine.preview());
            screen.setTag("Doctrines", doctrines);
        }
        MilitaryNetwork.send(player, MilitaryNetwork.FACTION_WINDOW, screen);
    }

    private static void writeService(NBTTagCompound screen, MilitaryEconomy.Account account, String allegiance) {
        String service = MilitaryRelations.serviceFaction(account.owner);
        boolean organized = MilitaryRelations.dynamic(allegiance);
        boolean subordinate = organized && !allegiance.equals(MilitaryRelations.sovereign(allegiance));
        screen.setString("AllegianceName", allegiance.isEmpty() ? "" : MilitaryRelations.displayName(allegiance));
        screen.setString("ServiceFactionName", service.isEmpty() ? "" : MilitaryRelations.displayName(service));
        screen.setString("Status", allegiance.isEmpty() ? "status_unaffiliated" : subordinate ? "status_subordinate"
                : organized ? "status_sovereign" : "status_pledged");
        screen.setBoolean("Subordinate", subordinate);
        screen.setInteger("PersonalGroups", account.groups.size());
        screen.setInteger("PersonalPersonnel", account.activeCount());
        screen.setInteger("RecruitLimit", MilitaryRecruitment.limit(account.owner));
        NBTTagList options = new NBTTagList();
        for (String id : MilitaryRelations.factions()) {
            if (!MilitaryRelations.available(id) || MilitaryRelations.INDEPENDENT.equals(id)) continue;
            MilitaryRelations.Faction profile = MilitaryRelations.definition(id);
            if (!profile.pledging && !MilitaryRelations.dynamic(id) && !service.equals(id)) continue;
            NBTTagCompound row = identity(profile);
            int score = MilitaryRelations.personalReputation(account.owner, id);
            row.setBoolean("ApprovalRequired", MilitaryRelations.dynamic(id));
            row.setInteger("Alignment", score);
            row.setInteger("PledgeRequired", MilitaryRelations.pledgeRequired(id));
            row.setInteger("RecruitTier", MilitaryRelations.recruitmentTier(id, score));
            row.setInteger("NextRecruit", MilitaryRelations.nextRecruitmentAlignment(id, score));
            row.setString("Restriction", FactionSubmission.restriction(account.owner, id));
            options.appendTag(row);
        }
        screen.setTag("ServiceOptions", options);
    }

    static void action(EntityPlayerMP player, String wire) {
        if (wire.isEmpty()) { send(player, "", true); return; }
        if ("service".equals(wire)) { send(player, "", true, null, true); return; }
        String[] fields = wire.split("\\|", -1);
        UUID playerId = player.getUniqueID();
        String faction = founded(playerId), result = "faction_invalid";
        if (fields.length == 1 && "dissolve_preview".equals(fields[0])) {
            previewTransition(player, "dissolve", "", false);
            return;
        } else if (fields.length == 1 && ("renounce_preview".equals(fields[0]) || "independence_preview".equals(fields[0]))) {
            previewTransition(player, "renounce_preview".equals(fields[0]) ? "renounce" : "independence", "", false);
            return;
        } else if (fields.length == 2 && ("pledge_preview".equals(fields[0]) || "apply".equals(fields[0]))) {
            previewTransition(player, "pledge", fields[1], false);
            return;
        } else if (fields.length == 2 && "faction_confirm".equals(fields[0])) {
            result = confirmTransition(player, fields[1]);
        } else if (fields.length == 2 && "faction_cancel".equals(fields[0])) {
            Confirmation confirmation = confirmations.get(playerId);
            if (confirmation != null && confirmation.token.equals(fields[1])) clearConfirmation(playerId);
            return;
        } else if (fields.length == 8 && "found".equals(fields[0])) {
            try {
                result = found(playerId, fields[1].trim(), Integer.parseInt(fields[2], 16), Integer.parseInt(fields[3], 16),
                        fields[4], fields[5], fields[6], civilianPolicy(fields[7]), false);
            } catch (NumberFormatException invalid) { result = "faction_invalid"; }
        } else if (fields.length == 2) {
            if ("policy".equals(fields[0])) result = policy(playerId, faction, fields[1], false);
            else if ("rename".equals(fields[0])) result = rename(playerId, faction, fields[1].trim(), false);
            else if ("crew".equals(fields[0]) && MilitaryVehicles.availableCrewSources(player).contains(fields[1])) {
                result = MilitaryVehicles.hire(player, MilitaryVehicles.crewType(MilitaryVehicles.lookedAt(player)), fields[1]);
            }
            else result = decide(playerId, faction, MilitaryEconomy.parseUuid(fields[1]), fields[0], false);
        } else if (fields.length == 3 && "restitution".equals(fields[0])) {
            result = MilitaryEconomy.get().restitution.respond(playerId, fields[1], MilitaryEconomy.parseUuid(fields[2]));
        } else if (fields.length == 3 && "stance".equals(fields[0]) && ("war".equals(fields[2]) || "hostile".equals(fields[2]))) {
            result = diplomacy(playerId, faction, fields[1], "war".equals(fields[2]) ? -60 : -10, false);
        } else if (fields.length == 1 && "leave".equals(fields[0]) && MilitaryRelations.dynamic(MilitaryRelations.allegiance(playerId))) {
            result = FactionSubmission.renounce(player);
        }
        if ("faction_founded".equals(result)) QuestTraining.event(player, "found");
        send(player, result, false);
    }

    static String requestPledge(EntityPlayerMP player, String target) { return previewTransition(player, "pledge", target, true); }

    static String requestRenounce(EntityPlayerMP player) { return previewTransition(player, "renounce", "", true); }

    private static String previewTransition(EntityPlayerMP player, String action, String target, boolean openOffice) {
        UUID owner = player.getUniqueID();
        String faction = founded(owner);
        String allegiance = MilitaryRelations.allegiance(owner);
        clearConfirmation(owner);
        NBTTagCompound data = new NBTTagCompound();
        data.setString("Action", action);
        try {
            if ("dissolve".equals(action)) {
                if (faction.isEmpty()) throw new IllegalArgumentException("faction_authority");
                FactionDissolution.Preview preview = FactionDissolution.preview(faction, "");
                data.setString("Name", MilitaryRelations.displayName(faction));
                data.setString("Destination", preview.destination);
                data.setBoolean("Personal", preview.personal);
                data.setInteger("Members", preview.members);
                data.setInteger("Settlements", preview.settlements);
                data.setInteger("Groups", preview.groups);
                data.setInteger("Conflicts", preview.conflicts);
            } else if ("pledge".equals(action)) {
                FactionSubmission.Preview preview = FactionSubmission.preview(owner, target);
                data.setString("Name", MilitaryRelations.displayName(target));
                data.setString("Destination", preview.destination);
                data.setBoolean("Submission", preview.submission);
                data.setBoolean("Application", MilitaryRelations.dynamic(target));
                data.setInteger("Members", preview.members);
                data.setInteger("Settlements", preview.settlements);
                data.setInteger("Groups", preview.groups);
                data.setInteger("Personnel", preview.personnel);
                data.setInteger("Conflicts", preview.conflicts);
            } else if ("independence".equals(action)) {
                if (faction.isEmpty() || faction.equals(MilitaryRelations.sovereign(faction))) throw new IllegalArgumentException("faction_authority");
                data.setString("Name", MilitaryRelations.displayName(faction));
            } else {
                if (!faction.isEmpty() || allegiance.isEmpty()) throw new IllegalArgumentException("faction_authority");
                data.setString("Name", MilitaryRelations.displayName(allegiance));
                data.setBoolean("Membership", MilitaryRelations.dynamic(allegiance));
            }
            Confirmation confirmation = new Confirmation(action, target, MilitaryRelations.definition(faction), allegiance);
            confirmations.put(owner, confirmation);
            data.setString("Token", confirmation.token);
            if (openOffice && player.openContainer != player.inventoryContainer) player.closeScreen();
            send(player, "", openOffice, data, false);
            return "faction_confirmation_open";
        } catch (IllegalArgumentException invalid) {
            send(player, invalid.getMessage(), false);
            return invalid.getMessage();
        }
    }

    private static String confirmTransition(EntityPlayerMP player, String token) {
        UUID owner = player.getUniqueID();
        String faction = founded(owner);
        Confirmation confirmation = confirmations.get(owner);
        if (confirmation == null || !confirmation.token.equals(token)) return "faction_confirmation_expired";
        clearConfirmation(owner);
        if (confirmation.expiresAt < MilitaryEconomy.now() || confirmation.faction != MilitaryRelations.definition(faction)
                || !confirmation.allegiance.equals(MilitaryRelations.allegiance(owner))
                || !confirmation.service.equals(MilitaryRelations.serviceFaction(owner))
                || !confirmation.destination.equals(MilitaryRelations.sovereign(confirmation.target))) {
            return "faction_confirmation_expired";
        }
        try {
            switch (confirmation.action) {
                case "dissolve": return FactionDissolution.dissolve(faction, "");
                case "independence": return FactionSubmission.independence(owner);
                case "renounce": return FactionSubmission.renounce(player);
                default: return FactionSubmission.pledge(player, confirmation.target);
            }
        } catch (IllegalArgumentException invalid) {
            return invalid.getMessage();
        }
    }

    static void clearConfirmation(UUID owner) { confirmations.remove(owner); }
    static void clearConfirmations() { confirmations.clear(); }
    static boolean matchesConfirmation(UUID owner, String wire) {
        Confirmation confirmation = confirmations.get(owner);
        return confirmation != null && wire.equals("faction_confirm|" + confirmation.token);
    }

    private static final class Confirmation {
        final String action, target, allegiance, service, destination;
        final MilitaryRelations.Faction faction;
        final String token = UUID.randomUUID().toString();
        final long expiresAt = MilitaryEconomy.now() + 1800;

        Confirmation(String action, String target, MilitaryRelations.Faction faction, String allegiance) {
            this.action = action;
            this.target = target;
            this.faction = faction;
            this.allegiance = allegiance;
            service = MilitaryRelations.sovereign(allegiance);
            destination = MilitaryRelations.sovereign(target);
        }
    }
}
