
package hmggvcmob.military;

import cpw.mods.fml.common.FMLLog;
import hmggvcmob.entity.util.PlatoonOBJ;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.entity.player.EntityPlayerMP;
import java.util.UUID;

final class MilitaryRecruitment {
    private MilitaryRecruitment() {}

    static void open(EntityPlayer player, EntityMilitaryTrader trader) {
        Occupation post = trader.post();
        if (!permitted(player, trader, post)) {
            refused(player);
            return;
        }
        if (player instanceof EntityPlayerMP) MilitaryNetwork.openRecruitment((EntityPlayerMP)player, trader);
    }

    static String hire(EntityPlayer player, int traderId, String presetId) {
        Entity entity = player.worldObj.getEntityByID(traderId);
        if (!(entity instanceof EntityMilitaryTrader)) return "trader";
        EntityMilitaryTrader trader = (EntityMilitaryTrader) entity;
        Occupation post = trader.post();
        if (!permitted(player, trader, post)) return "denied";
        if (!MilitaryTraders.canRecruit(trader.location().role)) return "unavailable";
        if (MilitaryVehicles.isCrewOffer(presetId)) return MilitaryVehicles.hireCrewOffer(player, trader, presetId);
        UnitPresets.Preset preset = UnitPresets.get(presetId);
        if (preset == null || !UnitPresets.pool(trader.faction(), false).contains(preset)) return "unavailable";
        String lock = lock(player, preset);
        if (!lock.isEmpty()) return lock;
        MilitaryEconomy economy = MilitaryEconomy.get();
        MilitaryEconomy.Account account = economy.account(player.getUniqueID());
        if (account.activeCount() >= limit(account.owner)) return "limit";
        int price = price(player.getUniqueID(), preset);
        if (account.currency < price) return "funds";

        EntityMilitaryUnit unit = new EntityMilitaryUnit(player.worldObj);
        Occupation.TraderLocation location = trader.location();
        ChunkCoordinates spot = MilitaryOccupation.findSpace(player.worldObj, location.x, location.y, location.z, 1, 5, false, unit);
        if (spot == null) return "space";
        unit.configure(preset, player.getUniqueID(), null);
        if (!CampaignProgress.eligible(player)) unit.getEntityData().setBoolean(CampaignProgress.ADMIN_ENTITY, true);
        if (!player.worldObj.spawnEntityInWorld(unit)) return "space";
        account.currency -= price;
        unit.setPlatoon(PlatoonOBJ.create(unit));
        unit.getPlatoon().follow(player);
        economy.recruit(unit, preset);
        CampaignProgress.recruited(player, unit, preset);
        if (MilitaryConfig.diagnostics) FMLLog.info("[GVC military] %s hired %s for %d from %s",
                player.getCommandSenderName(), preset.id, price, post.id);
        return "hired";
    }

    static boolean permitted(EntityPlayer player, EntityMilitaryTrader trader, Occupation post) {
        Occupation.TraderLocation location = trader.location();
        return post != null && location != null && trader.isEntityAlive()
                && trader.getUniqueID().equals(location.entity)
                && player.isEntityAlive() && player.getDistanceSqToEntity(trader) <= 64
                && player.canEntityBeSeen(trader) && stationRestriction(player, post, trader.faction()).isEmpty();
    }

    static String stationRestriction(EntityPlayer player, Occupation post, String faction) {
        if (!MilitaryConfig.recruitment) return "stations_disabled";
        if (post.owner != null && !post.owner.equals(player.getUniqueID())) return "stations_owner";
        if (player.getUniqueID().equals(post.claimant)) return "stations_claimant";
        if (faction.isEmpty()) return "stations_unstaffed";
        if (MilitaryRelations.hostileToPlayer(player.getUniqueID(), faction)) return "stations_standing";
        return FactionOffice.controls(player.getUniqueID(), post) || MilitaryRelations.permitsTrade(player, faction) ? "" : "stations_standing";
    }

    static int price(UUID player, UnitPresets.Preset preset) {
        return (int) Math.max(1, ((long) preset.recruitmentCost * (100 - MilitaryRelations.discount(player, preset.faction)) + 99) / 100);
    }

    static boolean mobilize(EntityPlayer player, EntityMilitaryUnit unit) {
        UnitPresets.Preset preset = unit.preset();
        String response = "unavailable";
        if (preset != null && preset.recruitable && unit.owner() == null && unit.isEntityAlive()
                && unit.groundVehicle() == null && unit.ridingEntity == null && unit.getAttackTarget() == null
                && player.getDistanceSqToEntity(unit) < 36) {
            MilitaryEconomy economy = MilitaryEconomy.get();
            MilitaryEconomy.Account account = economy.account(player.getUniqueID());
            response = lock(player, preset);
            int cost = price(account.owner, preset);
            if (response.isEmpty()) {
                if (account.activeCount() >= limit(account.owner)) response = "limit";
                else if (account.currency < cost) response = "funds";
                else {
                    account.currency -= cost;
                    unit.mobilize(player);
                    if (!CampaignProgress.eligible(player)) unit.getEntityData().setBoolean(CampaignProgress.ADMIN_ENTITY, true);
                    economy.recruit(unit, preset);
                    CampaignProgress.recruited(player, unit, preset);
                    response = "hired";
                }
            }
        }
        player.addChatComponentMessage(new ChatComponentTranslation("gvc.military.result." + response));
        return true;
    }

    static String lock(EntityPlayer player, UnitPresets.Preset preset) {
        UUID owner = player.getUniqueID();
        if (MilitaryRelations.hostileToPlayer(owner, preset.faction)
                || MilitaryRelations.personalReputation(owner, preset.faction) < MilitaryRelations.requirement(preset)) return "reputation_locked";
        if (preset.allegianceRequired && !preset.faction.equals(MilitaryRelations.serviceFaction(owner))
                && !MilitaryRelations.member(owner, preset.faction)) return "allegiance_locked";
        return "";
    }

    static int limit(UUID player) {
        String service = MilitaryRelations.serviceFaction(player);
        if (!MilitaryReputation.allianceCandidate(service)) return MilitaryConfig.playerLimit;
        int tier = MilitaryRelations.recruitmentTier(service, MilitaryRelations.personalReputation(player, service));
        int index = Math.max(0, Math.min(tier - 1, MilitaryConfig.commissionPersonnelLimits.length - 1));
        return Math.min(MilitaryConfig.playerLimit, MilitaryConfig.commissionPersonnelLimits[index]);
    }

    static String pledge(EntityPlayerMP player, int traderId, String faction) {
        Entity entity = player.worldObj.getEntityByID(traderId);
        if (!(entity instanceof EntityMilitaryTrader)) return "trader";
        EntityMilitaryTrader trader = (EntityMilitaryTrader) entity;
        Occupation post = trader.post();
        if (!permitted(player, trader, post) || !trader.faction().equals(faction)
                || !MilitaryTraders.canRecruit(trader.location().role)) return "denied";
        return FactionOffice.requestPledge(player, faction);
    }

    static void refused(EntityPlayer player) {
        player.addChatComponentMessage(new ChatComponentTranslation("gvc.military.trade.denied"));
    }

    static boolean assign(EntityPlayer player, UUID followerId, UUID leaderId) {
        MilitaryEconomy economy = MilitaryEconomy.get();
        EntityMilitaryUnit follower = economy.loaded(followerId);
        EntityMilitaryUnit leader = economy.loaded(leaderId);
        if (follower == null || leader == null || follower == leader || !follower.canBeCommandedBy(player)
                || !leader.canBeCommandedBy(player) || leader.commandRank() <= follower.commandRank()
                || leader.worldObj != player.worldObj || follower.worldObj != player.worldObj
                || player.getDistanceSqToEntity(leader) > 96 * 96 || player.getDistanceSqToEntity(follower) > 96 * 96) return false;
        MilitaryEconomy.Account account = economy.account(player.getUniqueID());
        if (account.roster.get(followerId).group != null || account.roster.get(leaderId).group != null) return false;
        PlatoonOBJ platoon = leader.getPlatoon();
        if (platoon == null || !leaderId.equals(platoon.leaderId())) {
            platoon = PlatoonOBJ.create(leader);
            leader.setPlatoon(platoon);
            platoon.follow(player);
        }
        if (follower.getPlatoon() != platoon) {
            if (!platoon.hasRoom()) return false;
            follower.setPlatoon(platoon);
        }
        economy.updateAssignment(follower);
        economy.updateAssignment(leader);
        return true;
    }
}
