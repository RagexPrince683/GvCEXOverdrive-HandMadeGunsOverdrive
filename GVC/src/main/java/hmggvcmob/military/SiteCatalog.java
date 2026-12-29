package hmggvcmob.military;

import com.google.gson.Gson;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static hmggvcmob.military.SettlementDevelopment.District;
import java.util.zip.GZIPInputStream;

import static hmggvcmob.military.DistrictPlan.*;
import static hmggvcmob.military.ModularBuildings.Family;

/** Server-side immutable design registry. No scanning on the chunk writer. */
final class SiteCatalog {
    private static final String ROOT = "/assets/gvcmob/architecture/sites/";
    private static final class Holder { static final SiteCatalog INSTANCE = load(); }
    static SiteCatalog instance() { return Holder.INSTANCE; }

    static final class Program {
        Map<String,String[]> demands;
        Map<String,String> services;
        Layout[] layouts;
        Map<String,Expansion> streets = new HashMap<>();
    }
    static final class Expansion {
        District[] city, town, hamlet;
        int avenue, lane;
        int hubRadius, marketRadius, compoundRadius;
        int bedWidth=7, bedLength=7, crop;
    }
    private static Expansion streets(DistrictPlan plan) {
        return plan.version<VERSION ? null : instance().program.streets.get(plan.homeland);
    }

    // A program owns its cross streets and the working ground behind the lots.
    // Leave perimeter loops to ordinary uncovered and specialist programs.
    static int armMask(DistrictPlan plan,Area a,int span) {
        if (streets(plan)==null) return 15;
        for (Layout layout:instance().layouts) {
            if (layout.radius>0 || !layout.homeland.equals(plan.homeland) || !layout.district.equals(a.district.name())
                    || !contains(layout.contexts,plan.requested.name()) || layout.minSpan>span) continue;
            int mask=0;
            for (Lot lot:layout.lots) {
                if (lot.quadrant==null) return 15;
                boolean negative=lot.face%2==0 ? lot.quadrant.endsWith("w") : lot.quadrant.startsWith("n");
                mask |= 1 << (lot.face%2==0 ? negative ? 3 : 1 : negative ? 0 : 2);
            }
            for (String q:layout.beds) mask |= q.startsWith("n") ? 1 : 4;
            for (String q:layout.commons.keySet()) mask |= q.endsWith("w") ? 8 : 2;
            return mask;
        }
        return 15;
    }

    static Layout independentOrder(DistrictPlan plan, District district) {
        for (Layout layout:instance().layouts)
            if (layout.radius>0 && district.name().equals(layout.district) && layout.homeland.equals(plan.homeland)
                    && contains(layout.contexts,plan.requested.name())) return layout;
        return null;
    }

    // Access terminates in a shallow apron. Face the surveyed connection, even on a side approach.
    static void independent(Area area, Layout order) {
        Box b=area.box;
        Lot lot=order.lots[0];
        int face=area.accessSide<0 ? lot.face : area.accessSide;
        if (Arrays.asList(lot.needs).contains("earthwork")) {
            Piece position=new Piece(Use.BUILDING,b,null,face,0,0,true,false);
            position.site=b;
            position.request=lot.needs.clone();
            area.pieces.add(position);
            return;
        }
        int apron=3;
        Box approach, plot;
        if (face%2==0) {
            approach=new Box(b.x,face==0 ? b.z : b.endZ()-apron,b.w,apron);
            plot=new Box(b.x,b.z+(face==0 ? apron : 0),b.w,b.d-apron);
        } else {
            approach=new Box(face==3 ? b.x : b.endX()-apron,b.z,apron,b.d);
            plot=new Box(b.x+(face==3 ? apron : 0),b.z,b.w-apron,b.d);
        }
        Piece address=new Piece(Use.BUILDING,plot,null,face,0,0,true,false);
        address.site=plot;
        address.request=lot.needs.clone();
        area.pieces.add(address);
        area.pieces.add(new Piece(Use.SERVICE,approach,null,face,0,0,true,false));
    }

    static int streetRadius(DistrictPlan plan,Area a,boolean city) {
        Expansion pattern=streets(plan);
        if (pattern==null) return 0;
        for (Layout layout:instance().layouts)
            if (layout.radius==0 && layout.homeland.equals(plan.homeland) && layout.district.equals(a.district.name())
                    && contains(layout.contexts,plan.requested.name()))
                return city ? pattern.avenue : pattern.lane;
        return 0;
    }

    static int minimumRadius(DistrictPlan plan,boolean fortified) {
        Expansion pattern=streets(plan);
        return pattern==null ? 0 : fortified ? pattern.compoundRadius : pattern.marketRadius;
    }

    static int hubRadius(DistrictPlan plan) {
        Expansion pattern=streets(plan);
        return pattern==null ? 0 : pattern.hubRadius;
    }

    static boolean held(String homeland) {
        SiteCatalog c=instance();
        return c.program.streets.containsKey(homeland) && !c.released.contains(homeland);
    }

    static boolean founded(DistrictPlan plan) {
        return streets(plan)!=null;
    }

    static District[] expansion(DistrictPlan plan,boolean city,boolean hamlet) {
        Expansion pattern=streets(plan);
        if (pattern==null) return null;
        District[] blocks=city ? pattern.city : hamlet ? pattern.hamlet : pattern.town;
        return blocks.clone();
    }
    static final class Layout {
        String homeland, district;
        int minSpan, radius;
        // Quadrants left intentionally open for a collection of individually graded beds.
        String[] beds = new String[0];
        // Blank addresses stay open. Explicit work courts retain their own ground use.
        Map<String,Use> commons = new TreeMap<>();
        String[] contexts = new String[0];
        Lot[] lots;
    }
    static final class Lot {
        String[] needs;
        int[] box;
        int face;
        // Paired addresses measured outwards from the intersection.
        int front;
        boolean required, joined;
        // Optional plot relative to the measured road edge instead of fixed coordinates.
        String quadrant;
    }

    final Map<String,SiteDesign> revisions = new TreeMap<>();
    final Map<String,SiteDesign> active = new TreeMap<>();
    final List<Layout> layouts = new ArrayList<>();
    private final Set<String> complaints = new HashSet<>();
    /** Bundled decisions are trusted release inputs. Config directories cannot authorize themselves. */
    private static final class Decision {
        String digest, reference, comparison, ownerApproval, reviewer;
        String technical, architecture, fidelity, function, environment, readiness;

        boolean accepted() {
            return digest!=null && digest.matches("[0-9a-f]{64}")
                    && documented(reference) && documented(comparison) && documented(ownerApproval)
                    && documented(reviewer) && "pass".equals(technical) && "accepted".equals(architecture)
                    && "pass".equals(fidelity) && "pass".equals(function) && "pass".equals(environment)
                    && "approved".equals(readiness);
        }

        private boolean documented(String value) {
            return value!=null && !value.trim().isEmpty();
        }
    }

    private final Set<String> released = new HashSet<>();

    Program program;

    private static SiteCatalog load() {
        SiteCatalog c=new SiteCatalog();
        String name="programs.json";
        try {
            try (Reader reader=new InputStreamReader(resource(name),StandardCharsets.UTF_8)) {
                c.program=new Gson().fromJson(reader,Program.class);
            }
            validate(c.program.layouts);
            for (Expansion pattern:c.program.streets.values()) {
                if (pattern.avenue<1 || pattern.avenue>5 || pattern.lane<1 || pattern.lane>4)
                    throw new IllegalArgumentException("invalid settlement street width");
                if (pattern.hubRadius<0 || pattern.hubRadius>42
                        || pattern.marketRadius<0 || pattern.marketRadius>26
                        || pattern.compoundRadius<0 || pattern.compoundRadius>36 || pattern.crop<0 || pattern.crop>5
                        || pattern.bedWidth<5 || pattern.bedWidth>9 || pattern.bedLength<5 || pattern.bedLength>9)
                    throw new IllegalArgumentException("invalid hub envelope or bed module");
                for (District[] sequence:new District[][]{pattern.city,pattern.town,pattern.hamlet})
                    if (sequence==null || sequence.length==0 || sequence.length>32 || Arrays.asList(sequence).contains(null))
                        throw new IllegalArgumentException("invalid founding development sequence");
            }
            for (Map.Entry<String,String[]> order : c.program.demands.entrySet()) {
                Family.valueOf(order.getKey());
                if (order.getValue().length == 0) throw new IllegalArgumentException("empty service request");
            }
            c.layouts.addAll(Arrays.asList(c.program.layouts));
            try (BufferedReader in=new BufferedReader(new InputStreamReader(resource("manifest.txt"),StandardCharsets.UTF_8))) {
                String row;
                while ((row=in.readLine())!=null) {
                    String[] pair=row.trim().split(" +");
                    if (pair.length!=2 || !pair[0].matches("[a-z0-9_.-]+@[0-9]+\\.gvca\\.json\\.gz"))
                        throw new IOException("invalid asset declaration "+row);
                    name=pair[0];
                    c.install(decode(resource(name),name),pair[1]);
                }
            }
        } catch (Exception ex) {
            throw new IllegalStateException("Broken bundled architecture "+name,ex);
        }
        // Only the exact bundled bytes seen by the reviewer can acquire a selection role.
        // Never promote a higher revision found in a local directory, including a review.
        try (Reader in=new InputStreamReader(resource("admissions.json"),StandardCharsets.UTF_8)) {
            java.lang.reflect.Type type=new com.google.gson.reflect.TypeToken<Map<String,Decision>>() {}.getType();
            Map<String,Decision> permits=new Gson().fromJson(in,type);
            for (Map.Entry<String,Decision> row:permits.entrySet()) {
                SiteDesign a=c.revisions.get(row.getKey());
                Decision record=row.getValue();
                if (a==null || a.schema!=2 || a.id.startsWith("proof.") || record==null
                        || !record.accepted() || !a.digest.equals(record.digest)
                        || c.active.put(a.id,a)!=null)
                    throw new IOException("Unapproved or ambiguous architecture "+row.getKey());
            }
        } catch (Exception ex) {
            throw new IllegalStateException("Broken architectural admissions",ex);
        }
        File dir=new File(System.getProperty("gvco.architecture.path","config/gvco-architecture"));
        File[] entries=dir.listFiles();
        if (entries!=null) {
            Arrays.sort(entries);
            for (File file:entries) {
                try {
                    if (file.getName().endsWith(".gvca.json.gz")) {
                        c.install(decode(new FileInputStream(file),file.getName()),null);
                    } else if (file.getName().equals("districts.json")) {
                        try (Reader input=new InputStreamReader(new FileInputStream(file),StandardCharsets.UTF_8)) {
                            Layout[] extra=new Gson().fromJson(input,Layout[].class);
                            validate(extra);
                            c.layouts.addAll(0, Arrays.asList(extra));
                        }
                    }
                } catch (Exception ex) {
                    c.warn(file.getName()+": "+ex);
                }
            }
        }
        // A partial set cannot populate an entire society from one accepted building.
        for (String home:c.program.streets.keySet()) {
            boolean complete=true;
            for (Layout order:c.layouts) {
                if (!order.homeland.equals(home) && !order.homeland.equals("*")) continue;
                for (Lot lot:order.lots) if (lot.required && c.active.values().stream().noneMatch(asset ->
                        contains(asset.site.homelands,home) && contains(asset.site.districts,order.district)
                        && Arrays.stream(lot.needs).allMatch(asset::has))) {
                    complete=false;
                    break;
                }
                if (!complete) break;
            }
            if (complete && !c.active.isEmpty()) c.released.add(home);
        }
        return c;
    }

    static InputStream resource(String name) throws IOException {
        InputStream in=SiteCatalog.class.getResourceAsStream(ROOT+name);
        if (in==null) throw new FileNotFoundException(ROOT+name);
        return in;
    }

    static SiteDesign decode(InputStream source,String name) throws IOException {
        ByteArrayOutputStream raw=new ByteArrayOutputStream();
        try (InputStream input=source; GZIPInputStream stream=new GZIPInputStream(input)) {
            byte[] bytes=new byte[8192];
            for (int n;(n=stream.read(bytes))>=0;) {
                if (raw.size()+n>4194304) throw new IOException("asset exceeds 4 MiB");
                raw.write(bytes,0,n);
            }
        }
        SiteDesign asset=SiteDesign.decode(raw.toByteArray());
        if (!name.equals(asset.id+"@"+asset.revision+".gvca.json.gz")) throw new IOException("filename conflicts with payload");
        return asset;
    }

    void install(SiteDesign a,String expected) {
        if (expected!=null && !expected.equals(a.digest)) throw new IllegalArgumentException("digest mismatch "+a.id);
        String name=a.id+"@"+a.revision;
        if (revisions.containsKey(name)) {
            if (!a.digest.equals(revisions.get(name).digest)) throw new IllegalArgumentException("immutable revision conflict "+name);
            return;
        }
        if (revisions.size()>=512) throw new IllegalArgumentException("too many revisions");
        SiteBlocks.check(a);
        if (a.schema == 2) for (SiteDesign.Socket socket : a.sockets)
            if ("service".equals(socket.kind) && !program.services.containsKey(socket.role))
                throw new IllegalArgumentException("unbound service " + socket.role);
        revisions.put(name,a);
        // Save replay includes rejected, superseded and externally pinned revisions.
        // Publication is a separate operation performed once, on bundled evidence only.
    }

    void warn(String message) {
        if (complaints.add(message)) java.util.logging.Logger.getLogger("GVCO").warning("[district architecture] "+message);
    }

    /** The old neighborhood vocabulary is a source of demands, never a typology constraint. */
    static String[] capabilities(DistrictPlan plan,Family family) {
        if (!founded(plan) || family==null) return null;
        String[] needs=wants(family);
        return needs!=null ? needs : new String[]{"missing."+family.id()};
    }

    static String[] wants(Family family) {
        return family == null ? null : instance().program.demands.get(family.name());
    }

    private static void validate(Layout[] layouts) {
        for (Layout layout:layouts) {
            if (layout.homeland == null || layout.district == null || layout.lots.length == 0 || layout.lots.length > 128 || layout.contexts == null)
                throw new IllegalArgumentException("invalid district");
            if (layout.minSpan<0 || layout.minSpan>96 || layout.beds==null)
                throw new IllegalArgumentException("invalid development span");
            for (Map.Entry<String,Use> site:layout.commons.entrySet()) {
                if (!site.getKey().matches("nw|ne|sw|se") || !Arrays.asList(Use.SQUARE,Use.YARD,Use.GREEN).contains(site.getValue()))
                    throw new IllegalArgumentException("invalid common ground");
            }
            for (String bed:layout.beds) if (!bed.matches("nw|ne|sw|se"))
                throw new IllegalArgumentException("invalid agricultural reserve");
            if ((layout.radius!=0 || "OUTLYING".equals(layout.district)) && (layout.radius < 6 || layout.radius > 42
                    || !"OUTLYING".equals(layout.district) && !"FORT".equals(layout.district)
                    || layout.lots.length != 1 || !layout.lots[0].required))
                throw new IllegalArgumentException("invalid independent site");
            for (Lot lot:layout.lots) {
                if (lot.front < 0 || lot.front > 2 || lot.front > 0 && lot.quadrant == null
                        || lot.face < 0 || lot.face > 3 || lot.needs.length == 0 || (lot.quadrant == null && (lot.box == null || lot.box.length != 4))
                        || lot.quadrant != null && !lot.quadrant.matches("nw|ne|sw|se")
                        || lot.quadrant == null && (lot.box[2] <= 0 || lot.box[3] <= 0 || lot.box[2] > 384 || lot.box[3] > 384 || Arrays.stream(lot.box).anyMatch(v -> v < -384 || v > 384))
                        || Arrays.stream(lot.needs).anyMatch(v -> v == null || v.isEmpty()))
                    throw new IllegalArgumentException("invalid allocation");
            }
        }
    }

    static boolean planLots(DistrictPlan plan,Area a,int centerX,int centerZ,int setback,int span) {
        if (plan.version<VERSION) return false;
        layouts: for (Layout layout:instance().layouts) {
            if (!("*".equals(layout.homeland) || layout.homeland.equals(plan.homeland))
                    || !layout.district.equals(a.district.name()) || !contains(layout.contexts,plan.requested.name())) continue;
            if (layout.radius>0 || span < layout.minSpan) continue;
            List<Piece> program=new ArrayList<>();
            for (Lot l:layout.lots) {
                Box box;
                if (l.quadrant == null) {
                    box = new Box(centerX+l.box[0],centerZ+l.box[1],l.box[2],l.box[3]);
                } else {
                    int x = l.quadrant.endsWith("w") ? -setback-span : setback;
                    int z = l.quadrant.startsWith("n") ? -setback-span : setback;
                    int w=span, d=span;
                    if (l.front!=0) {
                        // Below two thresholds keep the inland reserve as one lot.
                        if (span<16) {
                            if (l.front==2) continue;
                        } else {
                            int inner=span/2;
                            int outer=span-inner;
                            int length=l.front==1 ? inner : outer;
                            int shift=l.front==1 ? 0 : inner;
                            if (l.face%2==0) {
                                x=l.quadrant.endsWith("w") ? -setback-shift-length : setback+shift;
                                w=length;
                            } else {
                                z=l.quadrant.startsWith("n") ? -setback-shift-length : setback+shift;
                                d=length;
                            }
                        }
                    }
                    box = new Box(centerX+x,centerZ+z,w,d);
                }
                if (!a.box.contains(box.x,box.z) || !a.box.contains(box.endX()-1,box.endZ()-1)
                        || a.pieces.stream().anyMatch(p->p.box.intersects(box))
                        || program.stream().anyMatch(p->p.box.intersects(box))) {
                    if (l.required) continue layouts;
                    continue;
                }
                Piece piece = new Piece(Use.BUILDING,box,null,l.face,(plan.x*31+plan.z+box.x*17+box.z)&255,0,l.required,l.joined);
                piece.request=l.needs.clone();
                piece.site=box;
                program.add(piece);
            }
            if (!program.isEmpty()) {
                a.pieces.addAll(program);
                Expansion pattern=streets(plan);
                for (Map.Entry<String,Use> entry:layout.commons.entrySet()) {
                    String side=entry.getKey();
                    int left=centerX+(side.endsWith("w") ? -setback-span : setback);
                    int top=centerZ+(side.startsWith("n") ? -setback-span : setback);
                    Box open=new Box(left,top,span,span);
                    if (a.pieces.stream().noneMatch(p->p.box.intersects(open)))
                        a.pieces.add(new Piece(entry.getValue(),open,null,0,0,0,false,false));
                }
                if (pattern!=null) for (String side:layout.beds) {
                    int startX=centerX + (side.endsWith("w") ? -setback-span : setback);
                    int startZ=centerZ + (side.startsWith("n") ? -setback-span : setback);
                    Box court=new Box(startX,startZ,span,span);
                    if (!a.pieces.stream().anyMatch(p->p.box.intersects(court)))
                        DistrictTerrain.beds(a,court,pattern.bedWidth,pattern.bedLength,pattern.crop);
                }
                return true;
            }
        }
        return false;
    }

    static boolean reserved(Area area,int u,int v) {
        for (Piece other:area.pieces) if (!other.omitted && !other.assetId.isEmpty() && other.box.contains(u,v)) return true;
        return false;
    }

    static boolean available(DistrictPlan plan) {
        for (Area a:plan.districts) if (a.status!=OMITTED) for (Piece p:a.pieces) {
            if (p.omitted || p.assetId.isEmpty()) continue;
            SiteDesign design=p.asset();
            if (design==null || design.width!=p.width() || design.depth!=p.depth()) {
                instance().warn("Paused "+plan.x+","+plan.z+" for unavailable "+p.assetId+"@"+p.revision+" digest "+p.pinned);
                return false;
            }
        }
        return true;
    }

    static boolean contains(String[] list,String value) {
        return list.length==0 || Arrays.asList(list).contains("*") || Arrays.asList(list).contains(value);
    }

    /** A threshold may need a short landing over the block setback. Verify each step. */
    static int approach(DistrictPlan plan, Area area, Piece piece, SiteDesign design, int datum) {
        int front = design.entry[0];
        for (int step=1; step<=4; step++) {
            int u=piece.u(front,-step), v=piece.v(front,-step);
            int cell=plan.terrain(u,v);
            if (!area.box.contains(u,v) || cell==0 || water(cell)>0
                    || Math.abs(DistrictPlanner.streetLevel(plan,area,u,v)-datum)>design.site.entryTolerance
                    || Math.abs(ground(cell)-datum)>plan.gradeLimit+1) return -1;
            boolean lane=false;
            for (Piece other:area.pieces) if (!other.omitted && other!=piece && other.box.contains(u,v)) {
                if (other.use==Use.BUILDING || other.use==Use.WALL) return -1;
                if (DistrictTerrain.road(other.use) || other.use==Use.YARD || other.use==Use.SQUARE) lane=true;
            }
            if (lane) return step-1;
        }
        return -1;
    }

    static void connect(DistrictPlan plan, Area area, Piece p,List<Piece> paths) {
        SiteDesign asset=p.asset();
        int front=asset.entry[0];
        if (asset.has("earthwork")) return;
        int run=approach(plan,area,p,asset,p.elevation);
        if (run<=0) return;
        Box interval=new Box(Math.min(p.u(front,-run),p.u(front,-1)),Math.min(p.v(front,-run),p.v(front,-1)),
                p.face%2==0 ? 1:run,p.face%2==0?run:1);
        Piece path=new Piece(Use.WALK,interval,null,0,0,0,p.required,false);
        path.elevation=p.elevation;
        path.gradeAxis=p.face%2;
        paths.add(path);
    }

    private static boolean adjacent(Area area, Piece piece,String need) {
        for (Piece neighbor:area.pieces) if (neighbor!=piece && !neighbor.omitted
                && neighbor.use.name().equalsIgnoreCase(need) && neighbor.box.contains(piece.u(piece.width()/2,-1),
                piece.v(piece.width()/2,-1))) return true;
        return false;
    }

    private static boolean context(DistrictPlan plan,Area a,Piece p,SiteDesign asset) {
        SiteDesign.Rule r=asset.site;
        if (!contains(r.homelands,plan.homeland) || !contains(r.districts,a.district.name())
                || !contains(r.climates,a.climate.isEmpty()?plan.climate:a.climate)
                || !contains(r.contexts,plan.requested.name())
                || "joined".equals(r.attachment) && !p.joined || "detached".equals(r.attachment) && p.joined) return false;
        if ("joined".equals(r.attachment) && wMismatch(p,asset)) return false;
        for (String role:p.request) if (!asset.has(role)) return false;
        if (p.joined && !(Arrays.asList(r.sides).contains("left") && Arrays.asList(r.sides).contains("right"))) return false;
        for (String material:r.materials) if (!SiteBlocks.available(material,plan.excludedFinishes)) return false;
        for (SiteDesign.State state:asset.palette) if (!SiteBlocks.permitted(state,plan.excludedFinishes)) return false;
        return true;
    }

    private static boolean wMismatch(Piece p, SiteDesign a) {
        return a.width != (p.face % 2 == 0 ? p.site.w : p.site.d);
    }

    private static Box align(Box b,int face,int w,int d,int shift) {
        switch (face) {
            case 1:return new Box(b.endX()-d,b.z+shift,d,w);
            case 2:return new Box(b.x+shift,b.endZ()-d,w,d);
            case 3:return new Box(b.x,b.z+shift,d,w);
            default:return new Box(b.x+shift,b.z,w,d);
        }
    }

    /** Called during the grade search, never while replaying ready slices. At most 24 detailed fits per lot. */
    static boolean fit(DistrictPlan plan,Area area,Piece p,int limit) {
        if (plan.version<VERSION || p.request.length==0 || !p.assetId.isEmpty()) return false;
        SiteDesign best=null;
        Box chosen=null;
        int bestScore=Integer.MIN_VALUE;
        int attempts=0;
        int w=p.face%2==0?p.site.w:p.site.d, d=p.face%2==0?p.site.d:p.site.w;
        List<SiteDesign> pool = new ArrayList<>();
        for (SiteDesign design : instance().active.values()) {
            if (contains(design.site.homelands,plan.homeland)) pool.add(design);
        }
        pool.sort(Comparator.comparingInt((SiteDesign a) -> a.site.priority +
                (contains(a.site.homelands,"*") ? 0 : 4)).reversed());
        for (SiteDesign asset:pool) {
            if (attempts>=24) break;
            SiteDesign.Rule r=asset.site;
            if (w<r.frontage[0] || w>r.frontage[1] || d<r.depth[0] || d>r.depth[1] || !context(plan,area,p,asset)) continue;
            int slack=w-asset.width;
            int[] offsets = slack < 2 ? new int[slack+1] : new int[]{slack/2,0,slack};
            if (slack == 1) offsets[1] = 1;
            for (int offset:offsets) {
                if (attempts>=24) break;
                attempts++;
                Piece probe=new Piece(Use.BUILDING,align(p.site,p.face,asset.width,asset.depth,offset),
                        p.family,p.face,p.variant,p.size,p.required,p.joined);
                int y=DistrictPlanner.streetLevel(plan,area,probe.u(asset.entry[0],0),probe.v(asset.entry[0],0));
                int price=cost(plan,area,probe,asset,y,limit);
                if (price<0 || area.pieces.stream().anyMatch(other -> other!=p && !other.omitted
                        && other.use==Use.BUILDING && other.box.intersects(probe.box))) continue;
                int score=r.priority*1024-price-slack-(d-asset.depth)
                        +Math.floorMod((p.variant+plan.x*31+plan.z)^asset.id.hashCode(),17);
                if (!contains(r.homelands,"*")) score+=4096;
                for (String preference:r.preferences) if (SiteBlocks.available(preference,plan.excludedFinishes)) score+=32;
                if (score>bestScore) {
                    chosen=probe.box; best=asset; bestScore=score;
                }
            }
        }
        p.selected=best;
        p.fitted=chosen;
        return best!=null;
    }

    static int cost(DistrictPlan plan,Area area,Piece p,SiteDesign asset,int datum,int limit) {
        SiteDesign.Rule r=asset.site;
        if (datum<r.minGrade || datum>r.maxGrade || datum+asset.height>limit || datum+asset.min_y<1) return -1;
        for (String need:r.requires) {
            if ("frontage".equals(need)) {
                if (approach(plan,area,p,asset,datum)<0) return -1;
            } else if (!adjacent(area,p,need)) return -1;
        }
        // A field cut has its own exposed landing. Do not reserve a fictitious street cell.
        int outside = asset.has("earthwork") ? 0 : -1;
        int x=p.u(asset.entry[0],outside),z=p.v(asset.entry[0],outside);
        if (!area.box.contains(x,z) || Math.abs(DistrictPlanner.streetLevel(plan,area,x,z)-datum)>r.entryTolerance) return -1;
        if (plan.terrain(x,z)==0 || water(plan.terrain(x,z))>0
                || Math.abs(ground(plan.terrain(x,z))-datum)>plan.gradeLimit+1) return -1;
        int lo=256,hi=0,work=0;
        for (SiteDesign.Column c:asset.writes) {
            int cell=plan.terrain(p.u(c.x,c.z),p.v(c.x,c.z));
            if (cell==0 || water(cell)>r.maxWater) return -1;
            int terrain=ground(cell);
            lo=Math.min(lo,terrain); hi=Math.max(hi,terrain);
            if (hi-lo>r.maxRelief) return -1;
            if (c.base==Integer.MIN_VALUE) continue;
            int grade=datum+c.base;
            int change=grade-terrain;
            if (change>Math.min(asset.fill(),plan.gradeLimit) || -change>Math.min(asset.cut(),plan.gradeLimit)
                    || water(cell)>0 && grade<surface(cell)) return -1;
            work+=Math.abs(change);
        }
        return work<=asset.footings.size()*Math.max(1,plan.gradeLimit)?work:-1;
    }
}
