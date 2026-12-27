
package hmggvcmob.military;

import hmggvcmob.entity.navigation.NpcPathNavigate;
import hmggvcmob.entity.navigation.NpcTraversal;
import hmggvcmob.world.WorldSavedData_Flag;
import net.minecraft.entity.EntityCreature;
import net.minecraft.entity.ai.EntityAILookIdle;
import net.minecraft.entity.ai.EntityAIWatchClosest;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.DamageSource;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import java.util.UUID;

public final class EntityMilitaryTrader extends EntityCreature {
    private static final int DISPLAY_FACTION = 20, DISPLAY_ROLE = 21, CLOTHING = 22, PORTRAIT = 23;
    private static final int WARDROBE = 24, ORIGIN = 25;
    private static final int AFFILIATION_NAME = 26;
    private UUID postId;
    private String station = "main";
    private boolean placedFromEgg;
    private boolean migrateLegacyName;

    public EntityMilitaryTrader(World world) {
        super(world);
        setSize(.6F, 1.8F);
        NpcPathNavigate.install(this);
        NpcDialogueAttention.addTask(this, 0);
        tasks.addTask(1, new EntityAIWatchClosest(this, EntityPlayer.class, 8F));
        tasks.addTask(2, new EntityAILookIdle(this));
    }

    void bind(Occupation post, Occupation.TraderLocation location) {
        if (postId == null && wardrobeContext() == 0) {
            dataWatcher.updateObject(PORTRAIT, NpcAppearance.portrait(getUniqueID(), post.civilization(), false));
        }
        postId = post.id;
        station = location.key;
        updateIdentity(post.traderFaction(location), location.role, post);
        updateClothing(location);
        setWardrobe(post);
    }

    void placeFromEgg(String faction, String role) {
        placedFromEgg = true;
        dataWatcher.updateObject(PORTRAIT, NpcAppearance.portrait(getUniqueID(), faction, false));
        updateIdentity(faction, role, null);
        dataWatcher.updateObject(CLOTHING, appearanceCode(FactionUniforms.variant(
                MilitarySites.biome(worldObj, (int)Math.floor(posX), (int)Math.floor(posZ)), getUniqueID())));
        dataWatcher.updateObject(WARDROBE, NpcAppearance.atPosition(this));
        dataWatcher.updateObject(ORIGIN, faction);
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        NpcTraversal.register(this);
        dataWatcher.addObject(DISPLAY_FACTION, "");
        dataWatcher.addObject(DISPLAY_ROLE, "");
        dataWatcher.addObject(CLOTHING, (byte)0);
        dataWatcher.addObject(PORTRAIT, 0);
        dataWatcher.addObject(WARDROBE, 0);
        dataWatcher.addObject(ORIGIN, "");
        dataWatcher.addObject(AFFILIATION_NAME, "");
    }

    private void updateIdentity(String faction, String role, Occupation home) {
        if (migrateLegacyName && !role.isEmpty()) {
            // Vanilla wrote our old generated display name as if it had been set with a name tag.
            String suffix = StatCollector.translateToLocalFormatted("gvc.military.trader.identity", "", roleLabel(role));
            if (super.getCustomNameTag().endsWith(suffix)) setCustomNameTag("");
            migrateLegacyName = false;
        }
        dataWatcher.updateObject(DISPLAY_FACTION, faction);
        dataWatcher.updateObject(DISPLAY_ROLE, role);
        dataWatcher.updateObject(AFFILIATION_NAME, affiliationName(faction, home));
    }

    private static String affiliationName(String faction, Occupation home) {
        return TerritoryAtlas.powerName(faction, home != null && faction.equals(home.faction()) ? home.owner : null);
    }

    String affiliationName() {
        return worldObj.isRemote ? dataWatcher.getWatchableObjectString(AFFILIATION_NAME) : affiliationName(faction(), post());
    }

    public String displayFaction() { return dataWatcher.getWatchableObjectString(DISPLAY_FACTION); }
    public String displayRole() { return dataWatcher.getWatchableObjectString(DISPLAY_ROLE); }
    public int clothing() { return dataWatcher.getWatchableObjectByte(CLOTHING) & 15; }
    public int appearance() { return (dataWatcher.getWatchableObjectByte(CLOTHING) >>> 4) & 7; }
    public int appearanceDetails() { return dataWatcher.getWatchableObjectInt(PORTRAIT); }
    public boolean femaleAppearance() { return (dataWatcher.getWatchableObjectByte(CLOTHING) & 128) != 0; }
    public int wardrobeContext() { return dataWatcher.getWatchableObjectInt(WARDROBE); }
    public String culturalOrigin() { return dataWatcher.getWatchableObjectString(ORIGIN); }

    private void setWardrobe(Occupation post) {
        if (wardrobeContext() == 0) {
            dataWatcher.updateObject(WARDROBE, NpcAppearance.atHome(worldObj, post, getUniqueID()));
            dataWatcher.updateObject(ORIGIN, post.civilization());
        }
    }

    private void updateClothing(Occupation.TraderLocation location) {
        int climate = FactionUniforms.variant(MilitarySites.biome(worldObj, location.x, location.z), getUniqueID());
        dataWatcher.updateObject(CLOTHING, appearanceCode(climate));
    }

    private byte appearanceCode(int climate) {
        int cut = FactionUniforms.femaleAppearance(getUniqueID()) ? 128 : 0;
        return (byte)(cut | Math.floorMod(getUniqueID().hashCode(), 8) << 4 | climate & 15);
    }

    @Override
    public boolean hasCustomNameTag() { return super.hasCustomNameTag() || !displayRole().isEmpty(); }

    @Override
    public String getCustomNameTag() {
        String role = displayRole();
        if (super.hasCustomNameTag() || role.isEmpty()) return super.getCustomNameTag();
        return StatCollector.translateToLocalFormatted("gvc.military.trader.identity", affiliationName(), roleLabel(role));
    }

    private static String roleLabel(String role) {
        String roleKey = "gvc.military.gui.role." + role;
        return StatCollector.canTranslate(roleKey) ? StatCollector.translateToLocal(roleKey) : role;
    }

    @Override
    public boolean getAlwaysRenderNameTagForRender() { return hasCustomNameTag(); }

    Occupation post() {
        if (postId == null || worldObj.isRemote) return null;
        return WorldSavedData_Flag.get(worldObj).byId(postId);
    }

    Occupation.TraderLocation location() {
        Occupation post = post();
        return post == null ? null : post.trader(station);
    }

    String faction() {
        if (worldObj.isRemote || placedFromEgg) return displayFaction();
        Occupation post = post();
        Occupation.TraderLocation location = post == null ? null : post.trader(station);
        return location == null ? "" : post.traderFaction(location);
    }

    void refreshFormerFaction() {
        if (!placedFromEgg) {
            updateIdentity(faction(), displayRole(), post());
            return;
        }
        String faction = FactionDissolution.orphan(displayFaction()) ? MilitaryRelations.INDEPENDENT : displayFaction();
        updateIdentity(faction, displayRole(), null);
        if (FactionDissolution.orphan(culturalOrigin())) {
            dataWatcher.updateObject(ORIGIN, MilitaryRelations.INDEPENDENT);
        }
    }

    @Override
    protected boolean isAIEnabled() {
        return true;
    }

    @Override
    protected boolean canDespawn() {
        return false;
    }

    @Override
    public boolean canBePushed() {
        return false;
    }

    @Override
    public boolean attackEntityFrom(DamageSource damage, float amount) {
        return !MilitaryConfig.invulnerableTraders && super.attackEntityFrom(damage, amount);
    }

    @Override
    public boolean interact(EntityPlayer player) {
        if (!worldObj.isRemote) {
            if (!placedFromEgg && !player.isSneaking() && !MilitaryRelations.hostile(this, player)) {
                if (MilitaryQuests.open(this, player)) return true;
                if (player instanceof net.minecraft.entity.player.EntityPlayerMP && MilitaryRecruitment.permitted(player, this, post()))
                    QuestTraining.npc((net.minecraft.entity.player.EntityPlayerMP)player, this);
                MilitaryRecruitment.open(player, this);
            }
            NpcDialogue.speak(player, this);
        }
        return true;
    }

    @Override
    public void onLivingUpdate() {
        NpcTraversal.updateDimensions(this);
        if (!worldObj.isRemote && isEntityAlive() && (ticksExisted + getEntityId()) % 10 == 0) {
            if (placedFromEgg) {
                refreshFormerFaction();
                super.onLivingUpdate();
                return;
            }
            Occupation post = post();
            Occupation.TraderLocation location = post == null ? null : post.trader(station);
            if (location == null || !getUniqueID().equals(location.entity)) {
                setDead();
                return;
            }
            updateIdentity(post.traderFaction(location), location.role, post);
            setWardrobe(post);
            double x = location.x + .5;
            double z = location.z + .5;
            if (getDistanceSq(x, location.y, z) > .64 && getNavigator().noPath()
                    && !NpcDialogueAttention.engaged(this)) {
                getNavigator().tryMoveToXYZ(x, location.y, z, .8);
            }
        }
        super.onLivingUpdate();
    }

    @Override public float getEyeHeight() { return NpcTraversal.eye(this, super.getEyeHeight()); }

    @Override public boolean handleWaterMovement() {
        return NpcTraversal.low(this) ? (inWater = NpcTraversal.probeLowWater(this)) : super.handleWaterMovement();
    }

    @Override
    public void onDeath(DamageSource source) {
        super.onDeath(source);
        if (worldObj.isRemote) return;
        Occupation.TraderLocation location = location();
        if (location == null || !getUniqueID().equals(location.entity)) return;
        location.entity = null;
        location.waiting = true;
        location.nextTrader = MilitaryConfig.traderReplacement == 0 ? Long.MAX_VALUE
                : worldObj.getTotalWorldTime() + MilitaryConfig.traderReplacement;
        WorldSavedData_Flag.get(worldObj).markDirty();
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        NpcTraversal.read(this, tag);
        migrateLegacyName = super.hasCustomNameTag() && !tag.getBoolean("ExplicitTraderName");
        placedFromEgg = tag.getBoolean("PlacedFromEgg");
        if (placedFromEgg) updateIdentity(tag.getString("PlacedFaction"), tag.getString("PlacedRole"), null);
        postId = MilitaryEconomy.parseUuid(tag.getString("MilitaryPost"));
        if (tag.hasKey("MilitaryStation", 8)) station = tag.getString("MilitaryStation");
        dataWatcher.updateObject(PORTRAIT, tag.hasKey(NpcAppearance.PORTRAIT_TAG)
                ? tag.getInteger(NpcAppearance.PORTRAIT_TAG) : FactionUniforms.appearanceDetails(getUniqueID()));
        dataWatcher.updateObject(CLOTHING, appearanceCode(tag.getByte("Clothing")));
        dataWatcher.updateObject(WARDROBE, tag.getInteger(NpcAppearance.TAG));
        dataWatcher.updateObject(ORIGIN, tag.getString("WardrobeOrigin"));
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        NpcTraversal.write(this, tag);
        String explicitName = super.getCustomNameTag();
        if (explicitName.isEmpty()) tag.removeTag("CustomName");
        else {
            tag.setString("CustomName", explicitName);
            if (!migrateLegacyName) tag.setBoolean("ExplicitTraderName", true);
        }
        if (placedFromEgg) {
            tag.setBoolean("PlacedFromEgg", true);
            tag.setString("PlacedFaction", displayFaction());
            tag.setString("PlacedRole", displayRole());
        }
        if (postId != null) tag.setString("MilitaryPost", postId.toString());
        tag.setString("MilitaryStation", station);
        tag.setInteger(NpcAppearance.PORTRAIT_TAG, appearanceDetails());
        tag.setByte("Clothing", (byte)clothing());
        tag.setInteger(NpcAppearance.TAG, wardrobeContext());
        tag.setString("WardrobeOrigin", culturalOrigin());
    }

    @Override protected String getLivingSound() { return NpcVoice.IDLE; }
    @Override protected String getHurtSound() { return NpcVoice.HURT; }
    @Override protected String getDeathSound() { return NpcVoice.DEATH; }

}
