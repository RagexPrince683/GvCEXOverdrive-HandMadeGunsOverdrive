
package hmggvcmob.military;

import handmadeguns.entity.NpcFirearmUser;
import handmadeguns.items.guns.HMGItem_Unified_Guns;
import hmggvcmob.camp.CampObj;
import hmggvcmob.entity.friend.GVCEntityPMC;
import hmggvcmob.entity.util.PlatoonOBJ;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.DamageSource;
import net.minecraft.world.World;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

public class EntityMilitaryUnit extends GVCEntityPMC implements NpcFirearmUser {
    private static final int FACTION = 29;
    private static final int COMMAND_OWNER = 30;
    private static final int GROUND_OPERATOR = 28, GROUND_AIM = 31;
    static final int NO_GROUND_AIM = Integer.MIN_VALUE;
    private static final UUID HUNGER = UUID.fromString("3474f71d-1f8f-478a-aba9-f28d24025dff");
    private UUID owner, post, releasedOwner;
    private boolean readReleasedOwner;
    private UUID territorialOwner;
    UUID patrolPocket;
    boolean regionalIrregular;
    long regionalKey, regionalExpiry;
    private static final int PORTRAIT = 25, APPEARANCE = 26, UNIFORM = 27;
    private UUID groundVehicle;
    private Entity lastGroundVehicle;
    private int groundSeat = -1;
    private boolean groundPassenger;
    private String vehicleQualification = "";
    private int tenure;
    private String presetId = "";
    private boolean previewPalette;
    private UnitPresets.Preset preset;
    private TroopSkill troopSkill;
    private boolean everOwned;
    int stationAimError;
    private ItemStack stowedWeapon;
    private boolean holdingSecondary, shortSupply, checkRegistration = true;
    private boolean returningRecruit;

    public EntityMilitaryUnit(World world) {
        super(world);
        canuseAlreadyPlacedGun = false;
        setCanPickUpLoot(false);
        for (int i = 0; i <= 4; i++) setEquipmentDropChance(i, 0);
        NpcDialogueAttention.addTask(this, 0);
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        dataWatcher.addObject(FACTION, "free_company");
        dataWatcher.addObject(COMMAND_OWNER, "");
        dataWatcher.addObject(GROUND_OPERATOR, (byte)0);
        dataWatcher.addObject(GROUND_AIM, NO_GROUND_AIM);
        dataWatcher.addObject(UNIFORM, 0);
        dataWatcher.addObject(APPEARANCE, (byte)0);
        dataWatcher.addObject(PORTRAIT, 0);
    }

    public void configure(UnitPresets.Preset definition, UUID owner, Occupation post) {
        configure(definition, owner, post, -1);
    }

    void configure(UnitPresets.Preset definition, UUID owner, Occupation post, int encounterDanger) {
        this.preset = definition;
        this.presetId = definition.id;
        troopSkill = TroopSkill.assign(definition, encounterDanger, getRNG());
        everOwned = owner != null || post != null && post.owner != null;
        this.owner = owner;
        if (owner != null) func_110163_bv();
        dataWatcher.updateObject(COMMAND_OWNER, owner == null ? "" : owner.toString());
        this.post = post == null ? null : post.id;
        this.tenure = post == null ? 0 : post.tenure;
        this.territorialOwner = post == null ? null : post.owner;
        dataWatcher.updateObject(FACTION, definition.faction);
        if (appearanceDetails() == 0) {
            dataWatcher.updateObject(PORTRAIT, NpcAppearance.portrait(getUniqueID(), definition.faction, true));
        }
        updateAppearance();
        setCustomNameTag(definition.name);
        getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(definition.health);
        getEntityAttribute(SharedMonsterAttributes.movementSpeed).setBaseValue(movespeed = definition.speed);
        getEntityAttribute(SharedMonsterAttributes.followRange).setBaseValue(definition.range * 1.25);
        setHealth(definition.health);
        definition.equipArmor(this);
        ItemStack primary = definition.primary(getRNG());
        stowedWeapon = definition.secondary(getRNG());
        if (encounterDanger >= 0) {
            stowedWeapon = null;
            boolean support = encounterDanger == 2 && "support".equals(definition.behavior);
            if (!RegionalForces.lightEncounterWeapon(primary, support)) {
                primary = WeaponCatalog.choose("", new String[]{"ASSAULT_RIFLE", "SHOTGUN", "SUBMACHINE_GUN"}, getRNG());
                if (!RegionalForces.lightEncounterWeapon(primary, false)) primary = null;
            }
        }
        ItemStack ammunition = UnitPresets.Preset.item(definition.ammunition);
        readyWeapon(primary, ammunition);
        readyWeapon(stowedWeapon, ammunition);
        setCurrentItemOrArmor(0, primary);
        if (primary == null && stowedWeapon != null) useSecondary(true);
    }

    private void readyWeapon(ItemStack weapon, ItemStack ammunition) {
        if (weapon == null) return;
        HMGItem_Unified_Guns gun = (HMGItem_Unified_Guns) weapon.getItem();
        gun.prepareNpcWeapon(weapon, worldObj, ammunition == null ? null : ammunition.getItem());
    }

    public UUID owner() {
        return owner;
    }

    UUID territorialOwner() { return territorialOwner; }
    public int uniform() { return dataWatcher.getWatchableObjectInt(UNIFORM) & 255; }
    public int uniformColor() { return dataWatcher.getWatchableObjectInt(UNIFORM) >>> 8; }
    public int appearance() { return dataWatcher.getWatchableObjectByte(APPEARANCE) & 7; }
    public int appearanceDetails() { return dataWatcher.getWatchableObjectInt(PORTRAIT) & NpcAppearance.PORTRAIT_MASK; }
    public int appearanceRank() { return dataWatcher.getWatchableObjectInt(PORTRAIT) >>> 24 & 15; }
    public boolean femaleAppearance() { return (dataWatcher.getWatchableObjectByte(APPEARANCE) & 64) != 0; }

    public int uniformRole() {
        return dataWatcher.getWatchableObjectByte(GROUND_OPERATOR) != 0 ? 4 : assignedUniformRole();
    }

    int assignedUniformRole() {
        return (dataWatcher.getWatchableObjectByte(APPEARANCE) >>> 3) & 7;
    }

    private void updateAppearance() {
        int role = 0;
        if (!vehicleQualification.isEmpty()) role = 4;
        else if (preset != null) {
            if (preset.rank > 0) role = 1;
            else switch (preset.classification) {
                case "rifleman": role = post == null ? 0 : 3; break;
                case "elite": case "special_forces": role = 5; break;
                case "veteran": role = 6; break;
                default: role = 2;
            }
        }
        int cut = FactionUniforms.femaleAppearance(getUniqueID()) ? 64 : 0;
        dataWatcher.updateObject(APPEARANCE, (byte)(cut | role << 3 | Math.floorMod(getUniqueID().hashCode(), 8)));
        int rank = preset == null ? 0 : preset.rank;
        dataWatcher.updateObject(PORTRAIT, appearanceDetails() | rank << 24);
    }


    void regional(long key, long expiry, UUID patron) {
        regionalKey = key;
        regionalExpiry = expiry;
        territorialOwner = patron;
        everOwned |= patron != null;
        updateUniform();
    }

    void updateUniform() {
        if (NpcAppearance.serviceContext(this) == 0 && post != null) {
            Occupation home = hmggvcmob.world.WorldSavedData_Flag.get(worldObj).byId(post);
            if (home != null) dataWatcher.updateObject(NpcAppearance.SERVICE_WATCHER,
                    NpcAppearance.atHome(worldObj, home, getUniqueID()));
        }
        NpcAppearance.initializeService(this);
        FieldAppearance.initializeUnit(this);
        int terrain = FactionUniforms.variant(MilitarySites.biome(worldObj,
                net.minecraft.util.MathHelper.floor_double(posX), net.minecraft.util.MathHelper.floor_double(posZ)), getUniqueID());
        UUID patron = territorialOwner == null ? owner : territorialOwner;
        int color = MilitaryRelations.INDEPENDENT.equals(faction()) ? TerritoryAtlas.powerColor(faction(), patron)
                : MilitaryRelations.secondaryColor(faction());
        dataWatcher.updateObject(UNIFORM, color << 8 | terrain);
    }

    void mobilize(EntityPlayer player) {
        everOwned = true;
        RegionalForces.untrack(this);
        regionalExpiry = 0;
        territorialOwner = null;
        post = null;
        owner = player.getUniqueID();
        func_110163_bv();
        dataWatcher.updateObject(COMMAND_OWNER, owner.toString());
        setPlatoon(PlatoonOBJ.create(this));
        getPlatoon().follow(player);
    }

    public boolean showsOrdersTo(UUID player, String allegiance) {
        return player.toString().equals(dataWatcher.getWatchableObjectString(COMMAND_OWNER))
                || !allegiance.isEmpty() && allegiance.equals(faction());
    }

    public String faction() {
        return dataWatcher.getWatchableObjectString(FACTION);
    }

    void refreshFormerFaction() {
        boolean formerAllegiance = FactionDissolution.orphan(faction());
        boolean formerPreset = FactionDissolution.orphan(FactionDissolution.presetFaction(presetId));
        Occupation home = owner != null || post == null ? null : hmggvcmob.world.WorldSavedData_Flag.get(worldObj).byId(post);
        boolean newController = home != null && belongsTo(home) && home.politicalTransferTenure == tenure
                && (!home.faction().equals(faction()) || !java.util.Objects.equals(home.owner, territorialOwner));
        if (!formerAllegiance && !formerPreset && !newController) return;
        if (formerPreset) {
            presetId = FactionDissolution.personalPreset(presetId);
            preset = UnitPresets.get(presetId);
        }
        if (formerAllegiance || newController) {
            String successor = MilitaryRelations.INDEPENDENT;
            if (owner != null) {
                successor = TerritoryCapture.claimFaction(owner);
                territorialOwner = null;
            } else if (home != null && belongsTo(home)
                    && MilitaryRelations.available(home.faction())) {
                successor = home.faction();
                territorialOwner = home.owner;
            }
            dataWatcher.updateObject(FACTION, successor);
            everOwned |= territorialOwner != null;
            setAttackTarget(null);
            setRevengeTarget(null);
            getNavigator().clearPathEntity();
        }
        updateAppearance();
        updateUniform();
    }

    @cpw.mods.fml.relauncher.SideOnly(cpw.mods.fml.relauncher.Side.CLIENT)
    public void configurePreview(String faction, ItemStack weapon) {
        dataWatcher.updateObject(FACTION, faction);
        setCurrentItemOrArmor(0, weapon);
    }

    @cpw.mods.fml.relauncher.SideOnly(cpw.mods.fml.relauncher.Side.CLIENT)
    public void configurePreview(String faction, String id, String classification, int rank, ItemStack weapon, NBTTagList armor) {
        configurePreview(faction, weapon);
        presetId = id;
        UUID identity = UUID.nameUUIDFromBytes(("gvco-preview:" + faction + ":" + id).getBytes(StandardCharsets.UTF_8));
        int role = rank > 0 ? 1 : "rifleman".equals(classification) ? 0
                : "elite".equals(classification) || "special_forces".equals(classification) ? 5
                : "veteran".equals(classification) ? 6 : 2;
        int cut = FactionUniforms.femaleAppearance(identity) ? 64 : 0;
        dataWatcher.updateObject(APPEARANCE, (byte)(cut | role << 3 | Math.floorMod(identity.hashCode(), 8)));
        dataWatcher.updateObject(PORTRAIT, NpcAppearance.portrait(identity, faction, true) | rank << 24);
        int color = MilitaryRelations.INDEPENDENT.equals(faction) ? TerritoryAtlas.powerColor(faction, null)
                : MilitaryRelations.secondaryColor(faction);
        dataWatcher.updateObject(UNIFORM, color << 8);
        for (int slot = 1; slot <= 4; slot++) setCurrentItemOrArmor(slot, null);
        for (int i = 0; i < armor.tagCount(); i++) {
            NBTTagCompound item = armor.getCompoundTagAt(i);
            int slot = item.getInteger("Slot");
            if (slot >= 1 && slot <= 4)
                setCurrentItemOrArmor(slot, ItemStack.loadItemStackFromNBT(item.getCompoundTag("Stack")));
        }
    }

    @cpw.mods.fml.relauncher.SideOnly(cpw.mods.fml.relauncher.Side.CLIENT)
    public void configureFactionPreview(String uniform, int tint) {
        previewPalette = true;
        configurePreview(uniform, null);
        dataWatcher.updateObject(UNIFORM, tint << 8);
    }

    public boolean usesPreviewPalette() { return previewPalette; }

    public UnitPresets.Preset preset() {
        return preset;
    }

    TroopSkill troopSkill() {
        if (troopSkill == null) {
            troopSkill = preset == null ? TroopSkill.REGULAR
                    : TroopSkill.assign(preset, hmggvcmob.ai.InfantryEncounter.danger(this), new java.util.Random(
                            getUniqueID().getMostSignificantBits() ^ getUniqueID().getLeastSignificantBits()));
        }
        return troopSkill;
    }

    boolean wasPlayerControlled() { return everOwned || owner != null || territorialOwner != null; }
    boolean isReinforcement() { return reinforcing; }
    boolean isSiegeWave() { return siegeWave; }
    boolean isDeployed() { return preset != null && (regionalExpiry > 0 || post != null); }
    UUID homeSite() { return post; }
    boolean belongsTo(Occupation site) { return site.id.equals(post) && tenure == site.tenure; }

    boolean belongsToCurrentOccupation() {
        Occupation site = post == null ? null : hmggvcmob.world.WorldSavedData_Flag.get(worldObj).byId(post);
        return site != null && belongsTo(site);
    }

    void recordSettlementDefense() {
        if (post == null || worldObj.isRemote) return;
        Occupation site = hmggvcmob.world.WorldSavedData_Flag.get(worldObj).byId(post);
        if (site != null) TerritoryCapture.trackDefender(this, site);
    }
    UUID groundVehicle() { return groundVehicle; }
    int groundSeat() { return groundSeat; }
    Entity lastGroundVehicle() { return lastGroundVehicle; }
    void rememberGroundVehicle(Entity vehicle) { lastGroundVehicle = vehicle; }
    boolean isGroundPassenger() { return groundPassenger; }
    boolean isAssignedGroundCrew() { return groundVehicle != null && !groundPassenger; }
    boolean showsGroundOperator() { return dataWatcher.getWatchableObjectByte(GROUND_OPERATOR) != 0; }
    int groundAim() { return dataWatcher.getWatchableObjectInt(GROUND_AIM); }
    void setGroundAim(int packed) { dataWatcher.updateObject(GROUND_AIM, packed); }

    @Override
    public ItemStack getHeldItem() {
        // Keep the equipment in its original slot for inventory, death drops, saves and dismount.
        return ridingEntity != null && showsGroundOperator() && MilitaryVehicles.vehicleOf(ridingEntity) != null
                ? null : super.getHeldItem();
    }

    String vehicleQualification() { return vehicleQualification; }
    void qualifyForVehicle(String type) {
        vehicleQualification = type;
        updateAppearance();
        if (!worldObj.isRemote) FieldAppearance.initializeUnit(this);
    }

    void assignGroundVehicle(UUID vehicle, int seat) {
        assignGroundVehicle(vehicle, seat, false);
    }

    void assignGroundVehicle(UUID vehicle, int seat, boolean passenger) {
        groundVehicle = vehicle;
        groundSeat = seat;
        groundPassenger = passenger;
        dataWatcher.updateObject(GROUND_OPERATOR, (byte)(vehicle != null && !passenger ? 1 : 0));
        setGroundAim(NO_GROUND_AIM);
        if (vehicle != null && !passenger) {
            setSneaking(false);
            setSprinting(false);
            isSwingInProgress = false;
            swingProgress = prevSwingProgress = 0;
        }
        if (vehicle == null) {
            lastGroundVehicle = null;
            MilitaryVehicles.clearRiderPersistence(this);
        }
        getNavigator().clearPathEntity();
        setAttackTarget(null);
    }

    @Override
    protected void updateAITasks() {
        if (groundVehicle == null || ridingEntity == null) super.updateAITasks();
    }

    @Override
    public boolean canBeCommandedBy(EntityPlayer player) {
        return player.getUniqueID().equals(owner);
    }

    @Override
    public boolean canAutoEnlist() {
        return false;
    }

    @Override
    public int commandRank() {
        return preset == null ? 0 : preset.rank;
    }

    @Override
    public int commandSize() {
        return preset == null || preset.rank == 0 ? super.commandSize() : preset.capacity + 1;
    }

    @Override
    public CampObj getCampObj() {
        return MilitaryRelations.camp(faction());
    }

    @Override
    public boolean isThisAttackAbleCamp(CampObj camp) {
        return MilitaryRelations.atWar(faction(), MilitaryRelations.faction(camp));
    }

    @Override
    public boolean isThisFriendCamp(CampObj camp) {
        return MilitaryRelations.factionRelation(faction(), MilitaryRelations.faction(camp)) > 0;
    }

    @Override
    public boolean is_this_entity_friend(Entity other) {
        if (other instanceof EntityPlayer || MilitaryRelations.faction(other) != null) return !MilitaryRelations.hostile(this, other);
        return MilitaryRelations.atWar(faction(), "maritime") ? false : super.is_this_entity_friend(other);
    }

    public boolean mayEngage(EntityLivingBase target) {
        Occupation home = post == null ? null : hmggvcmob.world.WorldSavedData_Flag.get(worldObj).byId(post);
        return home == null || home.contains(target.posX, target.posZ);
    }

    public void setSupplyPenalty(boolean penalty, boolean hungry) {
        shortSupply = penalty;
        net.minecraft.entity.ai.attributes.IAttributeInstance speed = getEntityAttribute(SharedMonsterAttributes.movementSpeed);
        AttributeModifier applied = speed.getModifier(HUNGER);
        if (hungry && applied == null) speed.applyModifier(new AttributeModifier(HUNGER, "Military rations", -.18, 2).setSaved(false));
        else if (!hungry && applied != null) speed.removeModifier(applied);
    }

    public boolean hasSupplyPenalty() {
        return shortSupply;
    }

    @Override
    public int getTotalArmorValue() {
        return Math.min(20, super.getTotalArmorValue() + (preset == null ? 0 : preset.armor));
    }

    @Override
    protected void damageEntity(DamageSource source, float amount) {
        super.damageEntity(source, preset == null || source.isDamageAbsolute() ? amount : amount * (1F - preset.resistance));
    }

    @Override
    public float dispersionMultiplier(ItemStack weapon) {
        return (preset == null ? 1 : preset.dispersion) * (shortSupply ? 1.35F : 1)
                * (1 + (troopSkill().dispersion - 1) * MilitaryConfig.skillDispersionScale);
    }

    @Override
    public float recoilMultiplier(ItemStack weapon) {
        return preset == null ? 1 : preset.recoil;
    }

    @Override
    public float reloadTimeMultiplier(ItemStack weapon) {
        return (preset == null ? 1 : preset.reload) * (shortSupply ? 1.2F : 1);
    }

    @Override
    public boolean interact(EntityPlayer player) {
        if (player.isSneaking() && player.getHeldItem() == null && canBeCommandedBy(player)) {
            if (player instanceof net.minecraft.entity.player.EntityPlayerMP) {
                MilitaryEconomy.get().openCargo(this, (net.minecraft.entity.player.EntityPlayerMP)player);
            }
            return true;
        }
        if (!worldObj.isRemote && regionalExpiry > 0 && player.isSneaking()
                && player.getUniqueID().equals(territorialOwner)) return MilitaryRecruitment.mobilize(player, this);
        if (canBeCommandedBy(player) && super.interact(player)) return true;
        if (worldObj.isRemote) return true;
        return !player.isSneaking() && MilitaryQuests.open(this, player) || NpcDialogue.speak(player, this);
    }

    private javax.vecmath.Vector3d defensivePost;
    boolean reinforcing, siegeWave;

    public javax.vecmath.Vector3d defensivePost() { return owner == null ? defensivePost : null; }

    public boolean insidePatrolRegion(int x, int z) {
        if (worldObj.isRemote || owner != null || getPlatoon() == null || getPlatoon().areaPatrolRadius() == 0) return true;
        if (post == null && regionalExpiry <= 0) return true;
        if (regionalIrregular) return MilitaryRegions.get(worldObj).key(worldObj, x, z) == regionalKey;
        TerritorialInfluence.Power patrol = new TerritorialInfluence.Power(faction(), territorialOwner);
        if (post != null) {
            if (!MilitaryRegions.enabled(worldObj)) return true;
            Occupation home = hmggvcmob.world.WorldSavedData_Flag.get(worldObj).byId(post);
            if (home == null || !belongsTo(home)) return false;
            long homeKey = MilitaryRegions.get(worldObj).key(worldObj, home.flagPos[0], home.flagPos[2]);
            return TerritorialInfluence.permitsPatrol(worldObj, homeKey, patrol, null, x, z)
                    || TerritorialInfluence.permitsPatrol(worldObj, homeKey, patrol, post, x, z);
        }
        return TerritorialInfluence.permitsPatrol(worldObj, regionalKey, patrol, patrolPocket, x, z);
    }

    void assignDefensivePost(net.minecraft.util.ChunkCoordinates position) {
        defensivePost = new javax.vecmath.Vector3d(position.posX + .5, position.posY, position.posZ + .5);
    }

    void unloadRecruit() {
        if (owner == null && releasedOwner == null) return;
        MilitaryEconomy economy = MilitaryEconomy.get();
        if (isEntityAlive() && economy.loaded(getUniqueID()) == this) economy.updateAssignment(this);
        economy.unload(this);
        unloadPlatoon();
        checkRegistration = true;
        returningRecruit = true;
    }

    boolean admitSavedRecruit() {
        return !returningRecruit && releasedOwner == null || registerRecruit(MilitaryEconomy.get());
    }

    private boolean registerRecruit(MilitaryEconomy economy) {
        if (economy.reconcileRecruit(this)) return true;
        if (economy.loaded(getUniqueID()) == null) PlatoonOBJ.forgetSavedMember(this);
        else unloadPlatoon(); // This object may share its saved membership with the accepted entity.
        setDead();
        return false;
    }

    UUID releasedOwner() { return releasedOwner; }

    boolean readReleasedOwner() { return readReleasedOwner; }

    void releaseRecruit() {
        if (owner == null) return;
        setPlatoon(null);
        PlatoonOBJ.forgetSavedMember(this);
        if (ridingEntity != null && MilitaryVehicles.vehicleOf(ridingEntity) != null) mountEntity(null);
        assignGroundVehicle(null, -1);
        platoonName = null;
        setSupplyPenalty(false, false);
        releasedOwner = owner;
        owner = null;
        dataWatcher.updateObject(COMMAND_OWNER, "");
    }

    @Override
    public void onUpdate() {
        if (!worldObj.isRemote && checkRegistration) {
            checkRegistration = false;
            MilitaryEconomy economy = owner != null || releasedOwner != null || preset == null ? MilitaryEconomy.get() : null;
            refreshFormerFaction();
            if (preset == null) {
                preset = UnitPresets.get(presetId);
                if (preset != null) movespeed = preset.speed;
            }
            if ((owner != null || releasedOwner != null) && !registerRecruit(economy)) return;
            if (regionalExpiry > 0) RegionalForces.track(this);
            if (regionalExpiry <= 0 || NpcAppearance.serviceContext(this) == 0) updateUniform();
            else FieldAppearance.initializeUnit(this);
        }
        super.onUpdate();
    }

    @Override
    public void onLivingUpdate() {
        if (!worldObj.isRemote) {
            if ((ticksExisted + getEntityId()) % 20 == 0) {
                Occupation home = post == null ? null : hmggvcmob.world.WorldSavedData_Flag.get(worldObj).byId(post);
                if (MilitaryRelations.INDEPENDENT.equals(faction()) && (home == null || !home.personalCharter)) {
                    String migrated = home != null && belongsTo(home) && MilitaryRelations.dynamic(home.faction())
                            ? home.faction() : MilitaryRelations.sovereign(FactionOffice.founded(owner == null ? territorialOwner : owner));
                    if (!migrated.isEmpty()) {
                        dataWatcher.updateObject(FACTION, migrated);
                        if (owner == null) territorialOwner = null;
                        updateUniform();
                    }
                }
                if (owner == null && regionalExpiry > 0 && regionalExpiry <= worldObj.getTotalWorldTime() && groundVehicle == null
                        && (home == null || !home.capturable())) {
                    setDead();
                    return;
                }
                if (groundVehicle != null) MilitaryVehicles.restoreMount(this, groundVehicle, groundSeat);
                if (owner != null) MilitaryEconomy.get().updateAssignment(this);
                if (owner == null && post != null) {
                    if (home == null || home.tenure != tenure) {
                        setDead();
                        return;
                    }
                    TerritoryCapture.trackDefender(this, home);
                }
                if (groundVehicle == null || ridingEntity == null) selectWeapon();
            }
        }
        super.onLivingUpdate();
    }

    private void selectWeapon() {
        if (stowedWeapon == null || getHeldItem() == null || preset == null) return;
        EntityLivingBase target = getAttackTarget();
        boolean secondary = target != null && "anti_armor".equals(preset.behavior)
                && (getDistanceSqToEntity(target) < 15 * 15 || target.width < 1.2F && target.height < 2.6F);
        if (secondary != holdingSecondary) useSecondary(secondary);
    }

    private void useSecondary(boolean selected) {
        ItemStack replacement = stowedWeapon;
        stowedWeapon = getHeldItem();
        setCurrentItemOrArmor(0, replacement);
        holdingSecondary = selected;
    }

    @Override
    public void onDeath(DamageSource source) {
        super.onDeath(source);
        recordSettlementDefense();
        if (!worldObj.isRemote && dead && owner != null) MilitaryEconomy.get().lost(this);
    }

    @Override
    public void setDead() {
        if (!worldObj.isRemote) {
            RegionalForces.untrack(this);
            if (owner != null || releasedOwner != null) {
                MilitaryEconomy economy = MilitaryEconomy.get();
                if (owner != null && getHealth() <= 0) economy.lost(this);
                else economy.removed(this);
            }
        }
        super.setDead();
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        owner = MilitaryEconomy.parseUuid(tag.getString("MilitaryOwner"));
        releasedOwner = MilitaryEconomy.parseUuid(tag.getString("ReleasedMilitaryOwner"));
        readReleasedOwner = releasedOwner != null;
        if (owner != null) {
            func_110163_bv();
            returningRecruit = true;
        }
        territorialOwner = MilitaryEconomy.parseUuid(tag.getString("TerritorialOwner"));
        regionalKey = tag.getLong("RegionalKey");
        regionalExpiry = tag.getLong("RegionalExpiry");
        patrolPocket = MilitaryEconomy.parseUuid(tag.getString("RegionalPatrolPocket"));
        dataWatcher.updateObject(UNIFORM, tag.getInteger("Uniform"));
        dataWatcher.updateObject(COMMAND_OWNER, owner == null ? "" : owner.toString());
        post = MilitaryEconomy.parseUuid(tag.getString("MilitaryPost"));
        reinforcing = tag.getBoolean("MilitaryReinforcement");
        siegeWave = tag.getBoolean("SiegeWave");
        troopSkill = tag.hasKey("TroopSkill") ? TroopSkill.tier(tag.getInteger("TroopSkill")) : null;
        everOwned = tag.getBoolean("MilitaryEverOwned") || owner != null || territorialOwner != null;
        int[] guard = tag.getIntArray("DefensivePost");
        defensivePost = guard.length == 3 ? new javax.vecmath.Vector3d(guard[0] + .5, guard[1], guard[2] + .5) : null;
        groundVehicle = MilitaryEconomy.parseUuid(tag.getString("GroundVehicle"));
        lastGroundVehicle = null;
        groundSeat = groundVehicle == null ? -1 : tag.getInteger("GroundSeat");
        groundPassenger = groundVehicle != null && tag.getBoolean("GroundPassenger");
        dataWatcher.updateObject(GROUND_OPERATOR, (byte)(groundVehicle != null && !groundPassenger ? 1 : 0));
        vehicleQualification = tag.getString("VehicleQualification");
        tenure = tag.getInteger("MilitaryTenure");
        dataWatcher.updateObject(PORTRAIT, tag.hasKey(NpcAppearance.PORTRAIT_TAG)
                ? tag.getInteger(NpcAppearance.PORTRAIT_TAG) : FactionUniforms.appearanceDetails(getUniqueID()));
        presetId = tag.getString("MilitaryPreset");
        preset = UnitPresets.get(presetId);
        String faction = tag.getString("MilitaryFaction");
        regionalIrregular = tag.hasKey("RegionalIrregular") ? tag.getBoolean("RegionalIrregular")
                : post == null && MilitaryRelations.permanentlyHostile(faction);
        if (MilitaryRelations.validId(faction)) dataWatcher.updateObject(FACTION, faction);
        updateAppearance();
        if (preset != null) movespeed = preset.speed;
        holdingSecondary = tag.getBoolean("SecondaryActive");
        if (tag.hasKey("StowedWeapon")) stowedWeapon = ItemStack.loadItemStackFromNBT(tag.getCompoundTag("StowedWeapon"));
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        // MCHeli saves these native mounts separately. Rebind by vehicle UUID and seat on load.
        if (groundVehicle != null && MilitaryVehicles.vehicleOf(ridingEntity) != null) tag.removeTag("Riding");
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        if (owner != null) tag.setString("MilitaryOwner", owner.toString());
        if (releasedOwner != null) tag.setString("ReleasedMilitaryOwner", releasedOwner.toString());
        if (territorialOwner != null) tag.setString("TerritorialOwner", territorialOwner.toString());
        if (regionalExpiry > 0) {
            tag.setLong("RegionalKey", regionalKey);
            tag.setLong("RegionalExpiry", regionalExpiry);
            tag.setBoolean("RegionalIrregular", regionalIrregular);
            if (patrolPocket != null) tag.setString("RegionalPatrolPocket", patrolPocket.toString());
        }
        tag.setInteger("Uniform", dataWatcher.getWatchableObjectInt(UNIFORM));
        if (post != null) tag.setString("MilitaryPost", post.toString());
        if (reinforcing) tag.setBoolean("MilitaryReinforcement", true);
        if (siegeWave) tag.setBoolean("SiegeWave", true);
        if (everOwned) tag.setBoolean("MilitaryEverOwned", true);
        tag.setInteger("TroopSkill", troopSkill().ordinal() + 1);
        if (defensivePost != null) tag.setIntArray("DefensivePost", new int[]{
                net.minecraft.util.MathHelper.floor_double(defensivePost.x), (int)defensivePost.y,
                net.minecraft.util.MathHelper.floor_double(defensivePost.z)});
        if (groundVehicle != null) {
            tag.setString("GroundVehicle", groundVehicle.toString());
            tag.setInteger("GroundSeat", groundSeat);
            if (groundPassenger) tag.setBoolean("GroundPassenger", true);
        }
        if (!vehicleQualification.isEmpty()) tag.setString("VehicleQualification", vehicleQualification);
        tag.setInteger("MilitaryTenure", tenure);
        tag.setInteger(NpcAppearance.PORTRAIT_TAG, appearanceDetails());
        tag.setString("MilitaryPreset", presetId);
        tag.setString("MilitaryFaction", faction());
        tag.setBoolean("SecondaryActive", holdingSecondary);
        if (stowedWeapon != null) tag.setTag("StowedWeapon", stowedWeapon.writeToNBT(new NBTTagCompound()));
    }
}
