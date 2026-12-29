package hmggvcmob.military;

import net.minecraft.block.Block;
import java.util.*;
import static hmggvcmob.military.DistrictPlan.*;

/** One palette resolver and column writer for all compiled assets. */
final class SiteBlocks {
    private static final Set<String> INERT = new HashSet<>(Arrays.asList(
            "air","stone","dirt","grass","cobblestone","planks","brick_block","bookshelf","glass","glass_pane",
            "stonebrick","sandstone","obsidian","quartz_block","wool","leaves","leaves2","iron_bars","iron_block","gold_block",
            "fence","clay","stained_hardened_clay","stone_slab","double_stone_slab","wooden_slab","glowstone",
            "crafting_table","nether_brick","cobblestone_wall","stained_glass","stained_glass_pane","packed_ice","hay_block"));

    static ArchitectureCatalog.Family nativePart(String id) {
        for (ArchitectureCatalog.Family group:ArchitectureCatalog.INSTANCE.families)
            if (id.equalsIgnoreCase("gvcmob:"+group.id)) return group;
        return null;
    }

    static boolean available(String id,long excluded) {
        if (!id.contains(":")) return ArchitectureCatalog.INSTANCE.material.containsKey(id)
                && excluded!=-1L && ArchitectureCatalog.INSTANCE.available(id,excluded);
        return nativePart(id)!=null ? excluded!=-1L : id.startsWith("minecraft:") && Block.getBlockFromName(id)!=null;
    }

    static boolean permitted(SiteDesign.State state,long mask) {
        ArchitectureCatalog.Family family=nativePart(state.block);
        if (family==null) return true;
        int slot=family.stock()?state.meta[0]:state.meta[0]>>2;
        return mask!=-1L && ArchitectureCatalog.INSTANCE.available(family.materials[slot],mask);
    }

    static void check(SiteDesign asset) {
        for (SiteDesign.State state:asset.palette) {
            String id=state.block;
            ArchitectureCatalog.Family family=nativePart(id);
            int initial=state.meta[0];
            if (family!=null) {
                if ((family.stock()?initial:initial>>2)>=family.materials.length)
                    throw new IllegalArgumentException("invalid finish "+id);
                ArchitecturePart.lookup(family.id);
            } else if (!id.startsWith("minecraft:") || Block.getBlockFromName(id)==null) {
                throw new IllegalArgumentException("unbound registry name "+id);
            }
            String name=id.substring(id.indexOf(':')+1);
            int expected=initial;
            for (int turn=0;turn<4;turn++) {
                if (family!=null) expected=family.rotate(initial,turn);
                if (state.meta[turn]!=expected) throw new IllegalArgumentException("bad rotation "+id);
                if (family!=null) continue;
                if ((name.equals("leaves") || name.equals("leaves2"))
                        && ((initial & 12)!=4 || name.equals("leaves2") && (initial & 3)>1))
                    throw new IllegalArgumentException("persistent foliage required");
                if (name.endsWith("_stairs")) {
                    if (initial>7) throw new IllegalArgumentException("stair pose");
                    expected=(expected&4)|new int[]{2,3,1,0}[expected&3];
                } else if (name.equals("bed")) {
                    expected=(expected&12)|((expected+1)&3);
                } else if (name.equals("log") || name.equals("log2")) {
                    if ((expected&12)==4 || (expected&12)==8) expected^=12;
                } else if (name.equals("quartz_block") && expected>=3 && expected<=4) {
                    expected=7-expected;
                } else if (!INERT.contains(name)) {
                    throw new IllegalArgumentException("unaudited block "+id);
                }
            }
        }
    }

    private static Block find(SiteDesign.State state) {
        ArchitectureCatalog.Family f=nativePart(state.block);
        return f==null ? Block.getBlockFromName(state.block) : ArchitecturePart.lookup(f.id);
    }

    static void emit(SiteDesign a,Box clip,int turn,BuildingProgram.Fabric sink) {
        Block[] blocks=new Block[a.palette.length];
        for (SiteDesign.Column c:a.writes) {
            if (!clip.contains(c.x,c.z)) continue;
            for (SiteDesign.Cell cell:c.cells) {
                SiteDesign.State s=a.palette[cell.state];
                if (blocks[cell.state]==null) blocks[cell.state]=find(s);
                sink.put(cell.x,cell.y,cell.z,blocks[cell.state],s.meta[turn&3]);
            }
        }
        for (SiteDesign.Socket sock:a.stock) if (clip.contains(sock.at[0],sock.at[2]))
            sink.stock(sock.at[0],sock.at[1],sock.at[2],MilitaryLoot.Role.valueOf(sock.role));
    }

    static void place(DistrictPlan plan,Piece p,Box clip,BuildingProgram.Fabric sink) {
        SiteDesign design=p.asset();
        if (design==null) throw new IllegalStateException("unavailable architecture "+p.assetId);
        // Cap-specific fill. Do not use the rectangular grade() cleaner on the authored void mask.
        for (SiteDesign.Column c:design.writes) if (c.base!=Integer.MIN_VALUE && clip.contains(c.x,c.z)) {
            int natural=ground(plan.terrain(p.u(c.x,c.z),p.v(c.x,c.z)))-p.elevation;
            for (int y=natural+1;y<c.base;y++) sink.put(c.x,y,c.z,net.minecraft.init.Blocks.stone,0);
            for (int y=c.base+1;y<=natural;y++) {
                int address=((y-design.min_y)*design.depth+c.z)*design.width+c.x;
                if (!design.surveyed.get(address) && !design.grid.containsKey(address))
                    sink.put(c.x,y,c.z,net.minecraft.init.Blocks.air,0);
            }
        }
        emit(design,clip,(p.face+plan.turn)&3,sink);
    }
}
