package hmggvcmob.proxy;
import cpw.mods.fml.client.registry.ClientRegistry;
import cpw.mods.fml.common.registry.GameRegistry;
import hmggvcmob.event.EventRenderPlatoonInfo;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraftforge.common.MinecraftForge;

import static hmggvcmob.GVCMobPlus.VEHICLES_ENABLED;
import hmggvcmob.entity.*;
import hmggvcmob.entity.friend.*;
import hmggvcmob.entity.guerrilla.*;
import hmggvcmob.render.*;
import hmggvcmob.military.EntityMilitaryTrader;
import hmggvcmob.military.EntityMilitaryUnit;
import hmggvcmob.military.EntityCivilian;
import hmggvcmob.military.client.RenderCivilian;
import hmggvcmob.military.client.MilitaryClientEvents;
import hmggvcmob.military.client.ArmyCommandScreen;
import hmggvcmob.military.MilitaryNetwork;
import hmggvcmob.military.client.MilitaryFieldManual;
import hmggvcmob.military.client.MilitaryScreen;
import hmggvcmob.military.client.MerchantScreen;
import hmggvcmob.military.client.AchievementsScreen;
import hmggvcmob.military.client.CampaignToast;
import hmggvcmob.military.client.RenderMilitaryUnit;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import hmggvcmob.tile.TileEntityFlag;
import hmggvcmob.tile.TileEntityMobSpawner_Extend;

import hmggvcmob.tile.TileEntityMobSpawner_OneTime;
import net.minecraft.client.renderer.entity.RenderSnowball;
//import net.java.games.input.Keyboard;
import net.minecraft.init.Items;
import net.minecraft.world.World;
import cpw.mods.fml.client.FMLClientHandler;
import cpw.mods.fml.client.registry.RenderingRegistry;

public class ClientProxyGVCM extends CommonSideProxyGVCM {
    //�L�[��UnlocalizedName�A�o�C���h����L�[�̑Ή������l�iKeyboard�N���X�Q�Ƃ̂��Ɓj�A�J�e�S���[��
    //public static final KeyBinding Speedreload = new KeyBinding("Key.reload", Keyboard.KEY_R, "CategoryName");
	@Override
	public World getCilentWorld(){
		return FMLClientHandler.instance().getClient().theWorld;
		}
	
	
	@Override
	public void registerClientEvents() {
		MinecraftForge.EVENT_BUS.register(new EventRenderPlatoonInfo());
        MilitaryClientEvents.register();
        MinecraftForge.EVENT_BUS.register(new hmggvcmob.military.client.NpcQuestIndicators());
        hmggvcmob.military.client.OperationJournal.register();
        ArmyCommandScreen.register();
        hmggvcmob.military.client.TerritoryAtlasScreen.register();
        hmggvcmob.military.client.MilitaryReputationHud.register();
	}

    @Override
    public Object militaryGui(EntityPlayer player, int trader) {
        return new MilitaryScreen(player, trader);
    }

    @Override
    public void handleMilitarySnapshot(int window, NBTTagCompound snapshot) {
        if (window == MilitaryNetwork.ALLEGIANCE_WINDOW) {
            Minecraft client = Minecraft.getMinecraft();
            client.func_152344_a(() -> {
                if (client.theWorld != null) hmggvcmob.military.client.MilitaryReputationHud.accept(client.theWorld, snapshot);
            });
            return;
        }
        scheduleClientPacket(world -> {
            Minecraft client = Minecraft.getMinecraft();
            if (window == MilitaryNetwork.TITLES_WINDOW) {
                hmggvcmob.military.client.TitlesScreen.receive(client, snapshot);
                return;
            }
            if (window == MilitaryNetwork.CAMPAIGN_WINDOW) {
                AchievementsScreen.receive(client, snapshot);
                return;
            }
            if (window == MilitaryNetwork.CAMPAIGN_TOAST_WINDOW) {
                CampaignToast.receive(client, snapshot);
                return;
            }
            if (window == MilitaryNetwork.RESOURCES_WINDOW) {
                hmggvcmob.military.client.ResourceHud.receive(world, snapshot);
                return;
            }
            if (window == MilitaryNetwork.SIEGE_WINDOW) {
                hmggvcmob.military.client.MilitaryReputationHud.acceptSiege(world, snapshot);
                return;
            }
            if (window == MilitaryNetwork.QUEST_INDICATORS_WINDOW) {
                hmggvcmob.military.client.NpcQuestIndicators.accept(world, snapshot);
                return;
            }
            if (window == MilitaryNetwork.FACTION_WINDOW) {
                hmggvcmob.military.client.FactionOfficeScreen.receive(client, snapshot);
                return;
            }
            if (window == MilitaryNetwork.FACTION_OVERVIEW_WINDOW) {
                hmggvcmob.military.client.FactionOverviewScreen.receive(client, snapshot);
                return;
            }
            if (window == MilitaryNetwork.ATLAS_WINDOW) {
                hmggvcmob.military.client.TerritoryAtlasScreen.receive(client, snapshot);
                return;
            }
            if (window == MilitaryNetwork.MANUAL_WINDOW) {
                openFieldManual();
                return;
            }
            if (ArmyCommandScreen.snapshot(window, snapshot)) return;
            if (client.currentScreen instanceof MilitaryScreen) {
                ((MilitaryScreen) client.currentScreen).applySnapshot(window, snapshot);
            } else if (client.currentScreen instanceof MerchantScreen) {
                ((MerchantScreen) client.currentScreen).applySnapshot(window, snapshot);
            }
        });
    }

    @Override public void openFieldManual() { MilitaryFieldManual.open(Minecraft.getMinecraft()); }

	@Override
	public void scheduleClientPacket(java.util.function.Consumer<World> action) {
		Minecraft client = Minecraft.getMinecraft();
		WorldClient world = client.theWorld;
		if (world != null) {
			client.func_152344_a(() -> {
				if (client.theWorld == world) action.accept(world);
			});
		}
	}

	public void initSome(){
		super.initSome();
        RenderMilitaryWire.register();
        RenderArchitectureFurniture.register();
		RenderingRegistry.registerEntityRenderingHandler(GVCEntityGuerrilla.class, new RenderMilitaryUnit("insurgency", 0));
		RenderingRegistry.registerEntityRenderingHandler(GVCEntityGuerrilla_Flamer.class, new RenderMilitaryUnit("insurgency", 2));
		//RenderingRegistry.registerEntityRenderingHandler(GVCEntityGuerrilla.class, new GVCRenderGuerrillaobj());
		
		RenderingRegistry.registerEntityRenderingHandler(GVCEntityGuerrillaSP.class, new RenderMilitaryUnit("insurgency", 2));
		RenderingRegistry.registerEntityRenderingHandler(GVCEntityGuerrillaRPG.class, new RenderMilitaryUnit("insurgency", 2));
		RenderingRegistry.registerEntityRenderingHandler(GVCEntityGuerrillaSG.class, new RenderMilitaryUnit("insurgency", 2));
		RenderingRegistry.registerEntityRenderingHandler(GVCEntityGuerrillaMG.class, new RenderMilitaryUnit("insurgency", 2));
		RenderingRegistry.registerEntityRenderingHandler(GVCEntityGuerrillaBM.class, GVCRenderGuerrilla.onlyoneTexture("bommer"));
		RenderingRegistry.registerEntityRenderingHandler(GVCEntityGuerrillaP.class, new RenderMilitaryUnit("insurgency", 2));
		RenderingRegistry.registerEntityRenderingHandler(GVCEntityGuerrillaSkeleton.class, GVCRenderGuerrilla.onlyoneTexture("skeleton_guerrilla"));
		RenderingRegistry.registerEntityRenderingHandler(GVCEntityGuerrilla_ender.class, new RenderMilitaryUnit("insurgency", 2));
		
		RenderingRegistry.registerEntityRenderingHandler(GVCEntityGuerrillaM.class, new GVCRenderGuerrillaM());
		
		RenderingRegistry.registerEntityRenderingHandler(GVCEntityGK.class, new GVCRenderGK());

//		RenderingRegistry.registerEntityRenderingHandler(GVCEntityTank.class, new GVCRenderTankobj());
//		RenderingRegistry.registerEntityRenderingHandler(TU95.class, new GVCRenderTU95());
//		RenderingRegistry.registerEntityRenderingHandler(GVCEntityTankT90.class, new GVCRenderTankT90());
		/*if(GVCMobPlus.cfg_modelobj){
			RenderingRegistry.registerEntityRenderingHandler(GVCEntityAPC.class, new GVCRenderAPCobj());
			RenderingRegistry.registerEntityRenderingHandler(GVCEntityHeli.class, new GVCRenderHeliobj());
		}else{
			RenderingRegistry.registerEntityRenderingHandler(GVCEntityAPC.class, new GVCRenderAPC());
			RenderingRegistry.registerEntityRenderingHandler(GVCEntityHeli.class, new GVCRenderHeli());
		}*/
		
		
//		RenderingRegistry.registerEntityRenderingHandler(GVCEntityAPC.class, new GVCRenderAPC());
//		RenderingRegistry.registerEntityRenderingHandler(GVCEntityHeli.class, new GVCRenderHeliobj());
//		RenderingRegistry.registerEntityRenderingHandler(GVCEntityWZ10AttackHeli.class, new GVCRenderWZ10AttackHeli());
		if (VEHICLES_ENABLED) RenderingRegistry.registerEntityRenderingHandler(GVCEntityDrawn.class, new GVCRenderDrawn());

		
		
//		RenderingRegistry.registerEntityRenderingHandler(GVCEntityJeep.class, new GVCRenderJeep());
//		RenderingRegistry.registerEntityRenderingHandler(GVCEntityAAG.class, new GVCRenderAAG());
		RenderingRegistry.registerEntityRenderingHandler(EntityParachute.class, new GVCRenderParachute());

//		RenderingRegistry.registerEntityRenderingHandler(GVCEntityAA.class, new GVCRenderAA());
		
		//RenderingRegistry.registerEntityRenderingHandler(GVCEntityMobSpawner.class, new GVCRenderMobSpawner());
		RenderingRegistry.registerEntityRenderingHandler(GVCEntityMobSpawner.class, new RenderSnowball(Items.apple));
		RenderingRegistry.registerEntityRenderingHandler(GVCEntityMobSpawner2.class, new GVCRenderMobSpawner2());
		RenderingRegistry.registerEntityRenderingHandler(GVCEntityFlag.class, new GVCRenderFlag());
		
		
		
		RenderingRegistry.registerEntityRenderingHandler(GVCEntityPMC.class, new RenderMilitaryUnit("free_company", 0));
        RenderMilitaryUnit regionalPeople = new RenderMilitaryUnit();
        RenderingRegistry.registerEntityRenderingHandler(EntityMilitaryUnit.class, regionalPeople);
        RenderingRegistry.registerEntityRenderingHandler(EntityMilitaryTrader.class, regionalPeople);
        RenderingRegistry.registerEntityRenderingHandler(EntityCivilian.class, new RenderCivilian());
        RenderingRegistry.registerEntityRenderingHandler(hmggvcmob.military.EntityTraderMarker.class,
                new hmggvcmob.military.client.RenderTraderMarker());
		RenderingRegistry.registerEntityRenderingHandler(GVCEntityPMCSP.class, new RenderMilitaryUnit("free_company", 2));
		RenderingRegistry.registerEntityRenderingHandler(GVCEntityPMCMG.class, new RenderMilitaryUnit("free_company", 2));
		RenderingRegistry.registerEntityRenderingHandler(GVCEntityPMCRPG.class, new RenderMilitaryUnit("free_company", 2));
		
//		RenderingRegistry.registerEntityRenderingHandler(GVCEntityPMCTank.class, new GVCRenderPMCTankobj());
//		RenderingRegistry.registerEntityRenderingHandler(GVCEntityPMCT90Tank.class, new GVCRenderTankT90PMC());
//		RenderingRegistry.registerEntityRenderingHandler(GVCEntitySoldierBMP.class, new GVCRenderBMP());
//		RenderingRegistry.registerEntityRenderingHandler(GVCEntityPMCBMP.class, new GVCRenderPMCBMP());
//		RenderingRegistry.registerEntityRenderingHandler(EntityChild.class, new GVCRenderSeat());
		RenderingRegistry.registerEntityRenderingHandler(GVCdummyhitbox.class, new GVCRenderSeat());
//		RenderingRegistry.registerEntityRenderingHandler(GVCEntityPMCHeli.class, new GVCRenderPMCHeliobj());
//		RenderingRegistry.registerEntityRenderingHandler(GVCEntityPlane.class, new GVCRenderPlane());
		RenderingRegistry.registerEntityRenderingHandler(GVCEntityFriendGK.class, new GVCRenderFriendGK());
		
		
		RenderingRegistry.registerEntityRenderingHandler(GVCEntitySoldier.class, new RenderMilitaryUnit("maritime", 0));
		RenderingRegistry.registerEntityRenderingHandler(GVCEntitySoldierSP.class, new RenderMilitaryUnit("maritime", 2));
		RenderingRegistry.registerEntityRenderingHandler(GVCEntitySoldierMG.class, new RenderMilitaryUnit("maritime", 2));
		RenderingRegistry.registerEntityRenderingHandler(GVCEntitySoldierRPG.class, new RenderMilitaryUnit("maritime", 2));
		
//		RenderingRegistry.registerEntityRenderingHandler(GVCEntitySoldierTank.class, new GVCRenderSoldierTankobj());
//		RenderingRegistry.registerEntityRenderingHandler(GVCEntitySoldierHeli.class, new GVCRenderSoldierHeliobj());

		if (VEHICLES_ENABLED) RenderingRegistry.registerEntityRenderingHandler(EntityMGAX55.class, new GVCRenderMGM());
	}
	
	
    @Override
    public void registerClientInfo() {
        //ClientRegistry.registerKeyBinding(Speedreload);
    }
    @Override
    public void registerTileEntity() {
        ClientRegistry.bindTileEntitySpecialRenderer(hmggvcmob.military.FactionStandard.StandardTile.class,
                new hmggvcmob.military.client.RenderFactionStandard());
		ClientRegistry.registerTileEntity(TileEntityFlag.class, "FlagTile", new RenderTileFlag());//※ついで
		GameRegistry.registerTileEntity(TileEntityMobSpawner_Extend.class, "MobspawnerEX");//※ついで
		GameRegistry.registerTileEntity(TileEntityMobSpawner_OneTime.class, "MobspawnerOneTime");//※ついで
    }
}
