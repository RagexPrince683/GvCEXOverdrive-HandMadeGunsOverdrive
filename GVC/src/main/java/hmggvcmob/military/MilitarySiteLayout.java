package hmggvcmob.military;

import hmggvcmob.block.GVCBlockFlag;
import hmggvcmob.military.SiteRoof.Shape;
import hmggvcmob.tile.TileEntityFlag;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import hmggvcmob.military.MilitaryLoot.Role;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;
import net.minecraft.world.biome.BiomeGenBase;

import java.util.Arrays;
import java.util.ArrayDeque;
import java.util.Random;

final class MilitarySiteLayout {
    private enum Layout { CHECKPOINT, TOWER, BARRACKS, HEADQUARTERS, TRENCH, FARM, DEPOT, CONTRACT_YARD,
        MARKET, RELAY, LODGE, RIG, WAREHOUSE_RUIN, DERELICT_RIG, DISTRICT, VILLAGE_OFFICE, FORTRESS, SUPPLY_TOWN, BREACH,
        REGIONAL_TOWN, FORWARD_BASE, TRENCH_NETWORK, WAYSTATION, CINDER_CITADEL, URBAN_DISTRICT,
        FIGHTING_PITS, COVERED_NEST, TRENCH_LINE, BUNKER, RIDGE_POST, BARRIER, TUNNEL_HIDEOUT, TUNNEL_COMPOUND }
    private enum Palette { ADAPTIVE, STANDARDIZED, IMPROVISED, INDUSTRIAL, SALVAGED, CIVILIAN, SANDSTONE, ALPINE, BOREAL, IMPERIAL, NETHER }

    final World world;
    final MilitarySites.Definition site;
    private final Layout layout;
    final int x, z, turn, r;
    private final int[][] heights, clearance;
    private final Palette palette;
    private final String climate;
    private final Block wall, frame, roof, walkway;
    private String lootFaction;
    private final java.util.List<int[]> defensivePosts = new java.util.ArrayList<>();
    private final boolean offshore;
    private final boolean dryRig;
    private final boolean alternate;
    final int floor;
    private MilitaryFieldworks works;
    private int[][] trenchGrade;
    private int[][] writtenLow, writtenHigh;
    private int highestBlock;
    private static final int OUTSIDE_TRENCH = Integer.MIN_VALUE;
    private static final int[] BANK_X = {1, -1, 0, 0}, BANK_Z = {0, 0, 1, -1};
    private int[] cache;
    private final List<StockLocation> stockLocations = new ArrayList<>();

    private static final class StockLocation {
        final int x, y, z, x2, z2, direction;
        final Role role;

        StockLocation(int x, int y, int z, int x2, int z2, int direction, Role role) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.x2 = x2;
            this.z2 = z2;
            this.direction = direction;
            this.role = role;
        }
    }
    static final int MAX_WIDTH = 81;
    private static final int MAX_RISE = 18;
    private static final int ARTILLERY_X = -13, ARTILLERY_HALF_WIDTH = 5, ARTILLERY_HALF_LENGTH = 4;

    static boolean supports(String layout, String palette, int width) {
        try {
            Palette.valueOf(palette.toUpperCase(java.util.Locale.ROOT));
            int minimum;
            switch (Layout.valueOf(layout)) {
                case REGIONAL_TOWN: case CINDER_CITADEL: minimum = 61; break;
                case URBAN_DISTRICT: minimum = 49; break;
                case FORWARD_BASE: minimum = 39; break;
                case TRENCH_NETWORK: minimum = 31; break;
                case DISTRICT: minimum = 37; break;
                case FORTRESS: minimum = 57; break;
                case SUPPLY_TOWN: minimum = 45; break;
                case TUNNEL_COMPOUND: minimum = 25; break;
                case TUNNEL_HIDEOUT: minimum = 19; break;
                case TRENCH_LINE: case BUNKER: minimum = 13; break;
                case HEADQUARTERS: case CONTRACT_YARD: case MARKET: minimum = 17; break;
                case BARRACKS: case LODGE: case RIG: case DERELICT_RIG: minimum = 15; break;
                default: minimum = 11;
            }
            return width >= minimum && width <= MAX_WIDTH && width % 2 == 1;
        } catch (IllegalArgumentException | NullPointerException invalid) {
            return false;
        }
    }

    static MilitarySiteLayout survey(World world, MilitarySites.Definition site, int x, int z, int turn, String biome) {
        return survey(world, site, x, z, turn, biome, false);
    }

    static MilitarySiteLayout survey(World world, MilitarySites.Definition site, int x, int z, int turn, String biome,
                                     boolean preview) {
        return survey(world, site, x, z, turn, biome, preview, false);
    }

    static MilitarySiteLayout survey(World world, MilitarySites.Definition site, int x, int z, int turn, String biome,
                                     boolean preview, boolean tryOtherEntrances) {
        int r = site.width / 2;
        boolean offshore = "RIG".equals(site.layout) || "DERELICT_RIG".equals(site.layout);
        boolean dryRig = offshore && preview && !"ocean".equals(biome);
        boolean sea = offshore && !dryRig;
        boolean urban = site.urban();
        boolean precinct = "FORTRESS".equals(site.layout) || "SUPPLY_TOWN".equals(site.layout) || "DISTRICT".equals(site.layout)
                || "REGIONAL_TOWN".equals(site.layout) || "CINDER_CITADEL".equals(site.layout) || "FORWARD_BASE".equals(site.layout) || urban;
        int[][] heights = new int[site.width][site.width];
        int[][] clearance = sea ? null : new int[site.width][site.width];
        int[] samples = new int[site.width * site.width];
        int count = 0, water = -1, pockets = 0, highestPocket = -1;
        for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
            int sx = x + dx, sz = z + dz;
            int top = surfaceTop(world, sx, sz);
            int y = top;
            while (y > 1 && vegetation(world, sx, y, sz)) y--;
            Block surface = world.getBlock(sx, y, sz);
            if (sea) {
                if (surface.getMaterial() != Material.water || !"ocean".equals(biome)) return null;
                if (water < 0) water = y;
                if (water != y) return null;
                while (y > water - 29 && world.getBlock(sx, y, sz).getMaterial() == Material.water) y--;
                if (water - y < 5 || water - y > 28 || world.getBlock(sx, y, sz).getMaterial() == Material.water) return null;
            } else {
                BiomeGenBase local = world.getWorldChunkManager().getBiomeGenAt(sx, sz);
                if (!site.fieldwork && !dryRig && surface.getMaterial() == Material.water) {
                    if (++pockets > samples.length / (precinct ? 25 : 16)
                            || !urban && dx == rotateX(0, -r, turn) && dz == rotateZ(0, -r, turn)
                            || "SUPPLY_TOWN".equals(site.layout) && dx == rotateX(0, r, turn) && dz == rotateZ(0, r, turn)) return null;
                    highestPocket = Math.max(highestPocket, y);
                    int bottom = y - 4;
                    do {
                        surface = world.getBlock(sx, --y, sz);
                    } while (y > bottom && surface.getMaterial() == Material.water);
                }
                if (!(natural(surface, local) || precinct && ore(surface)) || top - y > 64
                        || y >= world.getActualHeight() - (urban ? UrbanDistrict.MAX_RISE : MAX_RISE) - (dryRig ? 4 : 0)) return null;

                int foundationDepth = "TRENCH_NETWORK".equals(site.layout) ? 8 : 3;
                for (int dy = 1; dy <= foundationDepth; dy++) {
                    Block below = world.getBlock(sx, y - dy, sz);
                    if (below.hasTileEntity(world.getBlockMetadata(sx, y - dy, sz))) return null;
                }
                if (dryRig) {
                    if (y < 17) return null;
                    for (int dy = 1; dy <= 12; dy++) {
                        Block below = world.getBlock(sx, y - dy, sz);
                        if (!natural(below, local) && !ore(below)) return null;
                    }
                }
            }
            heights[dx + r][dz + r] = y;
            if (!sea) clearance[dx + r][dz + r] = top;
            samples[count++] = y;
        }
        Arrays.sort(samples);
        int grade = samples[samples.length / 2];
        int floor = sea ? water + 4 : dryRig ? grade + 4 : grade;
        boolean town = "REGIONAL_TOWN".equals(site.layout) || "CINDER_CITADEL".equals(site.layout);
        int rise = site.slope + (town || urban ? 4 : 0);
        if (!sea && (highestPocket > grade || grade - samples[0] > rise
                || samples[samples.length - 1] - grade > rise)) return null;
        if (dryRig && samples[0] != samples[samples.length - 1]) return null;
        MilitarySiteLayout plan = new MilitarySiteLayout(world, site, x, z, turn, r, heights, clearance,
                floor, offshore, dryRig, biome);
        if (plan.layout.ordinal() >= Layout.FIGHTING_PITS.ordinal()) {
            plan.works = new MilitaryFieldworks(plan, biome);
            if (!plan.works.survey()) return null;
        } else if (plan.layout == Layout.TRENCH_NETWORK) {
            if (!plan.gradeTrench()) return null;
        } else if (urban && !UrbanDistrict.accessible(plan)) {
            if (!tryOtherEntrances) return null;
            for (int retry = 1; retry < 4; retry++) {
                MilitarySiteLayout rotated = new MilitarySiteLayout(world, site, x, z, (turn + retry) & 3, r,
                        heights, clearance, floor, offshore, dryRig, biome);
                if (UrbanDistrict.accessible(rotated)) return rotated;
            }
            return null;
        } else if (!offshore && !urban && (!plan.accessibleEdge(-r)
                || (plan.layout == Layout.SUPPLY_TOWN || plan.layout == Layout.REGIONAL_TOWN) && !plan.accessibleEdge(r))) {
            return null;
        }
        return plan;
    }

    private MilitarySiteLayout(World world, MilitarySites.Definition site, int x, int z, int turn, int r,
                               int[][] heights, int[][] clearance, int floor, boolean offshore, boolean dryRig, String biome) {
        this.world = world;
        this.site = site;
        this.x = x;
        this.z = z;
        this.turn = turn;
        this.r = r;
        this.heights = heights;
        this.clearance = clearance;
        this.floor = floor;
        this.offshore = offshore;
        this.dryRig = dryRig;
        alternate = MilitarySites.random(world, x, z, 0x6E69A562B77CD1C3L).nextBoolean();
        layout = Layout.valueOf(site.layout);
        climate = biome;
        Palette configured = Palette.valueOf(site.palette.toUpperCase(java.util.Locale.ROOT));
        palette = configured != Palette.ADAPTIVE ? configured
                : "desert".equals(biome) ? Palette.SANDSTONE : "snow".equals(biome) ? Palette.ALPINE : Palette.SALVAGED;
        switch (palette) {
            case STANDARDIZED: wall = MilitaryMaterials.CONCRETE; frame = MilitaryMaterials.BLAST_WALL; roof = MilitaryMaterials.STEEL_PLATE; walkway = MilitaryMaterials.TREADWAY; break;
            case IMPROVISED: wall = MilitaryMaterials.REVETMENT; frame = Blocks.log; roof = MilitaryMaterials.CORRUGATED; walkway = Blocks.dirt; break;
            case INDUSTRIAL: wall = MilitaryMaterials.CORRUGATED; frame = MilitaryMaterials.BLAST_WALL; roof = MilitaryMaterials.STEEL_PLATE; walkway = MilitaryMaterials.TREADWAY; break;
            case CIVILIAN: wall = Blocks.brick_block; frame = Blocks.log; roof = Blocks.wooden_slab; walkway = Blocks.gravel; break;
            case SANDSTONE: wall = Blocks.sandstone; frame = Blocks.sandstone; roof = Blocks.stone_slab; walkway = Blocks.sandstone; break;
            case ALPINE: wall = Blocks.log; frame = Blocks.cobblestone; roof = Blocks.wooden_slab; walkway = Blocks.cobblestone; break;
            case BOREAL: wall = cold() ? Blocks.log : Blocks.brick_block; frame = Blocks.stonebrick;
                roof = Blocks.wooden_slab; walkway = Blocks.cobblestone; break;
            case IMPERIAL: wall = dry() ? Blocks.hardened_clay : Blocks.stained_hardened_clay; frame = Blocks.stonebrick;
                roof = Blocks.nether_brick; walkway = Blocks.gravel; break;
            case NETHER: wall = Blocks.nether_brick; frame = Blocks.obsidian; roof = MilitaryMaterials.STEEL_PLATE;
                walkway = MilitaryMaterials.BATTLE_RUBBLE; break;
            default: wall = Blocks.mossy_cobblestone; frame = Blocks.log; roof = Blocks.wooden_slab; walkway = Blocks.gravel;
        }
    }

    void build(Occupation post, Random random) {
        if (post != null) {
            highestBlock = floor;
            if (works != null || layout == Layout.TRENCH_NETWORK) {
                writtenLow = new int[r * 2 + 1][r * 2 + 1];
                writtenHigh = new int[r * 2 + 1][r * 2 + 1];
                for (int[] row : writtenLow) Arrays.fill(row, 256);
            }
        }
        lootFaction = post == null ? site.faction : post.faction();
        if (works != null) {
            works.build(post, random);
        } else if (layout == Layout.URBAN_DISTRICT) {
            ground();
            clearApproach(-r);
            clearApproach(r);
            new UrbanDistrict(this).build(post, random);
        } else {
            if (offshore) deck();
            else if (layout != Layout.TRENCH_NETWORK) {
                ground();
                clearApproach(-r);
                if (layout == Layout.REGIONAL_TOWN || layout == Layout.SUPPLY_TOWN) clearApproach(r);
            }
            if (!offshore && layout != Layout.VILLAGE_OFFICE && layout != Layout.TRENCH_NETWORK) path(-1, -r + 1, 1, r - 2);
            if (!offshore && post != null) {

                int lip = layout == Layout.TRENCH_NETWORK ? trenchGrade[r][0] : Math.max(-1, Math.min(1, surface(0, -r)));
                post.entrance = point(0, lip + 1, -r);
                post.approach = turn;

                if (layout == Layout.SUPPLY_TOWN || layout == Layout.REGIONAL_TOWN || layout == Layout.TRENCH_NETWORK) {
                    lip = layout == Layout.TRENCH_NETWORK ? trenchGrade[r][r * 2] : Math.max(-1, Math.min(1, surface(0, r)));
                    post.rearEntrance = point(0, lip + 1, r);
                }
            }
            switch (layout) {
            case CHECKPOINT: checkpoint(); break;
            case TOWER: lookout(); break;
            case BARRACKS: barracks(); break;
            case HEADQUARTERS: headquarters(); break;
            case TRENCH: trench(); break;
            case FARM: farm(); break;
            case DEPOT: depot(); break;
            case CONTRACT_YARD: contractYard(); break;
            case MARKET: market(); break;
            case RELAY: relay(); break;
            case LODGE: lodge(); break;
            case RIG:
            case DERELICT_RIG: rig(layout == Layout.DERELICT_RIG); break;
            case WAREHOUSE_RUIN: ruin(random); break;
            case DISTRICT: district(); break;
            case VILLAGE_OFFICE:
                new VillageOffice(site.width, site.faction, (px, py, pz, block, meta) ->
                        put(px - r, py, pz - r, block, meta)).build();
                cache(-3, 1, 3);
                break;
            case FORTRESS: fortress(); break;
            case SUPPLY_TOWN: supplyTown(); break;
            case BREACH: breach(); break;
            case REGIONAL_TOWN: regionalTown(); break;
            case FORWARD_BASE: forwardBase(); break;
            case TRENCH_NETWORK: trenchNetwork(); break;
            case WAYSTATION: waystation(); break;
            case CINDER_CITADEL: cinderCitadel(); break;
            }
        }
        if (post == null) return;
        post.footprint = r;
        post.initialDefensivePosts.addAll(defensivePosts);
        if (post.guardPoint.length == 3) post.initialDefensivePosts.add(post.guardPoint);
        if (works != null) {
            loot(random);
            return;
        }
        FactionStandard.place(this, post);
        if (MilitaryRelations.permanentlyHostile(post.faction())) {
            loot(random);
            return;
        }
        for (MilitarySites.Trader entry : site.traders) {
            // Stations are immovable. Authored positions must have a walkable floor and clear headroom.
            if (get(entry.x, 0, entry.z).getMaterial().isSolid()
                    && get(entry.x, 1, entry.z) == Blocks.air && get(entry.x, 2, entry.z) == Blocks.air) {
                Occupation.TraderLocation location = new Occupation.TraderLocation(entry.key, entry.role);
                location.position(new int[]{x + rotateX(entry.x, entry.z, turn), floor + 1, z + rotateZ(entry.x, entry.z, turn)});
                location.neutral = entry.neutral;
                post.addTrader(location);
            }
        }
        civilianDestinations(post);
        loot(random);
        spawnScavengers();
    }

    void placeAnchor(Occupation post) {
        put(0, anchorY() - floor, 0, post.campObj.campsBlock,
                post.hasBeaconService() ? 0 : GVCBlockFlag.SITE_MARKER);
        TileEntity flag = world.getTileEntity(x, anchorY(), z);
        if (flag instanceof TileEntityFlag) ((TileEntityFlag)flag).designate(post);
        else cpw.mods.fml.common.FMLLog.warning("[GVC military] Settlement %s has no usable beacon at %d %d %d",
                post.id, x, anchorY(), z);
    }

    List<SettlementFootprint> geography() {
        if (writtenLow == null) {
            return java.util.Collections.singletonList(new SettlementFootprint(x - r, Math.max(0, floor - 2), z - r,
                    x + r, Math.min(255, Math.max(highestBlock + 1, floor + 3)), z + r));
        }
        // Include the control marker and group adjacent columns with equal elevations.
        recordColumn(0, anchorY(), 0);
        List<SettlementFootprint> parts = new ArrayList<>();
        for (int dz = 0; dz <= r * 2; dz++) {
            int start = 0;
            while (start <= r * 2) {
                int low = writtenLow[start][dz], high = writtenHigh[start][dz];
                int end = start;
                while (end < r * 2 && writtenLow[end + 1][dz] == low && writtenHigh[end + 1][dz] == high) end++;
                if (low < 256) parts.add(new SettlementFootprint(x - r + start, low, z - r + dz,
                        x - r + end, Math.min(255, Math.max(low + 2, high + 1)), z - r + dz));
                start = end + 1;
            }
        }
        return parts;
    }

    int anchorY() {
        return floor + (layout == Layout.TRENCH_NETWORK ? surface(0, 0) + 1 : works == null ? 1 : works.anchor());
    }

    int surface(int px, int pz) {
        return heights[r + rotateX(px, pz, turn)][r + rotateZ(px, pz, turn)] - floor;
    }

    int[] point(int px, int py, int pz) {
        return new int[]{x + rotateX(px, pz, turn), floor + py, z + rotateZ(px, pz, turn)};
    }

    private void civilianDestinations(Occupation post) {
        switch (layout) {
            case REGIONAL_TOWN:
                post.civilianActivities = civilianPoints(-6, 0, 6, 0, -12, 4, 12, 4, 1, -18, -5, 16, 6, 16, 0, 24);
                post.civilianShelters = civilianPoints(-9, -12, -17, -12, -9, 25, -19, 25, -15, 10);
                break;
            case MARKET:
                post.civilianActivities = civilianPoints(-3, -1, 3, 1, 0, 2, 6, -2);
                post.civilianShelters = civilianPoints(-3, 5, 4, 5);
                break;
            case FARM:
                post.civilianActivities = civilianPoints(-4, -2, 4, -1, -3, 2, 0, 3);
                post.civilianShelters = civilianPoints(-4, 3, -3, 3, 4, 4);
                break;
            case LODGE:
                post.civilianActivities = civilianPoints(0, 0, 2, 1, -4, 1);
                post.civilianShelters = civilianPoints(0, 5, -3, 4, 2, 4);
                break;
            case FORWARD_BASE:
                post.civilianActivities = civilianPoints(7, -4, 13, 6, 10, -3);
                post.civilianShelters = civilianPoints(9, -8, 10, -7);
                break;
            case SUPPLY_TOWN:
                post.civilianActivities = civilianPoints(2, 4, -5, 5, 1, -4, 8, 4);
                post.civilianShelters = civilianPoints(-8, -9, -10, 10, 8, 10);
                break;
            default:
                break;
        }
    }

    private int[] civilianPoints(int... coordinates) {
        int[] result = new int[coordinates.length / 2 * 3];
        for (int i = 0; i < coordinates.length / 2; i++) {
            int[] position = point(coordinates[i * 2], 1, coordinates[i * 2 + 1]);
            System.arraycopy(position, 0, result, i * 3, 3);
        }
        return result;
    }

    boolean hasArtilleryPad() {
        return layout == Layout.FORTRESS && ("insurgent_regional_redoubt".equals(site.id)
                || "company_regional_bastion".equals(site.id));
    }

    int[] artilleryPad() {
        return point(ARTILLERY_X, 0, artilleryZ());
    }

    AxisAlignedBB artilleryBounds() {
        int[] a = point(ARTILLERY_X - ARTILLERY_HALF_WIDTH, 1, artilleryZ() - ARTILLERY_HALF_LENGTH);
        int[] b = point(ARTILLERY_X + ARTILLERY_HALF_WIDTH, 1, artilleryZ() + ARTILLERY_HALF_LENGTH);
        return AxisAlignedBB.getBoundingBox(Math.min(a[0], b[0]), a[1], Math.min(a[2], b[2]),
                Math.max(a[0], b[0]) + 1, world.getActualHeight(), Math.max(a[2], b[2]) + 1);
    }

    private int artilleryZ() {
        // Leave the full pad between the curtain wall and the adjacent barracks roof.
        return 7 - r;
    }

    private boolean accessibleEdge(int edge) {
        for (int px = -1; px <= 1; px++) {

            int tolerance = layout == Layout.REGIONAL_TOWN || layout == Layout.CINDER_CITADEL ? 4 : 2;
            if (Math.abs(surface(px, edge)) > tolerance) return false;
        }
        return true;
    }

    private void ground() {
        for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
            int sx = r + rotateX(dx, dz, turn), sz = r + rotateZ(dx, dz, turn);
            int ground = heights[sx][sz] - floor;
            int top = clearance[sx][sz] - floor;
            if (Math.abs(dx) == r || Math.abs(dz) == r) {
                int lip = Math.max(-1, Math.min(1, ground));
                if (Math.abs(dx) <= 1 && (dz == -r || dz == r && layout == Layout.SUPPLY_TOWN)) {
                    for (int dy = ground + 1; dy < lip; dy++) put(dx, dy, dz, frame);
                    put(dx, lip, dz, walkway);
                }
                else if (ground >= -1 && ground <= 1) {
                    for (int dy = ground + 1; dy <= top; dy++) put(dx, dy, dz, Blocks.air);
                    continue;
                }
                else {
                    for (int dy = ground; dy < lip; dy++) put(dx, dy, dz, frame);
                    put(dx, lip, dz, frame);
                }
                for (int dy = lip + 1; dy <= top; dy++) put(dx, dy, dz, Blocks.air);
                continue;
            }
            Block landscape = get(dx, ground, dz);
            for (int dy = ground + 1; dy < 0; dy++) put(dx, dy, dz, frame);
            put(dx, 0, dz, ore(landscape) ? Blocks.stone : landscape);
            for (int dy = 1; dy <= top; dy++) put(dx, dy, dz, Blocks.air);
        }
    }

    private void clearApproach(int edge) {
        int direction = Integer.signum(edge);
        int startGrade = floor + (layout == Layout.URBAN_DISTRICT ? UrbanDistrict.gateGrade(this, edge) : 0);
        int lanes = layout == Layout.URBAN_DISTRICT ? 4
                : layout == Layout.REGIONAL_TOWN || layout == Layout.FORWARD_BASE ? 3 : 1;
        for (int step = 1; step <= 7; step++) for (int px = -lanes - 1; px <= lanes + 1; px++) {
            int pz = edge + direction * step;
            int wx = x + rotateX(px, pz, turn), wz = z + rotateZ(px, pz, turn);
            if (MilitarySites.loadedChunk(world, wx >> 4, wz >> 4) == null) continue;
            int top = surfaceTop(world, wx, wz);
            int bottom = top;
            while (bottom > 1 && vegetation(world, wx, bottom, wz)) bottom--;
            BiomeGenBase biome = world.getWorldChunkManager().getBiomeGenAt(wx, wz);
            if (!natural(world.getBlock(wx, bottom, wz), biome) || top - bottom > 48) continue;
            for (int dy = bottom + 1; dy <= top; dy++) {
                if (vegetation(world, wx, dy, wz)) world.setBlock(wx, dy, wz, Blocks.air, 0, 2);
            }
            if (Math.abs(px) <= lanes && Math.abs(bottom - startGrade) <= step + 3) {
                int grade = Math.max(startGrade - step, Math.min(startGrade + step, bottom));
                if (Math.abs(grade - bottom) > 3) continue;
                for (int y = bottom; y < grade; y++) world.setBlock(wx, y, wz, frame, 0, 2);
                for (int y = grade + 1; y <= bottom; y++) {
                    if (natural(world.getBlock(wx, y, wz), biome)) world.setBlock(wx, y, wz, Blocks.air, 0, 2);
                }
                world.setBlock(wx, grade, wz, walkway, 0, 2);
            }
        }
    }

    private void deck() {
        if (dryRig) {
            fill(-r, -16, -r, r, -16, r, Blocks.stone);
            fill(-r, -15, -r, r, -4, r, Blocks.water);
        }
        fill(-r + 1, 0, -r + 1, r - 1, 0, r - 1, MilitaryMaterials.STEEL_PLATE);
        for (int dx : new int[]{-r + 3, r - 3}) for (int dz : new int[]{-r + 3, r - 3}) {
            int ground = dryRig ? -16 : surface(dx, dz);
            fill(dx, ground + 1, dz, dx + 1, 0, dz + 1, frame);
        }
        for (int side : new int[]{-r + 3, r - 3}) {
            fill(-r + 3, -1, side, r - 2, -1, side + 1, MilitaryMaterials.STEEL_PLATE);
            fill(side, -1, -r + 3, side + 1, -1, r - 2, MilitaryMaterials.STEEL_PLATE);
        }
        fill(-2, -3, -r, 2, -3, -r + 1, Blocks.planks);
        fill(-2, -3, -r + 2, 2, 0, -r + 2, frame);
        ladder(0, -2, 0, -r + 1, 0);
        fence(Blocks.iron_bars);
    }

    private void checkpoint() {
        int front = -r + 2, left = -r + 1;
        Block barrier = palette == Palette.SANDSTONE ? Blocks.sandstone : MilitaryMaterials.SANDBAGS;
        path(-2, -r + 1, 2, r - 1);
        int back = palette == Palette.INDUSTRIAL || alternate ? 2 : 0;
        int height = palette == Palette.STANDARDIZED ? 5 : 4;
        Shape roof = palette == Palette.INDUSTRIAL ? Shape.SHED : palette == Palette.SALVAGED ? Shape.GABLE
                : palette == Palette.SANDSTONE ? Shape.PARAPET : Shape.HIP;
        room(left, 0, front, -2, height, back, roof);
        aperture(-2, 0, back - 2, 0, 1);
        office(left + 1, -3, 0, back - 1);
        cache(-3, 1, front + 1);
        for (int side : new int[]{-1, 1}) {
            int edge = side * (r - 1);
            fill(edge, 1, 2, edge, 1, r - 1, barrier);
            fill(side * 2, 1, front, side * 2, 4, front, frame);
            put(side * 2, 3, front + 1, Blocks.glowstone);
        }
        if (palette == Palette.SALVAGED) {
            canopy(3, r - 1, -1, 2, 3, MilitaryMaterials.CAMOUFLAGE);
        } else {
            fill(-2, 4, front, 2, 4, front + 1, roofBlock());
        }
        fill(3, 1, front, r - 1, 1, front, barrier);
        furnishing(r - 1, 1, 0, Blocks.cauldron);
        if (palette == Palette.SANDSTONE) {
            canopy(3, r - 1, front + 1, 1, 4, Blocks.sandstone);
        } else if (palette == Palette.SALVAGED) {
            rubble(3, r - 1, 1, r - 2, 3);
        }
        lamp(r - 2, 1, r - 2);
    }

    private void lookout() {
        boolean ruined = site.classification == Occupation.Classification.ABANDONED;
        int half = r >= 6 && palette != Palette.IMPROVISED ? 3 : 2;
        int height = palette == Palette.INDUSTRIAL ? 9 : palette == Palette.IMPROVISED ? 6 : 7 + (alternate ? 1 : 0);
        tower(0, 1, half, height, ruined);
        if (ruined) {
            rubble(-half - 1, half + 2, -2, 5, 7);
        } else {
            int left = -r + 1;
            fill(left, 1, -3, -2, 1, -3, MilitaryMaterials.SANDBAGS);
            furnishing(left, 1, -2, Blocks.crafting_table);
            cache(left + 1, 1, -2);
        }
    }

    private void tower(int dx, int dz, int half, int height, boolean ruined) {
        for (int px : new int[]{dx - half, dx + half}) for (int pz : new int[]{dz - half, dz + half}) {
            fill(px, 1, pz, px, height + 3, pz, frame);
            fill(px, 1, pz, px, 2, pz, MilitaryMaterials.BLAST_WALL);
        }
        fill(dx - half, height - 1, dz - half, dx + half, height - 1, dz - half, frame);
        fill(dx - half, height - 1, dz + half, dx + half, height - 1, dz + half, frame);
        fill(dx - half, height, dz - half, dx + half, height, dz + half, MilitaryMaterials.TREADWAY);
        perimeter(dx - half, height + 1, dz - half, dx + half, dz + half, wall);
        if (palette == Palette.STANDARDIZED || palette == Palette.INDUSTRIAL) {
            for (int y = height + 2; y <= height + 3; y++) {
                perimeter(dx - half, y, dz - half, dx + half, dz + half, Blocks.glass_pane);
                for (int px : new int[]{dx - half, dx + half}) for (int pz : new int[]{dz - half, dz + half}) {
                    put(px, y, pz, frame);
                }
            }
        }
        roof(dx - half, height + 4, dz - half, dx + half, dz + half,
                palette == Palette.ALPINE || palette == Palette.SALVAGED ? Shape.GABLE
                        : palette == Palette.IMPROVISED ? Shape.SHED : Shape.HIP);
        fill(dx + 1, 1, dz + 1, dx + 1, height - 1, dz + 1, frame);
        ladder(dx + 1, 1, height, dz, 0);
        if (ruined) {
            fill(dx - half, height + 1, dz, dx - half, height + 1, dz + 1, Blocks.air);
            fill(dx - half - 1, height + 4, dz + half - 1, dx - half + 1, height + 6, dz + half + 1, Blocks.air);
        } else {
            defensivePost(dx, height + 1, dz);
            put(dx + 1, height, dz + 1, frame);
            put(dx - half, height + 3, dz + half - 1, Blocks.glowstone);
            office(dx - half + 1, dx - half + 1, height, dz - half + 1);
        }
    }

    private void barracks() {
        fence(Blocks.iron_bars);
        int edge = r - 2;
        stockRoom(-edge, 0, alternate ? -edge + 2 : -edge, -2, alternate ? 4 : 5, edge,
                alternate ? Shape.BARREL : Shape.GABLE, Role.BARRACKS);
        aperture(-2, 0, 0, 0, 2);
        bunks(-edge + 1, -edge + (alternate ? 4 : 2), edge - 1);
        if (edge >= 8) bunks(-5, 4, edge - 1);
        if (edge >= 9) {
            for (int z : new int[]{-1, 5}) fill(-edge + 1, 1, z, -edge + 2, 2, z, frame);
        }
        int mess = edge >= 6 ? 2 : 0;
        stockRoom(2, 0, mess, edge, 5, edge, alternate ? Shape.HIP : Shape.SHED, Role.SUPPLY);
        dining(3, edge - 1, mess + 2, edge - 1);
        path(-2, -2, edge - 1, mess);
        if (edge >= 9) {
            room(4, 0, -edge + 1, edge, 4, -2, Shape.PARAPET);
            aperture(4, 0, -4, 0, 1);
            clinic(5, edge - 1, -edge + 3, -5);
            if (edge >= 10) washroom(edge - 3, 0, -5, edge - 1, -3);
            path(1, -5, 4, -3);
        }
        cache(3, 1, edge - 1);
    }

    private void headquarters() {
        fence(Blocks.iron_bars);
        int edge = r - 2;
        int hall = alternate ? 6 : 7;
        room(-edge, 0, 3, edge, hall, edge, Shape.PARAPET);
        if (alternate && edge >= 10) {
            stockRoom(-edge + 2, hall, 4, 2, hall + 5, edge, Shape.HIP, Role.VALUABLES);
            stairs(-edge + 3, -edge + 4, 5, 0, hall, frame);
            commandRoom(-edge + 2, hall, 5, 1, edge - 3);
            fill(3, hall, 3, edge, hall, edge, roofBlock());
        }
        stockRoom(-edge, 0, -edge, -3, 5, 0, Shape.SHED, Role.ARMORY);
        stockRoom(3, 0, -edge + 1, edge, 5, -2, alternate ? Shape.HIP : Shape.MONITOR, Role.SUPPLY);
        aperture(-5, 0, 0, 2, 0);
        aperture(4, 0, -2, 2, 0);
        canopy(-3, 3, 1, 3, 4, roof);
        office(-edge + 1, -7, 0, -edge + 2);
        if (edge >= 10) {
            screen(5, 0, 6, edge - 1, 8);
            office(6, edge - 1, 0, edge - 1);
            if (!alternate) {
                screen(-5, 0, 6, edge - 1, 8);
                office(-edge + 1, -6, 0, edge - 1);
            }
            commandRoom(-4, 0, 4, 4, edge - 1);
        } else {
            commandRoom(-edge + 1, 0, 3, edge - 1, edge - 1);
        }
        clinic(4, edge - 1, -edge + 3, -5);
        path(-edge + 1, 1, edge - 1, 2);
        cache(edge - 1, 1, -3);
    }

    private void trench() {
        fill(-r + 1, -2, 2, r - 1, -2, 3, Blocks.planks);
        fill(-r + 1, -1, 2, r - 1, 0, 3, Blocks.air);
        fill(-r + 1, -1, 4, r - 1, 1, 4, MilitaryMaterials.REVETMENT);
        fill(-r + 1, 1, 4, -2, 1, 4, MilitaryMaterials.SANDBAGS);
        fill(2, 1, 4, r - 1, 1, 4, MilitaryMaterials.SANDBAGS);
        fill(-1, -1, 3, 1, -1, 3, Blocks.planks);
        fill(-1, 0, 4, 1, 1, 4, Blocks.air);
        path(-1, 1, 1, 1);
        canopy(-r + 1, -2, 1, 4, 2, MilitaryMaterials.CAMOUFLAGE);
        room(2, 0, -r + 1, r - 1, 4, -1, Shape.SHED);
        aperture(3, 0, -1, 1, 0);
        utility(r - 2, 0, -r + 2);
        cache(r - 2, 1, -2);
    }

    private void farm() {
        int edge = r - 2;
        boolean ruined = site.classification == Occupation.Classification.ABANDONED;
        int front = alternate ? 1 : 0;
        stockRoom(-edge, 0, front, -2, 5, edge, palette == Palette.CIVILIAN && alternate ? Shape.HIP : Shape.GABLE, Role.HOUSEHOLD);
        aperture(-2, 0, 1, 0, 1);
        stockRoom(2, 0, 2, edge, 4, edge, palette == Palette.IMPROVISED ? Shape.SHED : Shape.GABLE, Role.SUPPLY);
        aperture(3, 0, 2, 2, 0);
        path(-edge + 1, -1, edge - 1, -1);
        for (int dx = 2; dx <= edge; dx++) for (int dz = -edge; dz <= -2; dz++) {
            if (ruined) {
                if (Math.floorMod(dx + dz, 4) == 0) put(dx, 1, dz, Blocks.tallgrass, 1);
            } else {
                put(dx, 0, dz, dx == 3 ? Blocks.water : Blocks.farmland, dx == 3 ? 0 : 7);
                if (dx != 3) put(dx, 1, dz, dx % 3 == 0 ? Blocks.carrots : Blocks.wheat, 5);
            }
        }
        fill(2, 1, -edge - 1, edge, 1, -edge - 1, Blocks.fence);
        if (ruined) {
            fill(-edge - 1, 5, edge - 1, -edge + 2, 8, edge + 1, Blocks.air);
            fill(2, 1, edge - 2, 2, 3, edge - 1, Blocks.air);
            rubble(3, edge, 3, edge, 6);
        } else {
            bunks(-edge + 1, front + 2, edge - 1);
            kitchen(-edge + 3, -3, edge - 1);
            shelving(edge - 1, 1, 3, edge - 1);
            if (edge >= 7) {
                canopy(-edge, -5, -3, front, 3, roof);
                furnishing(-edge + 1, 1, -2, Blocks.hay_block);
            }
        }
        cache(3, 1, edge - 1);
    }

    private void depot() {
        int edge = r - 2;
        boolean camp = palette == Palette.IMPROVISED;
        int left = camp ? -edge + 1 : -edge;
        int right = camp ? Math.max(1, edge - 3) : edge;
        int front = alternate && edge >= 7 ? 1 : -1;
        Shape cover = camp ? Shape.BARREL : palette == Palette.CIVILIAN ? Shape.GABLE
                : alternate ? Shape.BARREL : Shape.MONITOR;
        room(left, 0, front, right, camp ? 4 : 6, edge, cover);
        aperture(-2, 0, front, Math.min(right - 1, 2) + 2, 0);
        canopy(-3, Math.min(right, 3), front - 2, front, 4, roof);
        path(-edge, -edge, edge, front - 1);
        shelving(left + 1, 1, front + 2, edge - 1);
        shelving(right - 1, 1, front + 2, edge - 1);
        if (camp && edge >= 6) {
            canopy(edge - 2, edge, front + 2, edge, 4, MilitaryMaterials.CAMOUFLAGE);
            utility(edge - 1, 0, edge - 1);
        } else if (edge >= 7) {
            office(left + 1, -4, 0, -edge + 2);
            rack(right - 3, front + 3, edge - 1);
            if (right - left >= 15) rack(left + 3, front + 3, edge - 1);
            fill(-2, 0, -edge + 1, 2, 0, front - 1, MilitaryMaterials.TREADWAY);
        }
        cache(left + 2, 1, edge - 2);
    }

    private void contractYard() {
        fence(Blocks.iron_bars);
        int edge = r - 2;
        boolean salvage = palette == Palette.SALVAGED;
        int front = salvage || alternate ? 3 : 2;
        stockRoom(-edge, 0, front, edge, salvage ? 5 : 7, edge, salvage ? Shape.SHED : Shape.MONITOR, Role.INDUSTRIAL);
        bay(-edge + 2, -3, front);
        bay(1, Math.min(5, edge - 2), front);
        stockRoom(-edge, 0, -edge, -3, 5, -1, salvage ? Shape.GABLE : Shape.SHED, Role.TRADE);
        aperture(-5, 0, -1, 2, 0);
        office(-edge + 1, -4, 0, -edge + 1);
        path(-edge + 1, 0, edge - 1, 1);
        path(3, -edge, edge, -1);
        canopy(3, edge, -edge, -4, 4, MilitaryMaterials.CORRUGATED);
        shelves(4, edge - 1, -edge + 1, -5);
        workbench(-edge + 1, edge - 1, edge - 1);
        if (edge >= 8) {
            partition(edge - 4, 0, front + 1, edge - 1, 4, front + 2);
            rack(edge - 1, front + 2, edge - 2);
            maintenance(-edge + 2, -3, front, edge - 2);
            maintenance(1, Math.min(5, edge - 2), front, edge - 2);
        }
        if (salvage) {
            cargo(edge - 3, -edge + 2, edge - 1, -edge + 4, true);
            rubble(4, edge, -3, 0, 3);
            fill(-edge, 3, edge - 3, -edge, 4, edge - 2, MilitaryMaterials.CORRUGATED);
        }
        cache(edge - 1, 1, edge - 2);
        lamp(3, 1, -2);
    }

    private void market() {
        int edge = r - 2;
        boolean desert = palette == Palette.SANDSTONE || dry();
        stockRoom(-edge, 0, 3, -2, 5, edge, desert ? Shape.PARAPET : Shape.HIP, Role.TRADE);
        stockRoom(2, 0, alternate ? 4 : 3, edge, 5, edge, desert ? Shape.PARAPET : Shape.SHED, Role.SUPPLY);
        path(-edge, -7, edge, 2);
        stall(-5, -5, 0, desert ? 1 : 9);
        stall(5, -5, 0, desert ? 12 : 14);
        shelves(-edge + 1, -3, edge - 1, edge - 1);
        dining(3, edge - 1, 6, edge - 1);
        if (desert) {
            fill(-2, 0, -5, 2, 0, -3, Blocks.sandstone);
            fill(-1, 0, -4, 1, 0, -4, Blocks.water);
            perimeter(-2, 1, -5, 2, -3, Blocks.sandstone);
            canopy(-2, 2, -5, -3, 4, Blocks.sandstone);
        } else {
            furnishing(-edge + 1, 1, -1, Blocks.hay_block);
            furnishing(edge - 1, 1, -1, Blocks.flower_pot);
        }
        lamp(-edge, 1, 1);
        lamp(edge, 1, 1);
        cache(3, 1, edge - 2);
    }

    private void relay() {
        int edge = r - 1, mast = r - 3;
        room(-edge, 0, 1, -2, 5, edge, palette == Palette.ALPINE ? Shape.GABLE
                : palette == Palette.SANDSTONE ? Shape.PARAPET : Shape.SHED);
        aperture(-2, 0, 2, 0, 1);
        office(-edge + 1, -3, 0, edge - 1);
        utility(-3, 0, edge - 2);
        path(0, -2, edge, 3);
        fill(mast - 1, 0, 1, mast + 1, 0, 3, MilitaryMaterials.BLAST_WALL);
        fill(mast, 1, 2, mast, 10, 2, Blocks.iron_bars);
        fill(mast - 1, 1, 2, mast + 1, 3, 2, frame);
        fill(mast - 2, 7, 2, mast + 2, 7, 2, Blocks.iron_bars);
        fill(mast, 8, 0, mast, 8, 4, Blocks.iron_bars);
        put(mast, 11, 2, Blocks.glowstone);
        furnishing(edge - 1, 1, -2, Blocks.cauldron);
        cache(-edge + 1, 1, edge - 2);
    }

    private void lodge() {
        int edge = r - 2;
        stockRoom(-edge, 0, 2, edge, 6, edge, Shape.GABLE, Role.HOUSEHOLD);
        stockRoom(-edge, 0, -edge, -3, 4, -1, alternate ? Shape.GABLE : Shape.SHED, Role.SUPPLY);
        canopy(-3, 3, 0, 2, 4, Blocks.planks);
        fill(edge - 1, 1, edge - 1, edge - 1, 10, edge - 1, Blocks.cobblestone);
        put(edge - 2, 1, edge - 1, Blocks.furnace, facing(0));
        dining(-2, edge - 2, 5, edge - 2);
        bunks(-edge + 1, 4, edge - 1);
        if (edge >= 8) screen(-edge + 4, 0, 6, edge - 1, 7);
        shelving(edge - 1, 1, 4, edge - 3);
        shelves(-edge + 1, -4, -edge + 1, -2);
        cache(-edge + 2, 1, -3);
    }

    private void rig(boolean ruined) {
        int inset = r - 2;
        path(-1, -r + 1, 1, r - 2);
        stockRoom(-inset, 0, 2, -2, 5, inset, Shape.MONITOR, Role.INDUSTRIAL);
        aperture(-4, 0, 2, 1, 0);
        stockRoom(-inset, 0, -inset + 1, -6, 4, -3, Shape.SHED, Role.VALUABLES);
        aperture(-6, 0, -5, 0, 1);
        commandRoom(-inset + 1, 0, 2, -3, inset - 1);
        workbench(-inset + 1, -7, -4);
        if (!ruined) {
            furnishing(-inset + 1, 1, inset - 3, ArchitectureMaterials.SERVICE, 12 | ((turn + 1) & 3));
            furnishing(-inset + 1, 1, 4, ArchitectureMaterials.MACHINE, (turn + 1) & 3);
            furnishing(3, 1, inset - 4, ArchitectureMaterials.WORKS, 4 | (turn & 3));
            for (int z : new int[]{-inset + 2, inset - 3}) {
                for (int x : new int[]{-inset, inset}) {
                    put(x, 1, z, Blocks.iron_bars);
                    put(x, 2, z, Blocks.iron_bars);
                    put(x, 3, z, Blocks.glowstone);
                }
            }
        }
        if (inset >= 10) {
            stockRoom(3, 0, -inset, inset, 4, -5, Shape.SHED, Role.SUPPLY);
            aperture(3, 0, -7, 0, 1);
            if (ruined) shelving(inset - 1, 1, -inset + 2, -6);
            else clinic(4, inset - 1, -inset + 2, -7);
        }
        cache(-inset + 1, 1, inset - 2);
        int mast = inset - 1, craneHeight = inset > 12 ? 11 : 8;
        fill(mast - 1, 0, 1, mast + 1, 0, 5, MilitaryMaterials.BLAST_WALL);
        for (int rail = 2; rail <= 3; rail++) {
            fill(mast, 1, rail, mast, craneHeight + 2, rail, MilitaryMaterials.STEEL_PLATE);
            fill(mast - 2, 1, rail, mast - 2, craneHeight - 2, rail, MilitaryMaterials.CORRUGATED);
            fill(2, craneHeight, rail, mast, craneHeight, rail, MilitaryMaterials.STEEL_PLATE);
            for (int px = 2; px < mast; px++) put(px, craneHeight + 1, rail, Blocks.iron_bars);
        }
        fill(mast - 2, craneHeight - 2, 2, mast, craneHeight - 2, 3, MilitaryMaterials.STEEL_PLATE);
        fill(2, craneHeight - 3, 2, 2, craneHeight - 1, 2, Blocks.iron_bars);
        put(2, craneHeight - 4, 2, MilitaryMaterials.STEEL_PLATE);
        path(3, -inset, inset, -inset + 3);
        for (int px = 3; px <= inset - 2; px += 5) cargo(px, inset - 3, px + 2, inset, ruined);
        if (inset >= 10) {
            int utility = inset - 4;
            for (int dz : new int[]{-inset + 5, -inset + 10}) {
                if (dz < -4 || dz >= 0) continue;
                fill(utility, 1, dz, utility + 3, 1, dz + 2, MilitaryMaterials.BLAST_WALL);
                fill(utility, 2, dz, utility + 3, 3, dz + 2, Blocks.hardened_clay);
                fill(utility + 1, 4, dz, utility + 2, 4, dz + 2, MilitaryMaterials.STEEL_PLATE);
            }
        }
        if (ruined) {
            fill(-inset, 1, 3, -inset, 2, 4, Blocks.air);
            fill(-inset + 1, 5, 3, -inset + 3, 7, 5, Blocks.air);
            fill(r - 2, 0, -4, r - 1, 1, -2, Blocks.air);
            rubble(3, inset - 2, 5, inset - 4, 7);
        } else {
            put(mast, craneHeight + 2, 2, Blocks.glowstone);
            lamp(3, 1, -inset + 1);
        }
    }

    private void ruin(Random random) {
        int edge = r - 2;
        room(-edge, 0, -edge + 1, edge, 5, edge, Shape.MONITOR);
        int breach = -edge + 2 + random.nextInt(3);
        fill(-edge - 1, 5, breach, 0, 7, breach + 3, Blocks.air);
        fill(-edge, 1, breach, -edge, 5, breach + 3, Blocks.air);
        fill(edge - 2, 4, edge - 3, edge + 1, 6, edge + 1, Blocks.air);
        aperture(-1, 0, -edge + 1, 3, 0);
        fill(edge - 2, 2, -edge + 1, edge - 1, 3, -edge + 1, Blocks.air);
        shelving(edge - 1, 1, -2, edge - 1);
        rubble(-edge + 1, -2, breach, breach + 4, 4);
        rubble(2, edge - 1, 2, edge - 1, 6);
        rubble(edge - 3, edge + 1, -edge - 1, -edge, 3);
        cache(edge - 2, 1, -2);
    }

    private void district() {
        int outer = r - 3, mid = r / 2;
        fence(palette == Palette.CIVILIAN ? Blocks.fence : Blocks.iron_bars);
        fill(-1, 0, -r + 1, 1, 0, r - 1, Blocks.stonebrick);
        fill(-r + 1, 0, -1, r - 1, 0, 1, Blocks.stonebrick);
        path(-outer, -mid, outer, -mid + 1);
        path(-outer, mid + 2, outer, mid + 2);
        stockRoom(-outer, 0, -outer, -4, 7, -mid - 1, palette == Palette.CIVILIAN ? Shape.GABLE : Shape.PARAPET, Role.VALUABLES);
        aperture((-outer - 4) / 2, 0, -mid - 1, 1, 0);
        commandRoom(-outer + 1, 0, -outer, -5, -mid - 2);
        stockRoom(4, 0, -outer + 1, outer, 6, -mid - 1, Shape.MONITOR, Role.INDUSTRIAL);
        aperture((outer + 4) / 2 - 1, 0, -mid - 1, 3, 0);
        shelves(5, outer - 1, -outer + 3, -mid - 3);
        stockRoom(-outer, 0, 3, -4, 5, mid, Shape.GABLE, Role.HOUSEHOLD);
        stockRoom(4, 0, 3, outer - 2, 5, mid, Shape.SHED, Role.TRADE);
        aperture(-9, 0, 3, 2, 0);
        aperture(7, 0, 3, 3, 0);
        bunks(-outer + 1, 4, mid - 1);
        serving(5, outer - 3, mid - 1);
        stockRoom(-outer, 0, mid + 3, -4, 5, outer, Shape.SHED, Role.SUPPLY);
        clinic(-outer + 1, -5, mid + 5, outer - 1);
        fill(5, 0, mid + 3, outer, 0, outer, Blocks.stonebrick);
        canopy(6, outer - 1, outer - 4, outer, 4, roof);
        for (int px = 8; px <= outer - 3; px += 4) furnishing(px, 1, outer - 1, Blocks.hay_block);
        for (int z : new int[]{-mid, 2, mid + 2}) for (int x : new int[]{-3, 3}) lamp(x, 1, z);
        cache(5, 1, -mid - 2);
    }

    private void fortress() {
        int wallEdge = r - 2, precinct = r - 5;
        boolean irregular = "improvised".equals(site.palette);
        Block curtain = irregular ? MilitaryMaterials.REVETMENT : MilitaryMaterials.BLAST_WALL;
        Block lane = irregular ? Blocks.gravel : MilitaryMaterials.TREADWAY;
        fill(-3, 0, -r + 1, 3, 0, r - 4, lane);
        fill(-precinct, 0, -1, precinct, 0, 3, lane);
        for (int side : new int[]{-1, 1}) {
            int x = wallEdge * side;
            fill(x, 1, -wallEdge, x, 4, wallEdge, curtain);
            fill(x, 5, -wallEdge + 1, x, 5, wallEdge - 1, MilitaryMaterials.SANDBAGS);
            fill(x, 6, -wallEdge + 7, x, 6, wallEdge - 1, MilitaryMaterials.BARBED_WIRE);
            int left = side < 0 ? -wallEdge : 4, right = side < 0 ? -4 : wallEdge;
            fill(left, 1, -wallEdge, right, 4, -wallEdge, curtain);
            fill(left, 5, -wallEdge, right, 5, -wallEdge, MilitaryMaterials.SANDBAGS);
            fill(side < 0 ? -wallEdge + 7 : left, 6, -wallEdge,
                    side > 0 ? wallEdge - 7 : right, 6, -wallEdge, MilitaryMaterials.BARBED_WIRE);
            tower(side * (wallEdge - 3), -wallEdge + 4, 3, 7, false);
            lamp(side * 6, 1, -wallEdge + 1);
        }
        for (int z = -wallEdge + 10; z < wallEdge - 2; z += 7) {
            fill(-wallEdge, 1, z, -wallEdge + 1, 3, z, curtain);
            fill(wallEdge - 1, 1, z, wallEdge, 3, z, curtain);
        }
        fill(-wallEdge, 1, wallEdge, wallEdge, 4, wallEdge, curtain);
        canopy(-4, 4, -wallEdge - 1, -wallEdge + 2, 5, roof);
        perimeter(-4, 6, -wallEdge - 1, 4, -wallEdge + 2, MilitaryMaterials.SANDBAGS);
        for (int side : new int[]{-1, 1}) {
            fill(side * 4, 1, -wallEdge, side * 4, 5, -wallEdge + 1, curtain);
            put(side * 4, 4, -wallEdge - 1, Blocks.wool, accent());
        }

        int commandBack = precinct - 2;
        stockRoom(-10, 0, 8, 10, 6, commandBack, Shape.FLAT, Role.VALUABLES);
        room(-10, 6, 8, 10, 12, commandBack, irregular ? Shape.SHED
                : palette == Palette.INDUSTRIAL ? Shape.MONITOR : Shape.HIP);
        stockAlong(-9, 7, commandBack - 5, -9, commandBack - 12, 1, Role.VALUABLES);
        aperture(-2, 0, 8, 4, 0);
        fill(-1, 7, 8, 1, 8, 8, Blocks.glass_pane);
        canopy(-4, 4, 6, 8, 5, roof);
        fill(-10, 0, 6, 10, 0, 7, lane);
        fill(-3, 0, 4, 3, 0, 7, lane);
        stairs(-7, -5, 12, 0, 6, curtain);
        fortressCommand(commandBack, curtain);
        lamp(13, 1, 7);

        stockRoom(-precinct + 1, 0, -precinct + 8, -7, 6, -5, irregular ? Shape.GABLE : Shape.BARREL, Role.BARRACKS);
        aperture(-7, 0, -9, 0, 2);
        bunks(-precinct + 2, -precinct + 10, -6);
        stockRoom(7, 0, -precinct + 8, precinct - 1, 7, -4, Shape.MONITOR, Role.ARMORY);
        aperture(10, 0, -4, 4, 0);
        for (int x = 10; x < precinct - 2; x += 6) cargo(x, -11, x + 2, -8, false);
        stockAlong(8, 1, -precinct + 12, 8, -precinct + 16, 1, Role.ARMORY);
        stockRoom(-precinct + 1, 0, 7, -14, 6, commandBack, Shape.SHED, Role.SUPPLY);
        aperture(-14, 0, 10, 0, 1);
        dining(-precinct + 2, -15, 14, commandBack - 2);
        shelves(-precinct + 2, -16, 8, 9);
        stockRoom(14, 0, 7, precinct - 1, 6, commandBack, Shape.MONITOR, Role.ARMORY);
        aperture(14, 0, 10, 0, 2);
        workbench(15, precinct - 2, commandBack - 2);
        path(-precinct + 2, 4, -13, 6);
        path(14, 4, precinct - 2, 6);
        path(-precinct + 2, -4, -6, -2);
        path(8, -3, precinct - 2, -2);
        for (int side : new int[]{-1, 1}) {
            for (int z = -17; z <= 7; z += 8) lamp(side * 5, 1, z);
            for (int z = 15; z < commandBack; z += 8) lamp(side * 12, 1, z);
        }
        if (irregular) {
            canopy(-precinct + 2, -8, 0, 3, 4, MilitaryMaterials.CAMOUFLAGE);
        } else if ("industrial".equals(site.palette)) {
            fill(-9, 8, 8, 9, 9, 8, Blocks.glass_pane);
            fill(16, 1, 7, 19, 3, 7, Blocks.air);
            fill(21, 1, 7, 24, 3, 7, Blocks.air);
            fill(16, 0, 4, 24, 0, 6, lane);
        } else {
            for (int x : new int[]{-4, 4}) fill(x, 1, 8, x, 11, 8, curtain);
            fill(-3, 7, 7, 3, 7, 7, MilitaryMaterials.STEEL_PLATE);
            fill(-2, 5, 8, 2, 5, 8, Blocks.wool);
        }
        if (hasArtilleryPad()) {
            int z = artilleryZ();
            fill(ARTILLERY_X - ARTILLERY_HALF_WIDTH, 0, z - ARTILLERY_HALF_LENGTH,
                    ARTILLERY_X + ARTILLERY_HALF_WIDTH, 0, z + ARTILLERY_HALF_LENGTH, lane);
            for (int side : new int[]{-1, 1}) {
                int edge = ARTILLERY_X + side * ARTILLERY_HALF_WIDTH;
                fill(edge, 0, z - ARTILLERY_HALF_LENGTH, edge, 0, z + ARTILLERY_HALF_LENGTH, curtain);
            }
        }
    }

    private void fortressCommand(int back, Block partition) {
        int briefing = back - 3;
        for (int z = 9; z < back; z++) {
            put(-1, 0, z, MilitaryMaterials.TREADWAY);
            put(0, 0, z, MilitaryMaterials.TREADWAY);
            if (z > 9) {
                put(-1, 1, z, Blocks.carpet, accent());
                put(0, 1, z, Blocks.carpet, accent());
            }
        }
        fill(1, 1, 15, 10, 3, 15, partition);
        aperture(3, 0, 15, 2, 0);
        aperture(7, 0, 15, 1, 0);
        fill(1, 3, 15, 10, 3, 15, Blocks.glass_pane);
        serving(6, 9, 10);
        shelving(9, 1, 16, back - 2);
        workbench(2, 5, back - 1);
        furnishing(7, 1, back - 1, Blocks.anvil);
        clinic(7, 9, 12, 14);
        screen(6, 0, 11, 14, 12);
        cache(2, 1, back - 2);

        fill(-4, 6, 10, -3, 6, back - 1, MilitaryMaterials.TREADWAY);
        fill(-4, 7, 10, -3, 7, back - 1, Blocks.carpet);
        fill(0, 7, briefing - 1, 5, 7, briefing, MilitaryMaterials.REVETMENT);
        fill(1, 8, briefing - 1, 4, 8, briefing, Blocks.carpet);
        for (int x = 0; x <= 5; x += 2) {
            furnishing(x, 7, briefing - 2, Blocks.wooden_slab);
            furnishing(x, 7, briefing + 1, Blocks.wooden_slab);
        }
        shelving(9, 7, 10, back - 1);
        for (int z = 10; z < briefing - 3; z += 4) {
            shelving(2, 7, z, z + 1);
            furnishing(4, 7, z, Blocks.crafting_table);
            furnishing(5, 7, z, Blocks.wooden_slab);
        }
        for (int x = -9; x < 9; x += 3) furnishing(x, 7, back - 1, Blocks.bookshelf);
        screen(6, 6, 12, briefing, Math.max(12, briefing - 3));
        office(7, 9, 6, 11);
        if (back >= 23) office(-8, -6, 6, back - 3);
    }

    private void supplyTown() {
        int limit = r - 4, far = limit - 1;
        Block lane = "improvised".equals(site.palette) ? Blocks.gravel : MilitaryMaterials.TREADWAY;
        fill(-2, 0, -r + 1, 2, 0, r - 1, lane);
        fill(-limit, 0, -2, limit, 0, 2, lane);
        stockRoom(-limit, 0, -limit, -5, 6, -6, palette == Palette.CIVILIAN ? Shape.GABLE : Shape.PARAPET, Role.VALUABLES);
        stockRoom(5, 0, -limit + 2, limit, 7, -5, Shape.MONITOR, Role.INDUSTRIAL);
        stockRoom(-limit, 0, 6, -6, 6, far, Shape.GABLE, Role.HOUSEHOLD);
        stockRoom(5, 0, 7, limit - 2, 5, far, Shape.SHED, Role.SUPPLY);
        aperture(-5, 0, -13, 0, 2);
        aperture(5, 0, -13, 0, 2);
        aperture(-6, 0, 9, 0, 2);
        aperture(5, 0, 9, 0, 2);
        int westDoor = (-limit - 5) / 2, eastDoor = (5 + limit) / 2;
        aperture(westDoor, 0, -6, 1, 0);
        aperture(eastDoor - 1, 0, -5, 3, 0);
        serving(-limit + 1, -9, -8);
        shelving(-limit + 1, 1, -limit + 2, -9);
        shelves(7, limit - 1, -limit + 4, -limit + 6);
        cargo(limit - 5, -9, limit - 2, -7, false);
        bunks(-limit + 1, 8, far - 1);
        workbench(6, limit - 3, far - 2);
        canopy(-13, -6, 3, 6, 4, palette == Palette.CIVILIAN ? Blocks.wool : roof);
        canopy(5, 13, 3, 6, 4, palette == Palette.CIVILIAN ? Blocks.wool : roof);
        path(-limit, 3, -4, 5);
        path(4, 3, limit, 6);
        path(-4, -13, -3, -1);
        path(3, -13, 4, -1);
        for (int p : new int[]{-limit + 2, -4, 4, limit - 2}) lamp(p, 1, 4);
        serving(-12, -8, 5);
        for (int p = 8; p <= limit - 3; p += 4) {
            furnishing(p, 1, 6, palette == Palette.CIVILIAN ? Blocks.hay_block : MilitaryMaterials.REVETMENT);
        }
        cache(7, 1, far - 3);
        for (int side : new int[]{-1, 1}) {
            int x = side * (r - 2);
            fill(x, 1, -r + 3, x, 1, -3, MilitaryMaterials.SANDBAGS);
            fill(x, 1, 4, x, 1, r - 4, MilitaryMaterials.REVETMENT);
            fill(side < 0 ? -r + 2 : 3, 1, -r + 2, side < 0 ? -3 : r - 2, 1, -r + 2, MilitaryMaterials.SANDBAGS);
        }
    }

    private void regionalTown() {
        int edge = r - 4;

        boolean industrial = palette == Palette.INDUSTRIAL || palette == Palette.STANDARDIZED || palette == Palette.BOREAL
                || "maritime".equals(site.faction);
        boolean courtyards = palette == Palette.IMPERIAL || palette == Palette.SANDSTONE;
        Shape house = courtyards ? Shape.HIP : palette == Palette.IMPROVISED ? Shape.SHED : Shape.GABLE;
        Shape hall = industrial ? Shape.MONITOR : courtyards ? Shape.HIP : Shape.GABLE;

        path(-3, -r + 1, 3, r - 1);
        path(-edge, -3, edge, 3);
        path(-edge, -19, edge, -17);
        path(-edge, 15, edge, 17);
        path(-10, -9, 10, 9);
        for (int side : new int[]{-1, 1}) {
            int rx = side * (edge - 1);
            path(rx - 1, -edge, rx + 1, edge);
            for (int pz : new int[]{-25, -16, -4, 8, 16, 25}) lamp(side * 5, 1, pz);
        }

        stockRoom(-edge + 3, 0, -edge + 2, -10, 6, -20, industrial ? Shape.MONITOR : house, Role.INDUSTRIAL);
        workbench(-edge + 5, -12, -22);
        bay(-edge + 6, -edge + 10, -edge + 2);
        stockRoom(9, 0, -edge + 2, edge - 3, 7, -20, industrial ? Shape.BARREL : house, Role.SUPPLY);
        racksForMarket(11, edge - 6, -edge + 4, -22);
        stockRoom(-edge + 3, 0, -15, -12, 5, -6, house, Role.HOUSEHOLD);
        stockRoom(-10, 0, -15, -5, 5, -6, house, Role.HOUSEHOLD);
        stockRoom(12, 0, -15, edge - 3, 7, -6, hall, Role.VALUABLES);
        commandRoom(14, 0, -13, edge - 5, -7);
        aperture((12 + edge - 3) / 2, 0, -6, 2, 0);
        for (int px : new int[]{-17, -9, 9, 17}) {
            stall(px, 5, 0, accent());
        }

        stockRoom(-edge + 3, 0, 8, -8, 6, 13, industrial || alternate ? Shape.MONITOR : house, Role.TRADE);
        shelves(-edge + 5, -10, 10, 11);
        stockRoom(8, 0, 8, edge - 3, 6, 13, hall, Role.SUPPLY);
        bunks(edge - 5, 9, 12);
        stockRoom(-edge + 3, 0, 20, -15, 5, edge - 3, house, Role.HOUSEHOLD);
        bed(-edge + 6, 23, 0);
        stockRoom(-13, 0, 20, -5, 5, edge - 3, house, Role.HOUSEHOLD);
        bed(-10, 23, 0);
        managedFields(8, edge - 3, 20, edge - 3, courtyards);

        if (courtyards || palette == Palette.BOREAL || palette == Palette.ALPINE) {
            townBoundary(edge, courtyards ? wall : frame);
            tower(-edge + 3, edge - 3, 2, 6, false);
            tower(edge - 3, -edge + 3, 2, 6, false);
        } else {
            for (int px : new int[]{-edge + 3, edge - 3}) {
                fill(px, 1, -edge + 2, px, 1, -7, Blocks.stonebrick);
                fill(px, 1, 7, px, 1, edge - 2, Blocks.stonebrick);
            }
        }
        if (palette == Palette.IMPROVISED) {
            canopy(-6, 6, 6, 11, 4, Blocks.wool);
            fill(-edge + 4, 1, -5, -20, 1, -5, MilitaryMaterials.SANDBAGS);
            fill(20, 1, 5, edge - 4, 1, 5, MilitaryMaterials.SANDBAGS);
        } else if (palette == Palette.BOREAL || palette == Palette.INDUSTRIAL) {
            for (int px : new int[]{-edge + 5, edge - 5}) {
                fill(px, 6, -22, px + 1, 12, -21, Blocks.brick_block);
                fill(px - 1, 12, -23, px + 2, 12, -20, frame);
            }
        } else if (palette == Palette.IMPERIAL) {
            perimeter(13, 1, -15, edge - 4, -7, frame);
            aperture((12 + edge - 3) / 2, 0, -7, 2, 0);
            for (int px : new int[]{13, edge - 4}) {
                fill(px, 1, -17, px, 6, -17, frame);
            }
            roof(12, 7, -18, edge - 3, -16, Shape.PAGODA);
        } else if (palette == Palette.ALPINE) {
            for (int pz : new int[]{18, 26}) {
                fill(7, 0, pz, edge - 3, 0, pz, Blocks.cobblestone);
                fill(edge - 5, 1, pz, edge - 3, 1, pz, Blocks.stonebrick);
            }
        }
        cache(11, 1, -edge + 4);
    }

    private void racksForMarket(int left, int right, int front, int back) {
        for (int px = left; px <= right; px += 4) rack(px, front, back);
    }

    private void townBoundary(int edge, Block material) {
        for (int px : new int[]{-edge, edge}) {
            fill(px, 1, -edge, px, 2, -5, material);
            fill(px, 1, 5, px, 2, edge, material);
        }
        for (int pz : new int[]{-edge, edge}) {
            fill(-edge, 1, pz, -5, 2, pz, material);
            fill(5, 1, pz, edge, 2, pz, material);
        }
    }

    private void managedFields(int left, int right, int front, int back, boolean terraced) {
        int canal = (left + right) / 2;
        fill(canal, 0, front + 1, canal, 0, back - 1, Blocks.water);
        for (int px = Math.max(left, canal - 4); px <= Math.min(right, canal + 4); px++) {
            if (px == canal) continue;
            for (int pz = front + 1; pz < back; pz++) {
                put(px, 0, pz, Blocks.farmland, 7);
                put(px, 1, pz, (px & 1) == 0 ? Blocks.wheat : Blocks.carrots, 4 + Math.floorMod(px + pz, 4));
            }
        }
        if (terraced) fill(left, 1, front, right, 1, front, frame);
        else {
            fill(left, 1, front, right, 1, front, Blocks.fence);
            put(canal, 1, front, Blocks.fence_gate);
        }
    }

    private void forwardBase() {
        int edge = r - 3;
        path(-3, -r + 1, 3, edge);
        path(-edge, 2, edge, 5);
        townBoundary(edge, frame);
        stockRoom(-edge + 2, 0, -edge + 2, -7, 6, -3, alternate ? Shape.GABLE : Shape.MONITOR, Role.BARRACKS);
        stockRoom(7, 0, -edge + 2, edge - 2, 7, -3, Shape.BARREL, Role.ARMORY);
        bay(8, Math.min(14, edge - 3), -edge + 2);
        maintenance(8, edge - 3, -edge + 4, -6);
        bunks(-edge + 4, -edge + 4, -5);
        stockRoom(-edge + 2, 0, 7, -6, 6, edge - 2, Shape.GABLE, Role.SUPPLY);
        stockRoom(6, 0, 7, edge - 2, 6, edge - 2, Shape.MONITOR, Role.ARMORY);
        office(-edge + 4, -8, 0, edge - 4);
        shelving(edge - 4, 1, 9, edge - 4);
        tower(-edge + 1, -edge + 1, 2, alternate ? 9 : 7, false);
        tower(edge - 1, edge - 1, 2, 7, false);
        cache(edge - 5, 1, edge - 4);
    }

    private boolean gradeTrench() {
        int width = r * 2 + 1;
        trenchGrade = new int[width][width];
        for (int[] row : trenchGrade) Arrays.fill(row, OUTSIDE_TRENCH);
        int side = r - 4;
        trenchSection(-side, -1, side, 1);
        trenchSection(-side, -side + 3, -side + 2, side - 1);
        trenchSection(side - 2, -side + 3, side, side - 1);
        trenchSection(-side, side - 3, side, side - 1);
        trenchSection(-2, -side, 2, side);
        trenchSection(-7, 5, -3, 11);
        trenchSection(-4, 0, -3, 7);
        for (int px = -1; px <= 1; px++) for (int ramp = 0; ramp < 5; ramp++) {
            trenchGrade[px + r][ramp] = Math.min(3, ramp);
            trenchGrade[px + r][width - 1 - ramp] = Math.min(3, ramp);
        }

        int[][] lower = new int[width][width], upper = new int[width][width];
        for (int px = -r; px <= r; px++) for (int pz = -r; pz <= r; pz++) {
            int depth = trenchGrade[px + r][pz + r];
            if (depth == OUTSIDE_TRENCH) continue;
            int bank = surface(px, pz);
            if (floor + bank < 9 || get(px, bank + 1, pz).getMaterial().isLiquid()) return false;
            int min = bank - (depth == 0 ? 1 : 5), max = bank + (depth <= 1 ? 1 : 0);
            if (depth == 0) {
                Integer outside = approachLevel(px, pz + Integer.signum(pz));
                if (outside == null) return false;
                min = Math.max(min, outside - 1);
                max = Math.min(max, outside + 1);
            }
            if (min > max) return false;
            lower[px + r][pz + r] = min;
            upper[px + r][pz + r] = max;
            trenchGrade[px + r][pz + r] = Math.max(min, Math.min(max, bank - depth));
        }
        // Smooth the route itself. Neither a ravine outside the route nor a single low pocket sets the entire grade.
        propagateTrenchSlope(lower, true);
        propagateTrenchSlope(trenchGrade, false);
        for (int px = 0; px < width; px++) for (int pz = 0; pz < width; pz++) {
            if (trenchGrade[px][pz] == OUTSIDE_TRENCH) continue;
            int grade = Math.max(lower[px][pz], trenchGrade[px][pz]);
            if (grade > upper[px][pz]) return false;
            trenchGrade[px][pz] = grade;
        }
        return true;
    }

    private Integer approachLevel(int px, int pz) {
        int wx = x + rotateX(px, pz, turn), wz = z + rotateZ(px, pz, turn);
        if (MilitarySites.loadedChunk(world, wx >> 4, wz >> 4) == null) return null;
        int top = surfaceTop(world, wx, wz);
        int y = top;
        while (y > 1 && vegetation(world, wx, y, wz)) y--;
        Block surface = world.getBlock(wx, y, wz);
        BiomeGenBase biome = world.getWorldChunkManager().getBiomeGenAt(wx, wz);
        return top - y <= 2 && (natural(surface, biome) || ore(surface)) ? y - floor : null;
    }

    private void trenchSection(int x1, int z1, int x2, int z2) {
        for (int px = x1; px <= x2; px++) for (int pz = z1; pz <= z2; pz++) {
            if (px != 0 || pz != 0) trenchGrade[px + r][pz + r] = 3;
        }
    }

    private void propagateTrenchSlope(int[][] grades, boolean raise) {
        int width = r * 2 + 1;
        ArrayDeque<Integer> pending = new ArrayDeque<>();
        for (int px = 0; px < width; px++) for (int pz = 0; pz < width; pz++) {
            if (trenchGrade[px][pz] != OUTSIDE_TRENCH) pending.add(px * width + pz);
        }
        while (!pending.isEmpty()) {
            int index = pending.removeFirst(), px = index / width, pz = index % width;
            int next = grades[px][pz] + (raise ? -1 : 1);
            for (int side = 0; side < BANK_X.length; side++) {
                int nx = px + BANK_X[side], nz = pz + BANK_Z[side];
                if (nx < 0 || nx >= width || nz < 0 || nz >= width || trenchGrade[nx][nz] == OUTSIDE_TRENCH) continue;
                if (raise ? grades[nx][nz] >= next : grades[nx][nz] <= next) continue;
                grades[nx][nz] = next;
                pending.addLast(nx * width + nz);
            }
        }
    }

    private void trenchNetwork() {
        for (int px = -r; px <= r; px++) for (int pz = -r; pz <= r; pz++) {
            int grade = trenchGrade[px + r][pz + r];
            if (grade != OUTSIDE_TRENCH) trenchColumn(px, pz, grade);
        }
        for (int px = -r + 1; px < r; px++) for (int pz = -r + 1; pz < r; pz++) {
            int grade = trenchGrade[px + r][pz + r];
            if (grade != OUTSIDE_TRENCH) revetBanks(px, pz, grade);
        }
        for (int px = -7; px <= -4; px++) for (int pz = 6; pz <= 11; pz++) {
            put(px, trenchGrade[px + r][pz + r] + 3, pz, roof);
        }
        put(-6, trenchGrade[r - 6][r + 10] + 3, 10, Blocks.glowstone);
        cache(-7, trenchGrade[r - 7][r + 9] + 1, 9);
    }

    private void revetBanks(int px, int pz, int grade) {
        for (int side = 0; side < BANK_X.length; side++) {
            int nx = px + BANK_X[side], nz = pz + BANK_Z[side];
            if (nx == 0 && nz == 0 || trenchGrade[nx + r][nz + r] != OUTSIDE_TRENCH) continue;
            int top = surface(nx, nz);
            for (int height = grade + 1; height <= Math.min(grade + 3, top); height++) {
                Block block = get(nx, height, nz);
                if (natural(block, null) && !block.hasTileEntity(0)) put(nx, height, nz, height == grade + 1 ? frame : wall);
            }
            if (top >= grade + 2 && top <= grade + 4 && Math.floorMod(nx * 7 + nz, 4) < 2
                    && get(nx, top + 1, nz) == Blocks.air) put(nx, top + 1, nz, MilitaryMaterials.SANDBAGS);
        }
    }

    private void trenchColumn(int px, int pz, int y) {
        int sx = r + rotateX(px, pz, turn), sz = r + rotateZ(px, pz, turn);
        int clear = Math.max(y + 3, clearance[sx][sz] - floor);
        put(px, y, pz, walkway);
        for (int dy = y + 1; dy <= clear; dy++) put(px, dy, pz, Blocks.air);
    }

    private void waystation() {
        room(-r + 1, 0, 1, -2, 4, r - 1, palette == Palette.SANDSTONE ? Shape.HIP : Shape.SHED);
        canopy(1, r - 1, 2, r - 1, 4, roof);
        path(-1, -r, 1, r - 1);
        lamp(2, 1, -r + 2);
        put(-r + 2, 1, r - 2, Blocks.crafting_table);
        cache(r - 2, 1, r - 2);
    }

    private void cinderCitadel() {
        int edge = r - 3;
        path(-4, -r + 1, 4, edge);
        path(-edge, -3, edge, 3);
        townBoundary(edge, Blocks.nether_brick);
        for (int side : new int[]{-1, 1}) {
            tower(side * (edge - 2), -edge + 3, 3, 11, false);
            tower(side * (edge - 2), edge - 3, 3, 9, false);
        }
        stockRoom(-edge + 6, 0, -edge + 4, -8, 9, -7, Shape.MONITOR, Role.VALUABLES);
        stockRoom(8, 0, -edge + 4, edge - 6, 9, -7, Shape.BARREL, Role.ARMORY);
        maintenance(10, edge - 8, -edge + 6, -9);
        stockRoom(-edge + 5, 0, 8, -7, 7, edge - 5, Shape.PARAPET, Role.BARRACKS);
        stockRoom(7, 0, 8, edge - 5, 8, edge - 5, Shape.PARAPET, Role.ARMORY);
        bunks(-edge + 7, 11, edge - 9);
        for (int px : new int[]{-12, -5, 5, 12}) {
            fill(px, 1, 15, px, 9, 16, Blocks.nether_brick);
            put(px, 10, 15, Blocks.glowstone);
        }
        stockAlong(9, 1, -edge + 8, 9, -edge + 12, 1, Role.ARMORY);
        stockAlong(-edge + 7, 1, -edge + 8, -edge + 7, -edge + 13, 1, Role.SUPPLY);
        stockAlong(-edge + 6, 1, edge - 7, -edge + 6, edge - 12, 1, Role.SUPPLY);
        cache(9, 1, edge - 7);
    }

    private void spawnScavengers() {
        if (site.scavengers == 0 || world.difficultySetting == net.minecraft.world.EnumDifficulty.PEACEFUL) return;
        int count = 0;
        for (int[] spot : new int[][]{{-3, 3}, {3, 3}, {-3, -3}, {3, -3}}) {
            if (count >= site.scavengers) break;
            int px = spot[0], pz = spot[1];
            if (!get(px, 0, pz).getMaterial().isSolid() || get(px, 1, pz) != Blocks.air || get(px, 2, pz) != Blocks.air) continue;
            net.minecraft.entity.monster.EntityZombie scavenger = new net.minecraft.entity.monster.EntityZombie(world);
            scavenger.setLocationAndAngles(x + rotateX(px, pz, turn) + .5, floor + 1, z + rotateZ(px, pz, turn) + .5, 0, 0);
            if (world.spawnEntityInWorld(scavenger)) count++;
        }
    }

    private void stockRoom(int x1, int base, int z1, int x2, int top, int z2, Shape shape, Role role) {
        room(x1, base, z1, x2, top, z2, shape);
        int inside = x2 - x1 >= 5 ? x2 - 1 : x1 + 1;
        stockAlong(inside, base + 1, z2 - 1, inside, Math.max(z1 + 1, z2 - 5),
                inside == x1 + 1 ? 1 : 3, role);
    }

    private void room(int x1, int base, int z1, int x2, int top, int z2, Shape shape) {
        int door = (x1 + x2) / 2;
        Block flooring = palette == Palette.STANDARDIZED || palette == Palette.INDUSTRIAL || offshore
                ? MilitaryMaterials.TREADWAY : palette == Palette.SANDSTONE ? Blocks.sandstone : Blocks.planks;
        fill(x1, base, z1, x2, base, z2, flooring);
        for (int y = base + 1; y < top; y++) {
            perimeter(x1, y, z1, x2, z2, y == base + 1 ? frame : wall);
        }
        int bay = palette == Palette.STANDARDIZED ? 4 : palette == Palette.INDUSTRIAL ? 6 : 5;
        for (int px = x1; px <= x2; px += bay) {
            fill(px, base + 1, z1, px, top - 1, z1, frame);
            fill(px, base + 1, z2, px, top - 1, z2, frame);
        }
        for (int px : new int[]{x1, x2}) for (int pz : new int[]{z1, z2}) {
            fill(px, base + 1, pz, px, top - 1, pz, frame);
        }
        Block glazing = palette == Palette.IMPROVISED && site.classification == Occupation.Classification.INFLUENCE
                ? Blocks.iron_bars : Blocks.glass_pane;
        int windowTop = Math.min(top - 2, base + (palette == Palette.SANDSTONE ? 2 : 3));
        for (int px = x1 + 2; px < x2 - 1; px += bay) {
            fill(px, base + 2, z2, px + 1, windowTop, z2, glazing);
            if (px + 1 < door - 1 || px > door + 2) fill(px, base + 2, z1, px + 1, windowTop, z1, glazing);
        }
        for (int pz = z1 + 2; pz < z2 - 1; pz += bay) for (int px : new int[]{x1, x2}) {
            fill(px, base + 2, pz, px, windowTop, pz + 1, glazing);
        }
        if (palette == Palette.STANDARDIZED || palette == Palette.INDUSTRIAL) {
            perimeter(x1, top - 1, z1, x2, z2, MilitaryMaterials.STEEL_PLATE);
        }
        aperture(door, base, z1, Math.min(1, x2 - 1 - door), 0);
        if (top - base >= 5) {
            fill(door - 1, top - 1, z1, Math.min(door + 2, x2 - 1), top - 1, z1, frame);
            put(door, top - 2, z1, Blocks.stained_hardened_clay, accent());
        }
        roof(x1, top, z1, x2, z2, shape);
        for (int pz = z1 + 2; pz <= z2 - 1; pz += 7) {
            int span = x2 - x1;
            if (span >= 10 && top - base >= 5) {
                fill(x1 + 1, top - 1, pz, x2 - 1, top - 1, pz, frame);
                put(x1 + span / 3, top - 1, pz, Blocks.glowstone);
                put(x2 - span / 3, top - 1, pz, Blocks.glowstone);
            } else {
                put(x1 + 1, top - 1, pz, Blocks.glowstone);
                if (span >= 7) put(x2 - 1, top - 1, pz, Blocks.glowstone);
            }
        }
    }

    private void roof(int x1, int y, int z1, int x2, int z2, Shape shape) {
        if (palette == Palette.IMPERIAL && shape != Shape.SHED) shape = dry() ? Shape.HIP : Shape.PAGODA;
        else if (palette == Palette.BOREAL && cold()) shape = Shape.GABLE;
        else if (dry() && shape == Shape.GABLE && palette != Palette.BOREAL) shape = Shape.PARAPET;
        boolean acrossZ = shape != Shape.BARREL && x2 - x1 > z2 - z1;
        new SiteRoof(this::put, shape == Shape.BARREL ? MilitaryMaterials.CORRUGATED : roof, frame, turn)
                .build(x1, y, z1, x2, z2, -r + 1, r - 1, shape, acrossZ);
    }

    private Block roofBlock() {
        if (roof == Blocks.wooden_slab) return Blocks.planks;
        if (roof == Blocks.stone_slab) return Blocks.sandstone;
        return roof;
    }

    private int accent() {
        switch (palette) {
            case STANDARDIZED: return 11;
            case INDUSTRIAL: return 14;
            case IMPROVISED: return 13;
            case CIVILIAN: return 9;
            case SANDSTONE: return 1;
            case BOREAL: return cold() ? 0 : 13;
            case IMPERIAL: return 14;
            case NETHER: return 1;
            default: return 7;
        }
    }

    private boolean cold() { return "snow".equals(climate) || "taiga".equals(climate); }
    private boolean dry() { return "desert".equals(climate) || "savanna".equals(climate) || "mesa".equals(climate); }

    private void breach() {
        int edge = r - 2;
        path(-2, -edge, 2, edge);
        perimeter(-edge, 1, -edge, edge, edge, Blocks.nether_brick_fence);
        aperture(-2, 0, -edge, 4, 0);
        stockRoom(-edge, 0, 2, -3, 5, edge, Shape.PARAPET, Role.SUPPLY);
        aperture(-5, 0, 2, 1, 0);
        bunks(-edge + 1, 4, edge - 1);
        shelving(-4, 1, 4, edge - 1);
        stockRoom(3, 0, 2, edge, 6, edge, Shape.MONITOR, Role.ARMORY);
        aperture(4, 0, 2, 2, 0);
        fill(4, 1, edge - 1, edge - 1, 1, edge - 1, Blocks.furnace);
        put(edge - 1, 1, edge - 2, Blocks.crafting_table);
        cache(4, 1, 5);
        for (int side : new int[]{-1, 1}) {
            fill(side * 3, 1, -5, side * 3, 5, -5, Blocks.obsidian);
            put(side * 3, 5, -5, Blocks.glowstone);
            for (int z = -edge + 1; z < -2; z += 3) {
                put(side * (edge - 1), 0, z, dry() ? Blocks.hardened_clay : Blocks.soul_sand);
                put(side * (edge - 1), 1, z, Blocks.nether_brick_fence);
            }
        }
        fill(-2, 5, -5, 2, 5, -5, Blocks.nether_brick);
    }

    private void aperture(int px, int base, int pz, int width, int depth) {
        fill(px, base + 1, pz, px + width, base + 2, pz + depth, Blocks.air);
    }

    private void bay(int left, int right, int front) {
        fill(left, 1, front, right, 3, front, Blocks.air);
        fill(left, 4, front, right, 4, front, frame);
        fill(left, 0, front - 2, right, 0, front, MilitaryMaterials.TREADWAY);
    }

    private void stairs(int left, int right, int front, int base, int rise, Block support) {
        for (int step = 0; step < rise; step++) {
            int z = front + step;
            fill(left, base + 1, z, right, base + step, z, support);
            for (int x = left; x <= right; x++) {
                put(x, base + step + 1, z, Blocks.stone_brick_stairs, SiteRoof.stairMetadata(2, turn));
            }
            // Navigating mobs need the next standing height to clear the ceiling one tread early.
            fill(left, base + step + 2, z, right, base + step + 4, z, Blocks.air);
        }
        fill(left, base + rise, front + rise, right, base + rise, front + rise + 1, support);
        for (int z = front + Math.max(0, rise - 4); z < front + rise; z++) {
            furnishing(left - 1, base + rise + 1, z, Blocks.iron_bars);
            furnishing(right + 1, base + rise + 1, z, Blocks.iron_bars);
        }
    }

    private void partition(int x, int base, int front, int back, int height, int door) {
        fill(x, base + 1, front, x, base + height, back, wall);
        aperture(x, base, door, 0, 1);
    }

    private void screen(int x, int base, int front, int back, int door) {
        for (int z = front; z <= back; z++) {
            if (z == door || z == door + 1) continue;
            furnishing(x, base + 1, z, frame);
            furnishing(x, base + 2, z, Blocks.glass_pane);
        }
    }

    private void maintenance(int left, int right, int front, int back) {
        if (right - left < 2 || back <= front + 3) return;
        for (int z = front + 2; z <= back; z++) {
            int color = (z - front) % 3 == 0 ? 7 : 4;
            put(left, 0, z, Blocks.stained_hardened_clay, color);
            put(right, 0, z, Blocks.stained_hardened_clay, color);
        }
        furnishing(left, 1, back, Blocks.anvil);
        furnishing(right, 1, back, Blocks.crafting_table);
    }

    private void path(int x1, int z1, int x2, int z2) {
        fill(x1, 0, z1, x2, 0, z2, walkway == Blocks.dirt ? Blocks.gravel : walkway);
    }

    private void perimeter(int x1, int y, int z1, int x2, int z2, Block block) {
        fill(x1, y, z1, x2, y, z1, block);
        fill(x1, y, z2, x2, y, z2, block);
        fill(x1, y, z1 + 1, x1, y, z2 - 1, block);
        fill(x2, y, z1 + 1, x2, y, z2 - 1, block);
    }

    private void canopy(int x1, int x2, int z1, int z2, int y, Block cover) {
        for (int px : new int[]{x1, x2}) for (int pz : new int[]{z1, z2}) {
            for (int py = 1; py < y; py++) furnishing(px, py, pz, frame);
        }
        fill(x1, y, z1, x2, y, z2, cover == roof ? roofBlock() : cover);
    }

    private void stall(int px, int pz, int base, int color) {
        for (int col : new int[]{px - 2, px + 2}) for (int row : new int[]{pz - 2, pz + 1}) {
            fill(col, base + 1, row, col, base + 3, row, Blocks.fence);
        }
        for (int col = px - 2; col <= px + 2; col++) for (int row = pz - 2; row <= pz + 1; row++) {
            put(col, base + 4, row, Blocks.wool, (col - px) % 2 == 0 ? color : 0);
        }
        serving(px - 1, px + 1, pz - 1);
        furnishing(px + 1, base + 1, pz, Blocks.hay_block);
    }

    private void furnishing(int px, int py, int pz, Block block) {
        furnishing(px, py, pz, block, 0);
    }

    private void furnishing(int px, int py, int pz, Block block, int meta) {
        if ((px != 0 || pz != 0 || py > 2) && (py > 2 || !traderAt(px, pz)) && get(px, py, pz) == Blocks.air) {
            put(px, py, pz, block, meta);
        }
    }

    private void bunks(int px, int z1, int z2) {
        for (int pz = z1; pz <= z2; pz += 3) {
            bed(px, pz, 0);
            if (pz + 1 <= z2) furnishing(px, 1, pz + 1, Blocks.bookshelf);
        }
    }

    private void office(int left, int right, int base, int back) {
        for (int x = left; x <= right; x += 3) {
            furnishing(x, base + 1, back, Blocks.bookshelf);
            if (x + 1 <= right) furnishing(x + 1, base + 1, back, Blocks.wooden_slab);
        }
        if (right - left >= 3) {
            furnishing(right, base + 1, back - 2, Blocks.stone_slab);
            furnishing(right - 1, base + 1, back - 2, Blocks.wooden_slab);
        }
    }

    private void kitchen(int left, int right, int back) {
        for (int x = left; x <= right; x++) {
            int station = (x - left) % 4;
            furnishing(x, 1, back, station == 0 ? Blocks.furnace : station == 2 ? Blocks.cauldron
                    : station == 3 ? Blocks.crafting_table : Blocks.stone_slab);
        }
    }

    private void dining(int left, int right, int front, int back) {
        kitchen(left, right, back);
        if (right - left < 4 || back - front < 4) return;
        for (int z = front + 1; z < back - 2; z += 4) {
            for (int x = left + 1; x <= right - 2; x++) furnishing(x, 1, z, MilitaryMaterials.REVETMENT);
            for (int x = left + 1; x <= right - 2; x += 2) {
                furnishing(x, 1, z + 1, Blocks.wooden_slab);
                furnishing(x, 1, z - 1, Blocks.wooden_slab);
            }
        }
    }

    private void clinic(int left, int right, int front, int back) {
        if (back < front || right < left) return;
        for (int z = front; z <= back; z += 3) {
            if (right - left >= 2) {
                bed(left, z, 0);
                furnishing(left, 1, z + 1, Blocks.stone_slab);
            }
            furnishing(right, 1, z, Blocks.quartz_block);
            if (z < back) furnishing(right, 1, z + 1, Blocks.bookshelf);
        }
        utility(right, 0, back);
        furnishing(right, 3, back, Blocks.glowstone);
    }

    private void utility(int x, int base, int z) {
        furnishing(x, base + 1, z, Blocks.cauldron);
        furnishing(x, base + 1, z + 1, Blocks.quartz_stairs, SiteRoof.stairMetadata(3, turn));
    }

    private void washroom(int left, int base, int front, int right, int back) {
        screen(left, base, front, back, front + 1);
        fill(left, base, front, right, base, back, Blocks.quartz_block);
        utility(right, base, front + 1);
    }

    private void rack(int x, int front, int back) {
        if (back - front < 2) return;
        for (int z = front; z <= back; z++) {
            int offset = z - front;
            if (offset % 4 == 0 || z == back) {
                for (int y = 1; y <= 3; y++) furnishing(x, y, z, MilitaryMaterials.STEEL_PLATE);
            } else {
                furnishing(x, 1, z, offset % 2 == 0 ? Blocks.log : Blocks.hardened_clay);
                furnishing(x, 2, z, Blocks.wooden_slab, 1 | 8);
                if (offset % 3 == 0) furnishing(x, 3, z, MilitaryMaterials.REVETMENT);
            }
        }
    }

    void bed(int px, int pz, int base) {
        if ((px == 0 || px + 1 == 0) && pz == 0 || traderAt(px, pz) || traderAt(px + 1, pz)
                || !get(px, base, pz).getMaterial().isSolid() || !get(px + 1, base, pz).getMaterial().isSolid()
                || get(px, base + 1, pz) != Blocks.air || get(px + 1, base + 1, pz) != Blocks.air) return;
        int direction = (3 + turn) & 3;
        put(px, base + 1, pz, Blocks.bed, direction);
        put(px + 1, base + 1, pz, Blocks.bed, direction | 8);
    }

    private void serving(int x1, int x2, int pz) {
        for (int px = x1; px <= x2; px++) {
            furnishing(px, 1, pz, (px - x1) % 4 == 0 ? Blocks.crafting_table : Blocks.wooden_slab);
        }
    }

    private void commandRoom(int left, int base, int front, int right, int back) {
        for (int px = left; px <= right; px += 3) furnishing(px, base + 1, back, Blocks.bookshelf);
        int mid = (left + right) / 2;
        int table = Math.min(back - 2, front + (back - front) / 2);
        if (table <= front + 1) return;
        for (int px = mid - 1; px <= mid + 1; px++) furnishing(px, base + 1, table, MilitaryMaterials.REVETMENT);
        furnishing(mid, base + 2, table, Blocks.carpet);
        for (int px : new int[]{mid - 1, mid + 1}) furnishing(px, base + 1, table + 1, Blocks.wooden_slab);
    }

    private void workbench(int x1, int x2, int pz) {
        for (int px = x1; px <= x2; px += 3) {
            furnishing(px, 1, pz, Blocks.crafting_table);
            if (px + 1 <= x2) furnishing(px + 1, 1, pz, Blocks.furnace);
        }
    }

    private void shelves(int x1, int x2, int z1, int z2) {
        for (int px = x1; px <= x2; px += 3) shelving(px, 1, z1, z2);
    }

    private void shelving(int px, int y, int z1, int z2) {
        for (int pz = z1; pz <= z2; pz++) {
            furnishing(px, y, pz, (pz - z1) % 3 == 1 ? Blocks.planks : Blocks.bookshelf);
            if ((pz - z1) % 2 == 0) furnishing(px, y + 1, pz, Blocks.wooden_slab);
        }
    }

    private void cargo(int x1, int z1, int x2, int z2, boolean ruined) {
        fill(x1, 1, z1, x2, 2, z2, MilitaryMaterials.CORRUGATED);
        fill(x1, 3, z1, x2, 3, z2, MilitaryMaterials.STEEL_PLATE);
        for (int py = 1; py <= 2; py++) {
            put(x1, py, z1, MilitaryMaterials.REVETMENT);
            put(x2, py, z1, MilitaryMaterials.REVETMENT);
        }
        if (ruined) fill(x1 + 1, 1, z1, x1 + 1, 2, z1 + 1, Blocks.air);
    }

    private void rubble(int x1, int x2, int z1, int z2, int spacing) {
        for (int px = x1; px <= x2; px++) for (int pz = z1; pz <= z2; pz++) {
            if (Math.floorMod(px * 7 + pz * 3, spacing) == 0) {
                furnishing(px, 1, pz, MilitaryMaterials.BATTLE_RUBBLE);
            }
        }
    }

    private void cache(int px, int py, int pz) { cache = new int[]{px, py, pz}; }

    private void lamp(int px, int y, int pz) {
        if (traderAt(px, pz)) return;
        boolean steel = palette == Palette.STANDARDIZED || palette == Palette.INDUSTRIAL;
        put(px, y, pz, steel ? frame : Blocks.fence);
        fill(px, y + 1, pz, px, y + 2, pz, steel ? Blocks.iron_bars : Blocks.fence);
        put(px, y + 3, pz, Blocks.glowstone);
    }

    private void fence(Block material) {
        for (int i = -r + 1; i < r; i++) {
            if (Math.abs(i) > 1) put(i, 1, -r + 1, material);
            put(i, 1, r - 1, material);
            put(-r + 1, 1, i, material);
            put(r - 1, 1, i, material);
        }
    }

    void defensivePost(int px, int py, int pz) {
        defensivePosts.add(point(px, py, pz));
    }

    private void ladder(int px, int bottom, int top, int pz, int direction) {
        for (int dy = bottom; dy <= top; dy++) put(px, dy, pz, Blocks.ladder, facing(direction));
    }

    private int facing(int direction) { return new int[]{2, 5, 3, 4}[(direction + turn) & 3]; }

    int stairFacing(int direction) { return new int[]{3, 0, 2, 1}[(direction + turn) & 3]; }

    private void loot(Random random) {
        MilitaryLoot.SiteStock stock = new MilitaryLoot.SiteStock(site, lootFaction);
        if (!stock.enabled()) return;
        Random spoils = new Random(random.nextLong());
        java.util.Map<LootStorage.Storage, Role> containers = new java.util.LinkedHashMap<>();
        for (StockLocation location : stockLocations) {
            LootStorage.Storage tile = placeStock(location);
            if (tile != null) containers.put(tile, location.role);
        }
        if (containers.isEmpty()) {
            Role role = defaultStockRole();
            LootStorage.Storage fallback = cache == null ? null : placeStock(
                    new StockLocation(cache[0], cache[1], cache[2], cache[0], cache[2], -1, role));
            if (fallback == null && works == null) {
                for (int[] spot : new int[][]{{-2, 2}, {2, 2}, {-2, -2}, {2, -2}, {0, -2}, {-3, 0}, {3, 0}}) {
                    fallback = placeStock(new StockLocation(spot[0], 1, spot[1], spot[0], spot[1], -1, role));
                    if (fallback != null) break;
                }
            }
            if (fallback == null) return;
            containers.put(fallback, role);
        }
        LootStorage.Storage primary = null;
        int importance = -1;
        for (java.util.Map.Entry<LootStorage.Storage, Role> entry : containers.entrySet()) {
            int rank = stockRank(entry.getValue());
            if (rank > importance) {
                importance = rank;
                primary = entry.getKey();
            }
        }
        // Reserve the rare slot before the normal rolls fill the primary container.
        stock.rareReward(primary, spoils);
        for (java.util.Map.Entry<LootStorage.Storage, Role> entry : containers.entrySet()) {
            stock.fill(entry.getKey(), entry.getValue(), entry.getKey() == primary, spoils);
        }
    }

    private static int stockRank(Role role) {
        switch (role) {
            case ARMORY: return 4;
            case BARRACKS: return 3;
            case VALUABLES: return 2;
            case TRADE: return 1;
            default: return 0;
        }
    }

    private Role defaultStockRole() {
        switch (layout) {
            case BARRACKS: return Role.BARRACKS;
            case DEPOT: case HEADQUARTERS: case FORTRESS: case FORWARD_BASE: case CINDER_CITADEL: return Role.ARMORY;
            case MARKET: return Role.TRADE;
            case FARM: case LODGE: return Role.HOUSEHOLD;
            case VILLAGE_OFFICE: return Role.VALUABLES;
            case RIG: case DERELICT_RIG: case WAREHOUSE_RUIN: return Role.INDUSTRIAL;
            default: return Role.SUPPLY;
        }
    }

    void stockAlong(int px, int py, int pz, int x2, int z2, int direction, Role role) {
        stockLocations.add(new StockLocation(px, py, pz, x2, z2, direction, role));
    }

    private static final int[] FRONT_X = {0, 1, 0, -1}, FRONT_Z = {-1, 0, 1, 0};

    private LootStorage.Storage placeStock(StockLocation location) {
        int stepX = Integer.compare(location.x2, location.x), stepZ = Integer.compare(location.z2, location.z);
        int span = Math.max(Math.abs(location.x2 - location.x), Math.abs(location.z2 - location.z));
        for (int i = 0; i <= span; i++) {
            int px = location.x + stepX * i, py = location.y, pz = location.z + stepZ * i;
            if (Math.abs(px) >= r || Math.abs(pz) >= r || (px == 0 && pz == 0)
                    || !stockAccess(px, py, pz)) continue;
            boolean neighboring = false;
            for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
                if (Math.abs(dx) + Math.abs(dz) <= 2 && get(px + dx, py, pz + dz) instanceof LootStorage) neighboring = true;
            }
            if (neighboring) continue;
            for (int direction = 0; direction < 4; direction++) {
                if (location.direction >= 0 && direction != location.direction) continue;
                int dx = FRONT_X[direction], dz = FRONT_Z[direction];
                if (!stockAccess(px + dx, py, pz + dz)) continue;
                if (!stockAccess(px + 2 * dx, py, pz + 2 * dz)
                        && !stockAccess(px + dx + dz, py, pz + dz + dx)
                        && !stockAccess(px + dx - dz, py, pz + dz - dx)) continue;
                put(px, py, pz, location.role.kind.block, facing(direction));
                int[] worldPoint = point(px, py, pz);
                TileEntity tile = world.getTileEntity(worldPoint[0], worldPoint[1], worldPoint[2]);
                if (tile instanceof LootStorage.Storage) return (LootStorage.Storage)tile;
                break;
            }
        }
        return null;
    }

    private boolean stockAccess(int px, int py, int pz) {
        return (py > 2 || !traderAt(px, pz)) && get(px, py - 1, pz).isSideSolid(world,
                x + rotateX(px, pz, turn), floor + py - 1, z + rotateZ(px, pz, turn), net.minecraftforge.common.util.ForgeDirection.UP)
                && get(px, py, pz) == Blocks.air && get(px, py + 1, pz) == Blocks.air;
    }

    private boolean traderAt(int px, int pz) {
        for (MilitarySites.Trader trader : site.traders) if (trader.x == px && trader.z == pz) return true;
        return false;
    }

    void fill(int x1, int y1, int z1, int x2, int y2, int z2, Block block) {
        for (int px = x1; px <= x2; px++) for (int py = y1; py <= y2; py++) for (int pz = z1; pz <= z2; pz++) put(px, py, pz, block);
    }

    void put(int px, int py, int pz, Block block) { put(px, py, pz, block, 0); }

    void put(int px, int py, int pz, Block block, int meta) {
        int dx = rotateX(px, pz, turn), dz = rotateZ(px, pz, turn), y = floor + py;
        world.setBlock(x + dx, y, z + dz, block, meta, 2);
        if (block != Blocks.air && y >= 0 && y < 256) {
            highestBlock = Math.max(highestBlock, y);
            if (writtenLow != null) recordColumn(dx, y, dz);
        }
    }

    private void recordColumn(int dx, int y, int dz) {
        if (Math.abs(dx) > r || Math.abs(dz) > r) return;
        writtenLow[dx + r][dz + r] = Math.min(writtenLow[dx + r][dz + r], y);
        writtenHigh[dx + r][dz + r] = Math.max(writtenHigh[dx + r][dz + r], y);
    }

    Block get(int px, int py, int pz) {
        return world.getBlock(x + rotateX(px, pz, turn), floor + py, z + rotateZ(px, pz, turn));
    }

    static int rotateX(int x, int z, int turn) { return turn == 1 ? -z : turn == 2 ? -x : turn == 3 ? z : x; }
    static int rotateZ(int x, int z, int turn) { return turn == 1 ? x : turn == 2 ? -z : turn == 3 ? -x : z; }

    static boolean vegetation(World world, int x, int y, int z) {
        return vegetation(world, x, y, z, world.getBlock(x, y, z));
    }

    static boolean vegetation(World world, int x, int y, int z, Block block) {
        return vegetation(block) || block.isWood(world, x, y, z) || block.isLeaves(world, x, y, z)
                || block instanceof net.minecraftforge.common.IPlantable && block.isReplaceable(world, x, y, z);
    }

    static boolean vegetation(Block block) {
        Material material = block.getMaterial();
        return block == Blocks.air || block == Blocks.log || block == Blocks.log2 || block == Blocks.snow_layer
                || block == Blocks.cactus || material == Material.leaves || material == Material.plants || material == Material.vine;
    }

    static int surfaceTop(World world, int x, int z) {
        int y = Math.min(world.getActualHeight() - 1, world.getHeightValue(x, z));
        while (y > 0 && world.isAirBlock(x, y, z)) y--;
        return y;
    }

    static boolean natural(Block block, BiomeGenBase biome) {
        return block == Blocks.grass || block == Blocks.dirt || block == Blocks.stone || block == Blocks.sand

                || block == Blocks.gravel || block == Blocks.snow || block == Blocks.sandstone
                || block == Blocks.soul_sand || block == Blocks.netherrack || block == MilitaryMaterials.BATTLE_RUBBLE || NoMansLand.regionalStone(block)
                || biome != null && (block == biome.topBlock || block == biome.fillerBlock);
    }

    static boolean ore(Block block) {
        return block instanceof net.minecraft.block.BlockOre || block instanceof net.minecraft.block.BlockRedstoneOre;
    }
}
