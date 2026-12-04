package hmggvcmob.military;

import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import hmggvcmob.entity.friend.EntityPMCBase;
import hmggvcmob.entity.friend.EntitySoBase;
import hmggvcmob.entity.friend.GVCEntityFriendGK;
import hmggvcmob.entity.guerrilla.EntityGBase;
import hmggvcmob.entity.guerrilla.GVCEntityAPCSpawn;
import hmggvcmob.entity.guerrilla.GVCEntityDrawn;
import hmggvcmob.entity.guerrilla.GVCEntityGK;
import hmggvcmob.entity.guerrilla.GVCEntityGuerrillaSkeleton;
import hmggvcmob.entity.guerrilla.GVCEntityGuerrilla_ender;
import net.minecraft.block.Block;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.PlaySoundAtEntityEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** Uses the native living, damage and death callbacks and emits each vocal on the logical server. */
public final class NpcVoice {
    public static final String IDLE = "gvcmob:npc.idle";
    public static final String HURT = "gvcmob:npc.hurt";
    public static final String DEATH = "gvcmob:npc.death";

    private final Map<EntityLiving, VoiceTiming> timings = new WeakHashMap<>();
    private final Map<EntityPlayer, Long> lastNearbyIdle = new WeakHashMap<>();
    private final Map<World, List<PendingDeath>> deaths = new WeakHashMap<>();

    @SubscribeEvent
    public void vocalize(PlaySoundAtEntityEvent event) {
        boolean idle = IDLE.equals(event.name), hurt = HURT.equals(event.name);
        if (!idle && !hurt && !DEATH.equals(event.name)) return;
        event.setCanceled(true);
        if (!idle && !hurt || !(event.entity instanceof EntityLiving) || event.entity.worldObj.isRemote
                || MilitaryConfig.npcVoiceVolume <= 0) return;
        play((EntityLiving)event.entity, idle, hurt);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void die(LivingDeathEvent event) {
        if (!(event.entityLiving instanceof EntityLiving) || event.entityLiving.worldObj.isRemote
                || MilitaryConfig.npcVoiceVolume <= 0) return;
        EntityLiving npc = (EntityLiving)event.entityLiving;
        if (usesVoice(npc)) play(npc, false, false);
    }

    public static boolean usesVoice(EntityLiving npc) {
        if (npc instanceof EntityGBase) {
            return !(npc instanceof GVCEntityGuerrillaSkeleton || npc instanceof GVCEntityGuerrilla_ender
                    || npc instanceof GVCEntityGK || npc instanceof GVCEntityAPCSpawn || npc instanceof GVCEntityDrawn);
        }
        return npc instanceof EntityCivilian || npc instanceof EntityMilitaryTrader || npc instanceof EntitySoBase
                || npc instanceof EntityPMCBase && !(npc instanceof GVCEntityFriendGK);
    }

    private void play(EntityLiving npc, boolean idle, boolean hurt) {
        boolean ash = npc instanceof EntityMilitaryUnit && MilitaryRelations.CINDER.equals(((EntityMilitaryUnit)npc).faction());
        if (idle && (ash || MilitaryConfig.npcIdleVoiceTicks == 0 || !npc.isEntityAlive() || npc.getAttackTarget() != null)) return;

        VoiceTiming timing = timings.computeIfAbsent(npc, ignored -> new VoiceTiming());
        long now = npc.worldObj.getTotalWorldTime();
        if (timing.dead) return;
        if (idle) {
            if (timing.nextIdle == Long.MIN_VALUE) {
                timing.nextIdle = now + npc.getRNG().nextInt(MilitaryConfig.npcIdleVoiceTicks);
                return;
            }
            if (now < timing.nextIdle || now < timing.nextHurt) return;
            EntityPlayer listener = npc.worldObj.getClosestPlayerToEntity(npc, 14);
            if (listener == null || now < lastNearbyIdle.getOrDefault(listener, Long.MIN_VALUE)) return;
            lastNearbyIdle.put(listener, now + 60);
            int interval = MilitaryConfig.npcIdleVoiceTicks;
            timing.nextIdle = now + interval / 2L + npc.getRNG().nextInt(interval);
        } else if (hurt) {
            if (now < timing.nextHurt) return;
            timing.nextHurt = now + 24 + npc.getRNG().nextInt(12);
            timing.hurtEnds = now + 15;
        } else {
            timing.dead = true;
        }

        String category = idle ? "idle" : hurt ? "hurt" : "death";
        String sound = ash ? (hurt ? "mob.zombie.hurt" : "mob.zombie.death") : "gvcmob:npc." + demographic(npc) + "." + category;
        float volume = (idle ? .32F : hurt ? .66F : .74F) * MilitaryConfig.npcVoiceVolume;
        int profile = Math.floorMod(npc.getUniqueID().hashCode(), 101);
        float pitch = .95F + profile * .001F;
        double y = npc.boundingBox.minY + npc.getEyeHeight();
        if (!idle && !hurt && now < timing.hurtEnds) {
            deaths.computeIfAbsent(npc.worldObj, ignored -> new ArrayList<>())
                    .add(new PendingDeath(timing.hurtEnds, sound, volume, pitch, npc.posX, y, npc.posZ));
        } else npc.worldObj.playSoundEffect(npc.posX, y, npc.posZ, sound, volume, pitch);
    }

    void tick(World world) {
        List<PendingDeath> pending = deaths.get(world);
        if (pending == null) return;
        long now = world.getTotalWorldTime();
        Iterator<PendingDeath> voices = pending.iterator();
        while (voices.hasNext()) {
            PendingDeath voice = voices.next();
            if (now < voice.tick) continue;
            world.playSoundEffect(voice.x, voice.y, voice.z, voice.sound, voice.volume, voice.pitch);
            voices.remove();
        }
        if (pending.isEmpty()) deaths.remove(world);
    }

    private static String demographic(EntityLiving npc) {
        if (npc.isChild()) return "child";
        boolean female = npc instanceof EntityCivilian && ((EntityCivilian)npc).category() == 1
                || npc instanceof EntityMilitaryUnit && ((EntityMilitaryUnit)npc).femaleAppearance()
                || npc instanceof EntityMilitaryTrader && ((EntityMilitaryTrader)npc).femaleAppearance();
        return female ? "female" : "male";
    }

    public static void step(EntityLiving npc, int x, int y, int z, Block block) {
        Block above = npc.worldObj.getBlock(x, y + 1, z);
        if (above == Blocks.snow_layer) block = above;
        if (!block.getMaterial().isLiquid()) {
            npc.playSound(block.stepSound.getStepResourcePath(), block.stepSound.getVolume() * .15F, block.stepSound.getPitch());
        }
    }

    private static final class VoiceTiming {
        long nextIdle = Long.MIN_VALUE, nextHurt = Long.MIN_VALUE, hurtEnds = Long.MIN_VALUE;
        boolean dead;
    }

    private static final class PendingDeath {
        final long tick;
        final String sound;
        final float volume, pitch;
        final double x, y, z;

        PendingDeath(long tick, String sound, float volume, float pitch, double x, double y, double z) {
            this.tick = tick;
            this.sound = sound;
            this.volume = volume;
            this.pitch = pitch;
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }
}
