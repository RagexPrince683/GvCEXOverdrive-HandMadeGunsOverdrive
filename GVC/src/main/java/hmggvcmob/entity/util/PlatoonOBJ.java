package hmggvcmob.entity.util;

import handmadeguns.entity.IFF;
import handmadevehicle.entity.parts.Modes;
import hmggvcmob.entity.IGVCmob;
import hmggvcmob.entity.IPlatoonable;
import hmggvcmob.entity.friend.EntityPMCBase;
import hmggvcmob.military.EntityMilitaryUnit;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.WorldSavedData;

import javax.vecmath.Vector3d;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class PlatoonOBJ {
    public static final int MAX_MEMBERS = 8;
    private static final double SPACING = 2.4;
    private static final String SAVE_KEY = "GVCPlatoon";

    private final UUID id;
    private final Set<UUID> members = new HashSet<>();
    private final List<EntityAndPos> loadedMembers = new ArrayList<>();
    private final Data data;
    private final SquadSightings sightings = new SquadSightings();
    public EntityAndPos leader;
    private UUID leaderId;
    private UUID managedOwner, appointedLeader, designatedTarget;
    private int designatedEntityId = -1;
    private long nextTargetLookup;
    private boolean ceaseFire;
    private Formation formation = Formation.DOUBLE_COLUMN;
    private int leaderRank, capacity = MAX_MEMBERS, patrolCapacity;
    private UUID playerId;
    private String legacyPlayerName;
    private UUID headingPlayer;
    private final Vector3d lastFollowPosition = new Vector3d();
    private boolean followingOnFoot, followingSprintingPlayer;
    private long nextUpdate;
    private boolean scheduled;
    private final Vector3d patrolOrigin = new Vector3d();
    private boolean patrolOutbound = true;
    private int areaPatrolRadius;
    private boolean currentCamp;
    private final Vector3d heading = new Vector3d();
    private boolean hasHeading;
    private long routingUntil, recentLossUntil;
    private int recentLosses;
    private int threatId = -1;
    private long threatUntil;

    @Deprecated public Modes platoonMode = Modes.Wait;
    private PlatoonOrder currentOrder = PlatoonOrder.Wait;
    public final Vector3d PlatoonTargetPos = new Vector3d();

    private PlatoonOBJ(Data data, UUID id) {
        this.data = data;
        this.id = id;
    }

    public static PlatoonOBJ create(EntityLiving owner) {
        return create(owner, UUID.randomUUID());
    }

    public static PlatoonOBJ managed(EntityLiving member, UUID id, UUID owner) {
        PlatoonOBJ squad = find(member.worldObj, id);
        if (squad == null) {
            squad = create(member, id);
            squad.managedOwner = owner;
        }
        if (!owner.equals(squad.managedOwner)) throw new IllegalStateException("Unexpected managed platoon owner");
        return squad;
    }

    private static PlatoonOBJ create(EntityLiving owner, UUID id) {
        Data data = Data.get(owner.worldObj);
        PlatoonOBJ platoon = new PlatoonOBJ(data, id);
        platoon.PlatoonTargetPos.set(owner.posX, owner.boundingBox.minY, owner.posZ);
        platoon.patrolOrigin.set(platoon.PlatoonTargetPos);
        data.platoons.put(platoon.id, platoon);
        data.markDirty();
        return platoon;
    }

    public static void save(EntityLiving member, NBTTagCompound tag) {
        PlatoonOBJ platoon = ((IPlatoonable)member).getPlatoon();
        if (platoon != null) tag.setString(SAVE_KEY, platoon.id.toString());
        else if (member.getEntityData().hasKey(SAVE_KEY)) {
            tag.setString(SAVE_KEY, member.getEntityData().getString(SAVE_KEY));
        }
    }

    public static void read(EntityLiving member, NBTTagCompound tag) {
        if (tag.hasKey(SAVE_KEY)) member.getEntityData().setString(SAVE_KEY, tag.getString(SAVE_KEY));
        if (tag.getIntArray("platoonTargetPos").length == 3) {
            member.getEntityData().setIntArray("platoonTargetPos", tag.getIntArray("platoonTargetPos"));
        }
    }

    public static boolean pending(EntityLiving member) {
        return member.getEntityData().hasKey(SAVE_KEY) || member.getEntityData().hasKey("platoonTargetPos");
    }

    public void unloadMember(EntityLiving member) {
        member.getEntityData().setString(SAVE_KEY, id.toString());
        removeMember(member, false);
    }

    public static void forgetSavedMember(EntityLiving member) {
        NBTTagCompound tag = member.getEntityData();
        PlatoonOBJ saved = find(member.worldObj, parseId(tag.getString(SAVE_KEY)));
        if (saved != null) saved.removeUnloadedMember(member.getUniqueID());
        tag.removeTag(SAVE_KEY);
        tag.removeTag("platoonTargetPos");
    }

    public void removeUnloadedMember(UUID id) {
        if (id == null || loadedMembers.stream().anyMatch(member -> id.equals(member.entity.getUniqueID()))) return;
        removeSavedMember(id);
    }

    public static void restore(EntityLiving member) {
        IPlatoonable unit = (IPlatoonable)member;
        if (unit.getPlatoon() != null || !pending(member)) return;
        NBTTagCompound tag = member.getEntityData();
        UUID id = parseId(tag.getString(SAVE_KEY));
        PlatoonOBJ platoon = id == null ? null : Data.get(member.worldObj).platoons.get(id);
        int[] oldPosition = tag.getIntArray("platoonTargetPos");
        tag.removeTag(SAVE_KEY);
        tag.removeTag("platoonTargetPos");
        if (platoon != null && platoon.members.contains(member.getUniqueID())) {
            unit.setPlatoon(platoon);
        } else if (oldPosition.length == 3) {
            // Older saves did not store that unit's squad ID. Use its saved order without
            // merging neighboring squads just because they were moving toward the same flag.
            platoon = create(member);
            unit.setPlatoon(platoon);
            platoon.order(PlatoonOrder.Go, oldPosition[0] + 0.5, oldPosition[1], oldPosition[2] + 0.5);
            if (member instanceof EntityPMCBase) {
                String name = ((EntityPMCBase)member).leaderEntity_name;
                if (name != null && !name.isEmpty()) {
                    platoon.legacyPlayerName = name;
                    platoon.setOrder(PlatoonOrder.Follow);
                }
            }
        }
    }

    public boolean hasRoom() {
        return members.size() < (patrolCapacity > 0 ? patrolCapacity : capacity);
    }

    public void setPatrolCapacity(int limit) {
        patrolCapacity = limit;
        data.markDirty();
    }

    public int size() {
        return members.size();
    }

    public UUID id() {
        return id;
    }

    public UUID leaderId() {
        return leaderId;
    }

    public UUID managedOwner() {
        return managedOwner;
    }

    public boolean allMembersMatch(java.util.function.Predicate<UUID> test) {
        return members.stream().allMatch(test);
    }

    public boolean allLoadedMembersMatch(java.util.function.Predicate<EntityLiving> test) {
        return loadedMembers.size() == members.size() && loadedMembers.stream().allMatch(member -> test.test(member.entity));
    }

    public void forgetUnloadedMembers(java.util.function.Predicate<UUID> keep) {
        if (managedOwner == null || !members.removeIf(id -> !keep.test(id)
                && loadedMembers.stream().noneMatch(member -> id.equals(member.entity.getUniqueID())))) return;
        if (!members.contains(leaderId)) {
            leaderId = null;
            leaderRank = 0;
            leader = null;
            electLeader();
        }
        if (!members.contains(appointedLeader)) appointedLeader = null;
        data.markDirty();
    }

    public void setAppointedLeader(UUID selected) {
        if (java.util.Objects.equals(appointedLeader, selected)) return;
        appointedLeader = selected;
        leader = null;
        electLeader();
        scheduled = false;
        data.markDirty();
    }

    public static PlatoonOBJ find(World world, UUID id) {
        return id == null ? null : Data.get(world).platoons.get(id);
    }

    public void addMember(EntityLiving entity) {
        for (EntityAndPos member : loadedMembers) {
            if (member.entity == entity) return;
        }
        if (members.add(entity.getUniqueID())) data.markDirty();
        EntityAndPos member = new EntityAndPos(entity);
        loadedMembers.add(member);
        ((IPlatoonable)entity).setPosObj(member);
        int rank = entity instanceof EntityPMCBase ? ((EntityPMCBase)entity).commandRank() : 0;
        if (entity.getUniqueID().equals(appointedLeader) || appointedLeader == null
                && (entity.getUniqueID().equals(leaderId) || leaderId == null || rank > leaderRank)) appoint(member);
        else if (leader == null) electLeader();
        scheduled = false;
    }

    public void removeMember(EntityLiving entity, boolean permanent) {
        loadedMembers.removeIf(member -> member.entity == entity);
        if (permanent) removeSavedMember(entity.getUniqueID());
        if (leader != null && leader.entity == entity) leader = null;
        if (leader == null && !loadedMembers.isEmpty()) electLeader();
        else if (leader != null && leaderId == null) appoint(leader);
        scheduled = false;
    }

    private void removeSavedMember(UUID member) {
        if (!members.remove(member)) return;
        if (member.equals(appointedLeader)) appointedLeader = null;
        if (member.equals(leaderId)) {
            leaderId = null;
            leaderRank = 0;
            capacity = MAX_MEMBERS;
            leader = null;
            electLeader();
        }
        if (members.isEmpty()) data.platoons.remove(id);
        scheduled = false;
        data.markDirty();
    }

    private void electLeader() {
        for (EntityAndPos member : loadedMembers) {
            if (!member.entity.isEntityAlive()) continue;
            if (member.entity.getUniqueID().equals(appointedLeader != null ? appointedLeader : leaderId)) {
                leader = member;
                return;
            }
            if (leader == null || rank(member) > rank(leader)) leader = member;
        }
        if (leaderId == null && leader != null) appoint(leader);
    }

    private int rank(EntityAndPos member) {
        return member.entity instanceof EntityPMCBase ? ((EntityPMCBase)member.entity).commandRank() : 0;
    }

    private void appoint(EntityAndPos member) {
        leader = member;
        UUID selected = member.entity.getUniqueID();
        int rank = rank(member);
        int limit = member.entity instanceof EntityPMCBase ? ((EntityPMCBase)member.entity).commandSize() : MAX_MEMBERS;
        if (selected.equals(leaderId) && leaderRank == rank && capacity == limit) return;
        leaderId = selected;
        leaderRank = rank;
        capacity = limit;
        data.markDirty();
    }

    public PlatoonOrder getOrder() {
        // Preserve writes by callers of the old GVC field and Hasmode interface.
        if (platoonMode != currentOrder.legacyMode) {
            setOrder(PlatoonOrder.fromLegacy(platoonMode));
            platoonMode = currentOrder.legacyMode;
        }
        return currentOrder;
    }

    public void setMode(Modes mode) {
        setOrder(PlatoonOrder.fromLegacy(mode));
    }

    public void setOrder(PlatoonOrder order) {
        platoonMode = order.legacyMode;
        if (currentOrder == order) return;
        currentOrder = order;
        for (EntityAndPos member : loadedMembers) member.nextDefenseMove = 0;
        scheduled = false;
        data.markDirty();
    }

    public void order(Modes mode, double x, double y, double z) {
        order(PlatoonOrder.fromLegacy(mode), x, y, z);
    }

    public void order(PlatoonOrder mode, double x, double y, double z) {
        order(mode, x, y, z, null);
    }

    public void order(PlatoonOrder mode, double x, double y, double z, UUID target) {
        if (getOrder() == mode && PlatoonTargetPos.x == x && PlatoonTargetPos.y == y
                && PlatoonTargetPos.z == z && java.util.Objects.equals(designatedTarget, target)) return;
        if (mode == PlatoonOrder.Patrol && leader != null) {
            patrolOrigin.set(leader.entity.posX, leader.entity.boundingBox.minY, leader.entity.posZ);
            patrolOutbound = true;
        }
        playerId = null;
        legacyPlayerName = null;
        designatedTarget = target;
        designatedEntityId = -1;
        nextTargetLookup = 0;
        areaPatrolRadius = 0;
        if (mode == PlatoonOrder.Defend && currentOrder == mode) {
            for (EntityAndPos member : loadedMembers) member.nextDefenseMove = 0;
        }
        PlatoonTargetPos.set(x, y, z);
        setOrder(mode);
        scheduled = false;
        data.markDirty();
    }

    public void designate(EntityLivingBase target) {
        if (target != null && target.getUniqueID().equals(designatedTarget)) designatedEntityId = target.getEntityId();
    }

    public void areaPatrol(double x, double y, double z, int radius) {
        order(PlatoonOrder.Patrol, x, y, z);
        patrolOrigin.set(x, y, z);
        areaPatrolRadius = radius;
        scheduled = false;
        data.markDirty();
    }

    public int areaPatrolRadius() { return getOrder() == PlatoonOrder.Patrol ? areaPatrolRadius : 0; }

    public Vector3d patrolWaypoint(World world) {
        return areaPatrolRadius() == 0 ? groundOrderPosition(world) : new Vector3d(PlatoonTargetPos);
    }

    public void follow(EntityPlayer player) {
        playerId = player.getUniqueID();
        legacyPlayerName = null;
        headingPlayer = null;
        designatedTarget = null;
        setOrder(PlatoonOrder.Follow);
        scheduled = false;
        data.markDirty();
    }

    public boolean hasCurrentCamp() {
        return currentCamp;
    }

    public void setCurrentCamp(boolean currentCamp) {
        this.currentCamp = currentCamp;
        data.markDirty();
    }

    public boolean allowsEngagement(EntityLivingBase target) {
        if (ceaseFire || isRouting(target.worldObj.getTotalWorldTime())) return false;
        if (getOrder() == PlatoonOrder.Defend) {
            int radius = hmggvcmob.military.MilitaryConfig.infantryDefenseRadius + 10;
            return horizontalDistance(target, PlatoonTargetPos) <= radius * radius;
        }
        if (areaPatrolRadius() > 0) {
            int radius = areaPatrolRadius + 8;
            return horizontalDistance(target, patrolOrigin) <= radius * radius;
        }
        return true;
    }

    public boolean ceasesFire() { return ceaseFire; }

    public void observe(EntityLiving observer, EntityLivingBase contact, net.minecraft.entity.Entity position) {
        if (!observer.worldObj.isRemote && contact.isEntityAlive() && observer.worldObj == contact.worldObj
                && ((IPlatoonable)observer).getPlatoon() == this) sightings.observe(observer, contact, position);
    }

    public List<SquadSightings.Report> nearbySightings(EntityLiving receiver) {
        return sightings.nearby(receiver, this);
    }

    public void reportThreat(EntityLivingBase attacker, long now) {
        threatId = attacker.getEntityId();
        threatUntil = now + 140;
    }

    public EntityLivingBase recentThreat(World world) {
        if (world.getTotalWorldTime() >= threatUntil) return null;
        net.minecraft.entity.Entity entity = world.getEntityByID(threatId);
        return entity instanceof EntityLivingBase && entity.isEntityAlive() ? (EntityLivingBase)entity : null;
    }

    public void reportCasualty(EntityLiving member) {
        if (!members.contains(member.getUniqueID())) return;
        long now = member.worldObj.getTotalWorldTime();
        if (now >= recentLossUntil) recentLosses = 0;
        recentLossUntil = now + 240;
        recentLosses++;
        scheduled = false;
    }

    public boolean isRouting(long now) { return now < routingUntil; }

    private void updateMorale(World world, long now) {
        if (recentThreat(world) == null || isRouting(now)) return;
        int living = 0;
        double health = 0;
        for (EntityAndPos member : loadedMembers) {
            if (!member.entity.isEntityAlive()) continue;
            living++;
            health += member.entity.getHealth() / Math.max(1F, member.entity.getMaxHealth());
        }
        int losses = now < recentLossUntil ? recentLosses : 0;
        int survivors = Math.max(living, members.size() - (loadedMembers.size() - living));
        if (losses >= 2 && survivors * 2 <= losses || living > 0 && living == survivors && health / living <= .25) {
            routingUntil = now + 180;
        }
    }

    private void holdDefensePositions() {
        for (EntityAndPos member : loadedMembers) {
            EntityLiving soldier = member.entity;
            Vector3d post = soldier instanceof hmggvcmob.military.EntityMilitaryUnit
                    ? ((hmggvcmob.military.EntityMilitaryUnit)soldier).defensivePost() : null;
            Vector3d anchor = post == null ? PlatoonTargetPos : post;
            int radius = post == null ? hmggvcmob.military.MilitaryConfig.infantryDefenseRadius : 2;
            if (horizontalDistance(soldier, anchor) > radius * radius
                    || Math.abs(soldier.boundingBox.minY - anchor.y) > (post == null ? 5 : 1.05)) {
                member.set(anchor.x, anchor.y, anchor.z);
                continue;
            }
            int now = soldier.ticksExisted;
            if (soldier.getAttackTarget() != null) {
                member.set(soldier.posX, soldier.boundingBox.minY, soldier.posZ);
                continue;
            }
            if (now < member.nextDefenseMove) continue;
            member.nextDefenseMove = now + 55 + soldier.getRNG().nextInt(65);
            Vector3d next = MoveToPositionMng.walkPoint(soldier, anchor, post == null ? 3 : 1, radius, post == null ? 3 : 0);
            if (next != null) member.set(next.x, next.y, next.z);
            else member.set(anchor.x, anchor.y, anchor.z);
        }
    }

    public void setCeaseFire(boolean value) {
        ceaseFire = value;
        if (value) for (EntityAndPos member : loadedMembers) member.entity.setAttackTarget(null);
        data.markDirty();
    }

    public void setFormation(Formation value) {
        formation = value;
        scheduled = false;
        data.markDirty();
    }

    public enum Formation { DOUBLE_COLUMN, LINE, COLUMN, LOOSE }

    private final Vector3d siegeObjective = new Vector3d();
    private long siegeObjectiveUntil;

    public void siegeObjective(double x, double y, double z, long until) {
        if (managedOwner != null || ceasesFire()) return;
        siegeObjective.set(x, y, z);
        siegeObjectiveUntil = until;
    }

    public Vector3d groundOrderPosition(net.minecraft.world.World world) {
        switch (getOrder()) {
            case Follow:
                EntityPlayer player = playerId == null ? null : world.func_152378_a(playerId);
                return player != null && player.isEntityAlive() ? new Vector3d(player.posX, player.boundingBox.minY, player.posZ) : null;
            case Patrol:
                return new Vector3d(areaPatrolRadius > 0 || !patrolOutbound ? patrolOrigin : PlatoonTargetPos);
            default:
                return new Vector3d(PlatoonTargetPos);
        }
    }

    public boolean followingOnFoot() { return followingOnFoot; }

    public boolean followingSprintingPlayer() { return followingSprintingPlayer; }

    public EntityLivingBase designatedContact(net.minecraft.world.World world) {
        net.minecraft.entity.Entity entry = designatedTarget == null ? null : world.getEntityByID(designatedEntityId);
        return entry instanceof EntityLivingBase && designatedTarget.equals(entry.getUniqueID()) ? (EntityLivingBase)entry : null;
    }

    public boolean hasDesignatedContact() { return designatedTarget != null; }

    public void update(EntityLiving caller) {
        PlatoonOrder order = getOrder();
        long tick = caller.worldObj.getTotalWorldTime();
        if (scheduled && tick < nextUpdate) return;
        scheduled = true;
        nextUpdate = tick + 10 + (id.hashCode() & 7);
        if (leader == null || !leader.entity.isEntityAlive()) {
            leader = null;
            electLeader();
        }
        if (leader == null) return;

        EntityLiving captain = leader.entity;
        boolean infantryFollow = order == PlatoonOrder.Follow && captain instanceof EntityMilitaryUnit;
        if (infantryFollow) nextUpdate = tick + 4 + (id.hashCode() & 1);
        updateMorale(captain.worldObj, tick);
        boolean assaultMove = tick < siegeObjectiveUntil && !isRouting(tick) && captain.ridingEntity == null
                && captain.getAttackTarget() == null && order != PlatoonOrder.Wait && order != PlatoonOrder.Land;
        followingOnFoot = false;
        followingSprintingPlayer = false;
        if (!assaultMove && order == PlatoonOrder.Defend) {
            holdDefensePositions();
            return;
        }
        boolean hold = order == PlatoonOrder.Wait || order == PlatoonOrder.Land || order == PlatoonOrder.Pause;
        Vector3d anchor = order == PlatoonOrder.Patrol && !patrolOutbound ? patrolOrigin : PlatoonTargetPos;
        if (order == PlatoonOrder.Attack && designatedTarget != null) {
            net.minecraft.entity.Entity registered = captain.worldObj.getEntityByID(designatedEntityId);
            EntityLivingBase marked = registered instanceof EntityLivingBase && designatedTarget.equals(registered.getUniqueID())
                    ? (EntityLivingBase) registered : null;
            if (marked == null && tick >= nextTargetLookup) {
                nextTargetLookup = tick + 100;
                for (Object entry : captain.worldObj.getEntitiesWithinAABB(EntityLivingBase.class, captain.boundingBox.expand(128, 40, 128))) {
                    EntityLivingBase entity = (EntityLivingBase) entry;
                    if (designatedTarget.equals(entity.getUniqueID())) {
                        marked = entity;
                        designatedEntityId = marked.getEntityId();
                        break;
                    }
                }
            }
            if (marked != null && marked.isEntityAlive() && !((IFF) captain).is_this_entity_friend(marked)) {
                for (SquadSightings.Report report : nearbySightings(captain)) {
                    if (report.target == marked.getEntityId()) anchor = new Vector3d(report.x, report.y, report.z);
                }
                if (captain.getAttackTarget() == marked && captain.getEntitySenses().canSee(marked)) {
                    anchor = new Vector3d(marked.posX, marked.boundingBox.minY, marked.posZ);
                }
            }
        }
        if (order == PlatoonOrder.Patrol && areaPatrolRadius > 0) {
            if (captain.ridingEntity != null) return;
            MoveToPositionMng movement = ((IGVCmob)captain).getMoveToPositionMng();
            if (horizontalDistance(captain, patrolOrigin) > areaPatrolRadius * areaPatrolRadius) {
                PlatoonTargetPos.set(patrolOrigin);
            } else if (horizontalDistance(captain, PlatoonTargetPos) < 25 || movement.isBlocked()) {
                Vector3d next = MoveToPositionMng.walkPoint(captain, patrolOrigin, areaPatrolRadius / 2, areaPatrolRadius, 5);
                if (next != null) PlatoonTargetPos.set(next);
            }
            anchor = PlatoonTargetPos;
        } else if (order == PlatoonOrder.Patrol && horizontalDistance(captain, anchor) < 9) {
            patrolOutbound = !patrolOutbound;
            anchor = patrolOutbound ? PlatoonTargetPos : patrolOrigin;
            data.markDirty();
        }
        if (order == PlatoonOrder.Follow) {
            EntityPlayer player = playerId == null ? null : caller.worldObj.func_152378_a(playerId);
            if (player == null && legacyPlayerName != null) {
                player = caller.worldObj.getPlayerEntityByName(legacyPlayerName);
                if (player != null) follow(player);
            }
            if (player == null || !player.isEntityAlive()) {
                hold = true;
                headingPlayer = null;
            } else {
                anchor = new Vector3d(player.posX, player.boundingBox.minY, player.posZ);
                if (infantryFollow && !assaultMove && player.ridingEntity == null && captain.ridingEntity == null) {
                    updateFollowHeading(player, anchor);
                    followingOnFoot = true;
                    followingSprintingPlayer = player.isSprinting();
                }
            }
        }

        if (assaultMove) {
            anchor = siegeObjective;
            hold = false;
        }
        double dx = anchor.x - captain.posX;
        double dz = anchor.z - captain.posZ;
        double length = Math.sqrt(dx * dx + dz * dz);
        if (length > 3 && !hold && !followingOnFoot) {
            heading.set(dx / length, 0, dz / length);
            hasHeading = true;
        } else if (!hasHeading) {
            double yaw = Math.toRadians(captain.renderYawOffset);
            heading.set(-Math.sin(yaw), 0, Math.cos(yaw));
            hasHeading = true;
        }
        double forwardX = heading.x;
        double forwardZ = heading.z;
        double stopRange = order == PlatoonOrder.Attack ? 4 : order == PlatoonOrder.Follow ? 5 : 2;
        boolean climbing = ((IGVCmob)captain).getMoveToPositionMng().isClimbing();
        if (followingOnFoot) {
            boolean sameLevel = Math.abs(anchor.y - captain.boundingBox.minY) < 1.1 && !climbing;
            double stride = sameLevel ? 3.1 : 0;
            leader.set(anchor.x - forwardX * stride, anchor.y, anchor.z - forwardZ * stride);
        } else if (hold || (length < stopRange && !climbing && Math.abs(anchor.y - captain.boundingBox.minY) < 1.1)) {
            leader.set(captain.posX, captain.boundingBox.minY, captain.posZ);
        } else {
            double offset = length < stopRange + 1 ? 0 : stopRange;
            leader.set(anchor.x - forwardX * offset, anchor.y, anchor.z - forwardZ * offset);
        }

        int slot = 0;
        for (EntityAndPos member : loadedMembers) {
            if (member == leader) continue;
            if (order == PlatoonOrder.Pause) {
                member.set(member.entity.posX, member.entity.boundingBox.minY, member.entity.posZ);
                continue;
            }
            int row = 1 + slot / 2;
            double side = (slot++ % 2 == 0 ? -1 : 1) * SPACING;
            EntityLiving soldier = member.entity;
            double behind = row * SPACING;
            if (formation == Formation.LINE) {
                behind = 0;
                side = (slot % 2 == 0 ? 1 : -1) * ((slot + 1) / 2) * SPACING;
            } else if (formation == Formation.COLUMN) {
                behind = slot * SPACING;
                side = 0;
            } else if (formation == Formation.LOOSE) {
                behind *= 1.7;
                side *= 1.7;
            }
            double x = captain.posX - forwardX * behind + forwardZ * side;
            double z = captain.posZ - forwardZ * behind - forwardX * side;
            if (((IGVCmob)soldier).getMoveToPositionMng().isBlocked()) {
                // A narrow entrance may not admit the formation abreast.
                x = captain.posX - forwardX * slot * 1.7;
                z = captain.posZ - forwardZ * slot * 1.7;
            }
            member.set(x, captain.boundingBox.minY, z);
        }

    }

    private void updateFollowHeading(EntityPlayer player, Vector3d anchor) {
        if (!player.getUniqueID().equals(headingPlayer) || !hasHeading) {
            double yaw = Math.toRadians(player.rotationYaw);
            heading.set(-Math.sin(yaw), 0, Math.cos(yaw));
            headingPlayer = player.getUniqueID();
            hasHeading = true;
        } else {
            double x = anchor.x - lastFollowPosition.x, z = anchor.z - lastFollowPosition.z;
            double distance = Math.hypot(x, z);
            if (distance > .35) heading.set(x / distance, 0, z / distance);
        }
        lastFollowPosition.set(anchor);
    }

    private static double horizontalDistance(net.minecraft.entity.Entity entity, Vector3d point) {
        double x = entity.posX - point.x;
        double z = entity.posZ - point.z;
        return x * x + z * z;
    }

    private static UUID parseId(String value) {
        if (value.isEmpty()) return null;
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    public static class Data extends WorldSavedData {
        private static final String NAME = "GVC_Platoons";
        private final Map<UUID, PlatoonOBJ> platoons = new HashMap<>();

        public Data(String name) {
            super(name);
        }

        private static Data get(World world) {
            Data data = (Data)world.perWorldStorage.loadData(Data.class, NAME);
            if (data == null) {
                data = new Data(NAME);
                world.perWorldStorage.setData(NAME, data);
            }
            return data;
        }

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            platoons.clear();
            NBTTagList list = tag.getTagList("Platoons", 10);
            for (int i = 0; i < list.tagCount(); i++) {
                NBTTagCompound entry = list.getCompoundTagAt(i);
                UUID id = parseId(entry.getString("Id"));
                if (id == null) continue;
                PlatoonOBJ squad = new PlatoonOBJ(this, id);
                squad.leaderId = parseId(entry.getString("Leader"));
                squad.managedOwner = parseId(entry.getString("ManagedOwner"));
                squad.appointedLeader = parseId(entry.getString("AppointedLeader"));
                squad.designatedTarget = parseId(entry.getString("DesignatedTarget"));
                squad.ceaseFire = entry.getBoolean("CeaseFire");
                int formation = entry.getInteger("Formation");
                if (formation >= 0 && formation < Formation.values().length) squad.formation = Formation.values()[formation];
                squad.leaderRank = entry.getInteger("LeaderRank");
                squad.patrolCapacity = entry.getInteger("PatrolCapacity");
                squad.capacity = entry.hasKey("Capacity") ? Math.max(1, Math.min(33, entry.getInteger("Capacity"))) : MAX_MEMBERS;
                squad.playerId = parseId(entry.getString("Player"));
                squad.legacyPlayerName = entry.hasKey("PlayerName") ? entry.getString("PlayerName") : null;
                PlatoonOrder order = PlatoonOrder.fromId(entry.getInteger("Mode"));
                if (order != null) {
                    squad.currentOrder = order;
                    squad.platoonMode = order.legacyMode;
                }
                squad.PlatoonTargetPos.set(entry.getDouble("X"), entry.getDouble("Y"), entry.getDouble("Z"));
                squad.patrolOrigin.set(entry.getDouble("PatrolX"), entry.getDouble("PatrolY"), entry.getDouble("PatrolZ"));
                squad.patrolOutbound = entry.getBoolean("Outbound");
                squad.areaPatrolRadius = MathHelper.clamp_int(entry.getInteger("AreaPatrolRadius"), 0, 112);
                squad.currentCamp = entry.getBoolean("Camp");
                NBTTagList roster = entry.getTagList("Members", 8);
                for (int j = 0; j < roster.tagCount() && j < (squad.managedOwner == null ? 33 : 64); j++) {
                    UUID member = parseId(roster.getStringTagAt(j));
                    if (member != null) squad.members.add(member);
                }
                if (!squad.members.isEmpty()) platoons.put(id, squad);
            }
        }

        @Override
        public void writeToNBT(NBTTagCompound tag) {
            NBTTagList list = new NBTTagList();
            for (PlatoonOBJ squad : platoons.values()) {
                NBTTagCompound entry = new NBTTagCompound();
                entry.setString("Id", squad.id.toString());
                if (squad.leaderId != null) entry.setString("Leader", squad.leaderId.toString());
                if (squad.managedOwner != null) entry.setString("ManagedOwner", squad.managedOwner.toString());
                if (squad.appointedLeader != null) entry.setString("AppointedLeader", squad.appointedLeader.toString());
                if (squad.designatedTarget != null) entry.setString("DesignatedTarget", squad.designatedTarget.toString());
                entry.setBoolean("CeaseFire", squad.ceaseFire);
                entry.setInteger("Formation", squad.formation.ordinal());
                entry.setInteger("LeaderRank", squad.leaderRank);
                entry.setInteger("PatrolCapacity", squad.patrolCapacity);
                entry.setInteger("Capacity", squad.capacity);
                if (squad.playerId != null) entry.setString("Player", squad.playerId.toString());
                if (squad.legacyPlayerName != null) entry.setString("PlayerName", squad.legacyPlayerName);
                entry.setInteger("Mode", squad.getOrder().id);
                entry.setDouble("X", squad.PlatoonTargetPos.x);
                entry.setDouble("Y", squad.PlatoonTargetPos.y);
                entry.setDouble("Z", squad.PlatoonTargetPos.z);
                entry.setDouble("PatrolX", squad.patrolOrigin.x);
                entry.setDouble("PatrolY", squad.patrolOrigin.y);
                entry.setDouble("PatrolZ", squad.patrolOrigin.z);
                entry.setBoolean("Outbound", squad.patrolOutbound);
                if (squad.areaPatrolRadius > 0) entry.setInteger("AreaPatrolRadius", squad.areaPatrolRadius);
                entry.setBoolean("Camp", squad.currentCamp);
                NBTTagList roster = new NBTTagList();
                for (UUID member : squad.members) roster.appendTag(new NBTTagString(member.toString()));
                entry.setTag("Members", roster);
                list.appendTag(entry);
            }
            tag.setTag("Platoons", list);
        }
    }
}
