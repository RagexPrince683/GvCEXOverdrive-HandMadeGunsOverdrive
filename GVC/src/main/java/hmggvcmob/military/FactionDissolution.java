package hmggvcmob.military;

import cpw.mods.fml.common.FMLLog;
import hmggvcmob.world.WorldSavedData_Flag;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldSavedData;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;

import java.io.IOException;
import java.io.InputStream;
import java.nio.channels.FileChannel;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

import static java.nio.file.StandardCopyOption.ATOMIC_MOVE;
import static java.nio.file.StandardCopyOption.REPLACE_EXISTING;
import static java.nio.file.StandardOpenOption.WRITE;

/** Faction Office and operator entry points share the same server-thread transaction. */
final class FactionDissolution {
    private static final String JOURNAL = "GVC_FactionTransition";
    private static final String FLAGS = WorldSavedData_Flag.NAME + ".dat";
    private static final String[] OWNERSHIP_FIELDS = {"Faction", "Camp", "Owner", "PersonalCharter", "PoliticalTransferTenure",
            "Hierarchy", "GuardPreset", "RevenueConqueror", "RevenueConquestFaction", "RevenueDonation"};
    private static final String[] SIEGE_FIELDS = {"AttackingFaction", "Claimant", "LastCapturePresence", "CaptureTicks",
            "CaptureParticipation", "Contested", "Control", "NextReinforcement"};
    private static final String[] SIEGE_DETAIL_FIELDS = {"RivalFactions", "Aggression", "Administrative", "Phase",
            "AlignedFormations", "Challengers", "RecoverFrom", "QuietUntil"};

    private FactionDissolution() {}

    static boolean playerReference(String id) {
        return id != null && id.startsWith("player_") && MilitaryRelations.validId(id);
    }

    static boolean orphan(String id) {
        return playerReference(id) && !MilitaryRelations.dynamic(id);
    }

    static boolean canDelete(String faction) {
        return MilitaryRelations.dynamic(faction);
    }

    static boolean canTransferTo(String faction) {
        return MilitaryRelations.available(faction) && !MilitaryRelations.INDEPENDENT.equals(faction)
                && faction.equals(MilitaryRelations.sovereign(faction));
    }

    static boolean pending() {
        return Files.exists(file(JOURNAL));
    }

    static Preview preview(String faction, String target) {
        MilitarySystem.requireServerThread();
        return preview(validate(faction, target));
    }

    static Preview preview(Change change) {
        try {
            Plan plan = new Plan(change, false);
            MilitaryEconomy economy = MilitaryEconomy.get();
            plan.preview.groups = plan.sharedGroups.size();
            for (MilitaryEconomy.Account account : economy.accounts()) {
                if (change.includes(account)) {
                    plan.preview.members++;
                    plan.preview.groups += account.groups.size();
                    plan.preview.personnel += account.activeCount();
                }
            }
            plan.preview.personal = change.owner != null;
            if (change.owner != null) {
                MilitaryEconomy.Account founder = economy.findAccount(change.owner);
                plan.preview.destination = founder == null || founder.knownName.isEmpty() ? change.owner.toString() : founder.knownName;
            } else plan.preview.destination = MilitaryRelations.displayName(change.successor);
            return plan.preview;
        } catch (IOException failure) {
            FMLLog.warning("[GVCO factions] Unable to preview transition of %s: %s", change.faction, failure);
            throw new IllegalArgumentException("faction_delete_storage", failure);
        }
    }

    static String dissolve(String faction, String target) {
        MilitarySystem.requireServerThread();
        try {
            return commit(validate(faction, target));
        } catch (IllegalArgumentException validation) {
            return validation.getMessage();
        }
    }

    static String commit(Change change) {
        MilitarySystem.requireServerThread();
        if (pending()) return "faction_delete_storage";
        try {
            Plan plan = new Plan(change, false);
            NBTTagCompound intent = change.write();
            NBTTagList dimensions = new NBTTagList();
            for (Path path : plan.changedFiles()) dimensions.appendTag(new NBTTagString(root().relativize(path).toString()));
            intent.setTag("Dimensions", dimensions);
            // Persist intent before changing an account or a dimension. Keep it until every replacement succeeds.
            atomicWrite(file(JOURNAL), intent);
            plan.apply(plan.changedFiles());
            Files.deleteIfExists(file(JOURNAL));
            FMLLog.info("[GVCO factions] Completed %s for %s, successor %s", change.mode, change.faction, change.successor);
            switch (change.mode) {
                case DELETE: return "faction_dissolved";
                case SUBMIT: return "faction_submitted";
                case RENOUNCE: return "renounced";
                case RELEASE: return "faction_independent";
                default: return "pledged";
            }
        } catch (IOException failure) {
            FMLLog.warning("[GVCO factions] Transition of %s could not be saved: %s", change.faction, failure);
            return "faction_delete_storage";
        }
    }

    static void recover() {
        try {
            resume();
            new Plan(null, true).apply(java.util.Collections.emptySet());
        } catch (IOException failure) {
            throw new IllegalStateException("Could not recover the GVCO faction dissolution transaction", failure);
        }
    }

    static void retry() {
        if (!pending()) return;
        try {
            resume();
        } catch (IOException failure) {
            FMLLog.warning("[GVCO factions] The pending dissolution could not be saved: %s", failure);
        }
    }

    private static void resume() throws IOException {
        if (!pending()) return;
        NBTTagCompound intent = read(file(JOURNAL));
        String retired = intent.getString("Faction"), successor = intent.getString("Successor");
        Change change;
        try {
            Mode mode = Mode.valueOf(intent.getString("Mode"));
            UUID actor = MilitaryEconomy.parseUuid(intent.getString("Actor"));
            if ((mode == Mode.DELETE || mode == Mode.SUBMIT || mode == Mode.RELEASE) && !playerReference(retired)
                    || mode != Mode.COMMISSION && retired.equals(successor)
                    || mode != Mode.DELETE && actor == null
                    || !(mode == Mode.DELETE && MilitaryRelations.INDEPENDENT.equals(successor) || MilitaryRelations.available(successor))) {
                throw new IllegalArgumentException("Invalid faction transition");
            }
            change = new Change(mode, retired, successor, MilitaryEconomy.parseUuid(intent.getString("Owner")), actor);
        } catch (IllegalArgumentException invalid) {
            throw new IOException("Invalid faction transition journal", invalid);
        }
        Set<Path> paths = new HashSet<>();
        NBTTagList dimensions = intent.getTagList("Dimensions", 8);
        for (int i = 0; i < dimensions.tagCount(); i++) {
            Path path = root().resolve(dimensions.getStringTagAt(i)).normalize();
            if (!path.startsWith(root()) || !path.getFileName().toString().equals(FLAGS)) throw new IOException("Invalid dimension path");
            paths.add(path);
        }
        new Plan(change, false).apply(paths);
        Files.deleteIfExists(file(JOURNAL));
    }

    private static Change validate(String faction, String target) {
        if (pending()) throw new IllegalArgumentException("faction_delete_storage");
        if (!canDelete(faction)) throw new IllegalArgumentException(
                MilitaryRelations.isFaction(faction) || !playerReference(faction) ? "faction_delete_protected" : "faction_invalid");
        if (faction.equals(target)) throw new IllegalArgumentException("faction_delete_self_transfer");
        if (!target.isEmpty() && !canTransferTo(target)) throw new IllegalArgumentException("faction_invalid");
        return new Change(Mode.DELETE, faction, target.isEmpty() ? MilitaryRelations.INDEPENDENT : target,
                target.isEmpty() ? MilitaryRelations.definition(faction).founder : null, null);
    }

    private static WorldServer overworld() { return MinecraftServer.getServer().worldServerForDimension(0); }

    private static Path root() { return overworld().getSaveHandler().getWorldDirectory().toPath().toAbsolutePath().normalize(); }

    private static Path file(String name) { return overworld().getSaveHandler().getMapFileFromName(name).toPath(); }

    private static Path flags(WorldServer world) {
        return world.getChunkSaveLocation().toPath().toAbsolutePath().normalize().resolve("data").resolve(FLAGS);
    }

    private static NBTTagCompound read(Path file) throws IOException {
        try (InputStream in = Files.newInputStream(file)) {
            return CompressedStreamTools.readCompressed(in);
        }
    }

    private static void atomicWrite(Path file, NBTTagCompound root) throws IOException {
        Path directory = file.toAbsolutePath().getParent();
        Files.createDirectories(directory);
        Path temp = Files.createTempFile(directory, file.getFileName().toString() + ".", ".tmp");
        try {
            CompressedStreamTools.writeCompressed(root, Files.newOutputStream(temp));
            try (FileChannel data = FileChannel.open(temp, WRITE)) {
                data.force(true);
            }
            Files.move(temp, file, ATOMIC_MOVE, REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private static void save(Path file, WorldSavedData data) throws IOException {
        NBTTagCompound root = new NBTTagCompound(), content = new NBTTagCompound();
        data.writeToNBT(content);
        root.setTag("data", content);
        atomicWrite(file, root);
    }

    private static Set<Path> savedDimensions() throws IOException {
        Set<Path> files = new LinkedHashSet<>();
        Files.walkFileTree(root(), new SimpleFileVisitor<Path>() {
            @Override public FileVisitResult preVisitDirectory(Path directory, BasicFileAttributes attributes) {
                if (directory.equals(root())) return FileVisitResult.CONTINUE;
                String name = directory.getFileName().toString();
                if ("data".equals(name)) {
                    Path file = directory.resolve(FLAGS);
                    if (Files.isRegularFile(file)) files.add(file);
                    return FileVisitResult.SKIP_SUBTREE;
                }
                switch (name) {
                    case "region": case "playerdata": case "players": case "stats": case "advancements":
                        return FileVisitResult.SKIP_SUBTREE;
                    default: return FileVisitResult.CONTINUE;
                }
            }
        });
        return files;
    }

    private static Set<String> references(String owner, String attacker, String hierarchy, String guard, Iterable<String> rivals,
                                          Predicate<String> retired) {
        Set<String> result = new LinkedHashSet<>();
        if (retired.test(owner)) result.add(owner);
        if (retired.test(attacker)) result.add(attacker);
        if (retired.test(hierarchy)) result.add(hierarchy);
        String source = presetFaction(guard);
        if (retired.test(source)) result.add(source);
        for (String rival : rivals) if (retired.test(rival)) result.add(rival);
        return result;
    }

    static String presetFaction(String preset) {
        int end = preset.lastIndexOf('.');
        return end > 0 ? preset.substring(0, end) : "";
    }

    static String personalPreset(String retiredPreset) {
        int role = retiredPreset.lastIndexOf('.') + 1;
        return role > 0 && role < retiredPreset.length()
                ? FactionDoctrine.personalPreset(retiredPreset.substring(role)) : "independent_watch";
    }

    private static boolean cleanup(MilitaryEconomy.Account account, Predicate<String> retired, String successor) {
        boolean affected = retired.test(account.allegiance);
        boolean applicant = retired.test(account.pledgeRequest) || retired.test(account.pledgeSovereign);
        if (affected) {
            account.allegiance = "";
            account.allegianceAfter = 0;
            account.allianceNotices.clear();
            account.factionNotice = "faction_dissolved_notice";
        }
        if (applicant) {
            account.pledgeRequest = "";
            account.pledgeConsent = false;
            account.pledgeSovereign = "";
            if (!affected) account.factionNotice = "faction_application_closed";
        }
        boolean changed = (affected || applicant) | account.relations.keySet().removeIf(retired)
                | account.notices.keySet().removeIf(retired) | account.noticeDetails.keySet().removeIf(retired)
                | account.contracts.values().removeIf(contract -> retired.test(contract.faction) || retired.test(contract.targetFaction));
        for (Map<String, ?> records : java.util.Arrays.asList(account.questCooldowns, account.finishedQuests,
                account.defeated, account.captured, account.neutralized)) {
            changed |= records.keySet().removeIf(key -> retired.test(key.split("[:/]", 2)[0]));
        }
        for (Map.Entry<UUID, String> known : account.discovered.entrySet()) {
            if (retired.test(known.getValue())) {
                known.setValue(successor);
                changed = true;
            }
        }
        for (MilitaryEconomy.Personnel person : account.roster.values()) {
            if (retired.test(presetFaction(person.preset))) {
                person.preset = personalPreset(person.preset);
                changed = true;
            }
        }
        return changed;
    }

    static final class Preview {
        int members, settlements, groups, conflicts, personnel;
        boolean personal;
        String destination;
    }

    enum Mode { DELETE, COMMISSION, SUBMIT, RENOUNCE, RELEASE }

    static final class Change {
        final Mode mode;
        final String faction, successor;
        final UUID owner, actor;

        Change(Mode mode, String faction, String successor, UUID owner, UUID actor) {
            this.mode = mode;
            this.faction = faction;
            this.successor = successor;
            this.owner = owner;
            this.actor = actor;
        }

        boolean includes(MilitaryEconomy.Account account) {
            return mode == Mode.COMMISSION || mode == Mode.RENOUNCE ? actor.equals(account.owner) : faction.equals(account.allegiance);
        }

        boolean personalHolding(String controller, UUID owner) {
            return (mode == Mode.COMMISSION || mode == Mode.SUBMIT) && actor.equals(owner) && MilitaryRelations.INDEPENDENT.equals(controller);
        }

        boolean wasActor(UUID claimant) {
            return actor != null && actor.equals(claimant);
        }

        NBTTagCompound write() {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setString("Mode", mode.name());
            tag.setString("Faction", faction);
            tag.setString("Successor", successor);
            if (owner != null) tag.setString("Owner", owner.toString());
            if (actor != null) tag.setString("Actor", actor.toString());
            return tag;
        }
    }

    private static final class Live {
        final WorldServer world;
        final WorldSavedData_Flag registry;
        final Map<Occupation, Set<String>> affected = new LinkedHashMap<>();

        Live(WorldServer world) {
            this.world = world;
            registry = WorldSavedData_Flag.get(world);
        }
    }

    private static final class Plan {
        final Change change;
        final Predicate<String> retired;
        final String successor;
        final MilitaryEconomy economy = MilitaryEconomy.get();
        final Preview preview = new Preview();
        final Map<Path, Live> loaded = new LinkedHashMap<>();
        final Map<Path, NBTTagCompound> offline = new LinkedHashMap<>();
        final Map<UUID, Occupation> offlineRevenue = new LinkedHashMap<>();
        final Set<UUID> convertedHomes = new HashSet<>(), sharedGroups = new HashSet<>();

        Plan(Change change, boolean recovering) throws IOException {
            this.change = change;
            retired = change == null ? FactionDissolution::orphan
                    : change.mode == Mode.DELETE || change.mode == Mode.SUBMIT ? change.faction::equals : id -> false;
            successor = change == null ? MilitaryRelations.INDEPENDENT : change.successor;
            for (WorldServer world : DimensionManager.getWorlds()) {
                Live live = new Live(world);
                loaded.put(flags(world), live);
                for (Occupation site : live.registry.settlements()) {
                    Set<String> refs = inspect(site.faction(), site.owner, site.attackingFaction, site.claimant,
                            site.hierarchy, site.guardPreset, site.siege.rivalFactions);
                    if (refs.isEmpty()) continue;
                    live.affected.put(site, refs);
                    count(site.faction(), site.owner, site.attacked, site.attackingFaction, site.siege.rivalFactions, site.garrison, site.patrol);
                }
            }
            for (Path file : savedDimensions()) {
                if (loaded.containsKey(file)) continue;
                try {
                    NBTTagCompound envelope = read(file);
                    if (!envelope.hasKey("data", 10)) throw new IOException("Missing saved dimension data: " + file);
                    NBTTagCompound data = envelope.getCompoundTag("data");
                    boolean dirty = false;
                    NBTTagList sites = data.getTagList("Settlements", 10);
                    for (int index = 0; index < sites.tagCount(); index++) {
                        NBTTagCompound row = sites.getCompoundTagAt(index);
                        boolean changed = rewrite(row, true);
                        dirty |= changed;
                        if ((changed || recovering) && economy.revenue.tracked(MilitaryEconomy.parseUuid(row.getString("Id")))) {
                            Occupation site = Occupation.read(row);
                            if (site != null) offlineRevenue.put(site.id, site);
                        }
                    }
                    NBTTagList unresolved = data.getTagList("UnresolvedSettlements", 10);
                    for (int index = 0; index < unresolved.tagCount(); index++) {
                        NBTTagCompound record = unresolved.getCompoundTagAt(index).getCompoundTag("Record");
                        dirty |= rewrite(record, false);
                    }
                    if (dirty) offline.put(file, envelope);
                } catch (IOException failure) {
                    if (!recovering) throw failure;
                    FMLLog.warning("[GVCO factions] Cannot inspect %s for orphaned factions: %s", file, failure);
                }
            }
        }

        private Set<String> inspect(String faction, UUID owner, String attacker, UUID claimant, String hierarchy,
                                    String guard, Iterable<String> rivals) {
            Set<String> refs = references(faction, attacker, hierarchy, guard, rivals, retired);
            if (change != null && change.personalHolding(faction, owner)) refs.add(MilitaryRelations.INDEPENDENT);
            // An individual commission changes the patron of that commander's current assault.
            if (change != null && (change.wasActor(claimant) || change.mode == Mode.RELEASE && claimant != null
                    && MilitaryRelations.member(economy.findAccount(claimant), change.faction))) refs.add("");
            return refs;
        }

        private boolean holding(String faction, UUID owner) {
            return retired.test(faction) || change != null && change.personalHolding(faction, owner);
        }

        private void count(String faction, UUID owner, boolean active, String attacker, java.util.Collection<String> rivals,
                           UUID garrison, UUID patrol) {
            if (holding(faction, owner)) {
                preview.settlements++;
                if (garrison != null) sharedGroups.add(garrison);
                if (patrol != null) sharedGroups.add(patrol);
            }
            if (active && (holding(faction, owner) || retired.test(attacker) || rivals.stream().anyMatch(retired))) preview.conflicts++;
        }

        private UUID owner(String faction, UUID current) {
            if (change != null) return change.owner;
            if (current != null) return current;
            String legacyId = faction.substring("player_".length());
            if (!legacyId.matches("[0-9a-f]{32}")) return null;
            UUID legacy = UUID.fromString(legacyId.replaceFirst("(.{8})(.{4})(.{4})(.{4})(.{12})", "$1-$2-$3-$4-$5"));
            return economy.findAccount(legacy) == null ? null : legacy;
        }

        private boolean rewrite(NBTTagCompound row, boolean registered) {
            String former = row.getString("Faction"), attacker = row.getString("AttackingFaction");
            NBTTagCompound siege = row.getCompoundTag("Siege");
            NBTTagList entries = siege.getTagList("RivalFactions", 8);
            List<String> rivals = new ArrayList<>();
            for (int i = 0; i < entries.tagCount(); i++) rivals.add(entries.getStringTagAt(i));
            UUID originalOwner = MilitaryEconomy.parseUuid(row.getString("Owner"));
            UUID claimant = MilitaryEconomy.parseUuid(row.getString("Claimant"));
            boolean holding = holding(former, originalOwner);
            Set<String> refs = inspect(former, originalOwner, attacker, claimant, row.getString("Hierarchy"), row.getString("GuardPreset"), rivals);
            if (refs.isEmpty()) return false;
            Occupation site = Occupation.read(row);
            if (site == null) return false; // Malformed or historical quarantine record, not an active holding.
            if (registered) count(former, originalOwner, row.getBoolean("Contested"), attacker, rivals, site.garrison, site.patrol);
            if (holding && registered) convertedHomes.add(site.id);
            if (holding && registered) recordDonation(site);
            revise(site, refs, MilitaryEconomy.now());
            NBTTagCompound updated = site.write();
            copyFields(updated, row, OWNERSHIP_FIELDS);
            if (retired.test(attacker) || holding && row.getBoolean("Contested") || refs.contains("")) copyFields(updated, row, SIEGE_FIELDS);
            if (row.hasKey("Siege", 10)) copyFields(updated.getCompoundTag("Siege"), siege, SIEGE_DETAIL_FIELDS);
            return true;
        }

        private void revise(Occupation site, Set<String> refs, long now) {
            for (String faction : refs) {
                if (faction.isEmpty()) TerritoryCapture.cancelPoliticalCapture(site, now);
                else TerritoryCapture.retireFaction(site, faction, successor, owner(faction, site.owner), now);
            }
        }

        private void recordDonation(Occupation site) {
            if (change == null || site.revenueConqueror == null
                    || !site.faction().equals(site.revenueConquestFaction)
                    || change.mode != Mode.COMMISSION && change.mode != Mode.SUBMIT) return;
            if (change.personalHolding(site.faction(), site.owner) && change.actor.equals(site.revenueConqueror)) {
                SettlementRevenue.recordDonation(site, change.actor, "", successor);
            } else if (change.mode == Mode.SUBMIT && change.faction.equals(site.faction())) {
                SettlementRevenue.recordDonation(site, site.revenueConqueror, change.faction, successor);
            }
        }

        Set<Path> changedFiles() {
            Set<Path> paths = new LinkedHashSet<>(offline.keySet());
            loaded.forEach((path, live) -> {
                if (!live.affected.isEmpty()) paths.add(path);
            });
            return paths;
        }

        void apply(Set<Path> forceSave) throws IOException {
            long economicTime = MilitaryEconomy.now();
            if (change != null) economy.revenue.beforePolitics(economicTime);
            Set<UUID> members = new HashSet<>();
            for (MilitaryEconomy.Account account : economy.accounts()) {
                if (change != null && change.includes(account)) members.add(account.owner);
            }
            List<Runnable> updates = new ArrayList<>();
            for (Live live : loaded.values()) {
                for (Map.Entry<Occupation, Set<String>> edit : live.affected.entrySet()) {
                    Occupation site = edit.getKey();
                    String former = site.faction();
                    UUID previousOwner = site.owner;
                    boolean holding = holding(former, previousOwner);
                    SettlementRevenue.beforeChange(site);
                    if (holding) {
                        convertedHomes.add(site.id);
                        recordDonation(site);
                    }
                    revise(site, edit.getValue(), live.world.getTotalWorldTime());
                    SettlementRevenue.changed(site);
                    live.registry.siegeChanged(site);
                    updates.add(() -> TerritoryCapture.factionRetired(live.world, site, former, previousOwner, holding));
                }
                if (change != null) TerritoryCapture.forgetFaction(live.world, change.faction, members);
            }
            convertedHomes.forEach(economy.restitution::cancel);
            if (change == null || change.mode == Mode.DELETE) {
                for (MilitaryEconomy.Account account : economy.accounts()) {
                    if (cleanup(account, retired, successor)) economy.changed(account);
                }
                removeOverrides(economy, retired);
            }
            if (change != null) {
                switch (change.mode) {
                    case DELETE:
                        economy.restitution.cancelFaction(change.faction);
                        MilitaryReputation.forgetFaction(change.faction);
                        FactionSubmission.releaseDependents(economy, change.faction);
                        MilitaryRelations.removePlayerFaction(change.faction);
                        break;
                    case SUBMIT:
                        economy.restitution.cancelFaction(change.faction);
                        FactionSubmission.integrate(economy, change.faction, change.successor, change.actor);
                        break;
                    case COMMISSION:
                        FactionSubmission.commission(economy, change.actor, change.faction);
                        break;
                    case RENOUNCE:
                        FactionSubmission.resign(economy, change.actor, change.successor);
                        break;
                    case RELEASE:
                        FactionSubmission.release(economy, change.faction, change.successor, change.actor);
                        break;
                }
                economy.markDirty();
            }
            // Flags are written before the global registry. The journal also covers a restart between these writes.
            for (Map.Entry<Path, NBTTagCompound> file : offline.entrySet()) atomicWrite(file.getKey(), file.getValue());
            offlineRevenue.values().forEach(site -> economy.revenue.offlineChanged(site, economicTime));
            economy.revenue.refreshEligibility(economicTime);
            if (change != null) {
                for (Map.Entry<Path, Live> file : loaded.entrySet()) {
                    if (forceSave.contains(file.getKey()) || !file.getValue().affected.isEmpty()) save(file.getKey(), file.getValue().registry);
                }
                save(file(MilitaryEconomy.NAME), economy);
            }
            updates.forEach(Runnable::run);
            for (Live live : loaded.values()) {
                for (Object entity : new ArrayList<>(live.world.loadedEntityList)) {
                    if (entity instanceof EntityMilitaryUnit) ((EntityMilitaryUnit)entity).refreshFormerFaction();
                    else if (entity instanceof EntityMilitaryTrader) ((EntityMilitaryTrader)entity).refreshFormerFaction();
                    else if (entity instanceof net.minecraft.entity.Entity) MilitaryVehicles.refreshFormerFaction((net.minecraft.entity.Entity)entity);
                }
            }
            if (change != null) refreshPlayers();
        }
    }

    static void removeOverrides(MilitaryEconomy economy, Predicate<String> retired) {
        for (Object entry : new ArrayList<>(economy.diplomaticOverrides.func_150296_c())) {
            String key = (String)entry;
            for (String side : key.split("/", -1)) if (retired.test(side)) {
                economy.diplomaticOverrides.removeTag(key);
                economy.markDirty();
                break;
            }
        }
    }

    private static void copyFields(NBTTagCompound from, NBTTagCompound to, String[] keys) {
        for (String key : keys) {
            if (from.hasKey(key)) to.setTag(key, from.getTag(key).copy());
            else to.removeTag(key);
        }
    }

    private static void refreshPlayers() {
        for (Object entry : MinecraftServer.getServer().getConfigurationManager().playerEntityList) {
            EntityPlayerMP player = (EntityPlayerMP)entry;
            MilitaryEconomy.Account account = MilitaryEconomy.get().account(player.getUniqueID());
            account.lastAtlas = null;
            account.nextAtlasRefresh = account.nextJourneyMapRefresh = 0;
            FactionOffice.deliverNotice(player, account);
            MilitaryNetwork.syncAllegiance(player);
            MilitaryNetwork.updateSiegeHud(player);
            FactionOffice.send(player, "", false);
        }
    }
}
