package hmggvcmob.military;

import handmadeguns.entity.PlacedGunEntity;
import handmadeguns.entity.bullets.HMGEntityBulletBase;
import handmadevehicle.entity.EntityVehicle;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.DamageSource;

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
        if (!MilitaryRelations.isFaction(MilitaryRelations.faction(victim))) return;
        Entity attacker = attackSource(damage);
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
        if (player != null && (MilitaryConfig.attributeIndirect || MilitaryConfig.shareReputation)) {
            combat.participants.remove(player);
            combat.participants.put(player, now);
            if (combat.participants.size() > MAX_PARTICIPANTS) {
                Iterator<UUID> entries = combat.participants.keySet().iterator();
                entries.next();
                entries.remove();
            }
        }
    }

    static boolean retaliating(Entity victim, Entity attacker) {
        if (victim.worldObj.isRemote) return false;
        Combat combat = COMBAT.get(victim);
        return combat != null && attacker.getUniqueID().equals(combat.attacker)
                && victim.worldObj.getTotalWorldTime() < combat.retaliateUntil;
    }

    static void death(EntityLivingBase victim, DamageSource damage) {
        String defeated = MilitaryRelations.faction(victim);
        if (!MilitaryRelations.isFaction(defeated)) return;
        Combat combat = COMBAT.computeIfAbsent(victim, ignored -> new Combat());
        if (combat.credited) return;
        combat.credited = true;
        UUID killer = responsible(damage);
        long cutoff = victim.worldObj.getTotalWorldTime() - MilitaryConfig.assistTicks;
        if (killer == null && MilitaryConfig.attributeIndirect && attackSource(damage) == null) {
            for (Map.Entry<UUID, Long> participant : combat.participants.entrySet()) {
                if (participant.getValue() >= cutoff) killer = participant.getKey();
            }
        }
        if (killer == null) return;
        if (!(victim instanceof EntityCivilian)) MilitaryQuests.combat(killer, victim, defeated);
        Entity attacker = attackSource(damage);
        Map<String, Float> recognition = TerritorialRecognition.forKill(victim, attacker, defeated);
        apply(killer, victim, defeated, 1, recognition);
        if (MilitaryConfig.shareReputation) {
            for (Map.Entry<UUID, Long> participant : combat.participants.entrySet()) {
                if (!killer.equals(participant.getKey()) && participant.getValue() >= cutoff) {
                    apply(participant.getKey(), victim, defeated, .5, recognition);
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
        return (squad ? MilitaryConfig.attributeSquad : MilitaryConfig.attributeHired) ? unit.owner() : null;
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

    private static void apply(UUID player, EntityLivingBase victim, String faction, double participation,
                              Map<String, Float> recognition) {
        MilitaryEconomy economy = MilitaryEconomy.get();
        MilitaryEconomy.Account account = economy.account(player);
        if (victim instanceof EntityCivilian) {
            // The victim's own faction records the loss. Each enemy applies its policy to enemy civilians.
            int loss = MilitaryConfig.reputationLoss + (faction.equals(account.allegiance) ? MilitaryConfig.ownFactionPenalty : 0);
            adjust(account, faction, -points(loss * participation * MilitaryRelations.definition(faction).lossMultiplier));
            boolean rewardChecked = false, rewardAvailable = false;
            for (String opponent : MilitaryRelations.opponents(faction)) {
                MilitaryRelations.Faction reaction = MilitaryRelations.definition(opponent);
                if (reaction.civilianPolicy == MilitaryRelations.CivilianPolicy.DISALLOWED) {
                    adjust(account, opponent, -points(MilitaryConfig.reputationLoss * participation * reaction.lossMultiplier));
                } else if (reaction.civilianPolicy == MilitaryRelations.CivilianPolicy.ENCOURAGED
                        && recognition.containsKey(opponent) && !faction.equals(account.allegiance)
                        && MilitaryRelations.factionRelation(account.allegiance, faction) <= 0) {
                    if (!rewardChecked) {
                        rewardAvailable = reward(economy, account);
                        rewardChecked = true;
                    }
                    if (rewardAvailable) adjust(account, opponent,
                            points(MilitaryConfig.reputationPerKill * participation * reaction.gainMultiplier * recognition.get(opponent)));
                }
            }
            return;
        }
        UnitPresets.Preset preset = victim instanceof EntityMilitaryUnit ? ((EntityMilitaryUnit) victim).preset() : null;
        double importance = preset == null ? victim instanceof EntityMilitaryTrader ? 1.5 : 1
                : (1 + (preset.tier - 1) * .25 + preset.rank * .35) * VALUES.getOrDefault(preset.classification, 1.0);
        int baseLoss = MilitaryConfig.reputationLoss;
        if (faction.equals(account.allegiance)) baseLoss += MilitaryConfig.ownFactionPenalty;
        adjust(account, faction, -points(baseLoss * importance * participation * MilitaryRelations.definition(faction).lossMultiplier));
        if (MilitaryConfig.reputationPerKill == 0 || MilitaryRelations.opponents(faction).isEmpty()
                || faction.equals(account.allegiance) || MilitaryRelations.factionRelation(account.allegiance, faction) > 0
                || player.equals(MilitaryRelations.owner(victim))) return;
        if (victim instanceof EntityMilitaryUnit) {
            EntityMilitaryUnit unit = (EntityMilitaryUnit)victim;
            if (!MilitaryConfig.rewardOwned && unit.wasPlayerControlled()
                    || !MilitaryConfig.rewardReinforcements && unit.isReinforcement()
                    || !unit.isDeployed() && !(MilitaryConfig.rewardOwned && unit.wasPlayerControlled())) return;
        } else if (victim instanceof EntityMilitaryTrader ? !MilitaryConfig.rewardTraders
                : !(victim instanceof net.minecraft.entity.EntityLiving)
                    || hmggvcmob.ai.InfantryEncounter.danger((net.minecraft.entity.EntityLiving)victim) < 0) {
            return;
        }
        boolean givesReward = false;
        for (Map.Entry<String, Float> recognized : recognition.entrySet()) {
            String opponent = recognized.getKey();
            int gain = points(MilitaryConfig.reputationPerKill * importance * participation * recognized.getValue()
                    * MilitaryRelations.definition(opponent).gainMultiplier);
            if (gain == 0 || MilitaryRelations.reputation(player, opponent) == MilitaryRelations.MAX_REPUTATION) continue;
            if (!givesReward) {
                if (!reward(economy, account)) return;
                givesReward = true;
            }
            adjust(account, opponent, gain);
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
        if (delta == 0 || MilitaryRelations.permanentlyHostile(faction)) return;
        int old = MilitaryRelations.reputation(account.owner, faction);
        int score = MilitaryRelations.clamp(old + delta);
        if (score == old) return;
        MilitaryRelations.setReputation(account.owner, faction, score);
        if (MilitaryConfig.reputationNotices) {
            account.notices.merge(faction, score - old, Integer::sum);
            PENDING.add(account.owner);
        }
    }

    static void sendNotices(long now) {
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
                    int current = MilitaryRelations.reputation(id, faction);
                    int previous = current - delta;
                    NBTTagCompound change = new NBTTagCompound();
                    change.setString("Id", faction);
                    change.setString("Name", definition.name);
                    change.setInteger("Delta", delta);
                    changes.appendTag(change);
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
                    int threshold = Math.max(definition.allegianceRequired, definition.hostileBelow);
                    if (definition.pledging && previous < threshold && current >= threshold) {
                        player.addChatComponentMessage(new ChatComponentTranslation("gvc.faction.pledge_available", definition.name));
                    }
                }
                if (changes.tagCount() > 0) MilitaryNetwork.updateReputationHud(player, false, changes);
                break;
            }
            account.notices.clear();
            account.nextNotice = now + MilitaryConfig.noticeTicks;
            pending.remove();
        }
    }

    static void stop() {
        COMBAT.clear();
        PENDING.clear();
    }

    private static final class Combat {
        UUID attacker;
        long retaliateUntil;
        boolean credited;
        final Map<UUID, Long> participants = new LinkedHashMap<>();
    }
}
