package TEST_PACKAGE;

import java.io.*;
import java.util.*;
import java.nio.file.*;
import java.lang.reflect.*;
import java.nio.charset.StandardCharsets;
import net.minecraft.block.Block;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.nbt.NBTTagCompound;

import static TEST_PACKAGE.DistrictPlan.*;
import static TEST_PACKAGE.SettlementDevelopment.*;
import static TEST_PACKAGE.ModularBuildings.Family;

/** Calls compiled production district, placement and persistence classes. See offline_sites.py for bindings. */
public final class SiteAcceptance {
    static void require(boolean b, String what) { if (!b) throw new AssertionError(what); }

    static DistrictPlan plan(int turn, String homeland) {
        DistrictPlan p=new DistrictPlan(14, -17, turn, new MilitarySites.Definition(),homeland,"plains",
                Zone.INTERIOR,true,SettlementArchetype.COMMERCIAL_CITY,Grammar.BRICK);
        p.datum=70;
        Area area=new Area(new Box(-25,-25,50,50),District.CIVIC,-1,15);
        p.districts.add(area);
        area.level=70;
        p.index();
        for (long k:area.chunks) {
            int[] sample=new int[256];
            Arrays.fill(sample,70);
            p.survey.put(k,sample);
        }
        return p;
    }

    private static SiteCatalog catalogue(){return SiteCatalog.instance();}

    static String pos(int[] p) { return p[0]+","+p[1]+","+p[2]; }
    static String canonical(World world) throws Exception {
        StringBuilder data=new StringBuilder();
        for (Map.Entry<String,String> v:world.cells.entrySet()) data.append(v.getKey()).append('=').append(v.getValue()).append('\n');
        return SiteDesign.sha(data.toString().getBytes(StandardCharsets.UTF_8));
    }

    static void checkWrites(DistrictPlan plan,Piece p,World full) {
        // Independent check against every final voxel, including required air and metadata.
        SiteDesign asset=p.asset();
        if (asset.has("drive-through")) {
            for (int lane:new int[]{4,16}) for (int x=lane;x<lane+4;x++) for (int z=0;z<asset.depth;z++) {
                for (int y=0;y<=4;y++) {
                    String value=full.cells.get(pos(p.point(plan,x,p.elevation+y,z)));
                    require(value!=null && (y==0 ? !value.startsWith("minecraft:air:") : value.equals("minecraft:air:0")),
                            "vehicle clearance "+asset.id+" "+x+","+y+","+z);
                }
            }
        }
        for (SiteDesign.Cell c:asset.grid.values()) {
            String value=full.cells.get(pos(p.point(plan,c.x,p.elevation+c.y,c.z)));
            SiteDesign.State state=asset.palette[c.state];
            require((state.block+":"+state.meta[(p.face+plan.turn)&3]).equalsIgnoreCase(value),asset.id+" "+c.x+","+c.y+","+c.z+" "+value);
        }
        for (int k=asset.surveyed.nextSetBit(0);k>=0;k=asset.surveyed.nextSetBit(k+1)) {
            String point=pos(p.point(plan,k%asset.width,p.elevation+k/(asset.width*asset.depth)+asset.min_y,k/asset.width%asset.depth));
            require(!full.cells.containsKey(point),"unobserved write "+point);
        }
    }

    static World sliced(DistrictPlan plan, Piece target, boolean reverse) {
        World result=new World();
        Area area=plan.districts.get(0);
        List<Long> chunks=new ArrayList<>(area.chunks);
        if (reverse) Collections.reverse(chunks);
        for (long k:chunks) {
            Box world=plan.world(target.box);
            int x=cx(k)<<4,z=cz(k)<<4;
            if (!new Box(x,z,16,16).intersects(world)) continue;
            Chunk chunk=new Chunk();
            chunk.xPosition=cx(k); chunk.zPosition=cz(k);
            World local=new World();
            new DistrictBlocks(local,chunk,plan,area,new MilitaryLoot.SiteStock()).build();
            for (Map.Entry<String,String> op:local.cells.entrySet()) {
                String[] point=op.getKey().split(",");
                int wx=Integer.parseInt(point[0]),wz=Integer.parseInt(point[2]);
                require((wx>>4)==cx(k) && (wz>>4)==cz(k),"cross-slice write");
                if (!world.contains(wx,wz)) continue;
                require(result.cells.put(op.getKey(),op.getValue())==null,"duplicate slice");
            }
        }
        return result;
    }

    /** Exercise the real placement cost independently of the pinned writer fixture. */
    static void reviewGrade(SiteDesign design, int rotation) {
        DistrictPlan survey=plan(rotation,design.site.homelands[0]);
        Area area=survey.districts.get(0);
        Box plot=new Box(-design.width/2,-design.depth/2,design.width,design.depth);
        Piece building=new Piece(Use.BUILDING,plot,Family.HOUSE,0,0,0,true,false);
        building.site=plot;
        building.bind(design,plot);
        area.pieces.add(building);
        area.pieces.add(new Piece(Use.SQUARE,new Box(plot.x,plot.z-2,plot.w,2),null,0,0,0,false,false));
        int datum=survey.datum;
        for (int u=0;u<design.width;u++) for (int v=0;v<design.depth;v++) {
            int x=survey.wx(building.u(u,v),building.v(u,v));
            int z=survey.wz(building.u(u,v),building.v(u,v));
            int rise=v*3/design.depth;
            survey.survey.get(key(x>>4,z>>4))[(z&15)*16+(x&15)]=datum+rise;
        }
        require(SiteCatalog.cost(survey,area,building,design,datum,256)>=0,design.id+" surveyed rise "+rotation);
        int x=survey.wx(building.u(design.entry[0],-1),building.v(design.entry[0],-1));
        int z=survey.wz(building.u(design.entry[0],-1),building.v(design.entry[0],-1));
        survey.survey.get(key(x>>4,z>>4))[(z&15)*16+(x&15)]=datum|256;
        require(SiteCatalog.cost(survey,area,building,design,datum,256)<0,design.id+" flooded approach accepted");
    }

    static void sample(SiteDesign a,int rotation,PrintWriter report) throws Exception {
        DistrictPlan plan=plan(rotation, "maritime");
        Area area=plan.districts.get(0);
        Box plot=new Box(-a.width/2,-a.depth/2,a.width,a.depth);
        Piece p=new Piece(Use.BUILDING,plot,Family.HOUSE,0,0,0,true,false);
        p.site=p.box;
        p.bind(a,p.box);
        if (a.schema==2) p.request=a.capabilities.clone();
        p.elevation=70;
        area.pieces.add(p);
        area.status=READY;
        area.done.add(area.chunks.iterator().next());
        NBTTagCompound stored=plan.save();
        DistrictPlan restored=new DistrictPlan(stored);
        Piece replay=restored.districts.get(0).pieces.get(0);
        require(replay.asset()==a && replay.pinned.equals(a.digest) && restored.districts.get(0).done.equals(area.done),"pin/restart");
        if (a.schema == 1 && rotation == 0) {
            stored.setInteger("Version",8);
            DistrictPlan pilot=new DistrictPlan(stored);
            require(pilot.districts.get(0).pieces.get(0).asset()==a,"pilot pin lost");
        }
        World whole=new World();
        SiteBlocks.place(plan,p,new Box(0,0,a.width,a.depth),new BuildingProgram.Fabric(){
            public void put(int x,int y,int z,Block b,int m) {
                int[] at=p.point(plan,x,p.elevation+y,z);
                whole.setBlock(at[0],at[1],at[2],b,m,2);
            }
            public void foundation(int x,int z,int h,Block b,int m){throw new AssertionError("broad grading");}
            public void stock(int x,int y,int z,MilitaryLoot.Role role){}
        });
        checkWrites(plan,p,whole);
        World slices=sliced(restored,replay,true);
        require(whole.cells.equals(slices.cells),a.id+" slice mismatch "+rotation+" "+whole.cells.size()+"/"+slices.cells.size());
        if (a.schema==2) {
            apply(restored, replay);
        }
        if (rotation == 0 && a.schema == 2 && a.rooms.length != 0) {
            // Reject corrupt runtime inputs even if the authoring gate is bypassed.
            SiteDesign.Room room=a.rooms[0];
            int[][] saved=room.bounds;
            try {
                room.bounds=new int[0][];
                Method verify=SiteDesign.class.getDeclaredMethod("validateProgram");
                verify.setAccessible(true);
                try {
                    verify.invoke(a);
                    throw new AssertionError("empty room accepted");
                } catch (InvocationTargetException refused) {
                    require(refused.getCause() instanceof IllegalArgumentException,"wrong rejection");
                }
            } finally {
                room.bounds=saved;
            }
        }
        if (rotation == 0) {
            require(catalogue().revisions.containsKey(a.id+"@"+a.revision),"absent catalog record");
        }
        replay.selected=null;
        replay.pinned=Collections.nCopies(64,"0").toString().replaceAll("[^0]","");
        require(!SiteCatalog.available(restored),"unexpected repin");
        report.println(a.id+"\t"+a.revision+"\t"+a.schema+"\t"+rotation+"\t"+a.grid.size()+"\t"+a.rooms.length+"\t"+a.sockets.length+"\t"+canonical(whole));
    }

    static void apply(DistrictPlan plan, Piece p) throws Exception {
        Area a=plan.districts.get(0);
        a.done.addAll(a.chunks);
        Occupation post=new Occupation();
        Method entry=DistrictConstruction.class.getDeclaredMethod("applyFacilities",DistrictPlan.class,Occupation.class);
        entry.setAccessible(true);
        entry.invoke(null,plan,post);
        entry.invoke(null,plan,post);
        int services=0;
        for (SiteDesign.Socket sock:p.asset().sockets) {
            int[] point=p.location(plan,sock);
            if (sock.kind.equals("service")) {
                services++;
                String role=SiteCatalog.instance().program.services.get(sock.role);
                require(post.traders().stream().anyMatch(v->v.role.equals(role)&&Arrays.equals(point,v.at)),"missing "+sock.role);
            }
            if (sock.kind.equals("guard")) require(post.initialDefensivePosts.stream()
                    .anyMatch(location->Arrays.equals(location,point)),"defense");
            if (sock.kind.equals("shelter")) require(Arrays.equals(post.civilianShelters,point),"shelter");
            if (sock.kind.equals("activity")) require(Arrays.equals(post.civilianActivities,point),"activity");
        }
        require(post.traders().size()==services && post.modularHousing==p.asset().housing,"occupation integration");
    }

    static void neighborhood(int turn, SiteCatalog.Layout schedule, PrintWriter survey) throws Exception {
        DistrictPlan p=plan(turn,schedule.homeland);
        require(SiteCatalog.expansion(p,true,false)!=null,"missing street sequence");
        p.districts.clear();
        District district=District.valueOf(schedule.district);
        int half=schedule.radius>0 ? schedule.radius : schedule.minSpan>0 ? SiteCatalog.hubRadius(p) : 25;
        p.districts.add(new Area(new Box(-half,-half,half*2,half*2),district,-1,15));
        p.index();
        Area a=p.districts.get(0);
        for (long k:a.chunks) if (!p.survey.containsKey(k)) {
            int[] samples=new int[256];
            Arrays.fill(samples,p.datum);
            p.survey.put(k,samples);
        }
        String scene=System.getProperty("gvco.review.scenes");
        if (scene!=null) {
            try (Scanner levels=new Scanner(new File(scene,"relief.tsv"),"UTF-8")) {
                for (int v=a.box.z;v<a.box.endZ();v++) for (int u=a.box.x;u<a.box.endX();u++) {
                    int x=p.wx(u,v),z=p.wz(u,v);
                    int height=levels.nextInt();
                    require(height>=10 && height<=200,"unsafe terrain fixture");
                    p.survey.get(key(x>>4,z>>4))[(z&15)*16+(x&15)]=height;
                }
                require(!levels.hasNext(),"terrain fixture oversize");
            }
        }
        Constructor<?> maker=DistrictPlanner.class.getDeclaredConstructors()[0];
        for (Constructor<?> c:DistrictPlanner.class.getDeclaredConstructors()) if (c.getParameterCount()==3) maker=c;
        maker.setAccessible(true);
        Object planner=maker.newInstance(p,new Profile(),new Random(499));
        Method layout=DistrictPlanner.class.getDeclaredMethod("neighborhood",Area.class,boolean.class,boolean.class);
        layout.setAccessible(true);
        if (schedule.radius>0) {
            a.accessSide=turn;
            SiteCatalog.independent(a,schedule);
        } else layout.invoke(planner,a,true,false);
        require(a.pieces.stream().anyMatch(c->c.required && c.request.length>0),"no production order");
        // Wait-state request is part of the plan too.
        p=new DistrictPlan(p.save()); a=p.districts.get(0);
        DistrictTerrain.resolve(new World(),p,a,0);
        if (a.status!=READY || a.core()==null || a.core().asset()==null) {
            for (Piece q:a.pieces) if (q.required)
                System.err.println("Parcel "+q.use+" "+q.family+" "+q.box.x+","+q.box.z+" "+q.width()+"x"+q.depth()
                    +" ground="+p.terrain(q.box.x,q.box.z)+" needs="+Arrays.toString(q.request)+" status="+q.selected);
        }
        require(a.status==READY && a.core().asset()!=null, "district "+a.reason);
        require(a.core().family==null,"independent allocation");
        if (a.district==District.CIVIC) {
            if (Arrays.asList(schedule.lots[0].needs).contains("administration")) {
                require(a.core().supplies("administration") && a.core().supplies("commerce"), "service selection");
            } else {
                require(a.core().supplies("defense"),"fortified centre");
            }
        }
        if (a.district==District.GARDENS) require(a.core().supplies("housing"),"residential allocation");
        if (System.getProperty("gvco.review.scenes")!=null) capture(p,a,survey);
        int resolved=0;
        for (Piece q:a.pieces) if (q.request.length>0) {
            require(q.asset()==catalogue().active.get(q.assetId),"inactive address "+q.assetId);
            require(q.asset()!=null && q.family==null && q.assetId.startsWith(p.homeland+"."),
                    "unresolved cultural parcel "+Arrays.toString(q.request));
            for (String need:q.request) require(q.supplies(need),"missing "+need);
            survey.println(p.homeland+"\t"+a.district+"\t"+turn+"\t"+q.assetId+"\t"
                    +q.box.x+"\t"+q.box.z+"\t"+q.face+"\t"+q.elevation);
            resolved++;
        }
        if (System.getProperty("gvco.review.scenes")==null)
            require(resolved==schedule.lots.length,schedule.homeland+" "+schedule.district+" incomplete allocation");
        Piece core=a.core();
        Piece unknown=new Piece(Use.BUILDING,core.site,null,core.face,0,0,true,false);
        unknown.site=core.site;
        unknown.request=new String[]{"unavailable_requirement"};
        require(!SiteCatalog.fit(p,a,unknown,256),"silent default on unavailable capability");
        World blocks=sliced(p,a.core(),false);
        require(!blocks.cells.isEmpty(),"no district writes");
        checkWrites(p,a.core(),blocks);
        for (Piece lot:a.pieces) if (lot.request.length!=0) {
            require(lot.family==null && lot.asset()!=null,"lot without resolution "+Arrays.toString(lot.request));
            System.out.println("District "+a.district+" "+turn+" "+Arrays.toString(lot.request)+" -> "+lot.assetId);
        }
    }

    static void environment(SiteCatalog catalog) {
        for (SiteDesign design:catalog.active.values()) {
            if (design.site.climates.length==0) continue;
            String owner=design.site.homelands[0];
            DistrictPlan p=plan(0,owner);
            Area a=p.districts.get(0);
            a.climate=design.site.climates[0];
            Piece q=new Piece(Use.BUILDING,new Box(-12,1,24,24),null,0,0,0,true,false);
            q.site=q.box;
            q.request=new String[]{"housing"};
            a.pieces.add(new Piece(Use.STREET,new Box(-20,-4,40,5),null,0,0,0,true,false));
            require(SiteCatalog.fit(p,a,q,256) && q.selected==design,"regional fit "+design.id
                    +" selected="+(q.selected==null ? "none" : q.selected.id));
            // A one-block crossfall in the surveyed lot tests real earthwork costs.
            for (int[] cells:p.survey.values()) for(int i=0;i<256;i++) cells[i]=70+((i&15)>=8?1:0);
            require(SiteCatalog.fit(p,a,q,256),"graded site "+design.id);
            require(!SiteCatalog.fit(p,a,q,72),"sky clearance");
            for (int[] cells:p.survey.values()) Arrays.fill(cells,70);
            a.climate="other_dimension";
            require(SiteCatalog.fit(p,a,q,256) && q.selected!=design,"regional rejection");
            q.site=new Box(-4,1,8,8);
            require(SiteCatalog.fit(p,a,q,256) && q.selected.width==8,"narrow lot "+design.id);
            q.site=new Box(-4,1,7,7);
            require(!SiteCatalog.fit(p,a,q,256),"undersized reservation");
            q.site=q.box;
            for (int[] cells:p.survey.values()) Arrays.fill(cells,70|(2<<8));
            require(!SiteCatalog.fit(p,a,q,256),"flood rejection");
        }
    }

    static void regression() throws Exception {
        DistrictPlan old=plan(0,"test");
        old.districts.get(0).pieces.add(new Piece(Use.BUILDING,new Box(0,0,17,19),Family.BARRACKS,0,1,0,true,false));
        NBTTagCompound record=old.save();
        record.setInteger("Version",6);
        DistrictPlan legacy=new DistrictPlan(record);
        require(legacy.version==6 && legacy.districts.get(0).core().request.length==0
                && legacy.districts.get(0).core().assetId.isEmpty(),"legacy procedural lot converted");
        BuildingProgram.Fabric sink=new BuildingProgram.Fabric(){
            public void put(int x,int y,int z,Block b,int m){}
            public void foundation(int x,int z,int c,Block b,int m){}
            public void stock(int x,int y,int z,MilitaryLoot.Role r){}
        };
        BuildingProgram b=new BuildingProgram(Family.BARRACKS,17,19,0,1,false,Grammar.BRICK,"plains",2,2,sink,"meridian",0,0);
        Field shape=BuildingProgram.class.getDeclaredField("form");
        shape.setAccessible(true);
        require(shape.get(b).toString().equals("H"),"incorrect regression form");
        b.reserveProgram();
        Method level=BuildingProgram.class.getDeclaredMethod("planLevel",int.class);
        level.setAccessible(true);
        Field floors=BuildingProgram.class.getDeclaredField("floors");
        floors.setAccessible(true);
        for(int floor=0;floor<floors.getInt(b);floor++) {
            Object result=level.invoke(b,floor);
            Field rooms=result.getClass().getDeclaredField("rooms");
            rooms.setAccessible(true);
            int count=((List<?>)rooms.get(result)).size();
            require(count>0,"no occupied room on level "+floor);
            System.out.println("17x19 barracks "+shape.get(b)+" level "+floor+" rooms "+count);
        }
        b.build(new Box(0,0,17,19),false);
    }

    private static void terrace() {
        DistrictPlan p=plan(1,"maritime");
        Area area=p.districts.get(0);
        DistrictTerrain.beds(area,new Box(-9,-8,18,16),6,8,0);
        require(area.pieces.size()==6,"surveyed bed count");
        int base=p.datum;
        for (int u=-9;u<9;u++) for (int v=-8;v<8;v++) {
            int x=p.wx(u,v), z=p.wz(u,v);
            int y=base + Math.floorDiv(u+9,6);
            p.survey.get(key(x>>4,z>>4))[(z&15)*16+(x&15)]=y | (u==-9 && v==-8 ? 256 : 0);
        }
        Piece wet=area.pieces.get(0);
        require(DistrictTerrain.bedGrade(p,wet,256)==0,"wet corner reclaimed");
        for (int j=1;j<6;j++) {
            Piece bed=area.pieces.get(j);
            bed.elevation=DistrictTerrain.bedGrade(p,bed,256);
            require(bed.elevation==base+j%3,"terrace failed "+j);
        }
        wet.omitted=true;
        DistrictPlan restored=new DistrictPlan(p.save());
        List<Piece> beds=restored.districts.get(0).pieces;
        require(beds.get(0).omitted && beds.get(5).elevation==base+2,"saved crop boundary");
        System.out.println("Rotated fields: 5 surveyed terraces, 1 flooded corner left intact");
    }

    /** Context is a complete resolved district. Capture the final writes in plan-local axes.
     * Turn zero avoids applying registry metadata twice in a local camera. */
    static void capture(DistrictPlan p,Area a,PrintWriter survey) throws Exception {
        File out=new File(System.getProperty("gvco.review.scenes"));
        World full=sliced(p,new Piece(Use.YARD,a.box,null,0,0,0,true,false),true);
        try (PrintWriter stream=new PrintWriter(new File(out,"context.tsv"),"UTF-8")) {
            stream.println(a.box.x+" "+a.box.z+" "+a.box.w+" "+a.box.d+" "+a.level);
            for (int v=a.box.z;v<a.box.endZ();v++) for (int u=a.box.x;u<a.box.endX();u++)
                stream.println(u+" "+v+" "+ground(p.terrain(u,v)));
            for (Map.Entry<String,String> row:full.cells.entrySet()) {
                String[] xyz=row.getKey().split(",");
                int wx=Integer.parseInt(xyz[0]), wz=Integer.parseInt(xyz[2]);
                stream.println(p.u(wx,wz)+" "+xyz[1]+" "+p.v(wx,wz)+" "+row.getValue());
            }
        }
        try (PrintWriter lots=new PrintWriter(new File(out,"neighbors.tsv"),"UTF-8")) {
            for (Piece lot:a.pieces) if (!lot.omitted && !lot.assetId.isEmpty())
                lots.println(lot.assetId+"@"+lot.revision+" "+lot.pinned+" "+lot.box.x+" "+lot.box.z+" "
                        +lot.face+" "+lot.elevation);
        }
    }

    /** Test-process-only address, isolated from normal release selection and personal saves. */
    static void context(SiteCatalog catalog,File out,String address) throws Exception {
        SiteDesign candidate=catalog.revisions.get(address);
        require(candidate!=null,"unregistered review address "+address);
        String home=candidate.site.homelands[0];
        for (SiteDesign a:catalog.revisions.values()) if (a.schema==2 && a.id.startsWith(home+".")) {
            SiteDesign older=catalog.active.get(a.id);
            if (older==null || older.revision<a.revision) catalog.active.put(a.id,a);
        }
        catalog.active.put(candidate.id,candidate);
        SiteCatalog.Layout order=Arrays.stream(catalog.program.layouts)
                .filter(x->x.homeland.equals(home) && x.district.equals("ADMIN"))
                .findFirst().get();
        System.setProperty("gvco.review.scenes",out.getAbsolutePath());
        try (PrintWriter survey=new PrintWriter(new File(out,"allocation.tsv"),"UTF-8")) {
            neighborhood(0,order,survey);
        }
        require(new String(java.nio.file.Files.readAllBytes(new File(out,"neighbors.tsv").toPath()),
                StandardCharsets.UTF_8).contains(address+" "+candidate.digest+" "),"review identity did not place");
    }

    private static void production(SiteCatalog catalog,File output) throws Exception {
        require(!catalog.program.streets.isEmpty(),"empty production");
        require(!catalog.active.isEmpty(),"production is suspended: no approved releases");
        Set<String> selected=new HashSet<>();
        try (PrintWriter survey=new PrintWriter(new File(output,"districts.tsv"),"UTF-8")) {
            survey.println("homeland\tdistrict\tturn\tid\tx\tz\tface\televation");
            int seq=0;
            for (SiteCatalog.Layout layout:catalog.program.layouts)
                neighborhood(seq++ & 3,layout,survey);
        }
        try(BufferedReader rows=new BufferedReader(new FileReader(new File(output,"districts.tsv")))) {
            rows.readLine();
            for (String s;(s=rows.readLine())!=null;) selected.add(s.split("\t")[3]);
        }
        require(selected.equals(catalog.active.keySet()),"unreachable addresses "+catalog.active.keySet().stream()
                .filter(k->!selected.contains(k)).collect(java.util.stream.Collectors.toList()));
        terrace();
        System.out.println(selected.size()+" scheduled designs across "+catalog.program.layouts.length+" orders");
    }

    public static void main(String[] args) throws Exception {
        java.util.logging.Logger.getLogger("GVCO").setLevel(args.length>1
                ? java.util.logging.Level.WARNING : java.util.logging.Level.SEVERE);
        SiteCatalog catalog=SiteCatalog.instance();
        if (args.length==3 && "--scene".equals(args[1])) {
            context(catalog,new File(args[0]),args[2]);
            return;
        }
        if (args.length==2 && "--archive".equals(args[1])) {
            require(catalog.active.isEmpty(),"quarantined design selected");
            for (String home:catalog.program.streets.keySet()) require(SiteCatalog.held(home),"unreviewed program");
            try (PrintWriter report=new PrintWriter(new File(args[0],"archive.tsv"),"UTF-8")) {
                for (SiteDesign design:catalog.revisions.values()) if (!design.id.startsWith("proof."))
                    sample(design,0,report);
            }
            return;
        }
        // Limit a review run to explicitly requested, externally staged revisions.
        if (args.length > 1) {
            try (PrintWriter report=new PrintWriter(new File(args[0],"placements.tsv"),"UTF-8")) {
                report.println("id\trevision\tschema\tturn\tcells\trooms\tsockets\tworld_digest");
                if (args[1].equals("--production")) {
                    production(catalog,new File(args[0]));
                    for (SiteDesign design:catalog.active.values())
                        for (int turn=0;turn<4;turn++) sample(design,turn,report);
                } else for (int i=1;i<args.length;i++) {
                    SiteDesign asset=catalog.revisions.get(args[i]);
                    require(asset!=null,"missing review revision "+args[i]);
                    for (int turn=0;turn<4;turn++) {
                        if (asset.schema==2 && Arrays.asList(asset.site.contexts).contains("review")
                                && Arrays.equals(asset.site.requires,new String[]{"frontage"})
                                && asset.site.maxRelief>=2 && asset.cut()>=2 && asset.min_y==0)
                            reviewGrade(asset,turn);
                        sample(asset,turn,report);
                    }
                }
            }
            return;
        }
        require(catalog.revisions.size()>=21,"expected archived and bundled assets "+catalog.revisions.keySet());
        try(PrintWriter out=new PrintWriter(new File(args[0],"placements.tsv"),"UTF-8")){
            out.println("id\trevision\tschema\tturn\tcells\trooms\tsockets\tworld_digest");
            for (SiteDesign asset:catalog.revisions.values()) {
                for (int turn=0;turn<4;turn++) sample(asset,turn,out);
            }
            require(catalog.active.keySet().stream().noneMatch(key->key.startsWith("proof.")),"active fixture");
            if (!catalog.active.isEmpty()) try (PrintWriter survey=new PrintWriter(new File(args[0],"districts.tsv"),"UTF-8")) {
                survey.println("homeland\tdistrict\tturn\tid\tx\tz\tface\televation");
                int sequence=0;
                for (SiteCatalog.Layout layout:catalog.program.layouts)
                    neighborhood(sequence++ & 3,layout,survey);
            }
            if (!catalog.active.isEmpty()) environment(catalog);
        }
        regression();
        System.out.println("Production parcel checks completed");
    }
}
