package hmggvcmob.military;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.inventory.IInventory;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;

import static hmggvcmob.military.DistrictPlan.*;

/** Renders one surveyed slice. All block and tile writes are clipped to its resident chunk. */
final class DistrictBlocks {
    private final World world;
    private final Chunk chunk;
    private final DistrictPlan plan;
    private final Area area;
    private final Box clip;
    private final MilitaryLoot.SiteStock stock;

    DistrictBlocks(World world, Chunk chunk, DistrictPlan plan, Area area, MilitaryLoot.SiteStock stock) {
        this.world = world; this.chunk = chunk; this.plan = plan; this.area = area; this.stock = stock;
        int x = chunk.xPosition << 4, z = chunk.zPosition << 4;
        clip = new Box(Math.min(plan.u(x, z), plan.u(x + 15, z + 15)), Math.min(plan.v(x, z), plan.v(x + 15, z + 15)), 16, 16);
    }

    void build() {
        DistrictEarthworks.build(plan, area, clip, this);
        for (Piece p : area.pieces) if (!p.omitted && p.box.intersects(clip) && p.use != Use.BUILDING) surface(p);
        for (Piece p : area.pieces) if (!p.omitted && p.box.intersects(clip) && p.use == Use.BUILDING) building(p);
        if (area.access != null) area.access.place(world, chunk, (x, z) -> plan.terrain(plan.u(x, z), plan.v(x, z)));
        chunk.setChunkModified();
    }

    private void building(Piece p) {
        int inverse = -p.face & 3;
        int firstX = p.u(0, 0), firstZ = p.v(0, 0);
        int u = clip.x - firstX, v = clip.z - firstZ;
        int uEnd = u + 15, vEnd = v + 15;
        Box buildingClip = new Box(Math.min(MilitarySiteLayout.rotateX(u, v, inverse), MilitarySiteLayout.rotateX(uEnd, vEnd, inverse)),
                Math.min(MilitarySiteLayout.rotateZ(u, v, inverse), MilitarySiteLayout.rotateZ(uEnd, vEnd, inverse)), 16, 16);
        boolean objective = area.parent == -1 && area.core() == p;
        design(plan, area, p, new BuildingProgram.Fabric() {
            @Override public void put(int x, int y, int z, Block block, int meta) {
                set(p.u(x, z), p.elevation + y, p.v(x, z), block, meta);
            }

            @Override public void foundation(int x, int z, int clearance, Block block, int meta) {
                grade(p.u(x, z), p.v(x, z), p.elevation, clearance, block, meta, false);
            }

            @Override public void architectureFoundation(int x, int y, int z, Block block, int meta, String mode) {
                int u = p.u(x, z), v = p.v(x, z), grade = p.elevation + y;
                grade(u, v, grade, 0, block, meta, false,
                        "cut_fill".equals(mode) ? Blocks.cobblestone : Blocks.stonebrick);
            }

            @Override public void stock(int x, int y, int z, MilitaryLoot.Role role) {
                if (!stock.enabled()) return;
                int u = p.u(x, z), v = p.v(x, z), height = p.elevation + y;
                if (!clip.contains(u, v)) return;
                int wx = plan.wx(u, v), wz = plan.wz(u, v);
                if (!world.isAirBlock(wx, height, wz) || world.isAirBlock(wx, height - 1, wz)) return;
                set(u, height, v, role.kind.block, 0);
                TileEntity storage = world.getTileEntity(wx, height, wz);
                if (storage instanceof IInventory) stock.fill((IInventory) storage, role, objective,
                        MilitarySites.random(world, wx, wz, 0x35F53934ACAA132FL));
            }
        }).build(buildingClip, objective);
    }

    static ParcelDesign design(DistrictPlan plan, Area area, Piece p, BuildingProgram.Fabric sink) {
        if (plan.version >= DistrictPlan.LIBRARY_ARCHITECTURE && !p.architecture.isEmpty()) {
            ArchitectureLibrary.Asset asset = ArchitectureLibrary.get(p);
            if (asset == null) throw new IllegalStateException("Unavailable architecture " + p.architecture + "@" + p.revision);
            return asset.design(p, (plan.turn + p.face) & 3, sink);
        }
        if (plan.version >= DistrictPlan.REFINED_ARCHITECTURE)
            return new ParcelArchitecture(p.family, p.width(), p.depth(), (plan.turn + p.face) & 3, p.variant, p.joined,
                    plan.grammar, plan.exterior, plan.furnishing, plan.uabArchitecture,
                    plan.archetype == SettlementArchetype.SALVAGE_YARD,
                    plan.urbanArchitecture() ? new UrbanForm(plan, area, p) : null, sink);
        return new BuildingProgram(p.family, p.width(), p.depth(), (plan.turn + p.face) & 3, p.variant, p.joined,
                plan.grammar, area.climate.isEmpty() ? plan.climate : area.climate, plan.exterior, plan.furnishing, sink);
    }

    private void surface(Piece p) {
        Box b = p.box;
        for (int v = Math.max(b.z, clip.z); v < Math.min(b.endZ(), clip.endZ()); v++) {
            for (int u = Math.max(b.x, clip.x); u < Math.min(b.endX(), clip.endX()); u++) {
                int y = DistrictTerrain.surfaceLevel(plan, area, p, u, v);
                boolean roadAlongX = plan.version >= 4 && DistrictTerrain.road(p.use) ? p.roadAlongX() : b.w >= b.d;
                int offset = roadAlongX ? v - b.z : u - b.x;
                int width = roadAlongX ? b.d : b.w;
                switch (p.use) {
                    case STREET: case LOCAL: case SERVICE: case WALK:
                        road(p, u, y, v, offset, width);
                        break;
                    case RUNWAY: case TAXIWAY: case AIR_ACCESS: case HELIPAD: case YARD:
                        hardstand(p, u, y, v);
                        break;
                    case PARKING:
                        grade(u, v, y, 6, ArchitectureMaterials.ASPHALT,
                                offset % 3 == 0 && (roadAlongX ? u : v) % 9 < 5 ? 2 : 0, false);
                        break;
                    case BOUNDARY:
                        grade(u, v, y, 3, Blocks.grass, 0, false);
                        if ((u + v) % 5 != 0) set(u, y + 1, v, plan.grammar == SettlementDevelopment.Grammar.SHADE
                                ? Blocks.fence : Blocks.cobblestone_wall, 0);
                        break;
                    case DRAIN:
                        grade(u, v, y - 1, 2, Blocks.gravel, 0, false);
                        break;
                    case BERTH:
                        berth(p, u, v);
                        break;
                    case QUAY: case PIER:
                        waterfront(p, u, y, v);
                        break;
                    case FIELD: case GREEN:
                        landscape(p, u, y, v);
                        break;
                    case SQUARE:
                        grade(u, v, y, 5, Blocks.stonebrick, (u & 3) == 0 || (v & 3) == 0 ? 0 : 3, false);
                        if (plan.landscaping > 0 && Math.abs(u - b.midX()) == 3 && Math.abs(v - b.midZ()) == 3)
                            set(u, y + 1, v, ArchitectureMaterials.STREET, plan.turn);
                        if (Math.abs(u - b.midX()) <= 2 && Math.abs(v - b.midZ()) <= 2) {
                            set(u, y + 1, v, Blocks.stone_slab, 5);
                            if (u == b.midX() && v == b.midZ())
                                set(u, y + 1, v, plan.grammar == SettlementDevelopment.Grammar.IMPERIAL ? Blocks.quartz_block : Blocks.glowstone, 0);
                        }
                        break;
                    case WALL:
                        boolean cinder = plan.grammar == SettlementDevelopment.Grammar.BASTION;
                        Block material = cinder ? Blocks.nether_brick : Blocks.stonebrick;
                        grade(u, v, y, 8, material, 0, false);
                        int height = (cinder ? 4 : 2) + (Math.floorMod(u, 4) == 0 ? 1 : 0);
                        for (int step = 1; step <= height; step++) set(u, y + step, v,
                                cinder && step == 1 ? Blocks.obsidian : material, 0);
                        break;
                    case TERRACE:
                        int terrain = ground(plan.terrain(u, v));
                        if (terrain > y) {
                            for (int h = y; h <= terrain; h++) set(u, h, v, Blocks.stonebrick, 0);
                            if (terrain > y + 1) set(u, terrain + 1, v, Blocks.stone_slab, 5);
                        } else if (terrain < y) {
                            grade(u, v, y, 2, Blocks.stonebrick, 0, false);
                            if (y - terrain > 1) set(u, y + 1, v, Blocks.cobblestone_wall, 0);
                        }
                        break;
                    default: break;
                }
            }
        }
    }

    private void road(Piece p, int u, int y, int v, int offset, int width) {
        boolean rural = area.district == SettlementDevelopment.District.FARMS
                || area.district == SettlementDevelopment.District.GARDENS;
        boolean walk = p.use == Use.WALK;
        boolean shoulder = width >= 7 && (offset == 0 || offset == width - 1) && onEdge(p, u, v);
        if (!plan.streets && !walk && Math.abs(offset - width / 2) > 1) return;
        Block pavement = !plan.streets || rural ? Blocks.gravel : shoulder || walk ? Blocks.stonebrick : ArchitectureMaterials.ASPHALT;
        int meta = 0;
        if (plan.streets && !rural && p.use == Use.STREET && !shoulder) {
            boolean axisX = p.roadAlongX();
            int crossing = axisX ? u - area.box.midX() : v - area.box.midZ();
            if (Math.abs(crossing) >= 6 && Math.abs(crossing) <= 8 && offset % 2 == 0) meta = 2;
        }
        grade(u, v, y, 5, pavement, meta, false);
        if (!shoulder && (plan.version >= 4 || p.use != Use.WALK)) {
            boolean alongX = p.roadAlongX();
            int forwardX = u + (alongX ? 1 : 0), forwardZ = v + (alongX ? 0 : 1);
            int backX = u - (alongX ? 1 : 0), backZ = v - (alongX ? 0 : 1);
            if (nextRoadGrade(p, forwardX, forwardZ) == y + 1)
                set(u, y + 1, v, Blocks.stone_brick_stairs, new int[]{3, 0, 2, 1}[(plan.turn + (alongX ? 1 : 2)) & 3]);
            else if (nextRoadGrade(p, backX, backZ) == y + 1)
                set(u, y + 1, v, Blocks.stone_brick_stairs, new int[]{3, 0, 2, 1}[(plan.turn + (alongX ? 3 : 0)) & 3]);
        }
    }

    private int nextRoadGrade(Piece road, int x, int z) {
        if (road.box.contains(x, z)) return DistrictTerrain.level(plan, area, road, x, z);
        if (plan.version >= 4 && road.gradeAxis >= 0) for (Piece p : area.pieces) {
            if (!p.omitted && p.use == road.use && p.gradeAxis == road.gradeAxis && p.box.contains(x, z))
                return DistrictTerrain.level(plan, area, p, x, z);
        }
        return Integer.MIN_VALUE;
    }

    private static boolean onEdge(Piece p, int u, int v) {
        return p.roadAlongX() ? u != p.box.x && u != p.box.endX() - 1 : v != p.box.z && v != p.box.endZ() - 1;
    }

    private void hardstand(Piece p, int u, int y, int v) {
        Box b = p.box;
        int meta = 0;
        if (p.use == Use.RUNWAY && (v == b.z || v == b.endZ() - 1
                || (u == b.x + 5 || u == b.endX() - 6) && (v - b.z) % 3 == 1)) meta = 2;
        if (p.use == Use.HELIPAD && (Math.abs(u - b.midX()) == 2 && Math.abs(v - b.midZ()) < 4
                || v == b.midZ() && Math.abs(u - b.midX()) < 3)) meta = 2;
        if (p.use == Use.YARD && (u == b.x + 1 || u == b.endX() - 2) && Math.floorMod(v, 4) == 0) meta = 2;
        grade(u, v, y, p.use == Use.RUNWAY ? 18 : 10, ArchitectureMaterials.ASPHALT, meta, false);
        if (p.use == Use.AIR_ACCESS) {
            if (v + 1 < p.box.endZ() && DistrictTerrain.level(plan, area, p, u, v + 1) == y + 1) {
                set(u, y + 1, v, Blocks.stone_brick_stairs, new int[]{3, 0, 2, 1}[(plan.turn + 2) & 3]);
            } else if (v > p.box.z && DistrictTerrain.level(plan, area, p, u, v - 1) == y + 1) {
                set(u, y + 1, v, Blocks.stone_brick_stairs, new int[]{3, 0, 2, 1}[plan.turn]);
            }
        }
    }

    private void waterfront(Piece p, int u, int y, int v) {
        int bed = berthBed(u, v);
        if (bed != 0) {
            if (p.use == Use.QUAY && (v == p.box.z || v == p.box.endZ() - 1)) {
                for (int t = bed + 1; t < y; t++) set(u, t, v, Blocks.stonebrick, 0);
            } else if (u == p.box.x || u == p.box.endX() - 1) {
                if (Math.floorMod(v, 5) == 0) for (int t = bed + 1; t < y; t++) set(u, t, v, Blocks.log, 1);
            }
            set(u, y, v, p.use == Use.QUAY && p.face == 1 ? Blocks.stonebrick : Blocks.planks, 0);
            if (p.use == Use.PIER && (u == p.box.x || u == p.box.endX() - 1) && (v - p.box.z) % 5 == 3)
                set(u, y + 1, v, ArchitectureMaterials.STREET, 12 | plan.turn);
            return;
        }
        if (water(plan.terrain(u, v)) == 0) {
            grade(u, v, y, 5, p.face == 1 ? Blocks.stonebrick : Blocks.planks, 0, false);
        } else {
            int level = ground(plan.terrain(u, v));
            if (Math.floorMod(v, 5) == 0 && (u == p.box.x || u == p.box.endX() - 1) || p.face == 1 && (u & 3) == 0) {
                for (int depth = level + 1; depth < y; depth++) set(u, depth, v, Blocks.log, 1);
            }
            set(u, y, v, p.face == 1 ? Blocks.stonebrick : Blocks.planks, 1);
        }
        if (p.use == Use.PIER && (u == p.box.x || u == p.box.endX() - 1) && (v - p.box.z) % 5 == 3)
            set(u, y + 1, v, ArchitectureMaterials.STREET, 12 | plan.turn);
    }

    private int berthBed(int u, int v) {
        for (Piece p : area.pieces) {
            if (p.use == Use.BERTH && !p.omitted && p.box.contains(u, v)) return Math.min(ground(plan.terrain(u, v)), p.elevation - p.size);
        }
        return 0;
    }

    private void berth(Piece piece, int u, int v) {
        int cell = plan.terrain(u, v);
        int bed = piece.elevation - piece.size;
        if (cell == 0 || ground(cell) <= bed) return;
        for (int y = bed + 1; y <= piece.elevation; y++) set(u, y, v, Blocks.water, 0);
        for (int y = piece.elevation + 1; y <= ground(cell) + 2; y++) set(u, y, v, Blocks.air, 0);
        set(u, bed, v, Blocks.gravel, 0);
    }

    private void landscape(Piece p, int u, int y, int v) {
        Box b = p.box;
        if (plan.version >= 5 && p.use == Use.GREEN && water(plan.terrain(u, v)) > 0) return;
        if (p.use == Use.FIELD) {
            boolean edge = u <= b.x + 1 || v <= b.z + 1 || u >= b.endX() - 2 || v >= b.endZ() - 2;
            int x = u - b.x;
            Block tile = edge ? Blocks.gravel : x % 6 == 3 ? Blocks.water : Blocks.farmland;
            grade(u, v, y, 3, tile, tile == Blocks.farmland ? 7 : 0, false);
            if (tile == Blocks.farmland) set(u, y + 1, v, x % 3 == 0 ? Blocks.carrots : Blocks.wheat, 4 + Math.floorMod(u + v, 4));
            return;
        }
        boolean path = Math.abs(u - b.midX()) <= 1 || Math.abs(v - b.midZ()) <= 1;
        String climate = area.climate.isEmpty() ? plan.climate : area.climate;
        boolean dry = "desert".equals(climate) || "mesa".equals(climate) || plan.grammar == SettlementDevelopment.Grammar.SHADE;
        Block ground = path ? Blocks.gravel : dry ? Blocks.sandstone : plan.grammar == SettlementDevelopment.Grammar.BASTION ? Blocks.netherrack : Blocks.grass;
        boolean tree = !path && plan.landscaping > 0 && Math.floorMod(u - b.x + 1, 7) == 3 && Math.floorMod(v - b.z + 1, 9) == 4
                && u >= b.x + 2 && v >= b.z + 2 && u < b.endX() - 2 && v < b.endZ() - 2;
        // A crown is evaluated as a set of destination columns so a chunk seam cannot lose leaves.
        grade(u, v, y, 3, ground, 0, !path && !dry);
        if (dry || plan.grammar == SettlementDevelopment.Grammar.BASTION) {
            if (tree) set(u, y + 1, v, dry ? Blocks.cobblestone_wall : Blocks.glowstone, 0);
            return;
        }
        if (plan.landscaping == 0) return;
        int treeX = u - Math.floorMod(u - b.x - 2 + 3, 7) + 3;
        int treeZ = v - Math.floorMod(v - b.z - 3 + 4, 9) + 4;
        if (treeX - b.x < 2 || b.endX() - treeX < 3 || treeZ - b.z < 2 || b.endZ() - treeZ < 3
                || Math.abs(treeX - b.midX()) <= 2 || Math.abs(treeZ - b.midZ()) <= 2) return;
        int range = Math.abs(u - treeX) + Math.abs(v - treeZ);
        boolean spruce = plan.grammar == SettlementDevelopment.Grammar.TIMBER || "taiga".equals(climate) || "snow".equals(climate);
        int h = 4 + Math.floorMod(treeX + treeZ, 3);
        if (range == 0) for (int dy = 1; dy <= h; dy++) set(u, y + dy, v, Blocks.log, spruce ? 1 : 0);
        if (range > 0 && range <= 3 && plan.landscaping == 2) {
            for (int dy = h - 2; dy <= h; dy++) {
                if (range <= (spruce ? h - dy + 1 : 3) && empty(u, y + dy, v)) set(u, y + dy, v, Blocks.leaves, spruce ? 5 : 4);
            }
        }
        if (range == 0) set(u, y + h + 1, v, Blocks.leaves, spruce ? 5 : 4);
    }

    private boolean empty(int u, int y, int v) {
        return chunk.getBlock(plan.wx(u, v) & 15, y, plan.wz(u, v) & 15) == Blocks.air;
    }

    void earthworkColumn(int u, int v, int y, boolean retaining, boolean clear) {
        int natural = ground(plan.terrain(u, v));
        int x = plan.wx(u, v), z = plan.wz(u, v);
        Block top = chunk.getBlock(x & 15, natural, z & 15);
        boolean sand = top == Blocks.sand || "desert".equals(plan.climate) || "mesa".equals(plan.climate);
        Block cover = retaining ? Blocks.stonebrick : sand ? Blocks.sand : top == Blocks.stone ? Blocks.stone : Blocks.grass;
        int meta = retaining ? 0 : sand && "mesa".equals(plan.climate) ? 1 : 0;
        Block fill = retaining || cover == Blocks.stone ? Blocks.stone
                : sand ? Blocks.sandstone : Blocks.dirt;
        for (int h = natural + 1; h < y; h++) set(u, h, v, fill, 0);
        for (int h = y + 1; h <= natural; h++) set(u, h, v, Blocks.air, 0);
        if (natural != y || clear) {
            int topY = Math.min(world.getActualHeight() - 1, chunk.getHeightValue(x & 15, z & 15));
            for (int h = Math.max(y, natural) + 1; h <= topY; h++) {
                Block existing = chunk.getBlock(x & 15, h, z & 15);
                if (existing != Blocks.air && MilitarySiteLayout.vegetation(world, x, h, z, existing)) set(u, h, v, Blocks.air, 0);
            }
        }
        set(u, y, v, cover, meta);
    }

    private void grade(int u, int v, int y, int clearance, Block block, int meta, boolean preserveTree) {
        Block footing = block == Blocks.grass || block == Blocks.farmland || block == Blocks.water ? Blocks.dirt : Blocks.stonebrick;
        grade(u, v, y, clearance, block, meta, preserveTree, footing);
    }

    private void grade(int u, int v, int y, int clearance, Block block, int meta, boolean preserveTree, Block footing) {
        if (!clip.contains(u, v)) return;
        int cell = plan.terrain(u, v);
        if (cell == 0) return;
        int old = ground(cell);
        int tx = plan.wx(u, v) & 15, tz = plan.wz(u, v) & 15;
        int top = Math.max(y + clearance, chunk.getHeightValue(tx, tz));
        if (plan.version >= DistrictPlan.REFINED_ARCHITECTURE && !preserveTree)
            top = Math.max(top, DistrictPlan.surface(cell) + clearance);
        top = Math.min(world.getActualHeight() - 1, top);
        for (int i = Math.max(1, old + 1); i < y; i++) set(u, i, v, footing, 0);
        for (int i = y + 1; i <= old; i++) set(u, i, v, Blocks.air, 0);
        for (int i = y + 1; i <= top; i++) {
            Block existing = chunk.getBlock(tx, i, tz);
            if (existing == Blocks.air) continue;
            if (!preserveTree && MilitarySiteLayout.vegetation(world, plan.wx(u, v), i, plan.wz(u, v), existing)) {
                set(u, i, v, Blocks.air, 0);
                continue;
            }
            if (i <= y + clearance && (i <= DistrictPlan.surface(cell) || existing.isReplaceable(world, plan.wx(u, v), i, plan.wz(u, v))))
                set(u, i, v, Blocks.air, 0);
        }
        set(u, y, v, block, meta);
    }

    private void set(int u, int y, int v, Block block, int meta) {
        if (!clip.contains(u, v) || y < 1 || y >= world.getActualHeight()) return;
        int x = plan.wx(u, v), z = plan.wz(u, v);
        Block old = chunk.getBlock(x & 15, y, z & 15);
        if (old == Blocks.bedrock || old.getMaterial() == net.minecraft.block.material.Material.lava
                || old == block && chunk.getBlockMetadata(x & 15, y, z & 15) == meta
                || old.hasTileEntity(chunk.getBlockMetadata(x & 15, y, z & 15))) return;
        world.setBlock(x, y, z, block, meta, 2);
    }
}
