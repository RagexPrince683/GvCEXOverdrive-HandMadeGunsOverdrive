package hmggvcmob.military;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Stored inside the authoritative settlement record. Times use persisted dimension ticks. */
final class SiegeState {
    enum Phase { SECURE, ASSAULT, CONTESTED, SECURING, RECOVERING }
    enum Block { NONE, WITHDRAWING, DEFENDERS, OBJECTIVE, RIVALS, RESERVES, SUPERIORITY, UNLOADED, DISABLED }

    Phase phase = Phase.SECURE;
    Block block = Block.NONE;
    boolean administrative;
    int waves = -1, failures, deployed, standing, reinforcement;
    long recoverFrom, dispatchAt, quietUntil;
    final Map<UUID, Defender> defenders = new HashMap<>();
    final Set<UUID> declared = new HashSet<>();
    final Set<UUID> alignedFormations = new HashSet<>();
    final Set<String> rivalFactions = new HashSet<>();
    final Set<UUID> challengers = new HashSet<>();
    final CampaignResistance.Operation operation = new CampaignResistance.Operation();

    int capacity(Occupation site) {
        SiegeRules.Reserve rule = SiegeRules.reserve(site);
        return rule == null || !site.occupied() || !site.capturable() || !canDeploy(site, rule) ? 0 : rule.waves;
    }

    int available(Occupation site) {
        SiegeRules.Reserve rule = SiegeRules.reserve(site);
        return SiegeRules.reserves && rule != null && canDeploy(site, rule) ? Math.max(0, waves) : 0;
    }

    private static boolean canDeploy(Occupation site, SiegeRules.Reserve rule) {
        int garrison = site.personnelLimit(false);
        int patrol = site.personnelLimit(true);
        int standingLimit = garrison < 0 ? MilitaryConfig.garrisonSize : garrison * MilitaryConfig.reinforcementPercent / 100;
        int patrolLimit = patrol < 0 ? MilitaryConfig.patrolSize : patrol * MilitaryConfig.reinforcementPercent / 100;
        return rule.infantry > 0 && (standingLimit > 0 && MilitaryConfig.garrisonRate > 0
                || patrolLimit > 0 && MilitaryConfig.patrolRate > 0) || MilitaryVehicles.hasSiegeCrew(site);
    }

    boolean recover(Occupation site, long now) {
        int old = waves;
        if (waves < 0) waves = capacity(site);
        waves = Math.min(waves, capacity(site));
        if (site.attackingFaction.isEmpty() && waves < capacity(site) && SiegeRules.reserves) {
            if (recoverFrom <= 0) recoverFrom = now;
            long elapsed = Math.max(0, now - recoverFrom);
            int interval = SiegeRules.reserve(site).recovery;
            int restored = (int)Math.min(capacity(site) - waves, elapsed / interval);
            waves += restored;
            recoverFrom += (long)restored * interval;
        }
        return old != waves;
    }

    NBTTagCompound write() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("Phase", phase.name());
        if (administrative) tag.setBoolean("Administrative", true);
        tag.setInteger("Waves", waves);
        tag.setInteger("DeploymentFailures", failures);
        tag.setInteger("WavesDeployed", deployed);
        tag.setLong("RecoverFrom", recoverFrom);
        tag.setLong("DispatchAt", dispatchAt);
        tag.setLong("QuietUntil", quietUntil);
        if (operation.lastActive > 0 || !operation.hostileContacts.isEmpty() || !operation.defendingContacts.isEmpty())
            tag.setTag("CampaignOperation", operation.write());
        NBTTagList roster = new NBTTagList();
        defenders.forEach((id, defender) -> {
            NBTTagCompound row = new NBTTagCompound();
            row.setString("Id", id.toString());
            row.setInteger("ChunkX", defender.x);
            row.setInteger("ChunkZ", defender.z);
            row.setBoolean("Wave", defender.wave);
            roster.appendTag(row);
        });
        tag.setTag("Defenders", roster);
        NBTTagList aggression = new NBTTagList();
        declared.forEach(id -> aggression.appendTag(new NBTTagString(id.toString())));
        tag.setTag("Aggression", aggression);
        NBTTagList allies = new NBTTagList();
        alignedFormations.forEach(id -> allies.appendTag(new NBTTagString(id.toString())));
        tag.setTag("AlignedFormations", allies);
        NBTTagList rivals = new NBTTagList();
        rivalFactions.forEach(faction -> rivals.appendTag(new NBTTagString(faction)));
        tag.setTag("RivalFactions", rivals);
        NBTTagList players = new NBTTagList();
        challengers.forEach(id -> players.appendTag(new NBTTagString(id.toString())));
        tag.setTag("Challengers", players);
        return tag;
    }

    void read(NBTTagCompound tag) {
        administrative = tag.getBoolean("Administrative");
        try { phase = Phase.valueOf(tag.getString("Phase")); }
        catch (IllegalArgumentException ignored) { phase = Phase.SECURE; }
        waves = tag.hasKey("Waves", 99) ? Math.max(-1, tag.getInteger("Waves")) : -1;
        failures = Math.max(0, tag.getInteger("DeploymentFailures"));
        deployed = Math.max(0, tag.getInteger("WavesDeployed"));
        recoverFrom = Math.max(0, tag.getLong("RecoverFrom"));
        dispatchAt = Math.max(0, tag.getLong("DispatchAt"));
        quietUntil = Math.max(0, tag.getLong("QuietUntil"));
        if (tag.hasKey("CampaignOperation", 10)) operation.read(tag.getCompoundTag("CampaignOperation"));
        NBTTagList roster = tag.getTagList("Defenders", 10);
        for (int i = 0; i < roster.tagCount(); i++) {
            NBTTagCompound row = roster.getCompoundTagAt(i);
            UUID id = MilitaryEconomy.parseUuid(row.getString("Id"));
            if (id != null) defenders.put(id, new Defender(row.getInteger("ChunkX"), row.getInteger("ChunkZ"), row.getBoolean("Wave")));
        }
        NBTTagList aggression = tag.getTagList("Aggression", 8);
        for (int i = 0; i < aggression.tagCount(); i++) {
            UUID id = MilitaryEconomy.parseUuid(aggression.getStringTagAt(i));
            if (id != null) declared.add(id);
        }
        readIds(tag.getTagList("AlignedFormations", 8), alignedFormations);
        readIds(tag.getTagList("Challengers", 8), challengers);
        NBTTagList rivals = tag.getTagList("RivalFactions", 8);
        for (int i = 0; i < rivals.tagCount(); i++) {
            String id = rivals.getStringTagAt(i);
            if (MilitaryRelations.isFaction(id) || FactionDissolution.playerReference(id)) rivalFactions.add(id);
        }
    }

    private static void readIds(NBTTagList list, Set<UUID> destination) {
        for (int i = 0; i < list.tagCount(); i++) {
            UUID id = MilitaryEconomy.parseUuid(list.getStringTagAt(i));
            if (id != null) destination.add(id);
        }
    }

    static final class Defender {
        final int x, z;
        final boolean wave;
        long missingSince = -1;

        Defender(int x, int z, boolean wave) {
            this.x = x;
            this.z = z;
            this.wave = wave;
        }
    }
}
