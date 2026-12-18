
package hmggvcmob.military;

import hmggvcmob.camp.CampObj;
import hmggvcmob.camp.CampObjAndPos;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.util.MathHelper;

import java.util.Collection;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class Occupation extends CampObjAndPos {
    public enum State { ACTIVE, CONTESTED, NEUTRALIZED, FACTION_CONTROLLED }
    public enum Classification { SETTLEMENT, INFLUENCE, HOSTILE, ABANDONED }

    public final UUID id;
    public final String type;
    public final int radius, patrolRadius;
    public UUID owner, garrison, patrol;
    public long nextReinforcement;
    long nextSpoils;
    public int control, tenure;
    public boolean established;
    private String factionId, civilization;
    long occupiedSince, lastCapturePresence;
    int captureTicks;
    final SiegeState siege = new SiegeState();
    UUID claimant, captureCommander;
    UUID revenueConqueror;
    String revenueConquestFaction = "";
    SettlementRevenue.Donation revenueDonation;
    boolean captureRewardSpent;
    int restitutionOfferedTenure = -1;
    boolean restitutionRewardSpent;
    final Map<UUID, Integer> captureParticipation = new LinkedHashMap<>();
    String attackingFaction = "";
    public State state = State.ACTIVE;
    private final Map<String, TraderLocation> traders = new LinkedHashMap<>();
    private Classification classification = Classification.SETTLEMENT;
    private boolean capture = true, beacon = true;
    private SettlementCategory category;
    private List<SettlementFootprint> bounds = Collections.emptyList();
    private String archetype = "", registrationSource = "legacy_record";
    int[] developmentCenters = {};
    private int dimension;
    private int garrisonLimit = -1, patrolLimit = -1;
    private int sitePrice = 100;
    String hierarchy = "local";
    String[] equipment = {}, quests = {};
    int[] entrance = {}, rearEntrance = {}, patrolPoint = {}, guardPoint = {};
    int[] roadEntrance = {}, roadExit = {};
    final java.util.List<int[]> initialDefensivePosts = new java.util.ArrayList<>();
    int[] standard = {}, standardBanner = {};
    String guardPreset = "";
    int approach;
    int footprint;
    boolean underground;
    int[] civilianActivities = {}, civilianShelters = {};
    int modularHousing;
    boolean modularParking;
    final Map<Integer, CivilianSlot> civilians = new LinkedHashMap<>();
    long nextCivilianArrival;

    public Occupation(int x, int y, int z, CampObj camp, String type) {
        this(UUID.randomUUID(), x, y, z, camp, type,
                MilitaryConfig.territoryRadius, MilitaryConfig.patrolRadius);
        control = MilitaryConfig.captureStrength;
        traders.put("main", new TraderLocation("main", "quartermaster"));
        capture = !camp.isRaidType && !camp.isOneTime;
        registrationSource = "flag";
        initializeGeography(MilitarySites.definition(type));
    }

    static Occupation generated(UUID id, int x, int y, int z, String faction, MilitarySites.Definition site, long time) {
        return generated(id, x, y, z, faction, site, time, site.radius);
    }

    static Occupation generated(UUID id, int x, int y, int z, String faction, MilitarySites.Definition site, long time, int radius) {
        Occupation post = new Occupation(id, x, y, z, MilitaryRelations.camp(faction), site.id,
                radius, site.patrolRadius);
        post.setFaction(faction);
        post.civilization = site.faction.isEmpty() ? faction : site.faction;
        post.classification = site.classification;
        post.capture = site.capture;
        post.beacon = site.beacon;
        post.garrisonLimit = site.garrison;
        post.patrolLimit = site.patrol;
        post.sitePrice = site.pricePercent;
        post.hierarchy = site.hierarchy;
        post.equipment = site.equipment;
        post.quests = site.quests;
        post.guardPreset = site.guardPreset;
        post.established = true;
        post.state = faction.isEmpty() ? State.NEUTRALIZED : State.ACTIVE;
        post.control = faction.isEmpty() ? 0 : MilitaryConfig.captureStrength;
        post.nextReinforcement = time + MilitaryConfig.reinforcementInterval;
        post.archetype = site.layout;
        post.category = site.category();
        return post;
    }

    void modular(String subtype, int garrison, int patrol, String homeland) {
        archetype = subtype;
        garrisonLimit = garrison;
        patrolLimit = patrol;
        civilization = homeland;
    }

    void downgradeCity() { category = SettlementCategory.TOWN; }

    private Occupation(UUID id, int x, int y, int z, CampObj camp, String type, int radius, int patrolRadius) {
        super(new int[]{x, y, z}, camp);
        this.id = id;
        this.type = type;
        this.radius = MathHelper.clamp_int(radius, 8, 128);
        this.patrolRadius = MathHelper.clamp_int(patrolRadius, 4, Math.min(64, this.radius));
        civilization = factionId = MilitaryRelations.faction(camp);
    }

    public String faction() {
        return factionId;
    }

    public String civilization() { return civilization; }
    public String displayName() { return SiteNames.fallback(type); }
    public SettlementCategory category() { return category; }
    public String archetype() { return archetype; }
    public String registrationSource() { return registrationSource; }
    public int dimension() { return dimension; }
    public List<SettlementFootprint> bounds() { return bounds; }
    public boolean distributed() { return developmentCenters.length != 0; }

    long developmentDistance(int x, int z) {
        long dx = (long) x - flagPos[0], dz = (long) z - flagPos[2];
        long nearest = dx * dx + dz * dz;
        for (int i = 0; i + 1 < developmentCenters.length; i += 2) {
            dx = (long) x - developmentCenters[i]; dz = (long) z - developmentCenters[i + 1];
            nearest = Math.min(nearest, dx * dx + dz * dz);
        }
        return nearest;
    }
    public Collection<String> serviceRoles() {
        java.util.Set<String> roles = new java.util.LinkedHashSet<>();
        for (TraderLocation location : traders.values()) roles.add(location.role);
        return roles;
    }

    public void attachDimension(int dimension) { this.dimension = dimension; }

    public void revenueInfrastructureChanged() {
        if (isRegionalSite() && MilitarySystem.onServerThread()
                && net.minecraftforge.common.DimensionManager.getWorld(0) != null) SettlementRevenue.infrastructureChanged(this);
    }

    public void setGeography(String source, List<SettlementFootprint> footprints) {
        registrationSource = source;
        bounds = Collections.unmodifiableList(new ArrayList<>(footprints));
    }

    private void initializeGeography(MilitarySites.Definition definition) {
        if (archetype.isEmpty() && definition != null) archetype = definition.layout;
        boolean knownPlot = footprint > 0 || definition != null;
        int half = footprint > 0 ? footprint : definition != null ? definition.width / 2 : Math.min(12, radius);
        if (category == null) category = SettlementCategory.of(type, archetype, half * 2 + 1, classification);
        if (!bounds.isEmpty()) return;
        int[] p = flagPos;
        boolean tunnel = underground || archetype.equals("TUNNEL_HIDEOUT") || archetype.equals("TUNNEL_COMPOUND");
        boolean trench = archetype.equals("TRENCH_NETWORK");
        int lower = tunnel ? 1 : trench ? 12 : knownPlot ? 5 : 3;
        int upper = tunnel ? 3 : archetype.equals("URBAN_DISTRICT") ? 40 : knownPlot ? 22 : 12;
        bounds = Collections.singletonList(new SettlementFootprint(Math.max(-30000000, p[0] - half),
                Math.max(0, p[1] - lower), Math.max(-30000000, p[2] - half), Math.min(30000000, p[0] + half),
                Math.min(255, p[1] + upper), Math.min(30000000, p[2] + half)));
    }

    int regionalValue() {
        if ("landmark".equals(hierarchy)) return 0;
        if ("command".equals(hierarchy)) return 15;
        if (classification == Classification.SETTLEMENT) return 7 + Math.max(0, garrisonLimit) / 3;
        if (classification == Classification.HOSTILE) return 4 + Math.max(0, garrisonLimit) / 3;
        return 2 + Math.max(0, garrisonLimit) / 3 + (beacon ? 1 : 0);
    }

    int logisticalValue() {
        MilitarySites.Definition definition = MilitarySites.definition(type);
        if (definition == null) return 0;
        switch (definition.layout) {
            case "URBAN_DISTRICT": return footprint >= 36 ? 7 : 4;
            case "REGIONAL_TOWN": return 5;
            case "DEPOT": case "SUPPLY_TOWN": case "FORWARD_BASE": return 3;
            case "FARM": case "MARKET": case "CONTRACT_YARD": case "BREACH": return 2;
            default: return classification == Classification.SETTLEMENT ? 1 : 0;
        }
    }

    void setFaction(String faction) {
        factionId = faction;
        campObj = MilitaryRelations.camp(faction);
    }

    // Holdings received on dissolution belong to the individual charter, even after a new founding.
    boolean personalCharter;
    int politicalTransferTenure = -1;

    public void migratePersonalHolding(net.minecraft.world.World world, UUID founder) {
        if (world.isRemote) return;
        String former = faction();
        UUID previousOwner = owner;
        String ownerFaction = FactionOffice.founded(owner);
        String claimantFaction = FactionOffice.founded(claimant);
        boolean territory = !personalCharter && MilitaryRelations.INDEPENDENT.equals(former) && owner != null
                && (founder == null || founder.equals(owner)) && !ownerFaction.isEmpty()
                && MilitaryRelations.sovereign(ownerFaction).equals(ownerFaction);
        boolean assault = attacked && MilitaryRelations.INDEPENDENT.equals(attackingFaction) && claimant != null
                && (founder == null || founder.equals(claimant)) && !claimantFaction.isEmpty()
                && MilitaryRelations.sovereign(claimantFaction).equals(claimantFaction);
        if (territory) {
            SettlementRevenue.beforeChange(this);
            setFaction(ownerFaction);
            owner = null;
            if (previousOwner.equals(revenueConqueror)) revenueConquestFaction = ownerFaction;
            SettlementRevenue.changed(this);
            FactionStandard.update(world, this);
        }
        if (assault) attackingFaction = claimantFaction;
        if (territory || assault) hmggvcmob.world.WorldSavedData_Flag.get(world).territoryChanged();
        if (territory) net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(
                new SettlementOwnershipChanged(world, this, former, previousOwner));
    }

    public boolean occupied() { return state != State.NEUTRALIZED; }
    public Classification classification() { return classification; }
    public boolean isRegionalSite() { return garrisonLimit >= 0; }
    int pricePercent() { return sitePrice; }
    void configureRegion(int price, int staffing, String[] equipment, String[] quests) {
        sitePrice = sitePrice * price / 100;
        garrisonLimit = Math.min(24, (garrisonLimit * staffing + 50) / 100);
        patrolLimit = Math.min(16, (patrolLimit * staffing + 50) / 100);
        if (equipment.length > 0) this.equipment = equipment;
        if (quests.length > 0) this.quests = quests;
    }
    public boolean hasBeaconService() { return beacon; }
    public boolean isUnderground() { return underground; }
    public boolean capturable() { return captureRestriction().isEmpty(); }

    String captureRestriction() {
        if (campObj.isRaidType) return "capture_raid_site";
        if (campObj.isOneTime) return "capture_temporary_site";
        return capture ? "" : "capture_site_closed";
    }
    public boolean travelDestination() {
        if (category == SettlementCategory.CITY || category == SettlementCategory.TOWN) return true;
        if (category != SettlementCategory.MILITARY_INSTALLATION || campObj.isRaidType) return false;
        MilitarySites.Definition definition = MilitarySites.definition(type);
        if (definition != null && definition.fastTravel != null) return definition.fastTravel;
        return definition == null || definition.width >= 19;
    }
    boolean captureRewardAvailable() { return isRegionalSite() && established && owner == null && !captureRewardSpent; }
    int personnelLimit(boolean patrolling) { return patrolling ? patrolLimit : garrisonLimit; }
    Collection<TraderLocation> traders() { return Collections.unmodifiableCollection(traders.values()); }
    TraderLocation trader(String key) { return traders.get(key); }
    void addTrader(TraderLocation location) { traders.put(location.key, location); }

    String traderFaction(TraderLocation location) {
        if (MilitaryRelations.permanentlyHostile(factionId)) return "";
        if (occupied() && MilitaryRelations.available(factionId)) return factionId;
        return location.neutral && MilitaryRelations.available("crossroads") ? "crossroads" : "";
    }

    public boolean contains(double x, double z) {
        double dx = x - flagPos[0] - .5;
        double dz = z - flagPos[2] - .5;
        return dx * dx + dz * dz <= radius * radius;
    }

    public boolean permits(net.minecraft.entity.player.EntityPlayer player) {
        String allegiance = player.worldObj.isRemote ? "" : MilitaryRelations.allegiance(player.getUniqueID());
        MilitaryRelations.Faction definition = MilitaryRelations.definition(faction());
        return permitsTrade(player) && (MilitaryRelations.playerRelation(player, faction()) >= 0
                || faction().equals(allegiance) && definition != null && definition.memberInfrastructure);
    }

    boolean permitsTrade(net.minecraft.entity.player.EntityPlayer player) {
        return occupied() && (owner == null || FactionOffice.controls(player.getUniqueID(), this))
                && (FactionOffice.controls(player.getUniqueID(), this) || MilitaryRelations.permitsTrade(player, faction()));
    }

    public NBTTagCompound write() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("Id", id.toString());
        tag.setIntArray("Position", flagPos);
        tag.setString("Camp", campObj.campName);
        tag.setString("Faction", factionId);
        tag.setString("Civilization", civilization);
        tag.setLong("OccupiedSince", occupiedSince);
        tag.setLong("LastCapturePresence", lastCapturePresence);
        tag.setInteger("CaptureTicks", captureTicks);
        if (capturable()) tag.setTag("Siege", siege.write());
        tag.setString("AttackingFaction", attackingFaction);
        if (claimant != null) tag.setString("Claimant", claimant.toString());
        if (captureCommander != null) tag.setString("CaptureCommander", captureCommander.toString());
        if (revenueConqueror != null) {
            tag.setString("RevenueConqueror", revenueConqueror.toString());
            tag.setString("RevenueConquestFaction", revenueConquestFaction);
        }
        if (revenueDonation != null) tag.setTag("RevenueDonation", revenueDonation.write());
        tag.setBoolean("CaptureRewardSpent", captureRewardSpent);
        if (restitutionOfferedTenure >= 0) tag.setInteger("RestitutionOfferedTenure", restitutionOfferedTenure);
        if (restitutionRewardSpent) tag.setBoolean("RestitutionRewardSpent", true);
        if (!captureParticipation.isEmpty()) {
            NBTTagCompound participants = new NBTTagCompound();
            captureParticipation.forEach((id, progress) -> participants.setInteger(id.toString(), progress));
            tag.setTag("CaptureParticipation", participants);
        }
        tag.setString("BeaconState", state.name());
        tag.setString("Type", type);
        tag.setString("Category", category.name());
        tag.setString("Archetype", archetype);
        tag.setString("RegistrationSource", registrationSource);
        NBTTagList footprints = new NBTTagList();
        for (SettlementFootprint component : bounds) {
            NBTTagCompound row = new NBTTagCompound();
            row.setIntArray("Bounds", component.coordinates());
            footprints.appendTag(row);
        }
        tag.setTag("Footprints", footprints);
        if (distributed()) tag.setIntArray("DevelopmentCenters", developmentCenters);
        tag.setInteger("Radius", radius);
        tag.setInteger("PatrolRadius", patrolRadius);
        tag.setInteger("Control", control);
        tag.setInteger("Tenure", tenure);
        tag.setBoolean("Contested", attacked);
        tag.setBoolean("Established", established);
        if (owner != null) tag.setString("Owner", owner.toString());
        if (personalCharter) tag.setBoolean("PersonalCharter", true);
        if (politicalTransferTenure == tenure) tag.setInteger("PoliticalTransferTenure", tenure);
        if (garrison != null) tag.setString("Garrison", garrison.toString());
        if (patrol != null) tag.setString("Patrol", patrol.toString());
        tag.setString("Classification", classification.name());
        tag.setBoolean("Capturable", capture);
        tag.setBoolean("BeaconService", beacon);
        tag.setInteger("GarrisonLimit", garrisonLimit);
        tag.setInteger("PatrolLimit", patrolLimit);
        tag.setInteger("SitePrice", sitePrice);
        tag.setString("Hierarchy", hierarchy);
        tag.setTag("EquipmentPool", writePool(equipment));
        tag.setTag("QuestPool", writePool(quests));
        if (entrance.length == 3) {
            tag.setIntArray("Entrance", entrance);
            tag.setInteger("Approach", approach);
        }
        if (patrolPoint.length == 3) tag.setIntArray("RoadPatrolPoint", patrolPoint);
        if (guardPoint.length == 3) tag.setIntArray("GuardPoint", guardPoint);
        if (standard.length == 3) tag.setIntArray("Standard", standard);
        if (standardBanner.length == 3) tag.setIntArray("StandardBanner", standardBanner);
        if (rearEntrance.length == 3) tag.setIntArray("RearEntrance", rearEntrance);
        if (roadEntrance.length == 4) tag.setIntArray("RoadEntrance", roadEntrance);
        if (roadExit.length == 4) tag.setIntArray("RoadExit", roadExit);
        if (footprint > 0) tag.setInteger("Footprint", footprint);
        if (underground) tag.setBoolean("Underground", true);
        if (!guardPreset.isEmpty()) tag.setString("GuardPreset", guardPreset);
        NBTTagList locations = new NBTTagList();
        for (TraderLocation location : traders.values()) locations.appendTag(location.write());
        tag.setTag("TraderLocations", locations);
        tag.setLong("NextReinforcement", nextReinforcement);
        tag.setLong("NextSpoils", nextSpoils);
        if (civilianActivities.length > 0) tag.setIntArray("CivilianActivities", civilianActivities);
        if (civilianShelters.length > 0) tag.setIntArray("CivilianShelters", civilianShelters);
        if (modularHousing > 0) tag.setInteger("ModularHousing", modularHousing);
        if (modularParking) tag.setBoolean("ModularParking", true);
        if (!civilians.isEmpty()) {
            NBTTagList residents = new NBTTagList();
            for (Map.Entry<Integer, CivilianSlot> entry : civilians.entrySet()) {
                NBTTagCompound resident = new NBTTagCompound();
                resident.setInteger("Slot", entry.getKey());
                if (entry.getValue().entity != null) resident.setString("Entity", entry.getValue().entity.toString());
                resident.setLong("Replacement", entry.getValue().replacement);
                residents.appendTag(resident);
            }
            tag.setTag("Civilians", residents);
        }
        tag.setLong("NextCivilianArrival", nextCivilianArrival);
        return tag;
    }

    public static Occupation read(NBTTagCompound tag) {
        UUID id = MilitaryEconomy.parseUuid(tag.getString("Id"));
        int[] pos = tag.getIntArray("Position");
        CampObj camp = savedCamp(tag.getString("Camp"));
        if (id == null || !validAnchor(pos)) return null;
        if (camp == null) {
            if (!tag.hasKey("Faction", 8)) return null;
            camp = MilitaryRelations.camp(tag.getString("Faction"));
        }
        String type = tag.getString("Type");
        if (type.isEmpty()) type = camp.isRaidType ? "raid" : "base";
        int radius = tag.hasKey("Radius", 99) ? tag.getInteger("Radius") : MilitaryConfig.territoryRadius;
        int patrolRadius = tag.hasKey("PatrolRadius", 99) ? tag.getInteger("PatrolRadius") : MilitaryConfig.patrolRadius;
        Occupation result = new Occupation(id, pos[0], pos[1], pos[2], camp, type, radius, patrolRadius);
        result.control = tag.getInteger("Control");
        result.tenure = tag.getInteger("Tenure");
        result.attacked = tag.getBoolean("Contested");
        String faction = tag.getString("Faction");
        if (tag.hasKey("Faction") && (faction.isEmpty() || MilitaryRelations.validId(faction))) result.factionId = faction;
        MilitarySites.Definition definition = MilitarySites.definition(result.type);
        result.civilization = tag.hasKey("Civilization", 8) ? tag.getString("Civilization")
                : definition != null && !definition.faction.isEmpty() ? definition.faction : result.factionId;
        result.occupiedSince = tag.getLong("OccupiedSince");
        result.lastCapturePresence = tag.getLong("LastCapturePresence");
        result.captureTicks = Math.max(0, tag.getInteger("CaptureTicks"));
        result.attackingFaction = tag.getString("AttackingFaction");
        result.claimant = MilitaryEconomy.parseUuid(tag.getString("Claimant"));
        result.captureCommander = MilitaryEconomy.parseUuid(tag.getString("CaptureCommander"));
        result.revenueConqueror = MilitaryEconomy.parseUuid(tag.getString("RevenueConqueror"));
        result.revenueConquestFaction = tag.getString("RevenueConquestFaction");
        result.revenueDonation = SettlementRevenue.Donation.read(tag.getCompoundTag("RevenueDonation"));
        result.captureRewardSpent = tag.hasKey("CaptureRewardSpent") ? tag.getBoolean("CaptureRewardSpent") : result.tenure > 0;
        if (tag.hasKey("RestitutionOfferedTenure", 99)) result.restitutionOfferedTenure = tag.getInteger("RestitutionOfferedTenure");
        result.restitutionRewardSpent = tag.getBoolean("RestitutionRewardSpent");
        NBTTagCompound participants = tag.getCompoundTag("CaptureParticipation");
        for (Object key : participants.func_150296_c()) {
            UUID participant = MilitaryEconomy.parseUuid((String)key);
            if (participant != null && result.captureParticipation.size() < 32) {
                result.captureParticipation.put(participant, Math.max(0, participants.getInteger((String)key)));
            }
        }
        result.state = State.ACTIVE;
        if (tag.hasKey("BeaconState")) {
            try { result.state = State.valueOf(tag.getString("BeaconState")); }
            catch (IllegalArgumentException ignored) {}
        }
        result.established = tag.getBoolean("Established");
        result.owner = MilitaryEconomy.parseUuid(tag.getString("Owner"));
        result.personalCharter = tag.getBoolean("PersonalCharter");
        if (tag.hasKey("PoliticalTransferTenure", 99)) result.politicalTransferTenure = tag.getInteger("PoliticalTransferTenure");
        result.garrison = MilitaryEconomy.parseUuid(tag.getString("Garrison"));
        result.patrol = MilitaryEconomy.parseUuid(tag.getString("Patrol"));
        if (tag.hasKey("Classification")) {
            try { result.classification = Classification.valueOf(tag.getString("Classification")); }
            catch (IllegalArgumentException ignored) {}
        }
        if (definition != null && definition.captureVersion != 0) result.capture = definition.capture;
        else if (tag.hasKey("Capturable")) result.capture = tag.getBoolean("Capturable");
        if (tag.hasKey("BeaconService")) result.beacon = tag.getBoolean("BeaconService");
        if (tag.hasKey("GarrisonLimit")) result.garrisonLimit = MathHelper.clamp_int(tag.getInteger("GarrisonLimit"), -1, 24);
        if (tag.hasKey("PatrolLimit")) result.patrolLimit = MathHelper.clamp_int(tag.getInteger("PatrolLimit"), -1, 16);
        if (tag.hasKey("SitePrice")) result.sitePrice = MathHelper.clamp_int(tag.getInteger("SitePrice"), 6, 1600);
        if (MilitaryRelations.validId(tag.getString("Hierarchy"))) result.hierarchy = tag.getString("Hierarchy");
        result.equipment = readPool(tag.getTagList("EquipmentPool", 8));
        result.quests = readPool(tag.getTagList("QuestPool", 8));
        result.entrance = readPoint(tag, "Entrance");
        result.rearEntrance = readPoint(tag, "RearEntrance");
        result.roadEntrance = tag.getIntArray("RoadEntrance");
        result.roadExit = tag.getIntArray("RoadExit");
        result.approach = tag.getInteger("Approach") & 3;
        result.patrolPoint = readPoint(tag, "RoadPatrolPoint");
        result.guardPoint = readPoint(tag, "GuardPoint");
        result.standard = readPoint(tag, "Standard");
        result.standardBanner = readPoint(tag, "StandardBanner");
        result.footprint = MathHelper.clamp_int(tag.getInteger("Footprint"), 0,
                "modular".equals(tag.getString("RegistrationSource")) ? 48 : MilitarySiteLayout.MAX_WIDTH / 2);
        result.underground = tag.getBoolean("Underground");
        result.archetype = tag.getString("Archetype");
        try { result.category = SettlementCategory.valueOf(tag.getString("Category")); }
        catch (IllegalArgumentException ignored) {}
        if (tag.hasKey("RegistrationSource", 8)) result.registrationSource = tag.getString("RegistrationSource");
        List<SettlementFootprint> bounds = new ArrayList<>();
        NBTTagList footprints = tag.getTagList("Footprints", 10);
        for (int i = 0; i < Math.min(4096, footprints.tagCount()); i++) {
            SettlementFootprint component = SettlementFootprint.read(footprints.getCompoundTagAt(i).getIntArray("Bounds"));
            if (component != null) bounds.add(component);
        }
        result.setGeography(result.registrationSource, bounds);
        int[] centers = tag.getIntArray("DevelopmentCenters");
        if (centers.length <= 32 && centers.length % 2 == 0) result.developmentCenters = centers;
        result.initializeGeography(definition);
        if (MilitaryRelations.validId(tag.getString("GuardPreset"))) result.guardPreset = tag.getString("GuardPreset");
        NBTTagList list = tag.getTagList("TraderLocations", 10);
        for (int i = 0; i < Math.min(8, list.tagCount()); i++) {
            TraderLocation location = TraderLocation.read(list.getCompoundTagAt(i));
            if (location != null) result.addTrader(location);
        }
        result.nextReinforcement = tag.getLong("NextReinforcement");
        result.nextSpoils = tag.getLong("NextSpoils");
        result.civilianActivities = readCivilianPoints(tag, "CivilianActivities");
        result.civilianShelters = readCivilianPoints(tag, "CivilianShelters");
        result.modularHousing = MathHelper.clamp_int(tag.getInteger("ModularHousing"), 0, CivilianPopulation.MAX_RESIDENTS);
        result.modularParking = tag.getBoolean("ModularParking");
        result.nextCivilianArrival = tag.getLong("NextCivilianArrival");
        NBTTagList residents = tag.getTagList("Civilians", 10);
        for (int i = 0; i < Math.min(CivilianPopulation.MAX_RESIDENTS, residents.tagCount()); i++) {
            NBTTagCompound resident = residents.getCompoundTagAt(i);
            int slot = resident.getInteger("Slot");
            if (slot < 0 || slot >= CivilianPopulation.MAX_RESIDENTS) continue;
            CivilianSlot entry = new CivilianSlot();
            entry.entity = MilitaryEconomy.parseUuid(resident.getString("Entity"));
            entry.replacement = resident.getLong("Replacement");
            result.civilians.putIfAbsent(slot, entry);
        }
        if (tag.hasKey("Siege", 10)) {
            result.siege.read(tag.getCompoundTag("Siege"));
            result.attacked = result.capturable() && MilitaryRelations.validId(result.attackingFaction)
                    && (MilitaryRelations.isFaction(result.attackingFaction) || FactionDissolution.playerReference(result.attackingFaction))
                    && (!MilitaryRelations.INDEPENDENT.equals(result.attackingFaction) || result.claimant != null);
        } else {
            // Phase 1 allowed proximity-only NPC starts and used incompatible progress units.
            // Close those assaults without transferring the settlement or reissuing declarations.
            if (result.claimant != null) result.siege.declared.add(result.claimant);
            result.attacked = false;
        }
        if (!result.attacked && result.capturable()) {
            result.attackingFaction = "";
            result.claimant = null;
            result.captureTicks = 0;
            result.captureParticipation.clear();
            result.control = result.occupied() ? MilitaryConfig.captureStrength : 0;
        }
        return result;
    }

    public static boolean validAnchor(int[] pos) {
        return pos.length == 3 && pos[1] >= 0 && pos[1] < 256 && Math.abs((long)pos[0]) <= 30000000
                && Math.abs((long)pos[2]) <= 30000000;
    }

    public static CampObj savedCamp(String name) {
        CampObj camp = hmggvcmob.GVCMobPlus.campsHash.get(name);
        if (camp != null) return camp;
        switch (name) {
            case "UNION": return hmggvcmob.GVCMobPlus.soldiers;
            case "ALLIES Radical Party": return hmggvcmob.GVCMobPlus.guerrillas;
            case "for Player": return hmggvcmob.GVCMobPlus.forPlayer;
            case "Raid Target": return hmggvcmob.GVCMobPlus.boxes_withRaid;
            default: return null;
        }
    }

    public static Occupation recover(UUID id, int x, int y, int z, CampObj camp, String type, boolean hidden, long now) {
        MilitarySites.Definition definition = MilitarySites.definition(type);
        Occupation post;
        if (definition == null) {
            post = new Occupation(id, x, y, z, camp, type, MilitaryConfig.territoryRadius, MilitaryConfig.patrolRadius);
            post.control = MilitaryConfig.captureStrength;
            post.traders.put("main", new TraderLocation("main", "quartermaster"));
        } else {
            String original = definition.faction;
            String controller = original.isEmpty() || MilitaryRelations.camp(original) == camp
                    ? original : MilitaryRelations.faction(camp);
            post = generated(id, x, y, z, controller, definition, now);
            post.civilization = original;
            post.footprint = definition.width / 2;
            post.underground = "TUNNEL_COMPOUND".equals(definition.layout) || "TUNNEL_HIDEOUT".equals(definition.layout);
            // The marker has no saved capture history. Do not reissue a one-time capture reward.
            post.captureRewardSpent = true;
            if (!MilitaryRelations.permanentlyHostile(controller)) for (MilitarySites.Trader station : definition.traders) {
                TraderLocation location = new TraderLocation(station.key, station.role);
                location.neutral = station.neutral;
                post.addTrader(location);
            }
        }
        post.beacon = !hidden;
        post.campObj = camp;
        post.registrationSource = definition == null ? "flag" : "recovered_marker";
        post.initializeGeography(definition);
        return post;
    }

    private static int[] readCivilianPoints(NBTTagCompound tag, String key) {
        int[] points = tag.getIntArray(key);
        return points.length <= 30 && points.length % 3 == 0 ? points : new int[0];
    }

    static final class CivilianSlot {
        UUID entity;
        long replacement;
    }

    private static int[] readPoint(NBTTagCompound tag, String key) {
        int[] point = tag.getIntArray(key);
        return point.length == 3 && point[1] > 0 && point[1] < 254 ? point : new int[0];
    }

    private static NBTTagList writePool(String[] pool) {
        NBTTagList list = new NBTTagList();
        for (String value : pool) list.appendTag(new NBTTagString(value));
        return list;
    }

    private static String[] readPool(NBTTagList list) {
        java.util.List<String> pool = new java.util.ArrayList<>();
        for (int i = 0; i < Math.min(128, list.tagCount()); i++) {
            String value = list.getStringTagAt(i);
            if (!value.isEmpty() && value.length() <= 160) pool.add(value);
        }
        return pool.toArray(new String[0]);
    }

    static final class TraderLocation {
        final String key, role;
        int x, y, z;
        boolean neutral, waiting;
        UUID entity;
        long nextTrader, retry, commerceEpoch = Long.MIN_VALUE, liquidityUsed;
        final Map<String, Integer> stockUsed = new LinkedHashMap<>();
        MilitaryCommerce.Assortment assortment;

        TraderLocation(String key, String role) {
            this.key = key;
            this.role = role;
        }

        void position(int[] pos) {
            if (pos.length != 3 || pos[1] < 1 || pos[1] > 253) return;
            x = pos[0];
            y = pos[1];
            z = pos[2];
        }

        NBTTagCompound write() {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setString("Key", key);
            tag.setString("Role", role);
            tag.setIntArray("Position", new int[]{x, y, z});
            tag.setBoolean("Neutral", neutral);
            tag.setBoolean("Waiting", waiting);
            tag.setLong("NextTrader", nextTrader);
            tag.setLong("CommerceEpoch", commerceEpoch);
            tag.setLong("LiquidityUsed", liquidityUsed);
            NBTTagCompound stock = new NBTTagCompound();
            for (Map.Entry<String, Integer> entry : stockUsed.entrySet()) stock.setInteger(entry.getKey(), entry.getValue());
            tag.setTag("StockUsed", stock);
            if (entity != null) tag.setString("Entity", entity.toString());
            return tag;
        }

        static TraderLocation read(NBTTagCompound tag) {
            String key = tag.getString("Key"), role = tag.getString("Role");
            if (!MilitaryRelations.validId(key) || !MilitaryRelations.validId(role)) return null;
            TraderLocation location = new TraderLocation(key, role);
            location.position(tag.getIntArray("Position"));
            location.entity = MilitaryEconomy.parseUuid(tag.getString("Entity"));
            location.neutral = tag.getBoolean("Neutral");
            location.waiting = tag.getBoolean("Waiting");
            location.nextTrader = tag.getLong("NextTrader");
            if (tag.hasKey("CommerceEpoch")) location.commerceEpoch = tag.getLong("CommerceEpoch");
            location.liquidityUsed = Math.max(0, tag.getLong("LiquidityUsed"));
            NBTTagCompound stock = tag.getCompoundTag("StockUsed");
            for (Object entry : stock.func_150296_c()) {
                String id = (String)entry;
                int used = stock.getInteger(id);
                if (id.length() <= 160 && used > 0) location.stockUsed.put(id, used);
            }
            return location;
        }
    }
}
