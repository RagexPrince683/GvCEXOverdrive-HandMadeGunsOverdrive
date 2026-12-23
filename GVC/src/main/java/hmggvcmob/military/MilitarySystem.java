
package hmggvcmob.military;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.FMLLog;
import cpw.mods.fml.common.event.FMLServerStartingEvent;
import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.network.IGuiHandler;
import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.registry.EntityRegistry;
import hmggvcmob.GVCMobPlus;
import hmggvcmob.entity.IGVCmob;
import hmggvcmob.entity.IPlatoonable;
import hmggvcmob.entity.util.PlatoonOBJ;
import handmadeguns.entity.IFF;
import handmadeguns.entity.bullets.HMGEntityBulletBase;
import handmadeguns.guide.FieldManualItem;
import hmggvcmob.world.WorldSavedData_Flag;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.DamageSource;
import net.minecraft.world.World;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.world.ChunkEvent;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.event.terraingen.PopulateChunkEvent;
import cpw.mods.fml.common.eventhandler.Event;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

public final class MilitarySystem implements IGuiHandler {
    private static volatile Thread serverThread;
    private static Path directory;
    private static final MilitaryRespawn respawn = new MilitaryRespawn();
    private static final NpcVoice voices = new NpcVoice();

    public static boolean onServerThread() {
        return Thread.currentThread() == serverThread;
    }

    private MilitarySystem() {}

    public static void registerItems(File mainConfig) {
        directory = mainConfig.toPath().getParent().resolve("gvc-military");
        MilitarySupplies.registerItems();
        MilitaryMaterials.register();
        TerritoryAtlas.register();
        NpcSpawnEgg.register();
        FactionStandard.register();
        cpw.mods.fml.common.registry.GameRegistry.registerItem(new ItemStructurePlan(), "structure_plan");
        FieldManualItem.register("FieldManual", "gvco_field_manual", GVCMobPlus.tabgvcm, net.minecraft.init.Items.paper,
                true, () -> GVCMobPlus.proxy.openFieldManual());
        MilitarySupplies.load();
    }

    public static void register(GVCMobPlus mod) {
        EntityRegistry.registerModEntity(EntityMilitaryTrader.class, "MilitaryTrader", 90, mod, 80, 3, true);
        EntityRegistry.registerModEntity(EntityMilitaryUnit.class, "MilitaryUnit", 91, mod, 250, 3, true);
        EntityRegistry.registerModEntity(EntityTraderMarker.class, "TraderMarker", 92, mod, 48, 10, false);
        EntityRegistry.registerModEntity(EntityCivilian.class, "Civilian", 93, mod, 64, 3, true);
        cpw.mods.fml.common.registry.GameRegistry.registerWorldGenerator(new MilitarySites(), 15);
        MilitaryNetwork.init();
        QuestOperations.register();
        MilitarySystem events = new MilitarySystem();
        NetworkRegistry.INSTANCE.registerGuiHandler(mod, events);
        MinecraftForge.EVENT_BUS.register(events);
        MinecraftForge.TERRAIN_GEN_BUS.register(events);
        MinecraftForge.EVENT_BUS.register(respawn);
        MinecraftForge.EVENT_BUS.register(voices);
        MinecraftForge.EVENT_BUS.register(new AlignmentTitles.Chat());
        MinecraftForge.EVENT_BUS.register(new MilitarySupplies.CoinDeposits());
        FMLCommonHandler.instance().bus().register(events);
        FMLCommonHandler.instance().bus().register(respawn);
    }

    public static void loadDefinitions() {
        NoMansLand.register();
        try {
            Files.createDirectories(directory);
        } catch (IOException failure) {
            FMLLog.warning("[GVC military] Could not create configuration directory %s: %s", directory, failure.getMessage());
        }
        MilitaryRelations.load(directory, MilitaryConfig.factionRelations);
        MilitaryReputation.configure();
        WeaponCatalog.load(directory);
        UnitPresets.load(directory);
        MilitarySites.load(directory);
        MilitaryVehicles.load(directory);
        MilitaryCommerce.load(directory);
        MilitaryQuests.load(directory);
        NpcDialogue.load(directory);
        FactionStandard.recipes();
    }

    public static void beforeWorldLoad() {
        serverThread = Thread.currentThread();
    }

    public static void start(FMLServerStartingEvent event) {
        MilitaryEconomy economy = MilitaryEconomy.get();
        FactionDissolution.recover();
        MilitaryReputation.evaluateAlliances(economy);
        for (net.minecraft.world.WorldServer world : net.minecraftforge.common.DimensionManager.getWorlds()) {
            hmggvcmob.world.WorldSavedData_Flag.get(world).migratePersonalHoldings(world, null);
        }
        economy.revenue.start(MilitaryEconomy.now());
        event.registerServerCommand(new MilitaryCommand(false));
        event.registerServerCommand(new MilitaryCommand(true));
    }

    static void requireServerThread() {
        if (Thread.currentThread() != serverThread) throw new IllegalStateException("GVCO military data requires the Minecraft server thread");
    }

    public static void stop() {
        MilitarySites.clearGeneration();
        respawn.clear();
        RegionalForces.clear();
        NpcDialogue.clear();
        NpcDialogueAttention.clear();
        MilitaryVehicles.stop();
        MilitaryReputation.stop();
        CampaignProgress.clear();
        CampaignCapability.clear();
        MilitaryNetwork.clear();
        MilitaryRelations.clearPlayerFactions();
        serverThread = null;
    }

    @SubscribeEvent
    public void projectileJoined(net.minecraftforge.event.entity.EntityJoinWorldEvent event) {
        if (!event.world.isRemote && MilitaryVehicles.blockLegacyNuclearProjectile(event.entity)) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void npcIntroduction(net.minecraftforge.event.entity.player.EntityInteractEvent event) {
        if (!(event.entityPlayer instanceof EntityPlayerMP) || !onServerThread()
                || !(event.target instanceof net.minecraft.entity.EntityLiving)) return;
        String type = event.target.getClass().getName();
        if (!type.startsWith("hmggvcmob.") && !type.startsWith("hmggvcutil.")) return;
        EntityPlayerMP player = (EntityPlayerMP)event.entityPlayer;
        if (QuestTraining.prompt(player, () -> {
            if (event.target.worldObj == player.worldObj && event.target.isEntityAlive()
                    && player.worldObj.getEntityByID(event.target.getEntityId()) == event.target
                    && player.getDistanceSqToEntity(event.target) <= 36) player.interactWith(event.target);
        })) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void itemIntroduction(net.minecraftforge.event.entity.player.PlayerInteractEvent event) {
        if (!(event.entityPlayer instanceof EntityPlayerMP) || !onServerThread()
                || event.action == net.minecraftforge.event.entity.player.PlayerInteractEvent.Action.LEFT_CLICK_BLOCK
                || event.useItem == cpw.mods.fml.common.eventhandler.Event.Result.DENY) return;
        net.minecraft.item.ItemStack stack = event.entityPlayer.getHeldItem();
        if (stack == null || stack.getItem() instanceof TerritoryAtlas) return;
        cpw.mods.fml.common.registry.GameRegistry.UniqueIdentifier id =
                cpw.mods.fml.common.registry.GameRegistry.findUniqueIdentifierFor(stack.getItem());
        if (id != null && ("GVCMob".equals(id.modId) || "GVCGuns".equals(id.modId))) {
            QuestTraining.prompt((EntityPlayerMP)event.entityPlayer, null);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void militaryEntityJoined(net.minecraftforge.event.entity.EntityJoinWorldEvent event) {
        if (event.world.isRemote || !onServerThread()) return;
        if (event.entity instanceof EntityMilitaryUnit && net.minecraftforge.common.DimensionManager.getWorld(0) != null
                && !((EntityMilitaryUnit)event.entity).admitSavedRecruit()) {
            event.setCanceled(true);
            return;
        }
        if (!MilitaryVehicles.joined(event.world, event.entity)) event.setCanceled(true);
    }

    @SubscribeEvent
    public void mountChunkUnloaded(ChunkEvent.Unload event) {
        if (!event.world.isRemote && onServerThread()) MilitaryVehicles.unloadChunk(event.world, event.getChunk());
    }

    @SubscribeEvent
    public void mountWorldUnloaded(net.minecraftforge.event.world.WorldEvent.Unload event) {
        if (event.world.isRemote || !onServerThread()) return;
        MilitaryVehicles.unloadWorld(event.world);
        if (net.minecraftforge.common.DimensionManager.getWorld(0) != null) MilitaryEconomy.get().unloadWorld(event.world);
    }

    @SubscribeEvent
    public void playerLogin(cpw.mods.fml.common.gameevent.PlayerEvent.PlayerLoggedInEvent event) {
        if (event.player instanceof EntityPlayerMP) QuestPayments.recoverIntegratedInventory((EntityPlayerMP)event.player);
        if (event.player instanceof EntityPlayerMP) {
            FactionOffice.login((EntityPlayerMP)event.player);
            CampaignProgress.login((EntityPlayerMP)event.player);
            MilitaryNetwork.syncAllegiance((EntityPlayerMP)event.player);
        }
    }

    @SubscribeEvent
    public void playerLogout(cpw.mods.fml.common.gameevent.PlayerEvent.PlayerLoggedOutEvent event) {
        MilitaryNetwork.removeReputationHud(event.player.getUniqueID());
        MilitaryEconomy.Account account = MilitaryEconomy.get().findAccount(event.player.getUniqueID());
        if (account != null) {
            account.lastAtlas = null;
            account.nextJourneyMapRefresh = 0;
            TerritoryAtlas.clear(account);
        }
    }

    @SubscribeEvent
    public void playerChangedDimension(cpw.mods.fml.common.gameevent.PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.player instanceof EntityPlayerMP) {
            EntityPlayerMP player = (EntityPlayerMP)event.player;
            MilitaryEconomy.Account account = MilitaryEconomy.get().account(player.getUniqueID());
            account.nextJourneyMapRefresh = account.nextAtlasRefresh = 0;
            account.lastAtlas = null;
            TerritoryAtlas.clear(account);
            TerritoryAtlas.center(player, null, null);
            MilitaryNetwork.syncAllegiance(player);
        }
    }

    @SubscribeEvent
    public void playerRespawn(cpw.mods.fml.common.gameevent.PlayerEvent.PlayerRespawnEvent event) {
        if (event.player instanceof EntityPlayerMP) MilitaryNetwork.syncAllegiance((EntityPlayerMP)event.player);
    }

    @SubscribeEvent
    public void settlementOwnershipChanged(SettlementOwnershipChanged event) {
        MilitaryEconomy.get().restitution.cancel(event.settlement.id);
        MilitaryEconomy.get().transfers.ownershipChanged(event.settlement);
        TerritoryAtlas.ownershipChanged(event.world);
    }

    @SubscribeEvent
    public void serverTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || Thread.currentThread() != serverThread) return;
        MilitarySites.drainGeneration();
        MilitaryNetwork.drain();
        long now = MilitaryEconomy.now();
        if (now % 200 == 0) FactionDissolution.retry();
        if (now % 20 == 0) {
            MilitaryEconomy.get().restitution.expire(now);
            MilitaryReputation.sendNotices(now);
        }
        for (Object entry : MinecraftServer.getServer().getConfigurationManager().playerEntityList) {
            EntityPlayerMP player = (EntityPlayerMP)entry;
            CampaignProgress.tick(player, now);
            MilitaryQuests.visit(player);
            if (now % 20 == 0) {
                TerritoryAtlas.visit(player);
                MilitaryEconomy.get().deliverCargo(player);
            }
            if (now % 20 == 0) {
                MilitaryNetwork.updateReputationHud(player, false);
                MilitaryNetwork.updateSiegeHud(player);
            }
            if ((now + player.getEntityId()) % 25 == 0) MilitaryNetwork.updateQuestIndicators(player);
        }
        MilitaryEconomy economy = MilitaryEconomy.get();
        CampaignProgress.finishVehicleHits(now);
        economy.revenue.tick(now);
        if (now % MilitaryConfig.upkeepProcessing == 0) economy.processUpkeep(now);
    }

    @SubscribeEvent
    public void worldTick(TickEvent.WorldTickEvent event) {
        if (event.phase == TickEvent.Phase.END && Thread.currentThread() == serverThread) {
            if (event.world.perWorldStorage != null) AtlasTerrain.get(event.world).processPending(event.world, 8);
            ModularSettlements.tick(event.world);
            MilitaryRoads.tick(event.world);
            TerritoryCapture.tick(event.world);
            RegionalForces.tick(event.world);
            MilitaryVehicles.pruneHulls(event.world);
            voices.tick(event.world);
        }
    }

    @SubscribeEvent
    public void load(ChunkEvent.Load event) {
        if (event.world.isRemote || Thread.currentThread() != serverThread) return;
        AtlasTerrain.chunkLoaded(event.world, event.getChunk());
        if (net.minecraftforge.common.DimensionManager.getWorld(0) != null) MilitaryEconomy.get().visitChunk(event.world, event.getChunk());
        ModularSettlements.chunkLoaded(event.world, event.getChunk());
        for (Object tile : event.getChunk().chunkTileEntityMap.values()) {
            if (tile instanceof hmggvcmob.tile.TileEntityFlag) ((hmggvcmob.tile.TileEntityFlag)tile).setFlagData();
            else if (tile instanceof FactionStandard.StandardTile) FactionStandard.loaded(event.world, (FactionStandard.StandardTile)tile);
        }
        MilitaryRoads.chunkReady(event.world, event.getChunk().xPosition, event.getChunk().zPosition);
        for (List section : event.getChunk().entityLists) {
            for (Object entity : section) {
                if (entity instanceof EntityMilitaryUnit) {
                    EntityMilitaryUnit unit = (EntityMilitaryUnit)entity;
                    RegionalForces.track(unit);
                    unit.recordSettlementDefense();
                }
            }
        }
    }

    @SubscribeEvent
    public void beforePopulation(net.minecraftforge.event.terraingen.PopulateChunkEvent.Pre event) {
        if (!event.world.isRemote && Thread.currentThread() == serverThread) {
            ModularSettlements.beforePopulation(event.world, event.chunkX, event.chunkZ);
        }
    }

    @SubscribeEvent
    public void afterPopulation(PopulateChunkEvent.Post event) {
        if (!event.world.isRemote && Thread.currentThread() == serverThread)
            AtlasTerrain.chunkPopulated(event.world, event.chunkX, event.chunkZ);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void protectSettlementLakes(PopulateChunkEvent.Populate event) {
        if (!onServerThread() || event.world.isRemote || event.world.perWorldStorage == null
                || event.getResult() == Event.Result.DENY || isOutsideSettlementPopulation(event.world)) return;
        if (event.type != PopulateChunkEvent.Populate.EventType.LAKE
                && event.type != PopulateChunkEvent.Populate.EventType.LAVA) return;
        int x = event.chunkX << 4, z = event.chunkZ << 4;
        if (ModularSettlements.get(event.world).protectsLake(event.chunkX, event.chunkZ)
                || MilitaryRoads.protectsLake(event.world, event.chunkX, event.chunkZ)
                || WorldSavedData_Flag.get(event.world).inBounds(x, z, x + 30, z + 30).stream()
                    .flatMap(site -> site.bounds().stream())
                    .anyMatch(part -> part.minX <= x + 30 && part.maxX >= x && part.minZ <= z + 30 && part.maxZ >= z)) {
            event.setResult(Event.Result.DENY);
            if (MilitaryConfig.diagnostics) FMLLog.info("[GVCO generation] protected settlement from %s at population origin %d,%d",
                    event.type, event.chunkX, event.chunkZ);
        }
    }

    private static boolean isOutsideSettlementPopulation(World world) {
        return MilitarySites.isShowcase(world) || !MilitaryRegions.enabled(world);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void protectPlacement(BlockEvent.PlaceEvent event) {
        if (onServerThread() && !event.world.isRemote) {
            AtlasTerrain.blockChanged(event.world, event.x, event.z);
            if (event.player != null) ModularSettlements.protectEdit(event.world, event.x, event.z);
            if (event instanceof BlockEvent.MultiPlaceEvent) for (net.minecraftforge.common.util.BlockSnapshot block
                    : ((BlockEvent.MultiPlaceEvent) event).getReplacedBlockSnapshots()) {
                AtlasTerrain.blockChanged(event.world, block.x, block.z);
                if (event.player != null) ModularSettlements.protectEdit(event.world, block.x, block.z);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void protectBreak(BlockEvent.BreakEvent event) {
        if (onServerThread() && !event.world.isRemote) {
            AtlasTerrain.blockChanged(event.world, event.x, event.z);
            if (event.getPlayer() != null) ModularSettlements.protectEdit(event.world, event.x, event.z);
        }
    }

    @SubscribeEvent
    public void unload(ChunkEvent.Unload event) {
        if (event.world.isRemote || Thread.currentThread() != serverThread) return;
        AtlasTerrain.chunkUnloading(event.world, event.getChunk());
        for (List section : event.getChunk().entityLists) {
            for (Object entity : section) {
                if (!(entity instanceof EntityMilitaryUnit)) continue;
                EntityMilitaryUnit unit = (EntityMilitaryUnit)entity;
                unit.recordSettlementDefense();
                RegionalForces.untrack(unit);
                unit.unloadRecruit();
            }
        }
    }

    @SubscribeEvent
    public void drops(LivingDropsEvent event) {
        if (event.entityLiving.worldObj.isRemote) return;
        if (event.entityLiving instanceof EntityMilitaryTrader) {
            event.drops.clear();
            return;
        }
        if (event.entityLiving instanceof EntityMilitaryUnit) {
            MilitaryLoot.drop(event, (EntityMilitaryUnit)event.entityLiving);
            return;
        }
        if (MilitaryConfig.hostileCoinDrop <= 0 || event.entityLiving.worldObj.isRemote
                || !event.recentlyHit || !(event.source.getEntity() instanceof EntityPlayer)
                || !(event.entityLiving instanceof hmggvcmob.entity.IflagBattler)) return;
        EntityPlayer player = (EntityPlayer) event.source.getEntity();
        if (!MilitaryRelations.hostile(event.entityLiving, player)) return;
        int count = 1 + event.entityLiving.getRNG().nextInt(MilitaryConfig.hostileCoinDrop);
        event.drops.add(new EntityItem(event.entityLiving.worldObj, event.entityLiving.posX, event.entityLiving.posY,
                event.entityLiving.posZ, new ItemStack(MilitarySupplies.coinItem(0), count)));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void militaryReputation(LivingDeathEvent event) {
        if (event.entityLiving.worldObj.isRemote || MilitaryVehicles.incidentalCollision(event.source)) return;
        TerritoryCapture.combat(event.entityLiving, event.source, true);
        MilitaryReputation.death(event.entityLiving, event.source);
        recordCombatThreat(event.entityLiving, event.source, true);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void militaryDamage(LivingHurtEvent event) {
        if (event.entityLiving.worldObj.isRemote || event.ammount <= 0 || MilitaryVehicles.incidentalCollision(event.source)) return;
        Entity source = MilitaryReputation.attackSource(event.source);
        if (source != null && source != event.entityLiving) {
            if (event.entityLiving instanceof EntityPlayer) SettlementTravel.combat(event.entityLiving.getUniqueID());
            SettlementTravel.combat(source instanceof EntityPlayer ? source.getUniqueID() : MilitaryReputation.responsible(event.source));
        }
        TerritoryCapture.combat(event.entityLiving, event.source, false);
        MilitaryReputation.hurt(event.entityLiving, event.source);
        recordCombatThreat(event.entityLiving, event.source, false);
    }

    private static void recordCombatThreat(EntityLivingBase victim, DamageSource damage, boolean casualty) {
        if (!(victim instanceof EntityLiving) || !(victim instanceof IGVCmob)
                || !(victim instanceof IPlatoonable) || !(victim instanceof IFF)) return;
        EntityLivingBase attacker = combatAttacker(MilitaryReputation.attackSource(damage));
        if (attacker == null || attacker == victim || victim.isOnSameTeam(attacker)
                || ((IFF)victim).is_this_entity_friend(attacker)) return;
        long now = victim.worldObj.getTotalWorldTime();
        ((IGVCmob)victim).getMoveToPositionMng().withdrawal().hit(attacker, now);
        PlatoonOBJ squad = ((IPlatoonable)victim).getPlatoon();
        if (squad != null) {
            squad.reportThreat(attacker, now);
            if (casualty) squad.reportCasualty((EntityLiving)victim);
        }
    }

    static EntityLivingBase combatAttacker(Entity source) {
        if (source instanceof HMGEntityBulletBase) {
            source = ((HMGEntityBulletBase)source).thrower;
        }
        return source instanceof EntityLivingBase ? (EntityLivingBase)source : null;
    }

    @Override
    public Object getServerGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        return id == MilitaryNetwork.GUI ? new MilitaryContainer(player, x) : null;
    }

    @Override
    public Object getClientGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        return id == MilitaryNetwork.GUI ? GVCMobPlus.proxy.militaryGui(player, x) : null;
    }
}
