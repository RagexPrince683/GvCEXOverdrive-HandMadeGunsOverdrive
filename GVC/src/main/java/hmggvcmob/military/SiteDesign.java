package hmggvcmob.military;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.regex.Pattern;

/** Decoded once per revision. Coordinates are XYZ, ordered columns are XZ.
 * Only columns and mandatory void runs can issue writes. Never replay observed air. */
final class SiteDesign {
    static final Pattern KEY = Pattern.compile("[a-z][a-z0-9_.-]{0,79}");
    static final class Rule {
        String[] homelands, districts, climates, contexts, requires, materials, preferences, sides;
        int[] frontage, depth;
        String attachment;
        int priority, maxWater, minGrade, maxGrade, maxRelief, entryTolerance;
    }
    static final class Socket {
        String kind, role;
        int[] at, approach;
    }
    static final class Room {
        String id, purpose;
        int floor;
        int[] approach;
        int[][] bounds;
    }
    static final class Routes {
        String[][] edges;
        int[][] stairs;
        int[][][] flights;
    }
    static final class State {
        String block;
        int[] meta;
    }
    static final class Cell {
        final int x, y, z, state;
        Cell(int x, int y, int z, int state) {
            this.x = x; this.y = y; this.z = z; this.state = state;
        }
    }
    static final class Column {
        final int x, z, base;
        final List<Cell> cells = new ArrayList<>();
        Column(int x, int z, int base) { this.x = x; this.z = z; this.base = base; }
    }
    private static final class Foundation {
        int cut, fill;
        Datum[] datums;
    }
    private static final class Datum {
        int y;
        int[][] columns;
    }

    String id, target, typology;
    int schema, revision, min_y, housing;
    int[] size;
    String[] capabilities;
    State[] palette;
    Rule site;
    Room[] rooms;
    Socket[] sockets;
    Routes circulation;
    Foundation foundation;
    int[][] observed_air;
    transient String digest;
    transient int width, height, depth;
    transient int[] entry;
    transient List<Column> writes;
    transient Map<Integer,Cell> grid;
    transient Map<Integer,Integer> footings;
    transient BitSet surveyed;
    transient List<Socket> stock;

    static String sha(byte[] raw) {
        try {
            StringBuilder out = new StringBuilder();
            for (byte b : MessageDigest.getInstance("SHA-256").digest(raw)) {
                out.append(Character.forDigit(b >> 4 & 15, 16)).append(Character.forDigit(b & 15, 16));
            }
            return out.toString();
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new AssertionError(e);
        }
    }

    static SiteDesign decode(byte[] bytes) {
        JsonObject doc = new JsonParser().parse(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
        SiteDesign a = new Gson().fromJson(doc, SiteDesign.class);
        a.digest = sha(bytes);
        a.validate(doc);
        return a;
    }

    private void check(boolean ok, String what) {
        if (!ok) throw new IllegalArgumentException(id + "@" + revision + ": " + what);
    }

    private int index(int x, int y, int z) {
        check(x >= 0 && x < width && z >= 0 && z < depth && y >= min_y && y < height, "coordinate outside envelope");
        return ((y - min_y) * depth + z) * width + x;
    }

    private int key(int[] p) {
        check(p != null && p.length == 3, "position must be x,y,z");
        return index(p[0], p[1], p[2]);
    }

    private boolean solid(int x, int y, int z) {
        Cell v = grid.get(index(x,y,z));
        return v != null && v.state != 0;
    }

    private boolean air(int x,int y,int z) {
        Cell v = grid.get(index(x,y,z));
        return v != null && v.state == 0;
    }

    private void validate(JsonObject raw) {
        check(id != null && KEY.matcher(id).matches() && revision > 0, "invalid identity");
        check((schema == 1 || schema == 2) && "forge-1.7.10".equals(target), "unsupported format");
        check(size.length == 3 && min_y >= -255 && min_y <= 0, "datum");
        width=size[0]; height=size[1]; depth=size[2];
        check(width>0 && width<=384 && depth>0 && depth<=384 && height>1 && height-min_y<=255, "site size");
        check(palette.length>0 && palette.length<=4096 && foundation!=null, "palette or foundation");
        check(foundation.cut>=0 && foundation.cut<=255 && foundation.fill>=0 && foundation.fill<=255, "earthwork");
        for (int n=0; n<palette.length; n++) {
            State s=palette[n];
            check(s.block.matches("[a-zA-Z0-9_.-]+:[a-z0-9_.-]+") && (n==0)==s.block.equals("minecraft:air"), "palette identity");
            check(s.meta.length==4, "rotation count");
            for (int m:s.meta) check(m>=0 && m<=15,"invalid metadata");
        }
        writes=new ArrayList<>();
        grid=new HashMap<>();
        footings=new HashMap<>();
        surveyed=new BitSet();
        stock=new ArrayList<>();
        Set<Integer> seen=new HashSet<>();
        for (com.google.gson.JsonElement row:raw.getAsJsonArray("columns")) {
            com.google.gson.JsonArray v=row.getAsJsonArray();
            check(v.size()==4,"column");
            int x=v.get(0).getAsInt(), z=v.get(1).getAsInt();
            check(seen.add(index(x,0,z)), "duplicate column");
            int base=v.get(2).isJsonNull()?Integer.MIN_VALUE:v.get(2).getAsInt();
            Column col=new Column(x,z,base);
            for (com.google.gson.JsonElement run:v.get(3).getAsJsonArray()) {
                com.google.gson.JsonArray r=run.getAsJsonArray();
                check(r.size()==3,"run");
                int start=r.get(0).getAsInt(), length=r.get(1).getAsInt(), state=r.get(2).getAsInt();
                check(length>0 && length<=height-min_y && state>=0 && state<palette.length,"run bounds");
                for (int i=0;i<length;i++) {
                    Cell cell=new Cell(x,start+i,z,state);
                    check(grid.size()<250000 && grid.put(index(x,cell.y,z),cell)==null,"duplicate or excessive cells");
                    col.cells.add(cell);
                }
            }
            if (base!=Integer.MIN_VALUE) {
                check(solid(x,base,z),"unsupported foundation");
                if (schema==2) for (Cell cell:col.cells)
                    check(cell.y>=base || cell.state==0,"buried write below footing");
                footings.put(z*width+x,base);
            }
            writes.add(col);
        }
        for (int[] span:observed_air) {
            check(span.length==4 && span[3]>0 && span[3]<=width,"air span");
            for (int i=0;i<span[3];i++) {
                int k=index(span[2]+i,span[0],span[1]);
                check(!surveyed.get(k) && !grid.containsKey(k),"overlapping mask");
                surveyed.set(k);
            }
        }
        check(!footings.isEmpty(),"no bearing");
        for (Socket s:sockets) {
            key(s.at);
            check(s.kind != null && KEY.matcher(s.kind).matches(),"invalid socket kind");
            if ("entry".equals(s.kind)) {
                check(entry==null && s.at[2]==0 && s.at[1]==1, "front datum");
                entry=s.at;
            }
            if ("loot".equals(s.kind)) stock.add(s);
        }
        check(entry!=null,"missing entrance");
        if (schema==1) {
            // Revision-pinned pilot placements only. Never infer new service eligibility from a family.
            if (!id.matches("[a-z][a-z0-9-]{0,63}")) throw new IllegalArgumentException("pilot ID");
            capabilities=new String[0];
            for (Socket old:sockets) {
                if ("loot".equals(old.kind)) MilitaryLoot.Role.valueOf(old.role);
                if ("entry".equals(old.kind) || "npc".equals(old.kind) || "trader".equals(old.kind))
                    check(old.at[1]>min_y && solid(old.at[0],old.at[1]-1,old.at[2])
                            && air(old.at[0],old.at[1],old.at[2]) && air(old.at[0],old.at[1]+1,old.at[2]), "pilot socket");
            }
            return;
        }
        check(site!=null && site.priority >= -10000 && site.priority <= 10000 && KEY.matcher(typology).matches() && capabilities.length>0 && housing>=0, "program");
        check(site.frontage.length==2 && site.depth.length==2 && site.minGrade<=site.maxGrade
                && site.frontage[0]>=width && site.depth[0]>=depth && site.frontage[1]>=site.frontage[0]
                && site.depth[1]>=site.depth[0] && site.entryTolerance>=0 && site.entryTolerance<=1, "plot contract");
        check(Arrays.asList("any","joined","detached").contains(site.attachment),"attachment");
        Set<String> unique=new HashSet<>();
        check(site.homelands != null && site.districts != null && site.contexts != null && site.climates != null
                && site.requires != null && site.sides != null && site.materials != null && site.preferences != null,
                "missing selection rules");
        for (String k:capabilities) check(KEY.matcher(k).matches() && unique.add(k),"duplicate or invalid capability");
        check(has("housing")== (housing>0) && housing<=72,"housing");
        Set<Integer> datums=new HashSet<>();
        for (Datum mark:foundation.datums) for (int[] f:mark.columns) {
            check(f.length==2,"grade datum");
            index(f[0],mark.y,f[1]);
            int k=f[1]*width+f[0];
            check(datums.add(k) && Integer.valueOf(mark.y).equals(footings.get(k)),"inconsistent foundation");
        }
        check(datums.equals(footings.keySet()), "unassigned grade");
        validateProgram();
    }

    boolean has(String capability) {
        return Arrays.asList(capabilities).contains(capability);
    }

    int cut() { return foundation.cut; }
    int fill() { return foundation.fill; }

    private boolean stand(int x,int y,int z) {
        if (x<0 || z<0 || y<=min_y || x>=width || z>=depth || y+1>=height) return false;
        if (!air(x,y,z) || !air(x,y+1,z) || !solid(x,y-1,z)) return false;
        String id=palette[grid.get(index(x,y-1,z)).state].block;
        return !id.endsWith("_stairs") && !id.endsWith(":bed") && !id.contains("pane");
    }

    private void validateProgram() {
        // Open works are occupied at surveyed posts. They have no interior room graph.
        boolean open = "earthwork".equals(typology) && has("defense") && has("earthwork");
        check((rooms.length>0 || open) && rooms.length<=512,"empty spatial program");
        Map<Integer,List<int[]>> portals=new HashMap<>();
        Set<Integer> steps=new HashSet<>();
        for (int[] p:circulation.stairs) check(steps.add(key(p)), "duplicate stair");
        for (int[][] run:circulation.flights) {
            int[] start=run[0], end=run[run.length-1];
            check(run.length>=3 && stand(end[0],end[1],end[2]) && stand(start[0],start[1],start[2]),"landing");
            for (int n=1;n<run.length-1;n++) {
                int[] p=run[n], prev=run[n-1], next=run[n+1];
                int x=p[0],y=p[1],z=p[2];
                int dx=x-prev[0], dz=z-prev[2];
                check(steps.remove(key(p)) && solid(x,y,z) && Math.abs(dx)+Math.abs(dz)==1
                        && next[0]-x==dx && next[2]-z==dz && next[1]==y+1
                        && y-prev[1]==(n==1?0:1), "stair run");
                State s=palette[grid.get(key(p)).state];
                check(s.block.endsWith("_stairs") && s.meta[0]==(dx>0?0:dx<0?1:dz>0?2:3)
                        && air(x,y+1,z) && air(x,y+2,z) && air(x,y+3,z),"stair clearance");
            }
            portals.computeIfAbsent(key(start),k->new ArrayList<>()).add(end);
            portals.computeIfAbsent(key(end),k->new ArrayList<>()).add(start);
        }
        check(steps.isEmpty(),"unassigned stairs");
        Set<Integer> reached=new HashSet<>();
        Deque<int[]> queue=new ArrayDeque<>();
        queue.add(entry);
        while (!queue.isEmpty()) {
            int[] p=queue.removeFirst();
            int x=p[0],y=p[1],z=p[2];
            if (!stand(x,y,z) || !reached.add(key(p))) continue;
            queue.add(new int[]{x-1,y,z}); queue.add(new int[]{x+1,y,z});
            queue.add(new int[]{x,y,z-1}); queue.add(new int[]{x,y,z+1});
            List<int[]> next=portals.get(key(p));
            if (next!=null) queue.addAll(next);
        }
        Set<Integer> reserved = new HashSet<>();
        Set<String> ids=new HashSet<>();
        ids.add("front");
        for (Room room:rooms) {
            check(ids.add(room.id) && !room.purpose.isEmpty() && reached.contains(key(room.approach)), "unreachable room "+room.id);
            int usable=0;
            boolean inside=false;
            for (int[] r:room.bounds) {
                check(r.length==4 && r[3]>0 && r[3]<=width,"room span");
                for (int x=r[2];x<r[2]+r[3];x++) {
                    int pos=index(x,r[0]+1,r[1]);
                    check(reserved.add(pos), "overlapping room program "+room.id);
                    if (reached.contains(pos)) usable++;
                    if (key(room.approach)==pos) inside=true;
                }
            }
            check(inside && usable>=2, "room has no usable area "+room.id);
        }
        Set<String> linked=new HashSet<>();
        linked.add("front");
        for (int n=0;n<ids.size();n++) for (String[] edge:circulation.edges) {
            check(edge.length==2 && ids.contains(edge[0]) && ids.contains(edge[1]), "circulation reference");
            if (linked.contains(edge[0]) || linked.contains(edge[1])) {
                linked.add(edge[0]); linked.add(edge[1]);
            }
        }
        check(linked.equals(ids), "disconnected rooms");
        Set<String> functions=new HashSet<>();
        Set<Integer> used=new HashSet<>();
        for (Socket s:sockets) {
            int x=s.at[0],y=s.at[1],z=s.at[2];
            if ("furniture".equals(s.kind) || "loot".equals(s.kind)) {
                check(reached.contains(key(s.approach)) && Math.abs(x-s.approach[0])+Math.abs(z-s.approach[2])==1
                        && s.approach[1]==y && used.add(key(s.at)), "fixture approach");
                if ("loot".equals(s.kind)) {
                    MilitaryLoot.Role.valueOf(s.role);
                    check(stand(x,y,z),"stock volume");
                } else check(solid(x,y,z), "fixture");
            } else {
                check(reached.contains(key(s.at)), "unusable socket "+s.kind);
                if ("service".equals(s.kind)) check(has(s.role) && functions.add(s.role),"service contract");
                functions.add(s.kind);
            }
        }
        check(functions.contains("npc"),"missing NPC station");
        for (String use:new String[]{"housing","recruitment","commerce","administration","weapons","defense","activity","ground"})
            if (has(use)) check(functions.contains(use.equals("housing")?"shelter":use.equals("defense")?"guard":use),
                    "no functional socket for "+use);
        for (Socket s:sockets) if (!"loot".equals(s.kind)) check(!used.contains(key(s.at)) || "furniture".equals(s.kind),"overlapping service");
    }
}
