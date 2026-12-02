package hmggvcmob.entity;

import net.minecraft.entity.Entity;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;

/** Reads old support markers and removes them without executing a request. */
public class EntitySupportTGT extends Entity {
    public EntitySupportTGT(World world) {
        super(world);
    }

    @Override protected void entityInit() {}
    @Override protected void readEntityFromNBT(NBTTagCompound tag) {}
    @Override protected void writeEntityToNBT(NBTTagCompound tag) {}

    @Override public void onUpdate() {
        setDead();
    }
}
