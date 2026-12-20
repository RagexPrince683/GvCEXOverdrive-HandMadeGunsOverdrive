package hmggvcmob.military;

import com.glowingfederal.uqe.api.QuestAPI;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.storage.ISaveHandler;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.channels.Channels;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.util.Map;
import java.util.UUID;

import static hmggvcmob.military.QuestOperations.*;

final class QuestPayments implements QuestAPI.RetryableReward {
    private static final String RECEIPTS = "GvcoQuestInventory";

    @Override
    public boolean canGrant(QuestAPI.Context quest, Map<String, String> parameters) {
        return quest.player().nativePlayer(EntityPlayerMP.class)
                .map(player -> canSettle(player, quest.data(), quest.instance())).orElse(false);
    }

    static boolean canSettle(EntityPlayerMP player, Map<String, String> data, UUID receipt) {
        MilitaryEconomy.Account account = MilitaryEconomy.get().account(player.getUniqueID());
        if (account.questPayments.contains(receipt)) return true;
        return longNumber(data, "currency") <= MilitaryEconomy.MAX_BALANCE - account.currency
                && (receipts(player).getBoolean(id(receipt)) || inventory(player, data) != null);
    }

    @Override
    public void grant(QuestAPI.Context quest, Map<String, String> parameters) {
        EntityPlayerMP player = quest.player().nativePlayer(EntityPlayerMP.class).orElseThrow(IllegalStateException::new);
        MilitaryEconomy economy = MilitaryEconomy.get();
        MilitaryEconomy.Account account = economy.account(player.getUniqueID());
        Map<String, String> data = quest.data();
        UUID receipt = quest.instance();
        try {
            if (!account.questPayments.contains(receipt)) {
                commitInventory(player, data, receipt);
                account.currency += longNumber(data, "currency");
                MilitaryQuests.increment(account.finishedQuests, data.get("contract"));
                MilitaryReputation.adjust(account, data.get("faction"), number(data, "reputation"));
                cooldown(account, data);
                MilitaryQuests.completed(player, account, data);
                account.questPayments.add(receipt);
                economy.changed(account);
            }
            // The payout and receipt share the same GVCO account snapshot. Reflush it after any failed write.
            ISaveHandler save = worldSave();
            NBTTagCompound outer = new NBTTagCompound();
            NBTTagCompound payload = new NBTTagCompound();
            economy.writeToNBT(payload);
            outer.setTag("data", payload);
            write(outer, save.getMapFileFromName(MilitaryEconomy.NAME).toPath());
            economy.setDirty(false);
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    private static void commitInventory(EntityPlayerMP player, Map<String, String> data, UUID receipt) throws IOException {
        if (data.get("item").isEmpty() && data.get("items").isEmpty()) return;
        NBTTagCompound receipts = writableReceipts(player);
        if (receipts.getBoolean(id(receipt))) return;
        MilitaryInventory next = inventory(player, data);
        if (next == null) throw new IllegalStateException("Inventory changed before contract settlement");
        MilitaryInventory previous = new MilitaryInventory(player.inventory);
        next.commit();
        receipts.setBoolean(id(receipt), true);
        try {
            NBTTagCompound snapshot = new NBTTagCompound();
            player.writeToNBT(snapshot);
            write(snapshot, playerFile(player));
        } catch (IOException | RuntimeException failure) {
            previous.commit();
            receipts.removeTag(id(receipt));
            throw failure;
        }
    }

    /** The integrated host can load level.dat first after a crash. Replay its newer inventory checkpoint on login. */
    static void recoverIntegratedInventory(EntityPlayerMP player) {
        MinecraftServer server = MinecraftServer.getServer();
        if (!server.isSinglePlayer() || !player.getCommandSenderName().equals(server.getServerOwner())) return;
        Path path = playerFile(player);
        if (!Files.isRegularFile(path)) return;
        try (InputStream input = Files.newInputStream(path)) {
            NBTTagCompound saved = CompressedStreamTools.readCompressed(input);
            NBTTagCompound disk = saved.getCompoundTag("ForgeData").getCompoundTag(EntityPlayer.PERSISTED_NBT_TAG);
            NBTTagCompound savedReceipts = disk.getCompoundTag(RECEIPTS), current = receipts(player);
            if (!current.func_150296_c().containsAll(savedReceipts.func_150296_c())) {
                player.inventory.readFromNBT(saved.getTagList("Inventory", 10));
                NBTTagCompound persisted = player.getEntityData().getCompoundTag(EntityPlayer.PERSISTED_NBT_TAG);
                persisted.setTag(RECEIPTS, savedReceipts);
                player.getEntityData().setTag(EntityPlayer.PERSISTED_NBT_TAG, persisted);
            }
        } catch (IOException failure) {
            cpw.mods.fml.common.FMLLog.warning("[GVCO] Could not reconcile the quest inventory checkpoint: %s", failure);
        }
    }

    private static NBTTagCompound receipts(EntityPlayerMP player) {
        return player.getEntityData().getCompoundTag(EntityPlayer.PERSISTED_NBT_TAG).getCompoundTag(RECEIPTS);
    }

    private static NBTTagCompound writableReceipts(EntityPlayerMP player) {
        NBTTagCompound root = player.getEntityData();
        if (!root.hasKey(EntityPlayer.PERSISTED_NBT_TAG, 10)) root.setTag(EntityPlayer.PERSISTED_NBT_TAG, new NBTTagCompound());
        NBTTagCompound persisted = root.getCompoundTag(EntityPlayer.PERSISTED_NBT_TAG);
        if (!persisted.hasKey(RECEIPTS, 10)) persisted.setTag(RECEIPTS, new NBTTagCompound());
        return persisted.getCompoundTag(RECEIPTS);
    }

    private static MilitaryInventory inventory(EntityPlayerMP player, Map<String, String> data) {
        MilitaryInventory inventory = new MilitaryInventory(player.inventory);
        String item = data.get("item"), rewards = data.get("items");
        if (!item.isEmpty()) {
            ItemStack requested = UnitPresets.Preset.item(item);
            if (requested == null || !inventory.take(requested, number(data, "amount"))) return null;
        }
        if (!rewards.isEmpty()) {
            for (String entry : rewards.split(",")) {
                ItemStack reward = MilitaryQuests.rewardStack(entry);
                if (reward == null || !inventory.add(reward, reward.stackSize)) return null;
            }
        }
        return inventory;
    }

    static void cooldown(MilitaryEconomy.Account account, Map<String, String> data) {
        long now = MilitaryEconomy.now();
        account.questCooldowns.values().removeIf(until -> until <= now);
        int delay = number(data, "cooldown");
        if (delay > 0) account.questCooldowns.put(data.get("contract"), now + delay);
        MilitaryEconomy.get().changed(account);
    }

    private static ISaveHandler worldSave() {
        return MinecraftServer.getServer().worldServerForDimension(0).getSaveHandler();
    }

    private static Path playerFile(EntityPlayerMP player) {
        return worldSave().getWorldDirectory().toPath().resolve("playerdata").resolve(id(player.getUniqueID()) + ".dat");
    }

    private static void write(NBTTagCompound data, Path target) throws IOException {
        Path temporary = Files.createTempFile(target.getParent(), ".gvco-quest-", ".tmp");
        try {
            try (OutputStream output = Files.newOutputStream(temporary)) {
                CompressedStreamTools.writeCompressed(data, output);
            }
            try (FileChannel file = FileChannel.open(temporary, StandardOpenOption.WRITE)) {
                file.force(true);
            }
            Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }
}
