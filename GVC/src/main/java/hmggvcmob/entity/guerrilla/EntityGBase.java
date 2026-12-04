package hmggvcmob.entity.guerrilla;

import net.minecraft.world.World;
import net.minecraft.block.Block;
import hmggvcmob.military.NpcVoice;

import java.util.Random;

public class EntityGBase extends EntityGBases {

	//AI等行動関係を共通化しておくクラス
    Random rnd = new Random();
	public int deathTicks;


	public EntityGBase(World par1World) {
		super(par1World);
//		this.targetTasks.addTask(2, new AINearestAttackableTarget(this, EntityLiving.class, 0, false));
	}
    public void onUpdate(){
		super.onUpdate();
	}
    
//    public boolean spawnhight(){
//    	boolean spawn = true;
//
//    	int var1 = MathHelper.floor_double(this.posX);
//        int var2 = MathHelper.floor_double(this.boundingBox.minY);
//        int var3 = MathHelper.floor_double(this.posZ);
//        if(var2 < this.worldObj.getHeightValue(var1, var3) - 5 && this.rand.nextInt(16) != 0){
//        	spawn = false;
//        }
//
//        return spawn;
//    }

	
	/**
	 * Returns true if the newer Entity AI code should be run
	 */



    @Override protected String getLivingSound() { return NpcVoice.usesVoice(this) ? NpcVoice.IDLE : super.getLivingSound(); }
    @Override protected String getHurtSound() { return NpcVoice.usesVoice(this) ? NpcVoice.HURT : super.getHurtSound(); }
    @Override protected String getDeathSound() { return NpcVoice.usesVoice(this) ? NpcVoice.DEATH : super.getDeathSound(); }

    @Override protected void func_145780_a(int x, int y, int z, Block block) {
        if (!NpcVoice.usesVoice(this)) super.func_145780_a(x, y, z, block);
        else NpcVoice.step(this, x, y, z, block);
    }

}
