package hmggvcmob.military;

import handmadeguns.entity.PlacedGunEntity;
import handmadeguns.entity.bullets.HMGEntityBulletBase;
import handmadevehicle.entity.EntityVehicle;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.DamageSource;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

final class MilitaryReputation {
    private static final int MAX_PARTICIPANTS = 8;
    private static final Map<Entity, Combat> COMBAT = new WeakHashMap<>();
    private static final Map<UUID, Map<String, Deque<Long>>> MASS_AGGRESSION = new HashMap<>();
    private static final Set<UUID> PENDING = new LinkedHashSet<>();
    private static final Map<String, Double> VALUES = new HashMap<>();

    private MilitaryReputation() {}

    static void configure() {
        VALUES.clear();
        for (String entry : MilitaryConfig.classificationValues) {
            int separator = entry.indexOf('=');
            if (separator <= 0) continue;
            try {
                double value = Double.parseDouble(entry.substring(separator + 1).trim());
                if (value >= 0 && value <= 10) VALUES.put(entry.substring(0, separator).trim(), value);
            } catch (NumberFormatException ignored) {
                // An invalid override leaves the classification at its base value.
            }
        }
    }

    static void hurt(EntityLivingBase victim, DamageSource damage) {
        Entity attacker = attackSource(damage);
        if (victim.getEntityData().getBoolean(CampaignProgress.ADMIN_ENTITY)) return;
        recordAttackOnPlayer(victim, attacker);
        if (!MilitaryRelations.isFaction(MilitaryRelations.faction(victim))) return;
        UUID player = responsible(damage);
        if (attacker == null && player == null) return;
        Combat combat = COMBAT.computeIfAbsent(victim, ignored -> new Combat());
        long now = victim.worldObj.getTotalWorldTime();
        if (attacker instanceof EntityLivingBase && attacker != victim && MilitaryConfig.retaliationTicks > 0
                && !(MilitaryRelations.owner(victim) != null && MilitaryRelations.owner(victim).equals(
                        attacker instanceof EntityPlayer ? attacker.getUniqueID() : MilitaryRelations.owner(attacker)))) {
            combat.attacker = attacker.getUniqueID();
            combat.retaliateUntil = now + MilitaryConfig.retaliationTicks;
        }
        if (player != null) {
            remember(combat.participants, player, now);
            if (campaignAttacker(attacker)
                    && wartime(player, MilitaryRelations.serviceFaction(player), MilitaryRelations.faction(victim))) {
                remember(combat.campaign, player, now);
            }
            assault(player, victim, attacker, combat, now);
        }
    }

    private static boolean campaignAttacker(Entity attacker) {
        return attacker == null || !attacker.getEntityData().getBoolean(CampaignProgress.ADMIN_ENTITY)
                && (!(attacker instanceof EntityPlayer) || CampaignProgress.eligible((EntityPlayer)attacker));
    }

    private static void recordAttackOnPlayer(EntityLivingBase victim, Entity attacker) {
        UUID player = victim instanceof EntityPlayer ? victim.getUniqueID()
                : victim instanceof EntityMilitaryUnit ? SiegeBattle.commander((EntityMilitaryUnit)victim) : null;
        if (player == null || attacker == null || attacker == victim) return;
        if (MilitaryVehicles.vehicleOf(attacker) == attacker) attacker = MilitaryVehicles.combatOperator(attacker);
        else if (attacker instanceof EntityVehicle) {
            Entity[] seats = ((EntityVehicle)attacker).getBaseLogic().getRiddenEntityList();
            attacker = seats.length == 0 ? null : seats[0];
        } else if (attacker instanceof PlacedGunEntity) attacker = attacker.riddenByEntity;
        if (!(attacker instanceof EntityLivingBase) || attacker instanceof EntityPlayer
                || !MilitaryRelations.available(MilitaryRelations.faction(attacker))
                || attacker instanceof EntityMilitaryUnit && SiegeBattle.commander((EntityMilitaryUnit)attacker) != null) return;
        Combat combat = COMBAT.computeIfAbsent(attacker, ignored -> new Combat());
        long now = victim.worldObj.getTotalWorldTime();
        long cutoff = now - MilitaryConfig.selfDefenseTicks;
        if (combat.defenders.getOrDefault(player, Long.MIN_VALUE) >= cutoff
                || combat.participants.getOrDefault(player, Long.MIN_VALUE) < cutoff) {
            remember(combat.defenders, player, now);
        }
    }

    private static void remember(Map<UUID, Long> entries, UUID player, long now) {
        entries.remove(player);
        entries.put(player, now);
        if (entries.size() > MAX_PARTICIPANTS) {
            Iterator<UUID> oldest = entries.keySet().iterator();
            oldest.next();
            oldest.remove();
        }
    }

    private static void assault(UUID player, EntityLivingBase victim, Entity attacker, Combat combat, long now) {
        if (MilitaryConfig.assaultLoss == 0) return;
        Assault earlier = combat.assaults.get(player);
        if (earlier != null && now - earlier.time < (earlier.charges.isEmpty() ? 20 : MilitaryConfig.assistTicks)) {
            if (!earlier.charges.isEmpty()) earlier.time = now;
            return;
        }
        String faction = MilitaryRelations.faction(victim);
        String organization = MilitaryRelations.serviceFaction(player);
        if (MilitaryRelations.INDEPENDENT.equals(faction) || wartime(player, organization, faction)
                || defending(combat, player, now) || player.equals(MilitaryRelations.owner(victim))) return;
        Assault incident = new Assault(now);
        combat.assaults.remove(player);
        combat.assaults.put(player, incident);
        if (combat.assaults.size() > MAX_PARTICIPANTS) {
            Iterator<UUID> oldest = combat.assaults.keySet().iterator();
            oldest.next();
            oldest.remove();
        }
        Map<String, Float> recognition = TerritorialRecognition.forIncident(victim, attacker);
        if (recognition.isEmpty()) return;
        MilitaryEconomy.Account account = MilitaryEconomy.get().account(player);
        reactions(faction, MilitaryConfig.assaultLoss, 0, recognition, Reason.ASSAULT, Reason.HOSTILE_COMBAT, true, false)
                .forEach((affected, reaction) -> {
                    int previous = MilitaryRelations.personalReputation(player, affected);
                    adjust(account, affected, reaction.delta, reaction.reason, affected.equals(faction));
                    incident.charges.put(affected, previous - MilitaryRelations.personalReputation(player, affected));
                });
    }

    private static boolean wartime(UUID actor, String organization, String faction) {
        return MilitaryRelations.hostileToPlayer(actor, faction) || MilitaryRelations.atWar(organization, faction);
    }

    private static boolean defending(Combat combat, UUID actor, long now) {
        return combat.defenders.getOrDefault(actor, Long.MIN_VALUE) >= now - MilitaryConfig.selfDefenseTicks;
    }

    static boolean retaliating(Entity victim, Entity attacker) {
        if (victim.worldObj.isRemote) return false;
        Combat combat = COMBAT.get(victim);
        return combat != null && attacker.getUniqueID().equals(combat.attacker)
                && victim.worldObj.getTotalWorldTime() < combat.retaliateUntil;
    }

    static void death(EntityLivingBase victim, DamageSource damage) {
        if (victim.getEntityData().getBoolean(CampaignProgress.ADMIN_ENTITY)) return;
        String defeated = MilitaryRelations.faction(victim);
        if (!MilitaryRelations.available(defeated) || MilitaryRelations.INDEPENDENT.equals(defeated)) return;
        Combat combat = COMBAT.computeIfAbsent(victim, ignored -> new Combat());
        if (combat.credited) return;
        combat.credited = true;
        UUID killer = responsible(damage);
        boolean direct = killer != null;
        long cutoff = victim.worldObj.getTotalWorldTime() - MilitaryConfig.assistTicks;
        if (killer == null && MilitaryConfig.attributeIndirect && attackSource(damage) == null) {
            for (Map.Entry<UUID, Long> participant : combat.participants.entrySet()) {
                if (participant.getValue() >= cutoff) killer = participant.getKey();
            }
        }
        if (killer == null) return;
        if (!(victim instanceof EntityCivilian) && !(victim instanceof EntityMilitaryTrader)) {
            for (Map.Entry<UUID, Long> participant : combat.campaign.entrySet()) {
                if (participant.getValue() >= cutoff) {
                    CampaignProgress.defeat(FactionOffice.online(participant.getKey()), victim, false);
                }
            }
            EntityPlayerMP victor = FactionOffice.online(killer);
            if (direct && campaignAttacker(attackSource(damage)) && wartime(killer, MilitaryRelations.serviceFaction(killer), defeated)) {
                CampaignProgress.defeat(victor, victim, false);
            }
        }
        if (!(victim instanceof EntityCivilian)) MilitaryQuests.combat(killer, victim, defeated);
        Map<String, Float> recognition = TerritorialRecognition.forIncident(victim, attackSource(damage));
        if (recognition.isEmpty()) return;
        casualty(killer, victim, defeated, combat, direct, 1, recognition);
        if (MilitaryConfig.shareReputation) {
            for (Map.Entry<UUID, Long> participant : combat.participants.entrySet()) {
                if (!killer.equals(participant.getKey()) && participant.getValue() >= cutoff) {
                    casualty(participant.getKey(), victim, defeated, combat, false, .5, recognition);
                }
            }
        }
    }

    static UUID responsible(DamageSource damage) {
        Entity source = attackSource(damage);
        boolean nativeWeapon = MilitaryVehicles.isNativeProjectile(damage.getSourceOfDamage());
        boolean mounted = nativeWeapon;
        if (source != null && MilitaryVehicles.vehicleOf(source) == source) {
            if (!MilitaryConfig.attributeVehicle) return null;
            source = MilitaryVehicles.combatOperator(source);
            mounted = true;
        } else if (source instanceof EntityVehicle) {
            if (!MilitaryConfig.attributeVehicle) return null;
            Entity[] seats = ((EntityVehicle) source).getBaseLogic().getRiddenEntityList();
            source = seats.length == 0 ? null : seats[0];
            mounted = true;
        } else if (source instanceof PlacedGunEntity) {
            if (!MilitaryConfig.attributeVehicle) return null;
            source = source.riddenByEntity;
            mounted = true;
        }
        if (source instanceof EntityPlayer) {
            mounted |= (source == damage.getSourceOfDamage() || !damage.isProjectile()) && isMounted(source);
            return (mounted ? MilitaryConfig.attributeVehicle : MilitaryConfig.attributePlayer) ? source.getUniqueID() : null;
        }
        if (!(source instanceof EntityMilitaryUnit)) return null;
        EntityMilitaryUnit unit = (EntityMilitaryUnit) source;
        if ((mounted || isMounted(unit)) && !MilitaryConfig.attributeVehicle) return null;
        boolean squad = unit.getPlatoon() != null && (unit.getPlatoon().managedOwner() != null || unit.getPlatoon().size() > 1);
        return (squad ? MilitaryConfig.attributeSquad : MilitaryConfig.attributeHired) ? SiegeBattle.commander(unit) : null;
    }

    static Entity attackSource(DamageSource damage) {
        Entity source = damage.getEntity();
        if (source instanceof HMGEntityBulletBase) return ((HMGEntityBulletBase)source).getThrower();
        Entity immediate = damage.getSourceOfDamage();
        return source == null && immediate instanceof HMGEntityBulletBase
                ? ((HMGEntityBulletBase)immediate).getThrower() : source;
    }

    private static boolean isMounted(Entity source) {
        return source.ridingEntity instanceof PlacedGunEntity || source.ridingEntity instanceof EntityVehicle
                || source.ridingEntity instanceof handmadevehicle.entity.EntityDummy_rider
                || MilitaryVehicles.vehicleOf(source.ridingEntity) != null;
    }

    private static void casualty(UUID player, EntityLivingBase victim, String faction, Combat combat,
                                 boolean deliberate, double participation, Map<String, Float> recognition) {
        MilitaryEconomy economy = MilitaryEconomy.get();
        MilitaryEconomy.Account account = economy.account(player);
        String organization = MilitaryRelations.serviceFaction(player);
        boolean protectedNpc = victim instanceof EntityCivilian || victim instanceof EntityMilitaryTrader;
        long now = victim.worldObj.getTotalWorldTime();
        Assault prior = combat.assaults.get(player);
        boolean charged = prior != null && !prior.charges.isEmpty() && now - prior.time <= MilitaryConfig.assistTicks;
        boolean atWar = !charged && wartime(player, organization, faction);
        boolean selfDefense = !protectedNpc && defending(combat, player, now);
        boolean massacre = deliberate && !atWar && !selfDefense
                && !(victim instanceof EntityMilitaryUnit && ((EntityMilitaryUnit)victim).wasPlayerControlled())
                && massacre(player, faction);
        boolean atrocity = deliberate && protectedNpc || massacre;
        if (selfDefense && !atWar) return;
        UnitPresets.Preset preset = victim instanceof EntityMilitaryUnit ? ((EntityMilitaryUnit) victim).preset() : null;
        double importance = preset == null ? victim instanceof EntityMilitaryTrader ? 1.5 : 1
                : (1 + (preset.tier - 1) * .25 + preset.rank * .35) * VALUES.getOrDefault(preset.classification, 1.0);
        int baseLoss = MilitaryConfig.reputationLoss;
        if (faction.equals(organization)) baseLoss += MilitaryConfig.ownFactionPenalty;
        boolean rewardEligible = !protectedNpc && atWar && !player.equals(MilitaryRelations.owner(victim)) && rewardable(victim);
        Map<String, Reaction> reactions = reactions(faction, baseLoss * importance * participation,
                rewardEligible ? MilitaryConfig.reputationPerKill * importance * participation : 0, recognition,
                massacre ? Reason.MASSACRE : protectedNpc ? Reason.CIVILIAN : Reason.COMBAT,
                Reason.HOSTILE_COMBAT, !atWar || atrocity, atrocity);
        boolean rewarded = false;
        for (Map.Entry<String, Reaction> entry : reactions.entrySet()) {
            String affected = entry.getKey();
            Reaction reaction = entry.getValue();
            if (reaction.delta > 0) {
                if (MilitaryRelations.personalReputation(player, affected) == MilitaryRelations.MAX_REPUTATION) continue;
                if (!rewarded && !reward(economy, account)) continue;
                rewarded = true;
            }
            if (massacre && affected.equals(faction)) continue;
            int delta = reaction.delta;
            if (charged && delta < 0) delta = Math.min(0, delta + prior.charges.getOrDefault(affected, 0));
            adjust(account, affected, delta, reaction.reason, affected.equals(faction));
        }
        if (deliberate) {
            int penalty = protectedNpc ? MilitaryConfig.protectedDiplomacyLoss
                    : atWar ? MilitaryConfig.wartimeDiplomacyLoss : MilitaryConfig.militaryDiplomacyLoss;
            organizationReaction(organization, faction, penalty, recognition, !atWar || atrocity, atrocity);
        }
        if (massacre) {
            int hostile = MilitaryRelations.definition(faction).hostileBelow;
            adjust(account, faction, hostile - MilitaryRelations.personalReputation(player, faction), Reason.MASSACRE, true);
            refreshStanding(account);
        }
    }

    private static boolean massacre(UUID player, String faction) {
        if (MilitaryConfig.massacreKills == 0) return false;
        long now = MilitaryEconomy.now();
        Map<String, Deque<Long>> victims = MASS_AGGRESSION.computeIfAbsent(player, ignored -> new HashMap<>());
        Deque<Long> incidents = victims.computeIfAbsent(faction, ignored -> new ArrayDeque<>());
        incidents.removeIf(time -> time <= now - MilitaryConfig.massacreTicks || time > now);
        incidents.addLast(now);
        if (incidents.size() <= MilitaryConfig.massacreKills) return false;
        victims.remove(faction);
        if (victims.isEmpty()) MASS_AGGRESSION.remove(player);
        return true;
    }

    static void forgetFaction(String faction) {
        MASS_AGGRESSION.values().removeIf(victims -> {
            victims.remove(faction);
            return victims.isEmpty();
        });
    }

    private static boolean rewardable(EntityLivingBase victim) {
        if (victim instanceof EntityMilitaryUnit) {
            EntityMilitaryUnit unit = (EntityMilitaryUnit)victim;
            return (MilitaryConfig.rewardOwned || !unit.wasPlayerControlled())
                    && (MilitaryConfig.rewardReinforcements || !unit.isReinforcement())
                    && (unit.isDeployed() || MilitaryConfig.rewardOwned && unit.wasPlayerControlled());
        }
        return victim instanceof EntityLiving && hmggvcmob.ai.InfantryEncounter.danger((EntityLiving)victim) >= 0;
    }

    private static Map<String, Reaction> reactions(String defeated, double loss, double gain,
                                                    Map<String, Float> recognition, Reason directReason,
                                                    Reason gainReason, boolean aggression, boolean atrocity) {
        Map<String, Reaction> changes = new LinkedHashMap<>();
        if (!MilitaryRelations.isFaction(defeated)) return changes;
        int direct = points(loss * MilitaryRelations.definition(defeated).lossMultiplier);
        if (direct > 0 && !MilitaryRelations.permanentlyHostile(defeated)) changes.put(defeated, new Reaction(-direct, directReason));
        for (Map.Entry<String, Float> entry : recognition.entrySet()) {
            String faction = entry.getKey();
            MilitaryRelations.Faction definition = MilitaryRelations.definition(faction);
            if (faction.equals(defeated)) continue;
            double ally = aggression && MilitaryRelations.allied(faction, defeated) ? MilitaryConfig.alliedLoss : 0;
            double condemnation = atrocity && definition.civilianPolicy == MilitaryRelations.CivilianPolicy.DISALLOWED
                    ? MilitaryConfig.atrocityLoss : 0;
            int penalty = points(loss * Math.max(ally, condemnation) * definition.lossMultiplier * Math.min(1F, entry.getValue()));
            if (penalty > 0) {
                changes.put(faction, new Reaction(-penalty, condemnation > ally ? Reason.ATROCITY : Reason.ALLY));
            } else if (MilitaryRelations.atWar(faction, defeated)) {
                double recognitionWeight = gainReason == Reason.CAPTURE_GAIN ? Math.min(1F, entry.getValue()) : entry.getValue();
                int reward = points(gain * MilitaryConfig.hostileGain * definition.gainMultiplier * recognitionWeight);
                if (reward > 0) changes.put(faction, new Reaction(reward, gainReason));
            }
        }
        return changes;
    }

    private static void organizationReaction(String organization, String defeated, int direct,
                                             Map<String, Float> recognition, boolean aggression, boolean atrocity) {
        if (!MilitaryRelations.dynamic(organization)) return;
        FactionOffice.change(organization, defeated, -direct);
        if (!aggression) return;
        for (String observer : recognition.keySet()) {
            if (observer.equals(defeated) || observer.equals(organization)) continue;
            if (MilitaryRelations.allied(observer, defeated)
                    || atrocity && MilitaryRelations.definition(observer).civilianPolicy == MilitaryRelations.CivilianPolicy.DISALLOWED) {
                FactionOffice.change(organization, observer, -MilitaryConfig.observerDiplomacyLoss);
            }
        }
    }

    static NBTTagList capturePreview(EntityPlayer player, Occupation site, boolean completion) {
        NBTTagList rows = new NBTTagList();
        captureReactions(player, site, completion).forEach((faction, reaction) -> {
            int score = MilitaryRelations.personalReputation(player.getUniqueID(), faction);
            int change = MilitaryRelations.clamp(score + reaction.delta) - score;
            if (change != 0) rows.appendTag(notice(faction, change, reaction.reason));
        });
        return rows;
    }

    static void capture(EntityPlayer player, Occupation site, boolean completion) {
        MilitaryEconomy.Account account = MilitaryEconomy.get().account(player.getUniqueID());
        captureReactions(player, site, completion).forEach((faction, reaction) -> {
            int previous = MilitaryRelations.personalReputation(account.owner, faction);
            adjust(account, faction, reaction.delta, reaction.reason);
            int delta = MilitaryRelations.personalReputation(account.owner, faction) - previous;
            if (delta != 0 && MilitaryConfig.reputationNotices) {
                player.addChatComponentMessage(new ChatComponentTranslation("gvc.reputation.capture_notice",
                        MilitaryRelations.displayName(faction), (delta > 0 ? "+" : "") + delta,
                        new ChatComponentTranslation(reaction.reason.key), SiteNames.chat(site.type)));
            }
        });
    }

    static void conquest(String attacker, String defeated, boolean completion) {
        FactionOffice.change(attacker, defeated,
                -(completion ? MilitaryConfig.conquestFinishDiplomacyLoss : MilitaryConfig.conquestStartDiplomacyLoss));
    }

    static void restitution(UUID player, String homeland, int delta) {
        if (!MilitaryRelations.available(homeland)) return;
        MilitaryEconomy.Account account = MilitaryEconomy.get().account(player);
        adjust(account, homeland, delta, Reason.RESTITUTION);
        refreshStanding(account);
    }

    private static Map<String, Reaction> captureReactions(EntityPlayer player, Occupation site, boolean completion) {
        String defeated = site.faction();
        if (!site.occupied() || !MilitaryRelations.isFaction(defeated)) return java.util.Collections.emptyMap();
        int value = SiteSignificance.of(site).captureReward;
        UUID actor = player.getUniqueID();
        String organization = MilitaryRelations.serviceFaction(actor);
        boolean atWar = wartime(actor, organization, defeated);
        boolean gain = completion && site.captureRewardAvailable() && atWar;
        Map<String, Float> recognition = TerritorialRecognition.forCapture(player.worldObj, site, player);
        if (gain && MilitaryRelations.atWar(organization, defeated)) recognition.putIfAbsent(organization, 1F);
        return reactions(defeated, value * (completion ? MilitaryConfig.captureFinishLoss : MilitaryConfig.captureStartLoss),
                gain ? value : 0, recognition,
                completion ? Reason.CAPTURE_TAKEN : Reason.CAPTURE_START, Reason.CAPTURE_GAIN, !atWar, false);
    }

    private enum Reason {
        OTHER, ASSAULT, COMBAT, HOSTILE_COMBAT, CIVILIAN, MASSACRE, ATROCITY, ALLY, CAPTURE_START, CAPTURE_TAKEN, CAPTURE_GAIN, RESTITUTION;
        final String key = "gvc.reputation.reason." + name().toLowerCase(java.util.Locale.ROOT);
    }

    private static final class Reaction {
        final int delta;
        final Reason reason;

        Reaction(int delta, Reason reason) {
            this.delta = delta;
            this.reason = reason;
        }
    }

    private static boolean reward(MilitaryEconomy economy, MilitaryEconomy.Account account) {
        if (MilitaryConfig.reputationPerKill == 0) return false;
        long now = MilitaryEconomy.now();
        if (now - account.reputationWindow >= MilitaryConfig.reputationWindow || now < account.reputationWindow) {
            account.reputationWindow = now;
            account.creditedKills = 0;
        }
        if (MilitaryConfig.reputationKillLimit > 0 && account.creditedKills >= MilitaryConfig.reputationKillLimit) return false;
        account.creditedKills++;
        economy.markDirty();
        return true;
    }

    private static int points(double value) {
        return value <= 0 ? 0 : Math.max(1, (int) Math.round(value));
    }

    static void adjust(MilitaryEconomy.Account account, String faction, int delta) {
        adjust(account, faction, delta, Reason.OTHER);
    }

    private static void adjust(MilitaryEconomy.Account account, String faction, int delta, Reason reason) {
        adjust(account, faction, delta, reason, false);
    }

    private static void adjust(MilitaryEconomy.Account account, String faction, int delta, Reason reason, boolean directCasualty) {
        if (delta == 0 || MilitaryRelations.permanentlyHostile(faction)
                || delta < 0 && !directCasualty && MilitaryRelations.member(account, faction)) return;
        int old = MilitaryRelations.personalReputation(account.owner, faction);
        int score = MilitaryRelations.clamp(old + delta);
        if (score == old) return;
        MilitaryRelations.setReputation(account.owner, faction, score);
        if (score > old) CampaignProgress.reputation(account, faction, score);
        if (MilitaryConfig.reputationNotices) {
            account.notices.merge(faction, score - old, Integer::sum);
            account.noticeDetails.computeIfAbsent(faction, ignored -> new LinkedHashMap<>()).merge(reason.key, score - old, Integer::sum);
            PENDING.add(account.owner);
        }
    }

    static void sendNotices(long now) {
        if (now % 200 == 0) {
            MASS_AGGRESSION.values().removeIf(victims -> {
                victims.values().removeIf(incidents -> incidents.getLast() <= now - MilitaryConfig.massacreTicks);
                return victims.isEmpty();
            });
        }
        if (PENDING.isEmpty()) return;
        Iterator<UUID> pending = PENDING.iterator();
        while (pending.hasNext()) {
            UUID id = pending.next();
            MilitaryEconomy.Account account = MilitaryEconomy.get().findAccount(id);
            if (account == null) {
                pending.remove();
                continue;
            }
            if (now < account.nextNotice) continue;
            for (Object entry : MinecraftServer.getServer().getConfigurationManager().playerEntityList) {
                EntityPlayerMP player = (EntityPlayerMP) entry;
                if (!id.equals(player.getUniqueID())) continue;
                NBTTagList changes = new NBTTagList();
                for (Map.Entry<String, Integer> notice : account.notices.entrySet()) {
                    int delta = notice.getValue();
                    if (delta == 0) continue;
                    String faction = notice.getKey();
                    MilitaryRelations.Faction definition = MilitaryRelations.definition(faction);
                    if (definition == null) continue;
                    int current = MilitaryRelations.personalReputation(id, faction);
                    int previous = current - delta;
                    String title = AlignmentTitles.key(faction, current);
                    if (!title.equals(AlignmentTitles.key(faction, previous))) {
                        player.addChatComponentMessage(new ChatComponentTranslation("gvc.reputation.title_changed", definition.name,
                                AlignmentTitles.chat(faction, current)));
                    }
                    int currentTier = MilitaryRelations.recruitmentTier(faction, current);
                    if (MilitaryRelations.recruitmentTier(faction, previous) < currentTier) {
                        player.addChatComponentMessage(new ChatComponentTranslation("gvc.faction.unlock",
                                definition.name, currentTier));
                    }
                    int previousTier = MilitaryRelations.recruitmentTier(faction, previous);
                    if (previousTier > currentTier) player.addChatComponentMessage(new ChatComponentTranslation(
                            "gvc.atlas.recruitment_changed", definition.name, currentTier));
                    int trade = Math.max(definition.tradeRequired, definition.hostileBelow);
                    if ((previous >= trade) != (current >= trade)) player.addChatComponentMessage(new ChatComponentTranslation(
                            current >= trade ? "gvc.atlas.trade_opened_notice" : "gvc.atlas.trade_closed_notice", definition.name));
                    int threshold = Math.max(MilitaryRelations.pledgeRequired(faction), definition.hostileBelow + 1);
                    if (definition.pledging && previous < threshold && current >= threshold) {
                        player.addChatComponentMessage(new ChatComponentTranslation("gvc.faction.pledge_available", definition.name));
                    }
                }
                account.noticeDetails.forEach((faction, details) -> details.forEach((reason, delta) -> {
                    if (delta != 0) changes.appendTag(notice(faction, delta, reason));
                }));
                if (changes.tagCount() > 0) MilitaryNetwork.updateReputationHud(player, false, changes);
                break;
            }
            account.notices.clear();
            account.noticeDetails.clear();
            account.nextNotice = now + MilitaryConfig.noticeTicks;
            pending.remove();
        }
    }

    static void evaluateAlliances(MilitaryEconomy economy) {
        for (String id : MilitaryRelations.factions()) {
            MilitaryRelations.Faction profile = MilitaryRelations.definition(id);
            if (profile.founder != null) evaluateAlliances(economy, profile.founder);
        }
    }

    static void evaluateAlliances(MilitaryEconomy economy, UUID founder) {
        for (String other : MilitaryRelations.factions()) evaluateAlliance(economy, founder, other);
    }

    static void evaluateAlliance(MilitaryEconomy economy, UUID founder, String other) {
        if (!allianceCandidate(other)) return;
        String faction = FactionOffice.founded(founder);
        if (!MilitaryRelations.available(faction) || !faction.equals(MilitaryRelations.sovereign(faction))
                || MilitaryRelations.allied(faction, other) || MilitaryRelations.atWar(faction, other)
                || FactionOffice.explicitDiplomacy(economy, faction, other)
                || MilitaryRelations.reputation(founder, other) < MilitaryConfig.allianceAlignment) return;
        MilitaryRelations.Faction profile = MilitaryRelations.definition(faction);
        if (!profile.automaticAlliances.add(other)) return;
        MilitaryRelations.setRelation(faction, other, MilitaryRelations.ALLIED);
        economy.markDirty();
        for (MilitaryEconomy.Account account : economy.accounts()) {
            if (!founder.equals(account.owner) && !MilitaryRelations.member(account, faction)) continue;
            account.allianceNotices.add(other);
            economy.changed(account);
            EntityPlayerMP player = FactionOffice.online(account.owner);
            if (player == null) continue;
            deliverAllianceNotices(player, account);
            FactionOffice.send(player, "", false);
            refreshStanding(player, account);
        }
    }

    static boolean allianceCandidate(String faction) {
        return MilitaryRelations.available(faction) && !MilitaryRelations.dynamic(faction)
                && !MilitaryRelations.permanentlyHostile(faction) && !MilitaryRelations.INDEPENDENT.equals(faction);
    }

    static void readAllianceNotices(MilitaryEconomy.Account account, NBTTagCompound tag) {
        NBTTagList notices = tag.getTagList("AllianceNotices", 8);
        for (int i = 0; i < notices.tagCount(); i++) {
            String faction = notices.getStringTagAt(i);
            if (allianceCandidate(faction)) account.allianceNotices.add(faction);
        }
    }

    static void writeAllianceNotices(MilitaryEconomy.Account account, NBTTagCompound tag) {
        if (account.allianceNotices.isEmpty()) return;
        NBTTagList notices = new NBTTagList();
        for (String faction : account.allianceNotices) notices.appendTag(new NBTTagString(faction));
        tag.setTag("AllianceNotices", notices);
    }

    static void deliverAllianceNotices(EntityPlayerMP player, MilitaryEconomy.Account account) {
        if (account.allianceNotices.isEmpty()) return;
        for (String faction : account.allianceNotices) {
            player.addChatMessage(new ChatComponentTranslation("gvc.faction.office.alliance_established", MilitaryRelations.displayName(faction)));
        }
        account.allianceNotices.clear();
        MilitaryEconomy.get().markDirty();
    }

    private static void refreshStanding(MilitaryEconomy.Account account) {
        EntityPlayerMP player = FactionOffice.online(account.owner);
        if (player != null) refreshStanding(player, account);
    }

    private static void refreshStanding(EntityPlayerMP player, MilitaryEconomy.Account account) {
        MilitaryNetwork.syncAllegiance(player);
        if (account.lastAtlas != null) {
            account.nextAtlasRefresh = 0;
            TerritoryAtlas.send(player, -1, "");
        }
    }

    private static NBTTagCompound notice(String faction, int delta, Reason reason) { return notice(faction, delta, reason.key); }

    private static NBTTagCompound notice(String faction, int delta, String reason) {
        NBTTagCompound row = new NBTTagCompound();
        row.setString("Id", faction);
        row.setString("Name", MilitaryRelations.displayName(faction));
        row.setInteger("Delta", delta);
        row.setString("Reason", reason);
        return row;
    }

    static void stop() {
        COMBAT.clear();
        MASS_AGGRESSION.clear();
        PENDING.clear();
    }

    private static final class Combat {
        UUID attacker;
        long retaliateUntil;
        boolean credited;
        final Map<UUID, Long> participants = new LinkedHashMap<>();
        final Map<UUID, Long> campaign = new LinkedHashMap<>();
        final Map<UUID, Long> defenders = new LinkedHashMap<>();
        final Map<UUID, Assault> assaults = new LinkedHashMap<>();
    }

    private static final class Assault {
        long time;
        final Map<String, Integer> charges = new HashMap<>();

        Assault(long time) { this.time = time; }
    }
}
