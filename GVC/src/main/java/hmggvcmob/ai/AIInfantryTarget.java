package hmggvcmob.ai;

import handmadeguns.entity.IFF;
import hmggvcmob.entity.IGVCmob;
import hmggvcmob.entity.IPlatoonable;
import hmggvcmob.entity.friend.EntitySoBases;
import hmggvcmob.entity.friend.GVCEntityFlag;
import hmggvcmob.entity.util.PlatoonOBJ;
import hmggvcmob.entity.util.SquadSightings;
import hmggvcmob.military.EntityMilitaryUnit;
import hmggvcmob.military.MilitaryRelations;
import hmggvcmob.military.MilitaryConfig;
import hmggvcmob.military.TroopSkill;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.entity.monster.EntityGolem;
import net.minecraft.entity.monster.IMob;
import net.minecraft.entity.passive.EntityVillager;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.potion.Potion;
import net.minecraft.util.Vec3;

import static hmggvcmob.GVCMobPlus.cfg_infantryAggression;
import static hmggvcmob.GVCMobPlus.ignoreSoTargetEntity;

public class AIInfantryTarget extends EntityAIBase {
    private final EntityLiving soldier;
    private final CombatContacts known = new CombatContacts();
    private final ContactSweep sweep = new ContactSweep();
    private long nextScan, nextSweep, lastRevenge;
    private int[] candidates = new int[0];
    private int acquiringId;

    public AIInfantryTarget(EntityLiving soldier) {
        this.soldier = soldier;
        nextScan = soldier.worldObj.getTotalWorldTime() + soldier.getRNG().nextInt(8);
        setMutexBits(1);
    }

    @Override
    public boolean shouldExecute() {
        return soldier.isEntityAlive();
    }

    @Override
    public void updateTask() {
        long tick = soldier.worldObj.getTotalWorldTime();
        EntityLivingBase current = soldier.getAttackTarget();
        if (!InfantryEncounter.ready(soldier)) {
            if (current != null) soldier.setAttackTarget(null);
            return;
        }
        double awareness = InfantryEncounter.range(soldier, Math.min(512, Math.max(MilitaryConfig.infantryAwareness,
                soldier.getEntityAttribute(SharedMonsterAttributes.followRange).getAttributeValue() * cfg_infantryAggression)));
        if (current != null && !canEngage(soldier, current, awareness)) {
            soldier.setAttackTarget(null);
            current = null;
        }
        int revenge = soldier.func_142015_aE();
        boolean justHit = revenge != lastRevenge;
        lastRevenge = revenge;
        if (tick < nextScan && !justHit) return;
        nextScan = tick + 6;
        PlatoonOBJ squad = ((IPlatoonable)soldier).getPlatoon();
        EntityLivingBase marked = squad == null ? null : squad.designatedContact(soldier.worldObj);
        EntityLivingBase threat = soldier.getAITarget();
        net.minecraft.entity.Entity pending = soldier.worldObj.getEntityByID(acquiringId);
        final EntityLivingBase active = current;
        observe(current, squad, awareness, tick);
        if (marked != current) observe(marked, squad, awareness, tick);
        if (threat != current && threat != marked) observe(threat, squad, awareness, tick);
        if (pending instanceof EntityLivingBase && pending != current && pending != marked && pending != threat) {
            observe((EntityLivingBase)pending, squad, awareness, tick);
        }
        if (!soldier.isPotionActive(Potion.blindness)) {
            if (tick >= nextSweep) {
                nextSweep = tick + 19 + (soldier.getEntityId() & 3);
                candidates = ContactSweep.snapshot(soldier, awareness, 32);
                if (squad != null) {
                    for (SquadSightings.Report report : squad.nearbySightings(soldier)) {
                        EntityLivingBase target = report.resolve(soldier.worldObj);
                        if (valid(soldier, target, awareness) && isOrdinaryTarget(soldier, target)) {
                            known.report(target, report.source, report.x, report.y, report.z, report.tick);
                        }
                    }
                }
            }
            sweep.advance(soldier, candidates, 5, target -> target != active && target != marked && target != threat && target != pending
                    && isOrdinaryTarget(soldier, target) && observe(target, squad, awareness, tick));
        }
        known.prune(soldier.worldObj, tick, MilitaryConfig.contactMemory, target -> valid(soldier, target, awareness)
                && (target == active || target == marked || target == threat || isOrdinaryTarget(soldier, target)));

        EntityLivingBase best = null;
        double bestScore = Double.NEGATIVE_INFINITY, pendingScore = Double.NEGATIVE_INFINITY;
        acquiringId = 0;
        int acquisitionTicks = TroopSkill.of(soldier).acquisitionTicks();
        long lastShot = soldier.getEntityData().getLong("HMGGunshotTick");
        boolean firing = lastShot > 0 && tick - lastShot <= 24;
        for (CombatContacts.Contact contact : known.entries()) {
            EntityLivingBase target = contact.resolve(soldier.worldObj);
            if ((!contact.local && target != active) || !canEngage(soldier, target, awareness)) continue;
            double score = (contact.local ? 65 : 0) + (target == marked ? 160 : target == threat ? 40 : 0)
                    + (target == active ? firing ? 30 : 14 : 0)
                    - Math.sqrt(soldier.getDistanceSq(contact.position.x, contact.position.y, contact.position.z)) * .65;
            if (target != active && tick - contact.visibleSince < acquisitionTicks) {
                if (score > pendingScore) {
                    pendingScore = score;
                    acquiringId = contact.id;
                }
                continue;
            }
            if (score > bestScore) {
                best = target;
                bestScore = score;
            }
        }
        if (best != active) soldier.setAttackTarget(best);
    }

    private boolean observe(EntityLivingBase target, PlatoonOBJ squad, double range, long tick) {
        if (!valid(soldier, target, range)) return false;
        if (soldier.isPotionActive(Potion.blindness) || !hasSight(soldier, target)) {
            known.loseSight(target.getEntityId());
        } else {
            known.see(soldier, target, target, tick);
            if (squad != null) squad.observe(soldier, target, target);
        }
        return true;
    }

    public static boolean hasSight(EntityLiving soldier, EntityLivingBase target) {
        if (!ContactSweep.loadedLine(soldier.worldObj, soldier.posX, soldier.posZ, target.posX, target.posZ)) return false;
        Vec3 eye = Vec3.createVectorHelper(soldier.posX, soldier.posY + soldier.getEyeHeight(), soldier.posZ);
        Vec3 head = Vec3.createVectorHelper(target.posX, target.posY + target.getEyeHeight(), target.posZ);
        return InfantrySight.optical(soldier.worldObj, eye, head);
    }

    public static boolean canEngage(EntityLiving soldier, EntityLivingBase target, double range) {
        if (!valid(soldier, target, range) || ((IGVCmob)soldier).getMoveToPositionMng().isDisengagedFrom(target)) return false;
        if (((IGVCmob)soldier).getMoveToPositionMng().withdrawal().fleeing(soldier.worldObj.getTotalWorldTime())) return false;
        if (soldier instanceof EntityMilitaryUnit && !((EntityMilitaryUnit)soldier).mayEngage(target)) return false;
        if (soldier instanceof EntitySoBases && ignoreSoTargetEntity.containsKey(EntityList.getEntityString(target))) return false;
        PlatoonOBJ platoon = ((IPlatoonable)soldier).getPlatoon();
        return platoon == null || platoon.allowsEngagement(target);
    }

    public static boolean valid(EntityLiving soldier, EntityLivingBase target, double range) {
        return InfantryEncounter.ready(soldier) && target != null && target != soldier && target.isEntityAlive() && soldier.worldObj == target.worldObj
                && soldier.getDistanceSqToEntity(target) <= range * range && !soldier.isOnSameTeam(target)
                && (!(target instanceof hmggvcmob.military.EntityCivilian) || MilitaryRelations.hostile(soldier, target))
                && !((IFF)soldier).is_this_entity_friend(target)
                && (!(target instanceof EntityPlayer) || !((EntityPlayer)target).capabilities.disableDamage);
    }

    public static boolean isOrdinaryTarget(EntityLiving soldier, EntityLivingBase target) {
        if (target instanceof EntityPlayer || MilitaryRelations.faction(target) != null) {
            return MilitaryRelations.hostile(soldier, target);
        }
        if (MilitaryRelations.atWar(MilitaryRelations.faction(soldier), "maritime")) {
            return target instanceof EntityVillager || target instanceof EntityGolem || target instanceof GVCEntityFlag;
        }
        return target instanceof IMob;
    }
}
