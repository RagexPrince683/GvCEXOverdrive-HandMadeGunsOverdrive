'Build the shared 1.7.10 architectural catalog and its original tileable textures.'
import json
import random
from pathlib import Path
from PIL import Image

ROOT=Path(__file__).resolve().parents[2]/'GVC/src/main/resources/assets/gvcmob'
OUT=ROOT/'architecture'
TEX=ROOT/'textures/blocks/architecture'
OUT.mkdir(exist_ok=True)
TEX.mkdir(parents=True,exist_ok=True)
materials={}
families=[]


def finish(name, color, pattern):
    # Native 16px repeating courses with a material-specific grain.
    randomizer=random.Random(name)
    value=bytes.fromhex(color)
    def shade(delta):
        return tuple(max(0,min(255,n+delta)) for n in value)
    image=Image.new('RGBA',(16,16))
    pixels=image.load()
    for y in range(16):
        for x in range(16):
            delta=randomizer.randrange(-8,9)
            if pattern in ('brick','ashlar','tile'):
                height={'brick':4,'ashlar':8,'tile':4}[pattern]
                width=8 if height==4 else 16
                course=y//height
                if not (y%height) or not ((x+course*(width//2))%width):
                    delta= -31 if pattern!='brick' else 35
                else:
                    delta+= (course%3)*4-5 + (8 if y%height==1 else 0)
            elif pattern in ('wood','siding'):
                delta+=(-26 if not y%4 else 8 if y%4==1 else 0)
                if pattern=='wood' and (x+y*5)%11<3:
                    delta-=8
            elif pattern=='steel':
                delta+=(-31,-9,16,3)[x%4]
            elif pattern=='panel':
                if x in (0,15) or y in (0,15):
                    delta=-22 if x==0 or y==0 else 11
                elif x in (2,13) and y in (2,13):
                    delta=-33
            elif pattern=='glass':
                if min(x,y,15-x,15-y)>0 and (x+y)%13 not in (0,1):
                    pixels[x,y]=(0,0,0,0)
                    continue
                delta=17
            pixels[x,y]=(*shade(delta),255)
    image.save(TEX/('part_'+name+'.png'))
    materials[name]={'texture':'gvcmob:architecture/part_'+name,'cutout':pattern=='glass',
                     'substance':'wood' if pattern in ('wood','siding') else 'iron' if pattern in ('panel','steel') else 'rock'}


for pattern,spec in {
    'brick':'red_brick:964c3b brown_brick:69443d works_brick:965e49 nether_masonry:482632',
    'ashlar':'dressed_stone:cdc3ac limestone:e1d3b0 rough_stone:a79c81 basalt:45454b red_sandstone:b6653a blackstone:322c37',
    'mineral':'precast:aeafa9 render:e6ddca weathered:c9bca5 adobe:c79d72 polished:ded7c7 reinforced:84888a pale_plaster:f4eddb light_concrete:d8d5cd',
    'panel':'steel:778795 blue_steel:4d687a iron:38383e ironwork:272b30 concrete_panel:adb1b2 brass:b48a45',
    'wood':'timber:855133 painted:ece2c5 lacquer:7b3024 bamboo:b39c61 tropical:9f673a fungal:663c51',
    'siding':'weatherboard:decf9d',
    'steel':'zinc:909b9a cladding:576673 scorched:544249',
    'tile':'slate:454e5d ceramic:313942 terracotta:aa5130 clay:8b4937',
    'glass':'clear:bcdbe7 tinted:6c9dad'
}.items():
    for token in spec.split():
        finish(*token.split(':'),pattern)

stone='dressed_stone limestone precast basalt'
wood='timber painted lacquer tropical'
metal='steel blue_steel iron ironwork'
roof='slate ceramic terracotta zinc'
frame='painted timber lacquer steel'
wall='red_brick rough_stone render nether_masonry'
pave='dressed_stone limestone basalt reinforced'


def box(a,b,c,d,e,f,tex=0,collision=1):
    assert 0<=a<d<=16 and 0<=b<e<=16 and 0<=c<f<=16
    return [a,b,c,d,e,f,tex,collision]


def add(name, finishes, parts, *, link=None, moving=None, glass=None, placement='face', group='masonry'):
    choices=finishes.split()
    assert len(choices)==4 and set(choices)<=materials.keys()
    family=dict(id='arch_'+name,shape=name,materials=choices,boxes=parts,category=group,
                placement=placement,connection=link or 'none',functional=bool(moving),
                trim=glass or '',opacity=0,shading='ambient',render='cutout' if glass else 'solid')
    if moving:
        family['open']=moving
    families.append(family)


# All finish stock banks precede shape groups for crafting.
for index in range(0,len(materials),16):
    names=list(materials)[index:index+16]
    families.append(dict(id='arch_stock_'+str(index//16),shape='stock',materials=names,
                         boxes=[box(0,0,0,16,16,16)],category='stock',placement='fixed',
                         connection='none',functional=False,trim='',opacity=15,shading='ambient',render='solid'))

add('stair',stone,[box(0,0,0,16,8,16),box(0,8,8,16,16,16)])
add('slab',stone,[box(0,0,0,16,8,16)])
add('ceiling',stone,[box(0,13,0,16,16,16)])
add('leaf',wall,[box(0,0,0,16,16,8)])
add('lining','render adobe weathered pale_plaster',[box(0,0,14,16,16,16)])
add('wall',wall,[box(4,0,4,12,16,12)],link='wall')
add('column',stone,[box(3,0,3,13,16,13)])
add('pilaster',stone,[box(4,0,5,12,16,16)])
add('base',stone,[box(0,0,0,16,4,16),box(2,4,2,14,8,14),box(3,8,3,13,16,13)])
add('capital',stone,[box(3,0,3,13,8,13),box(2,8,2,14,12,14),box(0,12,0,16,16,16)])
add('molding',stone,[box(0,0,10,16,3,16),box(0,3,12,16,6,16)])
add('cornice',stone,[box(0,0,12,16,6,16),box(0,6,12,16,10,16),box(0,10,8,16,13,16),box(0,13,4,16,16,16)])
add('return',stone,[box(0,8,10,16,16,16),box(10,8,0,16,16,10),box(0,12,6,10,16,10),box(6,12,0,10,16,6)])
add('arch_left',stone,[box(0,0,6,3,16,16),box(3,6,6,6,16,16),box(6,10,6,10,16,16),box(10,13,6,16,16,16)])
add('arch_right',stone,[box(13,0,6,16,16,16),box(10,6,6,13,16,16),box(6,10,6,10,16,16),box(0,13,6,6,16,16)])
add('sill',stone,[box(0,0,8,16,5,16),box(0,5,3,16,8,16)])
add('lintel',stone,[box(0,8,7,16,14,16),box(0,14,4,16,16,16)])
add('curb',pave,[box(0,0,6,16,4,16)])
add('paver',pave,[box(0,0,0,16,2,16)])
add('retaining',pave,[box(0,0,4,16,5,16),box(0,5,7,16,16,16)])
add('parapet',stone,[box(0,0,5,16,10,12),box(0,10,3,16,13,14)])
add('baluster',stone,[box(0,0,5,16,3,13),box(0,13,5,16,16,13)]+[box(x,3,7,x+3,13,11) for x in [2,10]])
for name,parts in {
    'beam':[box(0,8,4,16,16,12)], 'post':[box(5,0,5,11,16,11)],
    'edge_post':[box(0,0,10,5,16,16)],'panel':[box(0,0,12,16,16,16)],
    'underside':[box(0,13,0,16,16,16)],'shutter':[box(0,0,4,5,16,7),box(11,0,4,16,16,7)],
    'bracket':[box(5,0,12,11,16,16),box(5,6,8,11,12,12),box(5,12,1,11,16,12)],
    'brace':[box(4,0,10,12,8,16)],'verge':[box(0,10,6,16,16,16),box(0,6,11,16,10,16)],
    'canopy':[box(0,13,0,16,16,16),box(0,9,0,16,13,2)]
}.items():
    add(name,wood,parts,group='timber')
add('trapdoor',wood,[box(0,0,0,16,3,16)],moving=[box(0,0,0,16,16,3)],group='timber')
add('fence',wood,[box(6,0,6,10,16,10)],link='fence',group='timber')
add('gate',wood,[box(0,0,7,16,16,9)],moving=[box(0,0,0,2,16,16)],group='timber')
add('door',frame,[box(0,0,6,16,16,9)],moving=[box(0,0,0,3,16,16)],group='timber')
add('grille','ironwork iron brass scorched',[box(x,0,8,x+2,16,10) for x in (1,7,13)]+[box(0,7,7,16,9,10)],group='metal')
add('screen','bamboo brass timber fungal',[box(x,0,8,x+2,16,10) for x in (0,7,14)]+[box(0,y,5,16,y+2,8) for y in (2,7,12)],group='timber')
add('rail',metal,[box(7,0,7,9,16,9)],link='rail',group='metal')
add('girder',metal,[box(4,0,3,12,2,13),box(7,2,3,9,14,13),box(4,14,3,12,16,13)],group='metal')
add('cladding','concrete_panel steel cladding weatherboard',[box(0,0,13,16,16,16)],group='metal')
add('concrete','precast reinforced light_concrete concrete_panel',[box(0,0,9,16,16,16)],group='metal')
add('louver',metal,[box(0,y,8,16,y+2,15) for y in (0,4,8,12)]+[box(0,0,15,16,16,16)],group='metal')
add('vent',metal,[box(0,0,10,16,16,16)]+[box(1,y,7,15,y+1,10) for y in (2,5,8,11,14)],group='metal')
add('roller',metal,[box(0,0,8,16,16,11)],moving=[box(0,14,6,16,16,12,0,0)],group='metal')
add('pane','clear tinted clear tinted',[box(7,0,7,9,16,9)],link='pane',glass='clear',group='glazing')
for name,depth,material in [('window',11,'clear'),('display',7,'clear'),('curtain',9,'tinted')]:
    parts=[box(0,0,depth-3,2,16,depth+2),box(14,0,depth-3,16,16,depth+2),
           box(2,14,depth-3,14,16,depth+2),box(2,0,depth-4,14,2,depth+2),
           box(2,2,depth,14,14,depth+1,1)]
    if name=='window':
        parts.extend([box(0,0,1,16,2,depth-3),box(0,14,4,16,16,depth-3),
                      box(7,2,depth-2,9,14,depth),box(1,2,5,2,14,depth-3),box(14,2,5,15,14,depth-3)])
    if name=='display':
        parts.extend([box(2,8,depth-2,14,9,depth)])
    add(name,frame,parts,glass=material,group='glazing')


def profile(name, heights):
    add(name,roof,[box(0,0,i*4,16,y,i*4+4) for i,y in enumerate(heights)],group='roof')


profile('slope',[4,8,12,16])
profile('low_pitch',[2,4,6,8])
profile('steep',[4,9,14,16])
profile('swept',[6,5,8,14])
profile('ridge',[8,12,12,8])
profile('valley',[14,8,8,14])
profile('eave',[3,4,6,8])
for name,levels in [('hip',[[4,4,4,4],[4,8,8,8],[4,8,12,12],[4,8,12,16]]),
                    ('inside_corner',[[4,8,12,16],[8,8,12,16],[12,12,12,16],[16,16,16,16]])]:
    add(name,roof,[box(i*4,0,j*4,i*4+4,v,j*4+4) for j,row in enumerate(levels) for i,v in enumerate(row)],group='roof')
add('seam','zinc steel cladding scorched',[box(0,0,0,16,3,16)]+[box(x,3,0,x+1,5,16) for x in (1,8,15)],group='roof')
add('barrel_rib',roof,[box(0,0,z,16,y,z+4) for z,y in [(0,7),(4,11),(8,13),(12,14)]],group='roof')
add('roof_plate',roof,[box(0,0,0,16,16,16)],group='roof')
add('hip_cap',roof,[box(i*4,0,i*4,i*4+4,i*3+4,i*4+4) for i in range(4)],group='roof')

# Role slots index the material list of the requested geometry. Never reorder shipped slots.
palettes={}
def architecture_styles():
    program=next((ROOT.parents[2]/"java").glob("*/military/BuildingProgram.java")).read_text()
    names=program.split("enum Tradition {")[1].split(";")[0]
    return [name.strip().lower() for name in names.split(",")[1:]]


styles=architecture_styles()
walls='red_brick concrete_panel render pale_plaster limestone weathered rough_stone reinforced nether_masonry red_sandstone light_concrete'.split()
roofs='slate zinc slate ceramic ceramic terracotta zinc zinc ceramic zinc terracotta'.split()
for i,style in enumerate(styles):
    palettes[style]=dict(structural_wall=walls[i],foundation=stone.split()[[0,2,0,3,1,0,1,2,3,1,2][i]],
                         frame=frame.split()[[0,3,1,2,0,1,1,3,3,1,1][i]],
                         roof=roofs[i],wood=wood.split()[[1,0,0,2,1,0,0,1,2,0,3][i]],
                         metal=metal.split()[[3,1,0,2,3,3,2,0,2,0,0][i]],
                         interior='pale_plaster',street=pave.split()[[0,3,0,2,1,0,1,3,2,0,1][i]])

# The common table contains canonical models for all 1.7.10 orientations.
# Rotate only here; both the renderer and the inspector consume these exact integers.
def rotate(b):
    x,y,z,u,v,w,*flags=b
    return [16-w,y,x,16-z,v,u,*flags]


def model(parts):
    result=[]
    for turn in range(4):
        result.append(parts)
        parts=[rotate(b) for b in parts]
    return result


links={'wall':[box(5,0,0,11,14,4)],'fence':[box(7,y,0,9,y+3,6) for y in (4,11)],
       'rail':[box(7,12,0,9,16,7),box(7,4,0,9,6,7)],'pane':[box(7,0,0,9,16,7)]}
for family in families:
    family['registry']='GVCMob:'+family['id']
    family['models']=model(family.pop('boxes'))
    if family['shape']=='pane':
        family['materials']=['clear','tinted']
    if family['functional']:
        family['models']=family['models'][:2]+model(family.pop('open'))[:2]
    if family['connection']!='none':
        family['arms']=model(links[family['connection']])
    if family['shape']=='stock' and any(materials[n]['cutout'] for n in family['materials']):
        family['opacity']=0
        family['render']='cutout'
    family['states']=[dict(meta=n,material=material,pose=n&3 if family['shape']!='stock' else 0,
                           opened=family['functional'] and bool(n&2))
                      for i,material in enumerate(family['materials'])
                      for n in ([i] if family['shape']=='stock' else range(4*i,4*i+4))]

catalog=dict(schema=1,unit=16,axis=['north','east','south','west'],
             cuboid=['x0','y0','z0','x1','y1','z1','textureIndex','collision'],
             selection='union of model parts',connection='arms for same connection group or solid adjacent cube, NESW bits 1,2,4,8',
             material=materials,families=families,palettes=palettes)
(OUT/'catalog.json').write_text(json.dumps(catalog,separators=(',',':'))+'\n')
lang=ROOT/'lang/en_US.lang'
existing=lang.read_text(encoding='utf8').split('# Native architectural components')[0].rstrip()
labels=['# Native architectural components']
for family in families:
    for mat in family['materials']:
        title=(mat+' '+('block' if family['shape']=='stock' else family['shape'])).replace('_',' ').title()
        labels.append('tile.gvc.'+family['id']+'.'+mat+'.name='+title)
lang.write_text(existing+'\n\n'+'\n'.join(labels)+'\n',encoding='utf8')
print(len(families),'IDs;',len(materials),'finishes;',len(labels)-1,'items')
