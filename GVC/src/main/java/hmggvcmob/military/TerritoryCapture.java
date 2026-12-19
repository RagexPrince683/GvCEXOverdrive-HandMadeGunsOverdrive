package hmggvcmob.military;

import hmggvcmob.entity.util.PlatoonOBJ;
import hmggvcmob.tile.TileEntityFlag;
import hmggvcmob.world.WorldSavedData_Flag;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.World;
import net.minecraftforge.common.MinecraftForge;

import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

/** Server-side conquest of the records owned by the existing settlement registry. */
public final class TerritoryCapture {
    private static final int TICK = 20, NPC_COMBAT_REACH = 192;
    private static final Map<World, Map<UUID, Contacts>> CONTACTS = new WeakHashMap<>();

    private TerritoryCapture() {}

    public static boolean open(EntityPlayer player, TileEntityFlag flag) {
        if (!MilitaryConfig.occupation || flag.vehicleBaseType || flag.campObj == null
                || flag.campObj.isOneTime || flag.campObj.isRaidType) return false;
        if (!(player instanceof EntityPlayerMP)) return true;
        Occupation site = flag.occupation();
        if (site == null) return false;
        UUID id = player.getUniqueID();
        String restriction = restriction(player, site);
        if (site.attacked || "capture_ready".equals(restriction)) {
            QuestTraining.unlock((EntityPlayerMP)player, "warfare");
            QuestTraining.event((EntityPlayerMP)player, "siege");
        }
        if ("capture_ready".equals(restriction)) {
            Contacts contacts = contacts(player.worldObj, site);
            long now = player.worldObj.getTotalWorldTime();
            Long first = contacts.confirmations.remove(id);
            if (site.occupied() && !hostile(id, site) && (first == null || now - first > 100)) {
                contacts.confirmations.put(id, now);
                player.addChatComponentMessage(new ChatComponentTranslation("gvc.military.siege.confirm", SiteNames.chat(site.type),
                        TerritoryAtlas.powerName(site.faction(), site.owner)));
            } else if ("capture_challenged".equals(request(player, site))) {
                player.addChatComponentMessage(new ChatComponentTranslation("gvc.military.result.capture_challenged"));
            }
        } else if (site.attacked) {
            player.addChatComponentMessage(new ChatComponentTranslation("gvc.military.siege.objective",
                    SiteNames.chat(site.type), TerritoryAtlas.powerName(site.faction(), site.owner),
                    new ChatComponentTranslation(blockKey(site)), progress(site)));
        } else TerritoryAtlas.send((EntityPlayerMP)player, TerritoryAtlas.SETTLEMENTS_PAGE, restriction, site);
        return true;
    }

    static void combat(EntityLivingBase victim, DamageSource damage, boolean lethal) {
        World world = victim.worldObj;
        if (!enabled() || !(victim instanceof EntityMilitaryUnit) || world.difficultySetting == EnumDifficulty.PEACEFUL) return;
        EntityMilitaryUnit defender = (EntityMilitaryUnit)victim;
        if (defender.homeSite() == null && !lethal) return;
        Entity source = MilitaryReputation.attackSource(damage);
        if (source != null && MilitaryVehicles.vehicleOf(source) == source) source = MilitaryVehicles.combatOperator(source);
        if (source instanceof handmadevehicle.entity.EntityVehicle) {
            Entity[] seats = ((handmadevehicle.entity.EntityVehicle)source).getBaseLogic().getRiddenEntityList();
            source = seats.length == 0 ? null : seats[0];
        }
        if (source instanceof handmadeguns.entity.PlacedGunEntity) source = source.riddenByEntity;
        if (source == null || source.worldObj != world || source == victim) return;
        long now = world.getTotalWorldTime();
        UUID commander = source instanceof EntityPlayer ? source.getUniqueID()
                : source instanceof EntityMilitaryUnit ? SiegeBattle.commander((EntityMilitaryUnit)source) : null;
        WorldSavedData_Flag registry = WorldSavedData_Flag.get(world);
        if (commander != null && lethal && SiegeBattle.commander(defender) == null)
            defenseContact(world, registry, defender, source, commander, now);
        if (defender.homeSite() == null) return;
        Occupation site = registry.byId(defender.homeSite());
        if (site == null || !site.capturable() || !SiegeBattle.assigned(site, defender) || !defender.belongsTo(site)
                || !SiegeBattle.local(site, victim)) return;
        List<Occupation> footprints = registry.settlementsAt(victim.posX, victim.boundingBox.minY, victim.posZ);
        if (!footprints.isEmpty() && !footprints.contains(site) && !SiegeBattle.objective(site, victim)) return;
        if (commander != null) {
            if (!SiegeBattle.local(site, source)) return;
            UUID owner = commander;
            EntityPlayer player = world.func_152378_a(owner);
            if (player == null || !SiegeBattle.local(site, player) || !mayClaim(player, site) || !hostile(owner, site)) return;
            String side = claimFaction(owner);
            if (site.attacked && !site.siege.administrative && SiegeBattle.campaignPlayer(player)
                    && !site.siege.challengers.contains(owner)
                    && (side.equals(site.attackingFaction) || MilitaryRelations.allied(side, site.attackingFaction))) {
                if (site.siege.operation.contact(owner, now, false)) registry.markDirty();
                if (matches(site, side, owner)) declare(player, site);
                return;
            }
            if (!SiegeRules.combatStart) return;
            if (site.attacked && matches(site, side, owner)) {
                declare(player, site);
                return;
            }
            Contacts contacts = contacts(world, site);
            Strike strike = contacts.playerHits.computeIfAbsent(owner, ignored -> new Strike());
            if (now - strike.last > 200) strike.hits = 0;
            if (strike.last != now) strike.hits++;
            strike.last = now;
            boolean deliberateMelee = lethal && !damage.isExplosion() && !damage.isProjectile()
                    && damage.getSourceOfDamage() == source;
            if (strike.hits >= SiegeRules.aggressionHits || deliberateMelee) {
                request(player, site);
                contacts.playerHits.remove(owner);
            }
        } else if (source instanceof EntityMilitaryUnit) {
            EntityMilitaryUnit unit = (EntityMilitaryUnit)source;
            PlatoonOBJ squad = unit.getPlatoon();
            String faction = unit.faction();
            if (squad != null && unit.territorialOwner() == null && SiegeRules.canAttack(faction)
                    && npcOpposes(faction, site) && SiegeBattle.horizontal(site, unit) <= NPC_COMBAT_REACH * NPC_COMBAT_REACH)
                contacts(world, site).npc.computeIfAbsent(faction, ignored -> new Muster()).engaged.put(squad.id(), now);
        }
    }

    private static void defenseContact(World world, WorldSavedData_Flag registry, EntityMilitaryUnit enemy,
                                       Entity source, UUID commander, long now) {
        Occupation site = registry.atSettlement(enemy.posX, enemy.posY, enemy.posZ);
        if (site == null || !site.attacked || site.claimant != null || site.siege.administrative
                || !site.attackingFaction.equals(enemy.faction()) || !SiegeBattle.local(site, source)) return;
        EntityPlayer player = world.func_152378_a(commander);
        if (player != null && SiegeBattle.campaignPlayer(player) && SiegeBattle.defends(site, claimFaction(commander), commander)
                && site.siege.operation.contact(commander, now, true)) registry.markDirty();
    }

    private static void awardDefense(World world, Occupation site, SiegeBattle battle, long now) {
        Set<UUID> credited = new HashSet<>();
        for (EntityPlayer player : battle.players) {
            UUID id = player.getUniqueID();
            Long hit = site.siege.operation.defendingContacts.get(id);
            if (hit != null && now - hit <= SiegeBattle.CONTACT_TICKS && SiegeBattle.campaignPlayer(player)
                    && SiegeBattle.defends(site, claimFaction(id), id)) credited.add(id);
        }
        if (!credited.isEmpty()) CampaignProgress.victory(world, site, null, credited, true, false);
    }

    static void tick(World world) {
        if (world.isRemote || world.getTotalWorldTime() % TICK != 0) return;
        long now = world.getTotalWorldTime();
        WorldSavedData_Flag data = WorldSavedData_Flag.get(world);
        Map<UUID, Contacts> local = CONTACTS.get(world);
        for (Occupation site : data.activeSieges()) update(world, site, local == null ? null : local.get(site.id), now);
        if (local == null) return;
        for (Iterator<Map.Entry<UUID, Contacts>> it = local.entrySet().iterator(); it.hasNext();) {
            Map.Entry<UUID, Contacts> entry = it.next();
            Occupation site = data.byId(entry.getKey());
            Contacts activity = entry.getValue();
            activity.prune(now);
            if (site == null || activity.empty()) it.remove();
            else if (!site.attacked && enabled() && site.capturable() && site.occupied() && anchorLoaded(world, site)
                    && (site.tenure == 0 || now >= site.occupiedSince + SiegeRules.consolidation)
                    && !activity.npc.isEmpty() && world.difficultySetting != EnumDifficulty.PEACEFUL)
                muster(world, site, activity, new SiegeBattle(world, site, now), now);
        }
    }

    private static void muster(World world, Occupation site, Contacts contacts, SiegeBattle battle, long now) {
        String winner = "";
        int strength = 0;
        for (Map.Entry<String, Muster> entry : contacts.npc.entrySet()) {
            String faction = entry.getKey();
            Muster candidate = entry.getValue();
            Set<UUID> supporters = contacts.allied(faction);
            SiegeBattle.Force force = battle.npc(site, faction, supporters);
            supporters.addAll(candidate.engaged.keySet());
            supporters.retainAll(force.formations);
            if (!SiegeRules.canAttack(faction) || !npcOpposes(faction, site)
                    || supporters.size() < SiegeRules.formations || force.strength < SiegeRules.strength
                    || force.ground.size() < SiegeRules.infantry) {
                candidate.since = -1;
                continue;
            }
            if (candidate.since < 0) candidate.since = now;
            if (now - candidate.since < SiegeRules.muster || force.strength < strength
                    || force.strength == strength && faction.compareTo(winner) >= 0) continue;
            if (atNpcLimit(world, faction)) continue;
            winner = faction;
            strength = force.strength;
        }
        if (!winner.isEmpty()) begin(world, site, winner, null, false);
    }

    private static void update(World world, Occupation site, Contacts activity, long now) {
        if (!enabled() || !site.capturable() || site.claimant == null && (!SiegeRules.canAttack(site.attackingFaction)
                || world.difficultySetting == EnumDifficulty.PEACEFUL)) {
            withdraw(world, site, now);
            return;
        }
        site.siege.recover(site, now);
        if (!anchorLoaded(world, site)) {
            site.siege.block = SiegeState.Block.UNLOADED;
            if (site.siege.operation.lowerSince != 0) {
                site.siege.operation.lowerSince = 0;
                WorldSavedData_Flag.get(world).markDirty();
            }
            if (now - site.lastCapturePresence >= SiegeRules.grace) withdraw(world, site, now);
            return;
        }

        SiegeBattle battle = new SiegeBattle(world, site, now);
        SiegeState siege = site.siege;
        boolean npc = site.claimant == null;
        String faction = site.attackingFaction;
        if (activity != null) {
            siege.rivalFactions.addAll(activity.npc.keySet());
            if (npc) siege.alignedFormations.addAll(activity.allied(faction));
        }
        Set<UUID> allied = npc ? siege.alignedFormations : Collections.emptySet();
        EntityPlayer leader = npc ? null : world.func_152378_a(site.claimant);
        SiegeBattle.Force force = npc ? battle.npc(site, faction, allied) : battle.player(site, faction, site.claimant);
        boolean present = npc ? force.strength >= SiegeRules.strength && force.formations.size() >= SiegeRules.formations
                && force.ground.size() >= SiegeRules.infantry && npcOpposes(faction, site)
                : leader != null && mayClaim(leader, site) && faction.equals(claimFaction(site.claimant)) && force.leader;
        siege.standing = battle.standing;
        siege.reinforcement = battle.reinforcement;
        if (present) site.lastCapturePresence = now;
        else siege.operation.lowerSince = 0;
        if (!present && now - site.lastCapturePresence >= SiegeRules.grace) {
            if (npc && !battle.unloaded && !siege.administrative) awardDefense(world, site, battle, now);
            EntityPlayer replacement = battle.players.stream()
                    .filter(player -> siege.challengers.contains(player.getUniqueID()) && mayClaim(player, site))
                    .sorted(Comparator.<EntityPlayer, Boolean>comparing(player -> !SiegeBattle.objective(site, player))
                            .thenComparingDouble(player -> SiegeBattle.horizontal(site, player)).thenComparing(Entity::getUniqueID))
                    .findFirst().orElse(null);
            withdraw(world, site, now);
            if (replacement != null) request(replacement, site);
            return;
        }

        boolean adaptive = CampaignResistance.enabled && !npc && !siege.administrative && present && SiegeBattle.campaignPlayer(leader);
        long nextAssessment = siege.operation.nextAssessment;
        if (adaptive) CampaignResistance.assess(world, site, battle, now);
        boolean canDispatch = siege.available(site) > 0 && siege.failures < SiegeRules.retries;
        boolean ready = present && site.occupied() && world.difficultySetting != EnumDifficulty.PEACEFUL && canDispatch
                && now >= siege.dispatchAt && battle.defense.strength <= Math.max(2, force.strength + 2)
                && battle.reinforcement == 0 && !battle.unloaded;
        if (adaptive && site.occupied() && canDispatch
                && (ready || siege.operation.decision == null || nextAssessment != siege.operation.nextAssessment))
            CampaignResistance.assault(world, site, progress(site));
        CampaignResponse.Decision response = adaptive ? siege.operation.decision : null;
        if (ready && (response == null || response.permitted > 0 || response.vehicle)) {
            siege.dispatchAt = now + SiegeRules.dispatch;
            int deployed = MilitaryOccupation.deployWave(world, site, response);
            if (adaptive) CampaignResistance.deployed(siege.operation, deployed);
            if (deployed > 0) {
                siege.waves--;
                siege.deployed++;
                siege.failures = 0;
                siege.reinforcement += deployed;
                announce(world, site, adaptive && siege.operation.committed > 1 ? "campaign_wave" : "wave");
            } else siege.failures++;
        }
        else if (ready) siege.dispatchAt = now + SiegeRules.dispatch;
        if (adaptive && site.occupied() && battle.reinforcement == 0 && !siege.operation.exhausted
                && siege.operation.committed > 0 && (siege.available(site) == 0 || response != null && "stock".equals(response.reason))) {
            announce(world, site, "campaign_exhausted");
            siege.operation.exhausted = true;
        }

        boolean rival = present && contested(site, battle, force);
        if (npc && rival && takeLead(world, site, battle, force, now)) return;
        boolean superiority = !npc || force.strength >= Math.max(1, battle.defense.strength) * SiegeRules.superiority;
        if (npc && present && superiority && !rival && battle.defense.objectiveStrength == 0) guideInfantry(world, site, force, now);
        SiegeState.Block blocked;
        if (!present) blocked = SiegeState.Block.WITHDRAWING;
        else if (battle.unloaded) blocked = SiegeState.Block.UNLOADED;
        else if (rival) blocked = SiegeState.Block.RIVALS;
        else if (!superiority) blocked = SiegeState.Block.SUPERIORITY;
        else if (siege.reinforcement > 0 || battle.defense.objectiveStrength > 0
                || !npc && battle.standing > 0) blocked = SiegeState.Block.DEFENDERS;
        else if (npc && SiegeRules.exhaust && siege.available(site) > 0 && siege.failures < SiegeRules.retries)
            blocked = SiegeState.Block.RESERVES;
        else if (adaptive && canDispatch && response != null && (response.permitted > 0 || response.vehicle)
                && CampaignResponse.intensity(siege.operation.threat, siege.operation.history) >= 2)
            blocked = SiegeState.Block.RESERVES;
        else if (force.objectiveStrength == 0 || npc && force.infantry < SiegeRules.infantry) blocked = SiegeState.Block.OBJECTIVE;
        else blocked = SiegeState.Block.NONE;
        progress(world, site, force, battle, blocked);
    }

    private static boolean contested(Occupation site, SiegeBattle battle, SiegeBattle.Force lead) {
        for (EntityPlayer player : battle.players) {
            UUID id = player.getUniqueID();
            if (site.siege.challengers.contains(id) && mayClaim(player, site) && !matches(site, claimFaction(id), id) && SiegeBattle.objective(site, player))
                return true;
        }
        for (String faction : site.siege.rivalFactions) {
            if (faction.equals(site.attackingFaction) || MilitaryRelations.factionRelation(faction, site.attackingFaction) > 0) continue;
            SiegeBattle.Force rival = battle.npc(site, faction, Collections.emptySet());
            if (rival.infantry > 0 && lead.objectiveStrength < rival.objectiveStrength * SiegeRules.superiority) return true;
        }
        return false;
    }

    private static boolean takeLead(World world, Occupation site, SiegeBattle battle, SiegeBattle.Force lead, long now) {
        String winner = "";
        int strongest = 0;
        for (String faction : site.siege.rivalFactions) {
            if (!SiegeRules.canAttack(faction) || !npcOpposes(faction, site)
                    || MilitaryRelations.factionRelation(site.attackingFaction, faction) > 0) continue;
            SiegeBattle.Force force = battle.npc(site, faction, Collections.emptySet());
            if (force.infantry < SiegeRules.infantry || force.formations.size() < SiegeRules.formations
                    || force.strength < SiegeRules.strength || force.objectiveStrength <= lead.objectiveStrength
                    || force.objectiveStrength < lead.objectiveStrength * SiegeRules.superiority
                    || force.objectiveStrength < strongest || force.objectiveStrength == strongest && faction.compareTo(winner) >= 0)
                continue;
            if (atNpcLimit(world, faction)) continue;
            strongest = force.objectiveStrength;
            winner = faction;
        }
        if (winner.isEmpty()) return false;
        site.attackingFaction = winner;
        site.captureTicks = 0;
        site.lastCapturePresence = now;
        site.captureParticipation.clear();
        site.siege.alignedFormations.clear();
        site.siege.phase = SiegeState.Phase.CONTESTED;
        site.siege.block = SiegeState.Block.RIVALS;
        changed(world, site);
        return true;
    }

    private static void guideInfantry(World world, Occupation site, SiegeBattle.Force force, long now) {
        int[] p = site.flagPos;
        Set<UUID> directed = new HashSet<>();
        force.ground.sort(Comparator.comparingDouble(unit -> SiegeBattle.horizontal(site, unit)));
        for (EntityMilitaryUnit unit : force.ground) {
            PlatoonOBJ squad = unit.getPlatoon();
            if (squad == null || squad.managedOwner() != null || !directed.add(squad.id())) continue;
            squad.siegeObjective(p[0] + .5, p[1] + 1, p[2] + .5, now + 2 * TICK);
            if (directed.size() >= SiegeRules.formations) break;
        }
    }

    private static void progress(World world, Occupation site, SiegeBattle.Force force, SiegeBattle battle, SiegeState.Block blocked) {
        site.siege.block = blocked;
        int target = duration(site);
        if (blocked == SiegeState.Block.NONE) {
            site.siege.phase = SiegeState.Phase.SECURING;
            site.captureTicks = Math.min(target, site.captureTicks + TICK);
            if (site.claimant == null) {
                for (EntityPlayer player : battle.players) {
                    UUID id = player.getUniqueID();
                    if (site.siege.declared.contains(id) && site.attackingFaction.equals(claimFaction(id))
                            && SiegeBattle.objective(site, player)) force.participants.add(id);
                }
            }
            for (UUID id : force.participants) {
                if (site.captureParticipation.containsKey(id) || site.captureParticipation.size() < 32)
                    site.captureParticipation.merge(id, TICK, (old, value) -> Math.min(target, old + value));
            }
        } else {
            site.siege.phase = blocked == SiegeState.Block.WITHDRAWING ? SiegeState.Phase.ASSAULT : SiegeState.Phase.CONTESTED;
            if (blocked != SiegeState.Block.UNLOADED) site.captureTicks = Math.max(0, site.captureTicks - TICK * SiegeRules.decay / 100);
        }
        site.control = site.occupied() ? (int)((long)MilitaryConfig.captureStrength * (target - Math.min(target, site.captureTicks)) / target) : 0;
        WorldSavedData_Flag.get(world).markDirty();
        if (blocked == SiegeState.Block.NONE && site.captureTicks >= target) complete(world, site, force.participants);
    }

    private static void complete(World world, Occupation site, Set<UUID> participants) {
        String former = site.faction(), attacker = site.attackingFaction;
        String priorController = site.occupied() ? former : "";
        UUID formerOwner = site.owner;
        UUID actor = site.claimant;
        EntityPlayer leader = actor == null ? null : world.func_152378_a(actor);
        boolean administrative = site.siege.administrative;
        boolean liberated = !priorController.isEmpty() && !attacker.equals(former) && attacker.equals(site.civilization());
        UUID creditedLeader = leader != null && SiegeBattle.campaignPlayer(leader) ? actor : null;
        Set<UUID> credited = new HashSet<>();
        Set<EntityPlayerMP> questParticipants = new HashSet<>();
        if (!administrative) {
            site.captureCommander = actor;
            if (leader != null) MilitaryReputation.capture(leader, site, true);
            for (UUID id : participants) {
                EntityPlayer player = world.func_152378_a(id);
                if (!id.equals(actor) && player != null && site.captureParticipation.getOrDefault(id, 0) >= duration(site) / 4) {
                    MilitaryReputation.capture(player, site, true);
                    if (player instanceof EntityPlayerMP) questParticipants.add((EntityPlayerMP)player);
                    if (SiegeBattle.campaignPlayer(player) && site.siege.operation.contacted(id, world.getTotalWorldTime())) credited.add(id);
                }
            }
        }
        site.captureRewardSpent = true;
        transfer(world, site, attacker, MilitaryRelations.INDEPENDENT.equals(attacker) ? actor : null);
        if (actor != null && !administrative) {
            String allegiance = MilitaryRelations.allegiance(actor);
            if (SettlementRevenue.npc(site.faction()) && site.faction().equals(MilitaryRelations.serviceFaction(actor))) {
                SettlementRevenue.recordDonation(site, actor, MilitaryRelations.dynamic(allegiance) ? allegiance : "", site.faction());
            } else {
                site.revenueConqueror = actor;
                site.revenueConquestFaction = site.faction();
            }
            SettlementRevenue.changed(site);
            MilitaryReputation.conquest(attacker, former, true);
            MilitaryQuests.control(world, site, actor, former);
            for (EntityPlayerMP participant : questParticipants) QuestOperations.control(participant, site, former);
            MilitaryEconomy.get().restitution.captured(world, site, priorController, formerOwner, actor);
        }
        if (!administrative && !priorController.isEmpty() && (creditedLeader != null || !credited.isEmpty()))
            CampaignProgress.victory(world, site, creditedLeader, credited, false, liberated);
        announce(world, site, "occupied");
    }

    static void transfer(World world, Occupation site, String faction, UUID owner) {
        faction = MilitaryRelations.sovereign(faction);
        if (site.occupied() && faction.equals(site.faction()) && Objects.equals(owner, site.owner)) return;
        String former = site.faction();
        UUID formerOwner = site.owner;
        long now = world.getTotalWorldTime();
        SettlementRevenue.beforeChange(site);
        site.captureRewardSpent = true;
        site.setFaction(faction);
        site.owner = owner;
        site.revenueConqueror = null;
        site.revenueConquestFaction = "";
        site.personalCharter = false;
        site.state = Occupation.State.FACTION_CONTROLLED;
        site.occupiedSince = now;
        site.tenure++;
        site.garrison = null;
        site.patrol = null;
        clear(site, now);
        site.siege.defenders.clear();
        site.siege.declared.clear();
        site.siege.waves = 0;
        site.siege.deployed = 0;
        site.siege.failures = 0;
        site.siege.operation.reset();
        Map<UUID, Contacts> local = CONTACTS.get(world);
        if (local != null) local.remove(site.id);
        FactionStandard.update(world, site);
        changed(world, site);
        SettlementRevenue.changed(site);
        MinecraftForge.EVENT_BUS.post(new SettlementOwnershipChanged(world, site, former, formerOwner));
    }

    /** Voluntary succession preserves station state and the tenure of settlement-native defenders. */
    static void transferHolding(World world, Occupation site, UUID recipient) {
        SettlementRevenue.beforeChange(site);
        UUID previous = site.owner;
        String previousFaction = site.faction();
        site.setFaction(MilitaryRelations.INDEPENDENT);
        site.owner = recipient;
        site.personalCharter = true;
        site.politicalTransferTenure = site.tenure;
        FactionStandard.update(world, site);
        changed(world, site);
        SettlementRevenue.changed(site);
        MinecraftForge.EVENT_BUS.post(new SettlementOwnershipChanged(world, site, previousFaction, previous));
    }

    /** An administrative succession keeps the valid defenders, tenure and reserves of the settlement. */
    static boolean retireFaction(Occupation site, String retired, String successor, UUID owner, long now) {
        boolean holding = retired.equals(site.faction());
        boolean leading = retired.equals(site.attackingFaction);
        boolean rival = site.siege.rivalFactions.remove(retired);
        boolean hierarchy = retired.equals(site.hierarchy);
        boolean preset = site.guardPreset.startsWith(retired + ".");
        if (holding) {
            site.setFaction(successor);
            site.owner = owner;
            site.revenueConqueror = null;
            site.revenueConquestFaction = "";
            site.personalCharter = owner != null;
            site.politicalTransferTenure = site.tenure;
        }
        if (hierarchy) site.hierarchy = "";
        if (preset) site.guardPreset = "";
        if (leading || holding && site.attacked) cancelPoliticalCapture(site, now);
        return holding || leading || rival || hierarchy || preset;
    }

    static void cancelPoliticalCapture(Occupation site, long now) {
        clear(site, now);
        site.siege.declared.clear();
    }

    static void factionRetired(World world, Occupation site, String retired, UUID formerOwner, boolean holding) {
        Map<UUID, Contacts> local = CONTACTS.get(world);
        if (local != null) local.remove(site.id);
        changed(world, site);
        if (holding) {
            FactionStandard.update(world, site);
            MinecraftForge.EVENT_BUS.post(new SettlementOwnershipChanged(world, site, retired, formerOwner));
        }
    }

    static void forgetFaction(World world, String faction, Set<UUID> members) {
        Map<UUID, Contacts> local = CONTACTS.get(world);
        if (local == null) return;
        for (Contacts contact : local.values()) {
            contact.npc.remove(faction);
            contact.playerHits.keySet().removeAll(members);
            contact.confirmations.keySet().removeAll(members);
        }
    }

    static String administrativeEligibility(World world, Occupation site, EntityPlayer player, String npcFaction) {
        String rule = siteRestriction(site);
        if (!rule.isEmpty()) return rule;
        if (site.attacked) return "capture_other_siege";
        if (player != null) {
            if (player.worldObj != world) return "capture_dimension";
            String restriction = restriction(player, site);
            return "capture_ready".equals(restriction) && site.occupied() && !hostile(player.getUniqueID(), site)
                    ? "capture_declaration" : restriction;
        }

        rule = SiegeRules.autonomousRestriction(npcFaction);
        if (!rule.isEmpty()) return rule;
        if (!site.occupied()) return "capture_npc_unoccupied";
        if (npcFaction.equals(site.faction())) return "capture_friendly";
        if (!npcOpposes(npcFaction, site)) return "capture_npc_war";
        if (world.difficultySetting == EnumDifficulty.PEACEFUL) return "capture_npc_peaceful";
        if (!anchorLoaded(world, site)) return "capture_missing_anchor";
        long now = world.getTotalWorldTime();
        if (site.tenure > 0 && now < site.occupiedSince + SiegeRules.consolidation) return "capture_npc_consolidating";
        if (atNpcLimit(world, npcFaction)) return "capture_npc_limit";

        Map<UUID, Contacts> local = CONTACTS.get(world);
        Contacts activity = local == null ? null : local.get(site.id);
        Muster attack = activity == null ? null : activity.npc.get(npcFaction);
        if (attack == null || attack.engaged.values().stream().noneMatch(tick -> now - tick <= SiegeBattle.CONTACT_TICKS))
            return "capture_npc_reach";
        Set<UUID> supporters = activity.allied(npcFaction);
        SiegeBattle.Force force = new SiegeBattle(world, site, now).npc(site, npcFaction, supporters);
        supporters.addAll(attack.engaged.keySet());
        supporters.retainAll(force.formations);
        if (supporters.size() < SiegeRules.formations || force.strength < SiegeRules.strength || force.ground.size() < SiegeRules.infantry)
            return "capture_npc_forces";
        return "capture_ready";
    }

    private static boolean atNpcLimit(World world, String faction) {
        return WorldSavedData_Flag.get(world).activeSieges().stream()
                .filter(other -> other.claimant == null && faction.equals(other.attackingFaction)).count() >= SiegeRules.concurrent;
    }

    static String adminStart(World world, Occupation site, EntityPlayer player, String npcFaction) {
        String eligibility = administrativeEligibility(world, site, player, npcFaction);
        if (!"capture_ready".equals(eligibility) && !"capture_declaration".equals(eligibility)) return eligibility;
        UUID owner = player == null ? null : player.getUniqueID();
        begin(world, site, owner == null ? npcFaction : claimFaction(owner), owner, true);
        return "capture_started";
    }

    static boolean adminCancel(World world, Occupation site) {
        if (!site.attacked) return false;
        withdraw(world, site, world.getTotalWorldTime());
        return true;
    }

    private static void begin(World world, Occupation site, String faction, UUID owner, boolean administrative) {
        long now = world.getTotalWorldTime();
        SettlementRevenue.beforeChange(site);
        site.siege.recover(site, now);
        site.siege.operation.expire(now);
        site.siege.operation.nextAssessment = 0;
        site.siege.administrative = administrative;
        site.claimant = owner;
        site.attackingFaction = faction;
        site.lastCapturePresence = now;
        site.captureTicks = 0;
        site.attacked = true;
        site.siege.phase = SiegeState.Phase.ASSAULT;
        site.siege.block = SiegeState.Block.OBJECTIVE;
        site.siege.dispatchAt = Math.max(site.siege.dispatchAt, now + SiegeRules.dispatch);
        changed(world, site);
        SettlementRevenue.changed(site);
        announce(world, site, "started");
    }

    private static void withdraw(World world, Occupation site, long now) {
        SettlementRevenue.beforeChange(site);
        clear(site, now);
        changed(world, site);
        SettlementRevenue.changed(site);
        announce(world, site, "withdrawn");
    }

    private static void clear(Occupation site, long now) {
        site.claimant = null;
        site.captureParticipation.clear();
        site.attackingFaction = "";
        site.lastCapturePresence = 0;
        site.captureTicks = 0;
        site.attacked = false;
        site.control = site.occupied() ? MilitaryConfig.captureStrength : 0;
        SiegeState siege = site.siege;
        siege.administrative = false;
        siege.phase = SiegeState.Phase.RECOVERING;
        siege.block = SiegeState.Block.NONE;
        siege.alignedFormations.clear();
        siege.rivalFactions.clear();
        siege.challengers.clear();
        siege.operation.interrupted();
        siege.standing = 0;
        siege.reinforcement = 0;
        siege.quietUntil = now + SiegeRules.occupation;
        siege.recoverFrom = siege.quietUntil;
        site.nextReinforcement = Math.max(site.nextReinforcement, now + Math.max(SiegeRules.occupation, SiegeRules.dispatch));
    }

    private static void changed(World world, Occupation site) {
        WorldSavedData_Flag.get(world).siegeChanged(site);
        if (anchorLoaded(world, site)) world.markBlockForUpdate(site.flagPos[0], site.flagPos[1], site.flagPos[2]);
    }

    static void trackDefender(EntityMilitaryUnit unit, Occupation site) {
        if (!site.capturable() || !SiegeBattle.assigned(site, unit) || !unit.belongsTo(site)) return;
        UUID id = unit.getUniqueID();
        SiegeState.Defender existing = site.siege.defenders.get(id);
        if (!unit.isEntityAlive() || !SiegeBattle.local(site, unit)) {
            if (site.siege.defenders.remove(id) == null) return;
        } else {
            int x = MathHelper.floor_double(unit.posX) >> 4, z = MathHelper.floor_double(unit.posZ) >> 4;
            if (existing != null && x == existing.x && z == existing.z) {
                existing.missingSince = -1;
                return;
            }
            site.siege.defenders.put(id, new SiegeState.Defender(x, z, unit.isSiegeWave()));
        }
        WorldSavedData_Flag.get(unit.worldObj).markDirty();
    }

    static boolean targetingClaimant(EntityMilitaryUnit unit, EntityPlayer player) {
        if (unit.worldObj.isRemote || unit.homeSite() == null) return false;
        Occupation site = WorldSavedData_Flag.get(unit.worldObj).byId(unit.homeSite());
        return site != null && site.attacked && CampaignResistance.supporting(site, player.getUniqueID(), unit.worldObj.getTotalWorldTime())
                && SiegeBattle.assigned(site, unit) && unit.belongsTo(site);
    }

    static boolean oppose(EntityMilitaryUnit first, EntityMilitaryUnit second) {
        if (first.worldObj.isRemote) return false;
        return attacks(first, second) || attacks(second, first);
    }

    private static boolean attacks(EntityMilitaryUnit attacker, EntityMilitaryUnit defender) {
        UUID owner = SiegeBattle.commander(attacker);
        if (owner == null || defender.homeSite() == null) return false;
        Occupation site = WorldSavedData_Flag.get(defender.worldObj).byId(defender.homeSite());
        return site != null && site.attacked && SiegeBattle.assigned(site, defender) && defender.belongsTo(site)
                && (owner.equals(site.claimant) || site.siege.challengers.contains(owner)
                || site.siege.declared.contains(owner) && matches(site, claimFaction(owner), owner)
                || CampaignResistance.supporting(site, owner, attacker.worldObj.getTotalWorldTime()));
    }

    private static boolean anchorLoaded(World world, Occupation site) {
        return MilitarySites.loadedChunk(world, site.flagPos[0] >> 4, site.flagPos[2] >> 4) != null;
    }

    private static boolean enabled() { return MilitaryConfig.occupation && MilitaryConfig.factionCapture; }

    static String claimFaction(UUID player) {
        String pledge = MilitaryRelations.serviceFaction(player);
        return pledge.isEmpty() ? MilitaryRelations.INDEPENDENT : pledge;
    }

    private static boolean npcOpposes(String faction, Occupation site) {
        return new TerritorialInfluence.Power(faction, null).opposes(TerritorialInfluence.power(site));
    }

    private static boolean hostile(UUID player, Occupation site) {
        return MilitaryRelations.hostileToPlayer(player, site.faction()) || MilitaryRelations.atWar(claimFaction(player), site.faction());
    }

    private static boolean mayClaim(EntityPlayer player, Occupation site) {
        return playerRestriction(player, site).isEmpty();
    }

    private static String playerRestriction(EntityPlayer player, Occupation site) {
        if (!SiegeBattle.eligible(player)) return "capture_player";
        UUID id = player.getUniqueID();
        String faction = claimFaction(id);
        if (!MilitaryRelations.available(faction)) return "capture_attacker";
        return SiegeBattle.defends(site, faction, id) ? "capture_friendly" : "";
    }

    private static String siteRestriction(Occupation site) {
        return enabled() ? site.captureRestriction() : "capture_disabled";
    }

    private static boolean matches(Occupation site, String faction, UUID player) {
        return faction.equals(site.attackingFaction) && (!MilitaryRelations.INDEPENDENT.equals(faction) || player.equals(site.claimant));
    }

    private static String restriction(EntityPlayer player, Occupation site) {
        String reason = siteRestriction(site);
        if (!reason.isEmpty()) return reason;
        reason = playerRestriction(player, site);
        if (!reason.isEmpty()) return reason;
        if (!SiegeBattle.objective(site, player)) return "capture_distance";
        if (!anchorLoaded(player.worldObj, site)) return "capture_missing_anchor";
        if (player.getUniqueID().equals(site.claimant)) return "capture_in_progress";
        return "capture_ready";
    }

    private static void declare(EntityPlayer player, Occupation site) {
        if (site.attacked && !site.siege.administrative && SiegeBattle.campaignPlayer(player)
                && matches(site, claimFaction(player.getUniqueID()), player.getUniqueID())
                && site.siege.operation.contact(player.getUniqueID(), player.worldObj.getTotalWorldTime(), false))
            WorldSavedData_Flag.get(player.worldObj).markDirty();
        if (site.occupied() && site.siege.declared.add(player.getUniqueID())) {
            if (!site.siege.administrative) {
                MilitaryReputation.capture(player, site, false);
                MilitaryReputation.conquest(claimFaction(player.getUniqueID()), site.faction(), false);
            }
            WorldSavedData_Flag.get(player.worldObj).markDirty();
        }
    }

    private static String request(EntityPlayer player, Occupation site) {
        UUID owner = player.getUniqueID();
        String faction = claimFaction(owner);
        declare(player, site);
        if (!site.attacked) begin(player.worldObj, site, faction, owner, false);
        else if (!matches(site, faction, owner)) {
            site.siege.challengers.add(owner);
            WorldSavedData_Flag.get(player.worldObj).markDirty();
            return "capture_challenged";
        }
        return "capture_started";
    }

    static String resolve(EntityPlayer player, String id, boolean claim) {
        UUID target = MilitaryEconomy.parseUuid(id);
        Occupation site = target == null ? null : WorldSavedData_Flag.get(player.worldObj).byId(target);
        if (site == null || !SiegeBattle.local(site, player)) return "capture_distance";
        if (claim) {
            String reason = restriction(player, site);
            return "capture_ready".equals(reason) ? request(player, site) : reason;
        }
        if (player.getUniqueID().equals(site.claimant)) {
            withdraw(player.worldObj, site, player.worldObj.getTotalWorldTime());
            return "capture_cancelled";
        }
        return "capture_denied";
    }

    static void refreshRecovery(World world, Occupation site) {
        if (!site.capturable() || site.attacked) return;
        long now = world.getTotalWorldTime();
        boolean dirty = site.siege.recover(site, now);
        if (site.siege.phase == SiegeState.Phase.RECOVERING && now >= site.siege.quietUntil
                && (!SiegeRules.reserves || site.siege.waves >= site.siege.capacity(site))) {
            site.siege.phase = SiegeState.Phase.SECURE;
            site.siege.failures = 0;
            dirty = true;
        }
        if (dirty) WorldSavedData_Flag.get(world).markDirty();
    }

    private static int duration(Occupation site) {
        if (!site.occupied()) return SiegeRules.abandonedHold;
        return SiegeRules.hold * (site.attacked && site.claimant == null ? SiegeRules.durationMultiplier : 1);
    }

    private static int progress(Occupation site) {
        return Math.min(100, site.captureTicks * 100 / Math.max(1, duration(site)));
    }

    private static String blockKey(Occupation site) {
        return "gvc.military.siege.block." + site.siege.block.name().toLowerCase(java.util.Locale.ROOT);
    }

    static void describe(EntityPlayer player, Occupation site, NBTTagCompound tag) {
        String reason = restriction(player, site);
        refreshRecovery(player.worldObj, site);
        tag.setString("CaptureReason", reason);
        String intended = claimFaction(player.getUniqueID());
        tag.setString("ClaimFaction", MilitaryRelations.INDEPENDENT.equals(intended) ? ""
                : MilitaryRelations.displayName(intended));
        tag.setBoolean("Local", SiegeBattle.objective(site, player) && anchorLoaded(player.worldObj, site));
        tag.setBoolean("Claim", "capture_ready".equals(reason));
        tag.setBoolean("Neutralize", SiegeBattle.local(site, player) && player.getUniqueID().equals(site.claimant));
        tag.setString("State", site.attacked ? Occupation.State.CONTESTED.name() : site.state.name());
        tag.setInteger("GarrisonLimit", site.personnelLimit(false));
        tag.setBoolean("Garrison", site.garrison != null);
        writeStatus(site, tag);
        tag.setInteger("ReserveWaves", site.siege.available(site));
        tag.setInteger("ReserveCapacity", site.siege.capacity(site));
        tag.setInteger("DeployedWaves", site.siege.deployed);
        tag.setInteger("RecoveryTicks", site.attacked || !SiegeRules.reserves || site.siege.waves >= site.siege.capacity(site) ? 0
                : (int)Math.max(0, site.siege.recoverFrom + SiegeRules.reserve(site).recovery - player.worldObj.getTotalWorldTime()));
        NBTTagList services = new NBTTagList();
        for (String role : site.serviceRoles()) services.appendTag(new NBTTagString(role));
        tag.setTag("ServiceRoles", services);
        if (tag.getBoolean("Claim") || tag.getBoolean("Neutralize")) {
            tag.setTag("CaptureStart", site.siege.declared.contains(player.getUniqueID()) ? new NBTTagList()
                    : MilitaryReputation.capturePreview(player, site, false));
            tag.setTag("CaptureFinish", MilitaryReputation.capturePreview(player, site, true));
        }
    }

    private static void writeStatus(Occupation site, NBTTagCompound tag) {
        tag.setString("SiegePhase", "gvc.military.siege.phase." + site.siege.phase.name().toLowerCase(java.util.Locale.ROOT));
        tag.setString("SiegeBlock", blockKey(site));
        tag.setInteger("Progress", progress(site));
        tag.setInteger("Standing", site.siege.standing);
        tag.setInteger("Reinforcement", site.siege.reinforcement);
        tag.setBoolean("Reserves", site.siege.available(site) > 0 && site.siege.failures < SiegeRules.retries);
        tag.setString("Attacker", TerritoryAtlas.powerName(site.attackingFaction,
                MilitaryRelations.INDEPENDENT.equals(site.attackingFaction) ? site.claimant : null));
        tag.setBoolean("Attacked", site.attacked);
    }

    static NBTTagCompound hud(EntityPlayer player) {
        WorldSavedData_Flag data = WorldSavedData_Flag.get(player.worldObj);
        Occupation site = data.settlementsAt(player.posX, player.posY, player.posZ).stream()
                .filter(post -> post.attacked).findFirst().orElse(null);
        if (site == null) {
            for (Occupation post : data.near(MathHelper.floor_double(player.posX), MathHelper.floor_double(player.posZ), 48)) {
                if (!post.attacked || !SiegeBattle.local(post, player)) continue;
                if (site == null || SiegeBattle.horizontal(post, player) < SiegeBattle.horizontal(site, player)) site = post;
            }
        }
        NBTTagCompound status = new NBTTagCompound();
        if (site != null) {
            status.setString("Type", site.type);
            status.setString("Controller", TerritoryAtlas.powerName(site.faction(), site.owner));
            writeStatus(site, status);
        }
        return status;
    }

    static void announce(World world, Occupation site, String event) {
        for (Object entry : world.playerEntities) {
            EntityPlayer player = (EntityPlayer)entry;
            if (SiegeBattle.local(site, player))
                player.addChatComponentMessage(new ChatComponentTranslation("gvc.military.siege." + event, SiteNames.chat(site.type),
                        TerritoryAtlas.powerName(site.faction(), site.owner)));
        }
    }

    static NBTTagCompound nearby(EntityPlayer player) {
        NBTTagCompound result = new NBTTagCompound();
        Occupation post = nearbyPost(player);
        if (post != null) {
            result.setString("Id", post.id.toString());
            result.setString("Type", post.type);
            result.setString("SiteName", SiteNames.fallback(post.type));
            result.setString("Faction", TerritoryAtlas.powerName(post.faction(), post.owner));
            result.setString("Civilization", MilitaryRelations.displayName(post.civilization()));
            describe(player, post, result);
        }
        return result;
    }

    static Occupation nearbyPost(EntityPlayer player) {
        return WorldSavedData_Flag.get(player.worldObj).atSettlement(player.posX, player.posY, player.posZ);
    }

    private static Contacts contacts(World world, Occupation site) {
        return CONTACTS.computeIfAbsent(world, ignored -> new HashMap<>()).computeIfAbsent(site.id, ignored -> new Contacts());
    }

    private static final class Strike {
        long last = -1;
        int hits;
    }

    private static final class Muster {
        long since = -1;
        final Map<UUID, Long> engaged = new HashMap<>();
    }

    private static final class Contacts {
        final Map<UUID, Strike> playerHits = new HashMap<>();
        final Map<UUID, Long> confirmations = new HashMap<>();
        final Map<String, Muster> npc = new HashMap<>();

        Set<UUID> allied(String faction) {
            Set<UUID> result = new HashSet<>();
            if (SiegeRules.allied) npc.forEach((side, muster) -> {
                if (!side.equals(faction) && MilitaryRelations.factionRelation(side, faction) > 0) result.addAll(muster.engaged.keySet());
            });
            return result;
        }

        void prune(long now) {
            playerHits.values().removeIf(strike -> now - strike.last > 200);
            confirmations.values().removeIf(first -> now - first > 100);
            npc.values().removeIf(muster -> {
                muster.engaged.values().removeIf(contact -> now - contact > SiegeBattle.CONTACT_TICKS);
                return muster.engaged.isEmpty();
            });
        }

        boolean empty() {
            return playerHits.isEmpty() && confirmations.isEmpty() && npc.isEmpty();
        }
    }
}
