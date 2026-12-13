package hmggvcmob.military;

import hmggvcmob.world.WorldSavedData_Flag;
import hmggvcmob.entity.util.MoveToPositionMng;
import net.minecraft.pathfinding.PathEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityCreature;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.EntityAISwimming;
import net.minecraft.entity.ai.EntityAIWatchClosest;
import net.minecraft.entity.monster.IMob;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import java.util.UUID;

public final class EntityCivilian extends EntityCreature {
    private UUID settlement;
    private int slot;
    private int nextMove;
    private Entity recentAttacker;
    private int dangerUntil;
    private boolean checkSavedClimate;
    private boolean placedFromEgg;

    public EntityCivilian(World world) {
        super(world);
        setSize(.58F, 1.78F);
        getNavigator().setAvoidsWater(true);
        tasks.addTask(0, new EntityAISwimming(this));
        tasks.addTask(1, new EntityAIWatchClosest(this, EntityPlayer.class, 5F));
    }

    @Override protected void entityInit() {
        super.entityInit();
        dataWatcher.addObject(24, "");
        dataWatcher.addObject(25, 0);
        dataWatcher.addObject(26, "resident");
        dataWatcher.addObject(27, 0);
    }

    @Override protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(16);
        getEntityAttribute(SharedMonsterAttributes.movementSpeed).setBaseValue(.27);
        getEntityAttribute(SharedMonsterAttributes.followRange).setBaseValue(16);
    }

    @Override public boolean isAIEnabled() { return true; }
    @Override protected boolean canDespawn() { return false; }
    @Override public boolean canPickUpLoot() { return false; }
    @Override public boolean attackEntityAsMob(Entity target) { return false; }
    @Override public boolean isChild() { return category() >= 2; }
    @Override public float getEyeHeight() { return isChild() ? 1.03F : 1.60F; }

    public String faction() { return dataWatcher.getWatchableObjectString(24); }
    public int category() { return dataWatcher.getWatchableObjectInt(25) & 3; }
    public int face() { return dataWatcher.getWatchableObjectInt(25) >> 2 & 7; }
    public int wardrobe() { return dataWatcher.getWatchableObjectInt(25) >> 5 & 1; }
    public int climate() { return dataWatcher.getWatchableObjectInt(25) >> 6 & 7; }
    public int appearanceDetails() { return dataWatcher.getWatchableObjectInt(25) >>> 9; }
    public String occupation() { return dataWatcher.getWatchableObjectString(26); }
    public int wardrobeContext() { return dataWatcher.getWatchableObjectInt(27); }
    UUID settlement() { return settlement; }
    int slot() { return slot; }

    Occupation home() { return settlement == null ? null : WorldSavedData_Flag.get(worldObj).byId(settlement); }

    void assign(Occupation post, int residentSlot, int category) {
        settlement = post.id;
        slot = residentSlot;
        dataWatcher.updateObject(24, post.civilization());
        int identity = getUniqueID().hashCode();
        dataWatcher.updateObject(25, category | (identity & 15) << 2 | homeClimate(post) << 6
                | FactionUniforms.appearanceDetails(getUniqueID()) << 9);
        dataWatcher.updateObject(26, category >= 2 ? "child" : adultOccupation(post, residentSlot));
        dataWatcher.updateObject(27, NpcAppearance.atHome(worldObj, post, getUniqueID()));
        resize();
        setCustomNameTag(MilitaryQuests.providerName(this));
        setHome(post);
    }

    void placeFromEgg(String faction, int category) {
        placedFromEgg = true;
        dataWatcher.updateObject(24, faction);
        dataWatcher.updateObject(25, category | (getUniqueID().hashCode() & 7) << 2
                | FactionUniforms.appearanceDetails(getUniqueID()) << 9);
        dataWatcher.updateObject(26, category >= 2 ? "child" : "resident");
        dataWatcher.updateObject(27, NpcAppearance.atPosition(this));
        resize();
    }

    private int homeClimate(Occupation post) {
        String biome = MilitarySites.biome(worldObj, post.flagPos[0], post.flagPos[2]);
        return FactionUniforms.climate(biome);
    }

    private static String adultOccupation(Occupation post, int slot) {
        switch (CivilianPopulation.layout(post)) {
            case "FARM": return "farmer";
            case "FORWARD_BASE": case "DEPOT": return "worker";
            case "MARKET": case "SUPPLY_TOWN": return (slot & 1) == 0 ? "shopkeeper" : "worker";
            case "URBAN_DISTRICT":
                switch ((slot + slot / 6) % 6) {
                    case 0: return "shopkeeper";
                    case 1: return "mechanic";
                    case 4: return "worker";
                    case 5: return "professional";
                    default: return "resident";
                }
            case "REGIONAL_TOWN":
                if (slot % 5 == 0) return "shopkeeper";
                if (slot % 5 == 1) return "worker";
                if (slot % 5 == 4) return "farmer";
                return "resident";
            default: return "resident";
        }
    }

    private void setHome(Occupation post) {
        setHomeArea(post.flagPos[0], post.flagPos[1], post.flagPos[2], Math.max(8, post.footprint + 3));
    }

    private void resize() {
        float size = isChild() ? .44F : .58F;
        float height = isChild() ? 1.31F : 1.78F;
        if (width != size || this.height != height) setSize(size, height);
    }

    @Override public boolean interact(EntityPlayer player) {
        if (!worldObj.isRemote) {
            NpcDialogue.speak(player, this);
            if (!player.isSneaking()) MilitaryQuests.open(this, player);
        }
        return true;
    }

    @Override public boolean attackEntityFrom(DamageSource source, float amount) {
        boolean hurt = super.attackEntityFrom(source, amount);
        if (hurt && !worldObj.isRemote) {
            recentAttacker = source.getEntity();
            dangerUntil = ticksExisted + 140;
            nextMove = ticksExisted;
        }
        return hurt;
    }

    @Override public void onDeath(DamageSource source) {
        if (!worldObj.isRemote && !placedFromEgg) CivilianPopulation.died(this);
        super.onDeath(source);
    }

    @Override public void onLivingUpdate() {
        resize();
        if (!worldObj.isRemote && !placedFromEgg && isEntityAlive() && (ticksExisted + getEntityId()) % 20 == 0) {
            Occupation post = home();
            Occupation.CivilianSlot record = post == null ? null : post.civilians.get(slot);
            if (record == null || !getUniqueID().equals(record.entity)) {
                setDead();
                return;
            }
            if (checkSavedClimate) {
                // Older saves stored several biome aliases as plains. Recheck after the home record loads.
                checkSavedClimate = false;
                int climate = homeClimate(post);
                if (climate != 0) dataWatcher.updateObject(25, dataWatcher.getWatchableObjectInt(25) | climate << 6);
            }
            if (wardrobeContext() == 0) dataWatcher.updateObject(27, NpcAppearance.atHome(worldObj, post, getUniqueID()));
            if (!hasHome()) setHome(post);
            if (worldObj.getClosestPlayer(posX, posY, posZ, 64) != null) moveAround(post);
        }
        super.onLivingUpdate();
    }

    boolean inDanger() { return ticksExisted < dangerUntil; }

    private void moveAround(Occupation post) {
        PathEntity pathInUse = getNavigator().getPath();
        if (pathInUse != null && !pathInUse.isFinished() && MoveToPositionMng.unsafeSegment(this, pathInUse.getPosition(this))) {
            getNavigator().clearPathEntity();
            getMoveHelper().setMoveTo(posX, boundingBox.minY, posZ, 0);
            nextMove = ticksExisted;
        }
        Entity threat = nearestThreat();
        if (threat != null) dangerUntil = ticksExisted + 100;
        boolean night = !worldObj.isDaytime();
        boolean hiding = night || inDanger() || post.attacked || MilitaryRelations.atWar(faction(), post.faction());
        if (threat == null && ticksExisted < nextMove) return;
        nextMove = ticksExisted + (hiding ? 35 : 75 + rand.nextInt(85));
        int x = MathHelper.floor_double(posX), y = MathHelper.floor_double(posY), z = MathHelper.floor_double(posZ);
        if (hiding && threat == null && !worldObj.canBlockSeeTheSky(x, y, z)) {
            getNavigator().clearPathEntity();
            return;
        }
        ChunkCoordinates spot = destination(hiding ? post.civilianShelters : post.civilianActivities, threat, hiding);
        if (spot == null && hiding && threat != null) spot = destination(post.civilianActivities, threat, false);
        if (spot == null) spot = nearbyDestination(post, x, y, z, threat, hiding && threat == null);
        if (spot == null || !worldObj.checkChunksExist(Math.min(x, spot.posX) - 10, y - 4, Math.min(z, spot.posZ) - 10,
                Math.max(x, spot.posX) + 10, y + 5, Math.max(z, spot.posZ) + 10)) {
            if (hiding) getNavigator().clearPathEntity();
            return;
        }
        PathEntity path = MoveToPositionMng.safePath(this, spot.posX, spot.posY, spot.posZ, 16);
        getNavigator().setPath(path, threat == null ? .72 : 1.25);
    }

    private Entity nearestThreat() {
        Entity nearest = null;
        double distance = 12 * 12;
        if (!inDanger() || recentAttacker != null && !recentAttacker.isEntityAlive()) recentAttacker = null;
        for (Object value : worldObj.getEntitiesWithinAABB(EntityLivingBase.class, boundingBox.expand(12, 5, 12))) {
            EntityLivingBase entity = (EntityLivingBase)value;
            if (entity == this || !entity.isEntityAlive()) continue;
            double candidate = getDistanceSqToEntity(entity);
            if (candidate >= distance || !dangerous(entity) || !getEntitySenses().canSee(entity)) continue;
            nearest = entity;
            distance = candidate;
        }
        return nearest;
    }

    private boolean dangerous(EntityLivingBase entity) {
        if (entity == recentAttacker || entity instanceof IMob) return true;
        if (entity instanceof EntityCivilian) return false;
        if (entity instanceof EntityPlayer) return MilitaryRelations.hostileToPlayer(entity.getUniqueID(), faction());
        String armed = MilitaryRelations.faction(entity);
        return MilitaryRelations.atWar(faction(), armed) || entity instanceof EntityLiving
                && ((EntityLiving)entity).getAttackTarget() != null && getDistanceSqToEntity(entity) < 64;
    }

    private ChunkCoordinates destination(int[] points, Entity threat, boolean shelter) {
        if (points.length == 0) return null;
        int size = points.length / 3;
        int start = rand.nextInt(size);
        ChunkCoordinates best = null;
        double farthest = threat == null ? 0 : getDistanceSqToEntity(threat) + 4;
        for (int i = 0; i < size; i++) {
            int index = (start + i) % size * 3;
            int x = points[index], y = points[index + 1], z = points[index + 2];
            if (getDistanceSq(x + .5, y, z + .5) < 4 || !safe(x, y, z, shelter)) continue;
            if (threat == null) return new ChunkCoordinates(x, y, z);
            double distance = threat.getDistanceSq(x + .5, y, z + .5);
            if (distance > farthest) {
                farthest = distance;
                best = new ChunkCoordinates(x, y, z);
            }
        }
        return best;
    }

    private ChunkCoordinates nearbyDestination(Occupation post, int x, int y, int z, Entity threat, boolean shelter) {
        int[] candidates = new int[24];
        for (int i = 0; i < candidates.length; i += 3) {
            int cx = x + rand.nextInt(15) - 7, cz = z + rand.nextInt(15) - 7;
            if (Math.abs(cx - post.flagPos[0]) > post.footprint + 3 || Math.abs(cz - post.flagPos[2]) > post.footprint + 3) continue;
            candidates[i] = cx;
            candidates[i + 2] = cz;
            for (int dy : new int[]{0, 1, -1, -2, 2}) if (safe(cx, y + dy, cz, shelter)) {
                candidates[i + 1] = y + dy;
                break;
            }
        }
        return destination(candidates, threat, shelter);
    }

    private boolean safe(int x, int y, int z, boolean shelter) {
        return CivilianPopulation.standing(worldObj, x, y, z) && (!shelter || !worldObj.canBlockSeeTheSky(x, y, z));
    }

    @Override public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        if (placedFromEgg) tag.setBoolean("PlacedFromEgg", true);
        if (settlement != null) tag.setString("Settlement", settlement.toString());
        tag.setInteger("CivilianSlot", slot);
        tag.setString("Civilization", faction());
        tag.setInteger("Appearance", dataWatcher.getWatchableObjectInt(25));
        tag.setInteger(NpcAppearance.TAG, wardrobeContext());
        tag.setString("Occupation", occupation());
    }

    @Override public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        placedFromEgg = tag.getBoolean("PlacedFromEgg");
        settlement = MilitaryEconomy.parseUuid(tag.getString("Settlement"));
        slot = tag.getInteger("CivilianSlot");
        dataWatcher.updateObject(24, tag.getString("Civilization"));
        dataWatcher.updateObject(25, (tag.getInteger("Appearance") & 511)
                | FactionUniforms.appearanceDetails(getUniqueID()) << 9);
        checkSavedClimate = climate() == 0;
        dataWatcher.updateObject(26, tag.getString("Occupation"));
        dataWatcher.updateObject(27, tag.getInteger(NpcAppearance.TAG));
        resize();
    }

    @Override protected String getLivingSound() { return NpcVoice.IDLE; }
    @Override protected String getHurtSound() { return NpcVoice.HURT; }
    @Override protected String getDeathSound() { return NpcVoice.DEATH; }

}
