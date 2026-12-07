package hmggvcmob.ai.newai;

import cpw.mods.fml.common.FMLLog;
import handmadeguns.entity.IFF;
import handmadeguns.entity.PlacedGunEntity;
import handmadeguns.items.WeaponClass;
import handmadeguns.items.guns.HMGItem_Unified_Guns;
import hmggvcmob.entity.IGVCmob;
import hmggvcmob.ai.AIPlatoonMovement;
import hmggvcmob.ai.AIInfantryTarget;
import hmggvcmob.ai.InfantryAim;
import hmggvcmob.ai.InfantryEncounter;
import hmggvcmob.entity.IPlatoonable;
import hmggvcmob.entity.guerrilla.GVCEntityGuerrillaMG;
import hmggvcmob.entity.guerrilla.GVCEntityGuerrillaSG;
import hmggvcmob.entity.guerrilla.GVCEntityGuerrillaSP;
import hmggvcmob.entity.friend.GVCEntityPMCMG;
import hmggvcmob.entity.friend.GVCEntityPMCSP;
import hmggvcmob.entity.friend.GVCEntitySoldierMG;
import hmggvcmob.entity.friend.GVCEntitySoldierSP;
import hmggvcmob.entity.util.MoveToPositionMng;
import hmggvcmob.entity.util.PlatoonOBJ;
import hmggvcmob.military.EntityMilitaryUnit;
import hmggvcmob.military.MilitaryConfig;
import hmggvcmob.military.UnitPresets;
import hmggvcmob.military.TroopSkill;
import hmggvcmob.military.WeaponCatalog;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.Entity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.potion.Potion;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;

import javax.vecmath.Vector3d;

import static hmggvcmob.GVCMobPlus.cfg_infantryAimError;
import static hmggvcmob.GVCMobPlus.cfg_infantryCombatDiagnostics;
import static hmggvcmob.GVCMobPlus.cfg_infantryReactionTicks;

public class AIAttackEntityByGun extends AIAttackToEntity {
    private enum FireState {
        NO_SIGHT, OUT_OF_RANGE, REACTION, AIMING, BLOCK, FRIENDLY, RELOADING, EMPTY, CYCLING, BETWEEN_BURSTS, TRIGGER
    }

    private enum MovementState { HOLD, PURSUE, SEARCH, FLANK, MOUNTED }

    private static final int RECOVERY_DELAY = 60;
    private static final int GIVE_UP_DELAY = 165;
    private enum Role {
        RIFLE(8, 34, 12, 15, 1.0),
        SUPPORT(11, 42, 26, 24, 1.2),
        MARKSMAN(13, 58, 1, 28, 0.6),
        CLOSE(3, 17, 9, 12, 1.4);

        final int minimum, maximum, burst, pause;
        final double error;

        Role(int minimum, int maximum, int burst, int pause, double error) {
            this.minimum = minimum;
            this.maximum = maximum;
            this.burst = burst;
            this.pause = pause;
            this.error = error;
        }
    }

    private final MoveToPositionMng movement;
    private ItemStack weapon;
    private Entity weaponUser;
    private Role role;
    private boolean visible;
    private int nextMovement;
    private int reaction;
    private int readyAimTicks;
    private int nextAimSample;
    private int shotPause;
    private int burstRemaining;
    private int lastAction;
    private int lastMovement;
    private int lostSightTicks;
    private int lastAmmo;
    private boolean lastReloading;
    private long lastShot;
    private int shots;
    private int flankAttempts;
    private int nextFlank;
    private final Vector3d progressPosition = new Vector3d();
    private double aimYaw, aimPitch, swayYaw, swayPitch, nextSwayYaw, nextSwayPitch, initialYaw, initialPitch;
    private final Vector3d trackedPoint = new Vector3d();
    private boolean tracking;
    private TroopSkill skill;
    private final Vector3d lastSeenFeet = new Vector3d();
    private boolean hasLastSeen;
    private FireState fireState;
    private MovementState movementState;
    private MovementState loggedMovement;
    private FireState loggedFire;
    private int stateSince;
    private int nextDiagnostic;
    private float targetPitch;
    private final EntityMilitaryUnit military;
    private int engagementRange;
    private double recoilError;

    public AIAttackEntityByGun(EntityLiving shooter, AIAttackManager manager) {
        super(shooter, manager);
        movement = ((IGVCmob)shooter).getMoveToPositionMng();
        rnd = shooter.getRNG();
        military = shooter instanceof EntityMilitaryUnit ? (EntityMilitaryUnit) shooter : null;
    }

    private ItemStack getWeapon() {
        return shooter.ridingEntity instanceof PlacedGunEntity
                ? ((PlacedGunEntity)shooter.ridingEntity).gunStack : shooter.getHeldItem();
    }

    private Entity getWeaponUser() {
        return shooter.ridingEntity instanceof PlacedGunEntity ? shooter.ridingEntity : shooter;
    }

    @Override
    public boolean shouldExecute() {
        ItemStack held = getWeapon();
        return InfantryEncounter.ready(shooter) && held != null && held.getItem() instanceof HMGItem_Unified_Guns
                && super.shouldExecute();
    }

    @Override
    public boolean continueExecuting() {
        return InfantryEncounter.ready(shooter) && target == shooter.getAttackTarget() && target != null && target.isEntityAlive()
                && weapon == getWeapon() && !((IFF)shooter).is_this_entity_friend(target);
    }

    @Override
    public void startExecuting() {
        weapon = getWeapon();
        HMGItem_Unified_Guns gun = (HMGItem_Unified_Guns)weapon.getItem();
        role = roleFor(gun);
        UnitPresets.Preset preset = military == null ? null : military.preset();
        int baseRange = preset == null ? role.maximum : preset.range;
        engagementRange = role == Role.CLOSE ? Math.min(baseRange, 24)
                : Math.max(1, Math.round(baseRange * MilitaryConfig.infantryEngagementScale));
        engagementRange = (int)InfantryEncounter.range(shooter, engagementRange);
        movement.stop();
        shooter.getNavigator().clearPathEntity();
        skill = TroopSkill.of(shooter);
        reaction = skill.settlingTicks() + Math.max(0, (preset == null ? cfg_infantryReactionTicks : preset.reactionTicks) - 12)
                + rnd.nextInt(5);
        if (military != null && military.hasSupplyPenalty()) reaction += 8;
        readyAimTicks = 0;
        tracking = false;
        aimYaw = shooter.rotationYawHead;
        aimPitch = shooter.rotationPitch;
        recoilError = 0;
        nextAimSample = 0;
        nextMovement = shooter.ticksExisted;
        shotPause = 0;
        burstRemaining = 0;
        lastAction = lastMovement = shooter.ticksExisted;
        weaponUser = getWeaponUser();
        lastShot = weaponUser.getEntityData().getLong("HMGGunshotTick");
        shots = 0;
        lastAmmo = -1;
        lastReloading = false;
        lostSightTicks = 0;
        flankAttempts = 0;
        nextFlank = shooter.ticksExisted + 18;
        progressPosition.set(shooter.posX, shooter.posY, shooter.posZ);
        hasLastSeen = false;
        movementState = MovementState.HOLD;
        loggedMovement = null;
        loggedFire = null;
        stateSince = nextDiagnostic = shooter.ticksExisted;
        gun.checkTags(weapon);
        NBTTagCompound tag = weapon.getTagCompound();
        int mode = tag.getInteger("HMGMode");
        int selected = -1;
        int preferred = role == Role.MARKSMAN ? Integer.MAX_VALUE : 0;
        for (int i = 0; i < gun.gunInfo.burstcount.size(); i++) {
            int count = gun.getburstCount(i);
            if (count == -1 && role != Role.MARKSMAN) {
                selected = i;
                break;
            }
            if (count > 0 && (role == Role.MARKSMAN ? count < preferred : count > preferred)) {
                selected = i;
                preferred = count;
            }
        }
        if (selected >= 0 && selected != mode) tag.setInteger("HMGMode", selected);
    }

    private Role roleFor(HMGItem_Unified_Guns gun) {
        String classification = WeaponCatalog.classification(gun);
        UnitPresets.Preset preset = military == null ? null : military.preset();
        if (preset != null) {
            if ("close".equals(preset.behavior)) return Role.CLOSE;
            if ("support".equals(preset.behavior)) return Role.SUPPORT;
            if ("marksman".equals(preset.behavior) || "LAUNCHER".equals(classification)) return Role.MARKSMAN;
        }
        WeaponClass type = gun.gunInfo.weaponClass;
        if ("SHOTGUN".equals(classification) || "SUBMACHINE_GUN".equals(classification) || "HANDGUN".equals(classification)
                || type == WeaponClass.SHOTGUN || type == WeaponClass.SUBMACHINE_GUN || type == WeaponClass.HANDGUN
                || shooter instanceof GVCEntityGuerrillaSG) return Role.CLOSE;
        if ("MACHINE_GUN".equals(classification) || type == WeaponClass.MACHINE_GUN || shooter instanceof GVCEntityGuerrillaMG
                || shooter instanceof GVCEntityPMCMG || shooter instanceof GVCEntitySoldierMG) return Role.SUPPORT;
        if ("SNIPER_RIFLE".equals(classification) || "BOLT_ACTION_RIFLE".equals(classification) || "LAUNCHER".equals(classification)
                || type == WeaponClass.SNIPER_RIFLE || type == WeaponClass.BOLT_ACTION_RIFLE || type == WeaponClass.LAUNCHER
                || shooter instanceof GVCEntityGuerrillaSP || shooter instanceof GVCEntityPMCSP
                || shooter instanceof GVCEntitySoldierSP) return Role.MARKSMAN;
        return Role.RIFLE;
    }

    @Override
    public void updateTask() {
        if (target != shooter.getAttackTarget() || target == null || !target.isEntityAlive() || weapon != getWeapon()) {
            resetTask();
            return;
        }
        visible = !shooter.isPotionActive(Potion.blindness) && AIInfantryTarget.hasSight(shooter, (EntityLivingBase)target);
        if (visible) {
            if (lostSightTicks > 0) {
                reaction = Math.max(1, skill.reacquisitionTicks());
                readyAimTicks = 0;
                tracking = false;
            }
            lostSightTicks = 0;
            lastSeenFeet.set(target.posX, target.boundingBox.minY, target.posZ);
            hasLastSeen = true;
        } else {
            lostSightTicks++;
        }
        if (visible && shooter.getDistanceSqToEntity(target) <= engagementRange * engagementRange) readyAimTicks++;
        observeProgress();
        aimTarget();
        fireWeapon();
        movePosition();
        if (cfg_infantryCombatDiagnostics) logCombat(false);
        int tick = shooter.ticksExisted;
        HMGItem_Unified_Guns gun = (HMGItem_Unified_Guns)weapon.getItem();
        int actionLimit = lastReloading ? Math.max(GIVE_UP_DELAY, gun.reloadTime(weapon, weaponUser) + 60) : GIVE_UP_DELAY;
        boolean unavailable = !visible && lostSightTicks >= Math.min(MilitaryConfig.contactMemory, 180)
                || fireState == FireState.EMPTY || fireState == FireState.BLOCK && flankAttempts >= 3;
        if (unavailable && tick - lastAction >= actionLimit && (tick - lastMovement >= RECOVERY_DELAY
                || movementState == MovementState.FLANK && flankAttempts >= 3)) {
            if (cfg_infantryCombatDiagnostics) logCombat(true);
            movement.disengage((EntityLivingBase)target);
            shooter.setAttackTarget(null);
            resetTask();
        }
    }

    private void observeProgress() {
        int tick = shooter.ticksExisted;
        if (shooter.getDistanceSq(progressPosition.x, progressPosition.y, progressPosition.z) >= 1) {
            lastMovement = tick;
            progressPosition.set(shooter.posX, shooter.posY, shooter.posZ);
        }
        HMGItem_Unified_Guns gun = (HMGItem_Unified_Guns)weapon.getItem();
        int ammo = gun.remain_Bullet(weapon);
        boolean reloading = isReloading(weapon.getTagCompound());
        if (lastAmmo >= 0 && ammo > lastAmmo) {
            lastAction = tick;
            if (cfg_infantryCombatDiagnostics) {
                FMLLog.info("[GVC combat] tick=%d npc=%d name=%s gun=%s reload=%d->%d/%d",
                        shooter.worldObj.getTotalWorldTime(), shooter.getEntityId(), shooter.getCommandSenderName(),
                        Item.itemRegistry.getNameForObject(gun), lastAmmo, ammo, gun.max_Bullet(weapon));
            }
        }
        if (lastReloading && !reloading) shotPause = 0;
        lastReloading = reloading;
        lastAmmo = ammo;
        Entity currentUser = getWeaponUser();
        long shot = currentUser.getEntityData().getLong("HMGGunshotTick");
        if (shotPause > 0) shotPause--;
        recoilError *= skill.recoilRetention;
        if (currentUser != weaponUser) {
            weaponUser = currentUser;
            lastShot = shot;
        } else if (shot != lastShot) {
            lastShot = shot;
            shots++;
            float recoil = military == null ? 1 : military.recoilMultiplier(weapon);
            recoilError = Math.min(3.5, recoilError + .38 * skill.sway * recoil);
            lastAction = tick;
            flankAttempts = 0;
            if (gun.getburstCount(weapon.getTagCompound().getInteger("HMGMode")) != -1) {
                shotPause = role.pause + rnd.nextInt(7);
            } else if (--burstRemaining <= 0) {
                burstRemaining = 0;
                shotPause = role.pause + rnd.nextInt(7);
            }
        }
    }

    @Override
    public void aimTarget() {
        IGVCmob infantry = (IGVCmob)shooter;
        if (!visible) {
            if (lostSightTicks > 12) infantry.setAimPos(null);
            shooter.setSneaking(false);
            return;
        }
        NBTTagCompound tag = weapon.getTagCompound();
        shooter.setSneaking(!isReloading(tag) && movementState == MovementState.HOLD
                && shooter.getDistanceSqToEntity(target) <= engagementRange * engagementRange);
        double eyeY = shooter.posY + shooter.getEyeHeight();
        double chest = target.boundingBox.minY + (target.boundingBox.maxY - target.boundingBox.minY) * .63;
        double distance = Math.max(1, Math.sqrt(shooter.getDistanceSqToEntity(target)));
        double ownSpeed = Math.hypot(shooter.posX - shooter.prevPosX, shooter.posZ - shooter.prevPosZ);
        double error = skill.sway * cfg_infantryAimError * MilitaryConfig.skillAimScale * role.error
                * (.72 + Math.min(1, distance / 70)) * (1 + Math.min(1, ownSpeed * 4) * skill.movementError);
        if (military != null && military.preset() != null) error *= military.preset().accuracy;
        if (military != null && military.hasSupplyPenalty()) error *= 1.5;
        if (!tracking) {
            trackedPoint.set(target.posX, chest, target.posZ);
            initialYaw = (rnd.nextDouble() * 2 - 1) * error * 2;
            initialPitch = (rnd.nextDouble() * 2 - 1) * error;
            nextAimSample = 0;
            tracking = true;
        }
        trackedPoint.x += (target.posX - trackedPoint.x) * skill.tracking;
        trackedPoint.y += (chest - trackedPoint.y) * skill.tracking;
        trackedPoint.z += (target.posZ - trackedPoint.z) * skill.tracking;
        if (--nextAimSample <= 0) {
            nextAimSample = 7 + rnd.nextInt(9);
            nextSwayYaw = rnd.nextDouble() * 2 - 1;
            nextSwayPitch = rnd.nextDouble() * 1.5 - .75;
        }
        swayYaw += (nextSwayYaw - swayYaw) * .15;
        swayPitch += (nextSwayPitch - swayPitch) * .15;
        initialYaw *= 1 - skill.tracking * .55;
        initialPitch *= 1 - skill.tracking * .55;
        double x = trackedPoint.x - shooter.posX, z = trackedPoint.z - shooter.posZ;
        double desiredYaw = Math.toDegrees(Math.atan2(-x, z)) + initialYaw + swayYaw * error;
        targetPitch = (float)(-Math.toDegrees(Math.atan2(trackedPoint.y - eyeY, Math.hypot(x, z)))
                + initialPitch + swayPitch * error - recoilError * MilitaryConfig.skillAimScale);
        float yawDelta = MathHelper.wrapAngleTo180_float((float)(desiredYaw - aimYaw));
        aimYaw += MathHelper.clamp_float(yawDelta, -skill.turnRate, skill.turnRate);
        aimPitch += MathHelper.clamp_float((float)(targetPitch - aimPitch), -skill.turnRate, skill.turnRate);
        aimPitch = Math.max(-89.9, Math.min(89.9, aimPitch));
        double yaw = Math.toRadians(aimYaw), pitch = Math.toRadians(aimPitch);
        double horizontal = distance * Math.cos(pitch);
        Vector3d aim = aiAttackManager.createAimingPoint();
        aim.set(shooter.posX - horizontal * Math.sin(yaw), eyeY - distance * Math.sin(pitch),
                shooter.posZ + horizontal * Math.cos(yaw));
        infantry.setAimPos(aim);
        InfantryAim.apply(shooter);
        if (Math.abs(yawDelta) > 14 || Math.abs(targetPitch - aimPitch) > 10) readyAimTicks = 0;
    }

    @Override
    public void movePosition() {
        if (shooter.ridingEntity != null) {
            movementState = MovementState.MOUNTED;
            return;
        }
        if (!visible && hasLastSeen && lostSightTicks > 8 && lostSightTicks <= 65 && !movement.isBlocked()
                && !movement.withdrawal().movingOffOrder() && military != null && military.defensivePost() == null) {
            hmggvcmob.entity.util.PlatoonOBJ squad = military.getPlatoon();
            if (squad != null && squad.getOrder() == hmggvcmob.entity.util.PlatoonOrder.Defend) {
                Vector3d anchor = squad.groundOrderPosition(shooter.worldObj);
                if (Math.hypot(lastSeenFeet.x - anchor.x, lastSeenFeet.z - anchor.z) <= MilitaryConfig.infantryDefenseRadius
                        && Math.abs(lastSeenFeet.y - anchor.y) <= 4) {
                    movement.moveTo(lastSeenFeet.x, lastSeenFeet.y, lastSeenFeet.z, .85);
                    movementState = MovementState.SEARCH;
                    return;
                }
            }
        }
        if (AIPlatoonMovement.followOrderInCombat(shooter, movement)) {
            movementState = MovementState.HOLD;
            return;
        }
        int tick = shooter.ticksExisted;
        if (!hasLastSeen) {
            movementState = MovementState.HOLD;
            return;
        }
        double dx = lastSeenFeet.x - shooter.posX;
        double dz = lastSeenFeet.z - shooter.posZ;
        double distance = Math.sqrt(dx * dx + dz * dz);
        boolean blockedLane = fireState == FireState.BLOCK || fireState == FireState.FRIENDLY;
        boolean stalledAim = (fireState == FireState.AIMING || fireState == FireState.TRIGGER || fireState == FireState.CYCLING)
                && tick - lastAction >= RECOVERY_DELAY;
        boolean atLastSeen = distance < 2 && Math.abs(lastSeenFeet.y - shooter.boundingBox.minY) < 2;
        if (movementState == MovementState.FLANK && tick < nextFlank
                && !movement.hasArrived() && fireState != FireState.TRIGGER) return;
        if ((blockedLane || stalledAim || !visible && (atLastSeen || movement.isBlocked()))
                && distance > 0.1 && tick >= nextFlank) {
            double side = ((shooter.getEntityId() + flankAttempts++) & 1) == 0 ? 3.5 : -3.5;
            double advance = fireState == FireState.FRIENDLY ? -0.5 : 1.4;
            if (distance < role.minimum) advance = -1.6;
            movement.moveTo(shooter.posX + (dx * advance - dz * side) / distance, shooter.boundingBox.minY,
                    shooter.posZ + (dz * advance + dx * side) / distance, 0.94);
            movementState = MovementState.FLANK;
            nextFlank = tick + 34 + rnd.nextInt(9);
            return;
        }
        if (tick < nextMovement) return;
        nextMovement = tick + 10 + rnd.nextInt(7);
        if (!visible) {
            movementState = MovementState.SEARCH;
            if (atLastSeen) movement.stop();
            else movement.moveTo(lastSeenFeet.x, lastSeenFeet.y, lastSeenFeet.z, 0.94);
        } else if (fireState == FireState.OUT_OF_RANGE
                || shooter.getDistanceSqToEntity(target) > engagementRange * engagementRange) {
            movementState = MovementState.PURSUE;
            movement.moveTo(lastSeenFeet.x, lastSeenFeet.y, lastSeenFeet.z, 1);
        } else {
            movementState = MovementState.HOLD;
            movement.stop();
        }
    }

    @Override
    public void fireWeapon() {
        HMGItem_Unified_Guns gun = (HMGItem_Unified_Guns)weapon.getItem();
        NBTTagCompound tag = weapon.getTagCompound();
        // Request a top-up once during a sustained break in contact. HMG owns every insertion.
        if (lostSightTicks == 24 && lastAmmo > 0 && lastAmmo <= gun.max_Bullet(weapon) / 2 && !lastReloading) {
            gun.startReloadFromKey(weapon, shooter.worldObj, weaponUser);
        }
        Vector3d aim = aiAttackManager.getAimingPoint();
        if (!visible || aim == null) fireState = FireState.NO_SIGHT;
        else if (shooter.getDistanceSqToEntity(target) > engagementRange * engagementRange) fireState = FireState.OUT_OF_RANGE;
        else if (isReloading(tag)) fireState = FireState.RELOADING;
        else if (lastAmmo <= 0) fireState = FireState.EMPTY;
        else if (readyAimTicks < reaction) fireState = FireState.REACTION;
        else fireState = FireState.AIMING;
        if (fireState != FireState.AIMING) {
            cancelTrigger(tag);
            return;
        }
        if (shotPause > 0 && !tag.getBoolean("Bursting")) {
            fireState = FireState.BETWEEN_BURSTS;
            return;
        }
        Vec3 origin = Vec3.createVectorHelper(shooter.posX, shooter.posY + shooter.getEyeHeight(), shooter.posZ);
        Vec3 toAim = Vec3.createVectorHelper(aim.x - origin.xCoord, aim.y - origin.yCoord, aim.z - origin.zCoord);
        // Check the firing ray as well as the visual target, which can be seen through glass.
        Vec3 end = origin.addVector(toAim.xCoord, toAim.yCoord, toAim.zCoord);
        if (!hmggvcmob.ai.InfantrySight.clearShot(shooter.worldObj, origin, end)) fireState = FireState.BLOCK;
        else if (friendlyInLane(origin, end) || unsafeExplosiveShot(gun)) fireState = FireState.FRIENDLY;
        if (fireState != FireState.AIMING) {
            cancelTrigger(tag);
            return;
        }
        if (shotPause > 0) {
            fireState = FireState.BETWEEN_BURSTS;
            return;
        }
        if (tag.getBoolean("Bursting") || tag.getByte("Bolt") > 1
                || gun.gunInfo.needcock && !tag.getBoolean("Cocking")) {
            fireState = FireState.CYCLING;
            return;
        }
        fireState = FireState.TRIGGER;
        // Give HMG a release tick before requesting the next shot or completing a charge trigger.
        if (tag.getBoolean("TriggerBacked")) return;
        if (burstRemaining == 0) burstRemaining = role.burst + (role.burst > 1 ? rnd.nextInt(6) : 0);
        tag.setBoolean("IsTriggered", true);
        shooter.getEntityData().setBoolean("HMGisUsingItem", true);
    }

    private boolean isReloading(NBTTagCompound tag) {
        return tag.getBoolean("IsReloading") || tag.getInteger("PerShellInterruptTime") > 0;
    }

    private boolean unsafeExplosiveShot(HMGItem_Unified_Guns gun) {
        if (!"LAUNCHER".equals(WeaponCatalog.classification(gun)) && gun.gunInfo.weaponClass != WeaponClass.LAUNCHER) return false;
        if (shooter.getDistanceSqToEntity(target) < 10 * 10) return true;
        for (Object entry : shooter.worldObj.getEntitiesWithinAABB(EntityLivingBase.class, target.boundingBox.expand(5, 4, 5))) {
            EntityLivingBase nearby = (EntityLivingBase) entry;
            if (nearby != target && nearby.isEntityAlive() && ((IFF)shooter).is_this_entity_friend(nearby)) return true;
        }
        return false;
    }

    private void logCombat(boolean givingUp) {
        int tick = shooter.ticksExisted;
        boolean changed = loggedFire != fireState || loggedMovement != movementState;
        boolean stalled = tick - lastAction >= RECOVERY_DELAY;
        if (!givingUp && (tick < nextDiagnostic || !changed && !stalled)) return;
        HMGItem_Unified_Guns gun = (HMGItem_Unified_Guns)weapon.getItem();
        NBTTagCompound tag = weapon.getTagCompound();
        PlatoonOBJ squad = ((IPlatoonable)shooter).getPlatoon();
        Vector3d destination = movement.getMovingSpeed() > 0 ? movement.getMoveToPos() : null;
        FMLLog.info("[GVC combat] tick=%d npc=%d name=%s target=%d gun=%s ammo=%d/%d reload=%s reloadTicks=%d mode=%d shots=%d lastShot=%d "
                        + "fire=%s move=%s destination=%s path=%s searches=%d failures=%d idle=%d stationary=%d "
                        + "previousStateTicks=%d pitch=%.1f/%.1f order=%s disengage=%s",
                shooter.worldObj.getTotalWorldTime(), shooter.getEntityId(), shooter.getCommandSenderName(), target.getEntityId(),
                Item.itemRegistry.getNameForObject(gun), lastAmmo, gun.max_Bullet(weapon), isReloading(tag), tag.getInteger("RloadTime"),
                tag.getInteger("HMGMode"), shots, lastShot, fireState, movementState, destination, movement.getPathStatus(),
                movement.getPathSearchCount(), movement.getFailures(), tick - lastAction, tick - lastMovement,
                tick - stateSince, shooter.rotationPitch, targetPitch, squad == null ? "none" : squad.getOrder(), givingUp);
        if (changed) stateSince = tick;
        loggedFire = fireState;
        loggedMovement = movementState;
        nextDiagnostic = tick + (stalled ? 35 : 15);
    }

    private boolean friendlyInLane(Vec3 start, Vec3 end) {
        AxisAlignedBB search = AxisAlignedBB.getBoundingBox(Math.min(start.xCoord, end.xCoord),
                Math.min(start.yCoord, end.yCoord), Math.min(start.zCoord, end.zCoord),
                Math.max(start.xCoord, end.xCoord), Math.max(start.yCoord, end.yCoord),
                Math.max(start.zCoord, end.zCoord)).expand(0.9, 0.9, 0.9);
        for (Object entry : shooter.worldObj.getEntitiesWithinAABB(EntityLivingBase.class, search)) {
            EntityLivingBase entity = (EntityLivingBase)entry;
            if (entity == shooter || entity == target || !entity.isEntityAlive()
                    || (!((IFF)shooter).is_this_entity_friend(entity) && !shooter.isOnSameTeam(entity))) continue;
            AxisAlignedBB hitBox = entity.boundingBox.expand(0.30, 0.24, 0.30);
            if (hitBox.isVecInside(start) || hitBox.calculateIntercept(start, end) != null) return true;
        }
        return false;
    }

    private void cancelTrigger(NBTTagCompound tag) {
        tag.setBoolean("IsTriggered", false);
        tag.setBoolean("TriggerBacked", false);
        tag.setBoolean("Bursting", false);
        burstRemaining = 0;
    }

    @Override
    public void resetTask() {
        if (weapon != null && weapon.hasTagCompound()) cancelTrigger(weapon.getTagCompound());
        shooter.getEntityData().setBoolean("HMGisUsingItem", false);
        shooter.setSneaking(false);
        ((IGVCmob)shooter).setAimPos(null);
        movement.stop();
        weapon = null;
        weaponUser = null;
    }
}
