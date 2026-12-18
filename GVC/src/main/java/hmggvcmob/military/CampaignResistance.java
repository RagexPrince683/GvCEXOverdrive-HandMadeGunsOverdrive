package hmggvcmob.military;

import hmggvcmob.entity.util.PlatoonOBJ;
import hmggvcmob.entity.util.PlatoonOrder;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.world.World;
import net.minecraftforge.common.config.Configuration;

import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Applies campaign policy only to established territorial operations. */
final class CampaignResistance {
    private static final String SECTION = "military.campaign";
    static boolean enabled = true;
    private static int historyPercent = 100, holdingsPercent = 15, forcePercent = 100;
    private static int interval = 100, recovery = 2400, expiration = 12000, maximumExtra = 6;
    private static long assessments, assessmentNanos, decisions, decisionNanos, attempts, deployed, manpower;

    private CampaignResistance() {}

    static void load(Configuration config) {
        enabled = config.getBoolean("adaptiveResistance", SECTION, true, "Scale deliberate assaults and counterattacks within existing military reserves.");
        historyPercent = config.getInt("historyPercent", SECTION, 100, 0, 100, "Percent of the bounded historical stage contribution.");
        holdingsPercent = config.getInt("holdingsPercent", SECTION, 15, 0, 30, "Percent contribution from persistent holdings, capped by locally committed forces.");
        forcePercent = config.getInt("committedForcePercent", SECTION, 100, 25, 200, "Weight of assets and players taking part in the local operation.");
        maximumExtra = config.getInt("maximumExtraPersonnel", SECTION, 6, 0, 16, "Maximum response increase above the small assault or ordinary counterattack size. Existing reserve and site limits still apply.");
        interval = config.getInt("assessmentIntervalTicks", SECTION, 100, 40, 1200, "Ticks between assessments of a loaded operation.");
        recovery = config.getInt("lowerThreatTicks", SECTION, 2400, 200, 24000, "Continuous lower-strength activity required to reduce assessed threat.");
        expiration = config.getInt("operationMemoryTicks", SECTION, 12000, 1200, 144000, "Inactive ticks before operation memory expires. Military reserves recover separately.");
    }

    static int significance(World world, Occupation site) {
        if (site.category() == SettlementCategory.CITY) return 2;
        if (site.category() == SettlementCategory.SMALL_FORTIFIED_POSITION) return 0;
        MilitaryRegions regions = MilitaryRegions.get(world);
        MilitaryRegions.Sovereignty control = regions.sovereignty(world, regions.key(world, site.flagPos[0], site.flagPos[2]));
        return control.hub == site && control.logistics >= 4 ? 2 : 1;
    }

    static boolean supporting(Occupation site, UUID id, long now) {
        if (id.equals(site.claimant)) return true;
        if (!site.siege.operation.contacted(id, now)) return false;
        String faction = TerritoryCapture.claimFaction(id);
        return !site.siege.challengers.contains(id) && (faction.equals(site.attackingFaction)
                || MilitaryRelations.allied(faction, site.attackingFaction));
    }

    static void assess(World world, Occupation site, SiegeBattle battle, long now) {
        Operation operation = site.siege.operation;
        operation.expire(now);
        operation.lastActive = now;
        if (now < operation.nextAssessment) return;
        long start = System.nanoTime();
        operation.nextAssessment = now + interval;
        int old = operation.threat;
        operation.assets.clear();
        operation.players.clear();
        double local = 0, total = 0;
        int stage = 0;
        Set<UUID> owners = new HashSet<>();
        for (EntityPlayer player : battle.players) {
            UUID id = player.getUniqueID();
            if (!SiegeBattle.campaignPlayer(player) || !supporting(site, id, now)) continue;
            operation.players.add(id);
            owners.add(id);
            local += 3;
            Entity hull = MilitaryVehicles.campaignHull(player.ridingEntity);
            if (hull != null && MilitaryVehicles.combatOperator(hull) == player) local += addHull(operation.assets, hull);
        }
        for (EntityMilitaryUnit unit : battle.units) {
            UUID owner = SiegeBattle.commander(unit);
            if (owner == null || !supporting(site, owner, now)) continue;
            PlatoonOBJ squad = unit.getPlatoon();
            if (squad != null && (squad.ceasesFire() || squad.isRouting(now))) continue;
            if (!operation.players.contains(owner) && !committed(site, unit)) continue;
            MilitaryEconomy economy = MilitaryEconomy.get();
            MilitaryEconomy.Account account = economy.findAccount(owner);
            MilitaryEconomy.Personnel record = account == null ? null : account.roster.get(unit.getUniqueID());
            if (record == null || !record.active() || economy.loaded(record.id) != unit) continue;
            owners.add(owner);
            Entity hull = MilitaryVehicles.campaignHull(unit.ridingEntity);
            if (hull != null) {
                if (!unit.isGroundPassenger()) local += addHull(operation.assets, hull);
            } else if (unit.ridingEntity == null && operation.assets.add(unit.getUniqueID())) {
                local += 2 * CampaignCapability.infantryWeight(unit);
            }
        }
        for (UUID owner : owners) {
            total += CampaignCapability.get(owner).strength;
            stage = Math.max(stage, CampaignProgress.history(owner));
        }
        int observed = CampaignResponse.threat(local, operation.players.size(), total, forcePercent, holdingsPercent);
        operation.observed = observed;
        operation.history = stage * historyPercent / 100;
        operation.significance = significance(world, site);
        if (observed > old + Math.max(2, old / 8) || old == 0) {
            operation.threat = observed;
            operation.lowerSince = 0;
        } else if (observed < old - Math.max(3, old / 6)) {
            if (operation.lowerSince == 0) operation.lowerSince = now;
            if (now - operation.lowerSince >= recovery) {
                operation.threat = observed;
                operation.lowerSince = 0;
            }
        } else operation.lowerSince = 0;
        assessments++;
        assessmentNanos += System.nanoTime() - start;
    }

    private static boolean committed(Occupation site, EntityMilitaryUnit unit) {
        if (SiegeBattle.objective(site, unit)) return true;
        Entity target = unit.getAttackTarget();
        if (target instanceof EntityMilitaryUnit && SiegeBattle.assigned(site, (EntityMilitaryUnit)target)) return true;
        PlatoonOBJ squad = unit.getPlatoon();
        if (squad == null || squad.getOrder() != PlatoonOrder.Attack) return false;
        double x = squad.PlatoonTargetPos.x - site.flagPos[0], z = squad.PlatoonTargetPos.z - site.flagPos[2];
        return x * x + z * z <= SiegeBattle.OBJECTIVE_RADIUS * SiegeBattle.OBJECTIVE_RADIUS;
    }

    private static double addHull(Set<UUID> assets, Entity hull) {
        double weight = CampaignCapability.vehicleWeight(hull);
        return weight > 0 && assets.add(hull.getUniqueID()) ? 2 * weight : 0;
    }

    static CampaignResponse.Decision assault(World world, Occupation site, int progress) {
        long start = System.nanoTime();
        Operation operation = site.siege.operation;
        MilitaryRegions regions = MilitaryRegions.get(world);
        long key = regions.key(world, site.flagPos[0], site.flagPos[2]);
        TerritorialInfluence.Power power = TerritorialInfluence.power(site);
        MilitaryRegions.Sovereignty regional = regions.sovereignty(world, key);
        MilitaryRegions.Supply lane = regions.supply(world, key, power, false);
        boolean supported = !MilitaryRegions.enabled(world) || power.equals(regional.authority) || regional.infrastructure.containsKey(power);
        operation.stock = supported ? regions.availableSupply(world, key, lane) : 0;
        operation.room = RegionalForces.room(world, key);
        operation.lane = lane.name();
        CampaignResponse.Decision result = CampaignResponse.assault(SiegeRules.reserve(site).infantry, maximumExtra,
                operation.significance, operation.threat, operation.history, progress, operation.committed,
                site.siege.available(site), operation.stock, operation.room);
        operation.decision = result;
        decisions++;
        decisionNanos += System.nanoTime() - start;
        return result;
    }

    static CampaignResponse.Decision counterattack(World world, Occupation site, Occupation source,
                                                    long key, TerritorialInfluence.Power power, long now) {
        long start = System.nanoTime();
        SiegeBattle battle = new SiegeBattle(world, site, now);
        double defense = battle.defense.strength;
        Set<UUID> assets = new HashSet<>();
        for (EntityPlayer player : battle.players) if (SiegeBattle.campaignPlayer(player)
                && SiegeBattle.defends(site, TerritoryCapture.claimFaction(player.getUniqueID()), player.getUniqueID())) {
            defense += SiegeBattle.objective(site, player) ? 1 : 3;
            Entity hull = MilitaryVehicles.campaignHull(player.ridingEntity);
            if (hull != null && MilitaryVehicles.combatOperator(hull) == player) defense += addHull(assets, hull);
        }
        for (EntityMilitaryUnit unit : battle.units) {
            UUID commander = SiegeBattle.commander(unit);
            PlatoonOBJ squad = unit.getPlatoon();
            if (squad != null && (squad.ceasesFire() || squad.isRouting(now))) continue;
            if (!SiegeBattle.defends(site, commander == null ? unit.faction() : TerritoryCapture.claimFaction(commander),
                    commander == null ? unit.territorialOwner() : commander)) continue;
            Entity hull = MilitaryVehicles.campaignHull(unit.ridingEntity);
            if (hull != null) {
                if (!unit.isGroundPassenger()) defense += addHull(assets, hull);
            } else if (unit.ridingEntity == null && assets.add(unit.getUniqueID())) defense += 2 * CampaignCapability.infantryWeight(unit);
        }
        MilitaryRegions regions = MilitaryRegions.get(world);
        MilitaryRegions.Supply lane = regions.supply(world, key, power, false);
        int stock = regions.availableSupply(world, key, lane), room = RegionalForces.room(world, key);
        int extra = Math.min(maximumExtra, source.personnelLimit(false) < 8 ? 2 : maximumExtra);
        CampaignResponse.Decision result = CampaignResponse.counterattack((int)Math.round(defense), significance(world, site), extra, stock, room);
        decisions++;
        decisionNanos += System.nanoTime() - start;
        return result;
    }

    static boolean specialist(UnitPresets.Preset preset) {
        return preset.rank == 0 && ("support".equals(preset.behavior) || "marksman".equals(preset.behavior)
                || "anti_armor".equals(preset.behavior));
    }

    static void deployed(Operation operation, int units) {
        attempts++;
        if (units <= 0) return;
        if (operation != null) operation.committed++;
        deployed++;
        manpower += units;
    }

    static NBTTagCompound metrics() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setLong("Assessments", assessments);
        tag.setLong("AssessmentNanos", assessmentNanos);
        tag.setLong("Decisions", decisions);
        tag.setLong("DecisionNanos", decisionNanos);
        tag.setLong("DeploymentAttempts", attempts);
        tag.setLong("Deployments", deployed);
        tag.setLong("Manpower", manpower);
        return tag;
    }

    static NBTTagCompound diagnostics(World world, Occupation site) {
        Operation operation = site.siege.operation;
        NBTTagCompound tag = operation.write();
        tag.setBoolean("Enabled", enabled);
        tag.setInteger("Objective", operation.significance);
        tag.setInteger("CurrentObservation", operation.observed);
        tag.setInteger("StockAtDecision", operation.stock);
        tag.setInteger("PopulationRoomAtDecision", operation.room);
        tag.setString("SupplyPartition", operation.lane);
        tag.setString("Controller", site.faction());
        tag.setString("Attacker", site.attackingFaction);
        tag.setString("Phase", site.siege.phase.name());
        tag.setString("Block", site.siege.block.name());
        tag.setInteger("ReserveWaves", site.siege.available(site));
        tag.setLong("DispatchAt", site.siege.dispatchAt);
        tag.setLong("Tick", world.getTotalWorldTime());
        tag.setTag("ObservedPlayers", ids(operation.players));
        tag.setTag("ObservedAssets", ids(operation.assets));
        tag.setTag("LastDeployment", operation.lastDeployment.copy());
        if (operation.decision != null) {
            tag.setInteger("RequestedInfantry", operation.decision.requested);
            tag.setInteger("PermittedInfantry", operation.decision.permitted);
            tag.setInteger("PermittedWaves", operation.decision.waves);
            tag.setInteger("RequestedSpecialists", operation.decision.specialists);
            tag.setBoolean("VehicleSupportRequested", operation.decision.vehicle);
            tag.setString("Decision", operation.decision.reason);
        }
        return tag;
    }

    private static NBTTagList ids(Set<UUID> ids) {
        NBTTagList result = new NBTTagList();
        for (UUID id : ids) result.appendTag(new NBTTagString(id.toString()));
        return result;
    }

    static final class Operation {
        private static final int MAX_CONTACTS = 32;
        final Map<UUID, Long> hostileContacts = new LinkedHashMap<>(), defendingContacts = new LinkedHashMap<>();
        final Set<UUID> assets = new HashSet<>(), players = new HashSet<>();
        NBTTagCompound lastDeployment = new NBTTagCompound();
        CampaignResponse.Decision decision;
        int threat, observed, history, significance, committed, stock, room;
        long lastActive, nextAssessment, lowerSince;
        boolean exhausted;
        String lane = "";

        boolean contacted(UUID id, long now) {
            Long tick = hostileContacts.get(id);
            return tick != null && tick <= now;
        }

        boolean contact(UUID id, long now, boolean defense) {
            Map<UUID, Long> activity = defense ? defendingContacts : hostileContacts;
            Long last = activity.get(id);
            if (last != null && now - last < 40) return false;
            if (activity.size() >= MAX_CONTACTS) {
                Iterator<Long> contacts = activity.values().iterator();
                while (contacts.hasNext()) if (now - contacts.next() > SiegeBattle.CONTACT_TICKS) contacts.remove();
                if (activity.size() >= MAX_CONTACTS && last == null) return false;
            }
            activity.put(id, now);
            return true;
        }

        void expire(long now) {
            if (lastActive > 0 && now - lastActive >= expiration) reset();
        }

        void interrupted() {
            lowerSince = 0;
            hostileContacts.clear();
            defendingContacts.clear();
        }

        void reset() {
            threat = observed = history = significance = committed = 0;
            lastActive = nextAssessment = lowerSince = 0;
            exhausted = false;
            hostileContacts.clear();
            defendingContacts.clear();
            assets.clear();
            players.clear();
            decision = null;
        }

        NBTTagCompound write() {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setInteger("Threat", threat);
            tag.setInteger("History", history);
            tag.setInteger("Objective", significance);
            tag.setInteger("CommittedWaves", committed);
            tag.setLong("LastActive", lastActive);
            tag.setLong("LowerSince", lowerSince);
            tag.setLong("NextAssessment", nextAssessment);
            tag.setBoolean("ExhaustedNotice", exhausted);
            tag.setTag("AttackContacts", writeContacts(hostileContacts));
            tag.setTag("DefenseContacts", writeContacts(defendingContacts));
            return tag;
        }

        void read(NBTTagCompound tag) {
            threat = Math.max(0, tag.getInteger("Threat"));
            history = Math.max(0, Math.min(4, tag.getInteger("History")));
            significance = Math.max(0, Math.min(2, tag.getInteger("Objective")));
            committed = Math.max(0, tag.getInteger("CommittedWaves"));
            lastActive = Math.max(0, tag.getLong("LastActive"));
            lowerSince = Math.max(0, tag.getLong("LowerSince"));
            nextAssessment = Math.max(0, tag.getLong("NextAssessment"));
            exhausted = tag.getBoolean("ExhaustedNotice");
            readContacts(tag.getTagList("AttackContacts", 10), hostileContacts);
            readContacts(tag.getTagList("DefenseContacts", 10), defendingContacts);
        }

        private static NBTTagList writeContacts(Map<UUID, Long> source) {
            NBTTagList list = new NBTTagList();
            source.forEach((id, tick) -> {
                NBTTagCompound row = new NBTTagCompound();
                row.setString("Id", id.toString());
                row.setLong("Tick", tick);
                list.appendTag(row);
            });
            return list;
        }

        private static void readContacts(NBTTagList list, Map<UUID, Long> target) {
            target.clear();
            for (int index = 0; index < Math.min(MAX_CONTACTS, list.tagCount()); index++) {
                NBTTagCompound row = list.getCompoundTagAt(index);
                UUID id = MilitaryEconomy.parseUuid(row.getString("Id"));
                if (id != null) target.put(id, Math.max(0, row.getLong("Tick")));
            }
        }
    }
}
