"""Run the actual compiled district classes against an in-memory chunk and registry. No game/bootstrap."""
import argparse
from pathlib import Path
import sys
import subprocess
import tempfile
import os
import json
import gzip
import hashlib
import re
from site_compiler import ASSETS, HERE, tools, publish, compile_site

ROOT = HERE.parents[1]
JAVA = next((ROOT / 'GVC/src/main/java').glob('*/military/BuildingProgram.java')).parent
PKG = JAVA.joinpath('DistrictPlan.java').read_text().split(';')[0].split()[-1]


def bind(folder):
    # The harness shadows engine bindings only. DistrictPlan, Piece, planner, terrain, catalogs,
    # architectural writers and the service application method are the built class files.
    def unit(name, source):
        path = folder / (name + '.java')
        path.write_text(source, encoding='utf8')
    unit('Block', '''package net.minecraft.block;
public class Block {
  public String id;
  static final java.util.Map<String, Block> data = new java.util.HashMap<>();
  public Block(String id){this.id = id;}
  public static Block getBlockFromName(String key){return data.computeIfAbsent(key, Block::new);}
  public boolean isReplaceable(net.minecraft.world.IBlockAccess world,int x,int y,int z){return false;}
  public boolean hasTileEntity(int meta){return id.equals("protected");}
  public net.minecraft.block.material.Material getMaterial(){return null;}
}''')
    unit('Material','package net.minecraft.block.material; public class Material {public static final Material lava=new Material();}')
    fields = set()
    for name in ['DistrictBlocks','BuildingProgram','DistrictEarthworks','SiteBlocks','SettlementDevelopment']:
        fields.update(re.findall(r'\bBlocks\.(\w+)', (JAVA/(name+'.java')).read_text()))
    typed = {'sand':'BlockSand','grass':'BlockGrass','leaves':'BlockLeaves','stone_slab':'BlockSlab'}
    for cls in typed.values():
        unit(cls, 'package net.minecraft.block; public class '+cls+' extends Block {public '+cls+'(String name){super(name);}}')
    unit('Blocks', 'package net.minecraft.init;import net.minecraft.block.*;public class Blocks {\n' +
         ''.join('public static final '+typed.get(s,'Block')+' '+s+'='+
                 ('new '+typed[s]+'("minecraft:'+s+'")' if s in typed else 'Block.getBlockFromName("minecraft:'+s+'")')+';\n'
                 for s in sorted(fields))+'}')
    unit('IBlockAccess','package net.minecraft.world; public interface IBlockAccess {}')
    unit('World','''package net.minecraft.world;
import net.minecraft.block.Block;
public class World implements IBlockAccess {
  public net.minecraft.village.VillageCollection villageCollectionObj;\n  public java.util.Map<String,String> cells=new java.util.TreeMap<>();
  public int getActualHeight(){return 256;}
  public boolean setBlock(int x,int y,int z,Block b,int m,int flags){
    cells.put(x+","+y+","+z, b.id+":"+m); return true;
  }
  public boolean isAirBlock(int x,int y,int z){return !cells.containsKey(x+","+y+","+z)||cells.get(x+","+y+","+z).equals("minecraft:air:0");}
  public net.minecraft.tileentity.TileEntity getTileEntity(int x,int y,int z){return null;}
}''')
    unit('Chunk','''package net.minecraft.world.chunk;
import net.minecraft.block.Block;
public class Chunk {
  public int xPosition,zPosition;
  public Block getBlock(int x,int y,int z){return new Block("natural");}
  public int getBlockMetadata(int x,int y,int z){return 0;}
  public int getHeightValue(int x,int z){return 70;}
  public void setChunkModified(){}
}''')
    unit('TileEntity','package net.minecraft.tileentity; public class TileEntity {}')
    unit('IInventory','package net.minecraft.inventory; public interface IInventory {}')
    unit('ChunkCoordIntPair','''package net.minecraft.world;public class ChunkCoordIntPair {
      public static long chunkXZ2Int(int x,int z){return x&0xffffffffL | ((long)z<<32);}
    }''')
    unit('NBTBase','package net.minecraft.nbt; public class NBTBase {}')
    unit('NBTTagList','''package net.minecraft.nbt;
public class NBTTagList extends NBTBase {
 final java.util.List<NBTTagCompound> l=new java.util.ArrayList<>();
 public void appendTag(NBTBase obj){l.add((NBTTagCompound)obj);}
 public int tagCount(){return l.size();}
 public NBTTagCompound getCompoundTagAt(int i){return l.get(i);}
}''')
    unit('NBTTagCompound','''package net.minecraft.nbt;
public class NBTTagCompound extends NBTBase {
 final java.util.HashMap<String,Object> map=new java.util.HashMap<>();
 public boolean hasKey(String k){return map.containsKey(k);}
 public void setTag(String k,NBTBase v){map.put(k,v);}
 public NBTTagList getTagList(String k,int t){return (NBTTagList)map.getOrDefault(k,new NBTTagList());}
 '''+''.join('public void set'+name+'(String k,'+typ+' v){map.put(k,v);} public '+typ+' get'+name+'(String k){return ('+typ+')map.getOrDefault(k,'+fallback+');}\n' for name,typ,fallback in [
        ('Integer','int','0'),('Long','long','0L'),('Boolean','boolean','false'),('String','String','""'),
        ('IntArray','int[]','new int[0]')])+'}')
    unit('ArchitecturePart','package '+PKG+'; public class ArchitecturePart extends net.minecraft.block.Block {ArchitecturePart(String name){super(name);} static ArchitecturePart lookup(String id){return new ArchitecturePart("gvcmob:"+id);}}')
    unit('MilitaryConfig','package '+PKG+'''; class MilitaryConfig {
        static boolean modularRoads=true,modularDefenses=false,nativeArchitecture=true,modularVariation=true;
        static int modularGrade=6,modularPersonnel=3,modularVehicles=0,modularDensity=100;
        static long excludedFinishes=0;
    }''')
    unit('MilitaryEconomy','package '+PKG+'''; class MilitaryEconomy {
        static java.util.UUID parseUuid(String s){return s.isEmpty()?null:java.util.UUID.fromString(s);}
    }''')
    unit('MilitarySites','package '+PKG+'''; class MilitarySites {
        static final class Definition {String id="offline";}
        static String biome(net.minecraft.world.World world,int x,int z){return "plains";}
        static boolean proceduralAt(net.minecraft.world.World world,int x,int z){return true;}
    }''')
    unit('MilitarySiteLayout','package '+PKG+'''; class MilitarySiteLayout {
      static int rotateX(int x,int z,int t){return t==1?-z:t==2?-x:t==3?z:x;}
      static int rotateZ(int x,int z,int t){return t==1?x:t==2?-z:t==3?-x:z;}
      static boolean vegetation(net.minecraft.world.World w,int x,int y,int z,net.minecraft.block.Block block){return false;}
    }''')
    unit('MilitaryLoot','package '+PKG+'''; class MilitaryLoot {
        enum Role { HOUSEHOLD,TRADE,VALUABLES,SUPPLY,INDUSTRIAL,BARRACKS,ARMORY }
        static class SiteStock {boolean enabled(){return false;}}
    }''')
    unit('MilitaryRelations','package '+PKG+'; class MilitaryRelations {static boolean permanentlyHostile(String s){return false;}}')
    unit('Occupation','package '+PKG+'''; class Occupation {
        int[] roadEntrance={},roadExit={},civilianActivities={},civilianShelters={},developmentCenters={};
        int footprint,modularHousing;
        boolean modularParking;
        java.util.List<int[]> initialDefensivePosts=new java.util.ArrayList<>();
        java.util.Map<String,TraderLocation> people=new java.util.HashMap<>();
        static class TraderLocation {
            int[] at;
            final String key,role;
            TraderLocation(String k,String r){key=k;role=r;}
            void position(int[] point){at=point;}
        }
        java.util.Collection<TraderLocation> traders(){return people.values();}
        TraderLocation trader(String k){return people.get(k);}
        void addTrader(TraderLocation p){people.put(p.key,p);}
        String faction(){return "maritime";}
    }''')
    unit('ArchitectureFurniture','package '+PKG+'; public class ArchitectureFurniture extends net.minecraft.block.Block {ArchitectureFurniture(String name){super(name);}}')
    kinds=dict((name,kind) for kind,name in re.findall(r'static final (Block|ArchitectureFurniture) (\w+) =',(JAVA/'ArchitectureMaterials.java').read_text()))
    unit('ArchitectureMaterials','package '+PKG+';import net.minecraft.block.Block; class ArchitectureMaterials {'+
         ''.join('static final '+kind+' '+name+'=new '+kind+'("'+name+'");\n' for name,kind in kinds.items())+'}')
    unit('MilitaryMaterials','package '+PKG+'; import net.minecraft.block.Block; class MilitaryMaterials {'+
        ''.join('static final Block '+s+'=new Block("'+s+'");\n'for s in set(re.findall(r'MilitaryMaterials\.(\w+)',(JAVA/'BuildingProgram.java').read_text()+(JAVA/'DistrictBlocks.java').read_text())))+'}')
    for n in ('SettlementDevelopment','ModularBuildings'):
        source=(JAVA/(n+'.java')).read_text()
        def enum(name):
            start=source.index('enum '+name+' ')
            q=source.index('{',start)
            d=1
            while d:
                q+=1
                d+=(source[q]=='{')-(source[q]=='}')
            return source[start:q+1]
        if n=='SettlementDevelopment':
            unit(n,'package '+PKG+'; class SettlementDevelopment {'+''.join(enum(t)for t in ['Zone','Grammar','District'])+'''
                 static int detail=2,furnishing=2,landscape=2,earthworkWidth=5,earthworkLimit=10;
                 static class Profile {int family(ModularBuildings.Family f){return 100;}}
            }''')
        else:
            unit(n,'package '+PKG+';import java.util.Locale;class ModularBuildings{'+enum('Family')+'}')
    unit('MilitaryFootprint','package '+PKG+';class MilitaryFootprint {}')
    unit('TradingSettings','package '+PKG+';class TradingSettings {}')
    unit('SiteAcceptance',(HERE/'SiteAcceptance.java').read_text().replace('TEST_PACKAGE',PKG))


def java(args,root):
    bind(root)
    jars=Path.home()/'.gradle/caches/modules-2/files-2.1'
    forge=Path.home()/'.gradle/caches/minecraft/net/minecraftforge/forge'
    signatures=next(p for p in forge.glob('1.7.10-10.13.4.1614-1.7.10/forgeSrc-*.jar') if not p.stem.endswith('-sources'))
    gson=next((jars/'com.google.code.gson/gson').glob('2.2.4/*/gson-2.2.4.jar'))
    entries=[root,ROOT/'GVC/build/classes/java/main',ROOT/'GVC/src/main/resources',gson,signatures]
    if args.candidate:
        entries.insert(1,args.candidate)
    cp=os.pathsep.join(map(str,entries))
    subprocess.run(['javac','-proc:none','-encoding','UTF-8','-cp',cp,'-d',str(root),*sorted(map(str,root.glob('*.java')))],check=True)
    subprocess.run(['java','-ea','-Xverify:all','-Dgvco.architecture.path='+str(args.pilot),'-cp',cp,
                    PKG+'.SiteAcceptance',str(args.out),*args.reviews],check=True)


def catalog(args):
    rows=(args.out/'placements.tsv').read_text().splitlines()[1:]
    ids={(a[0],int(a[1]),int(a[3])) for a in (line.split('\t') for line in rows)}
    assert len(rows)==len(ids) and len(ids)==4*(len(list((ASSETS/'sites').glob('*.gz')))+10)
    lines=['# District architecture - offline catalog','',
           f'{len(rows)} placement comparisons. Each digest covers final XYZ, registry name and metadata, including required air. See placements.tsv.',
           '', 'Ground plans show the y=1 layer. # solid, . required air, ? observed air, blank untouched. Each socket is listed in local XYZ. Front at top.','']
    for folder in (ASSETS/'sites',args.pilot):
        for f in sorted(folder.glob('*.gz')):
            raw=gzip.decompress(f.read_bytes())
            doc=json.loads(raw)
            key=doc['id']
            assert all((key,doc['revision'],n) in ids for n in range(4))
            w,h,d=doc['size']
            cells={}
            for y,z,x,length in doc.get('observed_air',[]):
                for i in range(length):cells[x+i,y,z]='?'
            for x,z,base,runs in doc['columns']:
                for y,length,state in runs:
                    for i in range(length):cells[x,y+i,z]='#' if state else '.'
            lines.extend(['## '+key+' @ '+str(doc['revision']),'',
                          f"{w} x {d} - Y [{doc['min_y']}, {h}) - schema {doc['schema']}",
                          '',', '.join(doc.get('capabilities',[])) or 'Archived pilot - replay only',
                          '', 'SHA-256 '+hashlib.sha256(raw).hexdigest(),'','~~~'])
            for z in range(d):
                lines.append('|'+''.join(cells.get((x,1,z),' ')for x in range(w))+'|')
            lines.extend(['~~~',''])
            lines.extend('- '+r['id']+' - '+r['purpose'] for r in doc['rooms'])
            lines.append('')
            lines.extend('- '+q['kind']+' '+str(q.get('role',''))+' '+str(q['at']) for q in doc['sockets'])
            lines.append('')
    lines.extend(['## Evidence totals',''])
    for schema in ['1','2']:
        selected=[line.split('\t') for line in rows if line.split('\t')[2:4]==[schema,'0']]
        lines.append(f"- Schema {schema} covers {len(selected)} sites, {sum(int(x[4]) for x in selected)} cells and {sum(int(x[5]) for x in selected)} room records per orientation.")
    (args.out/'Catalog.md').write_text('\n'.join(lines),encoding='utf8')


if __name__=='__main__':
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('kit',type=Path)
    parser.add_argument('pilot',type=Path)
    parser.add_argument('out',type=Path)
    parser.add_argument('--reviews',nargs='+',default=[],metavar='ID@REVISION',
                        help='Only check these external revisions against the compiled site writer')
    parser.add_argument('--archive',action='store_true',help='Verify a withdrawn release, including save pin replay')
    parser.add_argument('--scene',metavar='ID@REVISION',help='Resolve and export an archived or staged civic address offline')
    parser.add_argument('--production',action='store_true',
                        help='Use the bundled catalog and check settlement schedules and production revisions')
    parser.add_argument('--candidate',type=Path,
                        help='Stage a complete resources root for offline schedule checks only')
    # Scene selection is confined to the harness. It cannot publish an address.
    args=parser.parse_args()
    if args.scene or args.archive:
        if args.candidate or args.production or args.reviews or args.archive and args.scene:
            parser.error("Use one distinct catalog mode")
        args.out.mkdir(parents=True,exist_ok=True)
        args.out=args.out.resolve()
        args.pilot=args.pilot.resolve()
        args.pilot.mkdir(parents=True,exist_ok=True)
        args.reviews=["--scene",args.scene] if args.scene else ["--archive"]
        with tempfile.TemporaryDirectory() as work:
            java(args,Path(work))
        sys.exit(0)
    if args.candidate:
        staged=args.candidate/'assets'/ASSETS.parent.name/'architecture'/'sites'
        if not args.production or not all((staged/name).is_file() for name in ('manifest.txt','programs.json')):
            parser.error('--candidate requires --production and staged catalog resources')
    args.out.mkdir(parents=True,exist_ok=True)
    args.out=args.out.resolve()
    binding=tools(args.kit)
    if args.production:
        if args.reviews:
            parser.error('Use separate runs for production and staged reviews')
        with tempfile.TemporaryDirectory() as work:
            root=Path(work)
            args.pilot=root/'isolated'
            args.pilot.mkdir()
            args.reviews=['--production']
            java(args,root)
        sys.exit(0)
    if args.reviews:
        args.pilot=args.pilot.resolve()
        for key in args.reviews:
            if not re.fullmatch(r'[a-z][a-z0-9_.-]{0,79}@[1-9][0-9]*',key) or not (args.pilot/(key+'.gvca.json.gz')).is_file():
                parser.error('Missing external review package '+key)
        with tempfile.TemporaryDirectory() as work:
            java(args,Path(work))
        sys.exit(0)
    from _tools.structurekit.gvco_architecture import PLANS,author
    with tempfile.TemporaryDirectory() as folder:
        work=Path(folder)
        args.pilot=args.pilot.resolve()
        assert len(list(args.pilot.glob('*.gvca.json.gz')))==10
        for plan in PLANS:
            shape,payload,_=author(plan)
            original=binding[1].read(next(args.pilot.glob(plan.id+'@*.gz')))
            assert dict(binding[1].writes(payload))==dict(binding[1].writes(original))
            print("Archived writes",plan.id,len(dict(binding[1].writes(original))))
        from site_examples import corpus
        for design in corpus(binding):
            path,digest=publish(design,work)
            assert gzip.decompress((work/path).read_bytes())==gzip.decompress((ASSETS/'sites'/path).read_bytes()),path
        java(args,work)
        print("Compiled corpus matches bundled packages")
        catalog(args)
