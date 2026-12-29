"""Per-face pixel artwork, packed after the project geometry has been authored."""
from math import sin, cos, pi
from PIL import Image

PALETTE = {
    'steel':'505359','blue':'363841','oxide':'2a2c33','black':'202024',
    'bore':'101115','rubber':'29292c','edge':'71757a','pin':'8b8e8f',
    'parker':'46494e','brass':'997139','walnut':'512e26','birch':'65392a',
    'grip':'29282a','slide':'70747a','inlay':'aca892','bakelite':'562d27',
    'stain':'46231b','grain':'502e23','spring':'505257','crest':'919498'
}
AXES = dict(east=(2,1),west=(2,1),up=(2,0),down=(2,0),south=(0,1),north=(0,1))


def paint(rig,cube,side,finish,width,height):
    rgb=bytes.fromhex(PALETTE[finish])
    rng=rig.rng
    wood=finish in ('walnut','birch','bakelite','stain','grain')
    grain_phase=rng.uniform(0,5)
    shade={'east':-2,'west':0,'up':16,'down':-15,'south':-7,'north':-9}[side]
    bottom,top=cube['from'][1],cube['to'][1]
    start,end=cube['from'][2],cube['to'][2]
    color=rig.atlas.load()
    part=cube['name']
    for y in range(height):
        v=(y+.5)/height
        line=rng.choice([-2,-1,0,0,1,2])
        for x in range(width):
            u=(x+.5)/width
            z=start+(end-start)*(1-u if side=='west' else u)
            level=top-(top-bottom)*v
            noise=rng.randrange(-2,3)
            edge=min(x,width-x-1,y,height-y-1)
            light=shade+line+noise
            if wood:
                # Keep long, irregular grain lines continuous across adjacent stock stations.
                wave=level+.07*sin(z*.71+level*.43)+.145*cos(z*.23-level*.9)
                growth=sin(wave*8.7+.48*sin(wave*4.3+z*.31))
                light+=int(growth*3+sin(wave*19)*2+sin(z*.33+wave)*5)
                light-=6 if growth<-.88 else 0
                if 'laminate' in part or 'oiled' in part:
                    # Dark oil penetration at the heel and in the wrist, with a rubbed cheek rest.
                    light+=round(7*cos(z*.42+.18*level)-6*cos(level*1.15))
                    if 'lower' in part:
                        light-=8
                    elif 'upper' in part:
                        light+=7
                    if 'core' in part and side in ('east','west'):
                        light-=12 if level<bottom+.2 else 0
                elif 'lower' in part and side in ('east','west'):
                    light-=6 if .25<v<.65 else 0
                light+=int(8*(1-v)-9*v)
                if side in ('north','south'):
                    light-=6
                if edge==0 and rng.random()<.19:
                    light+=6
            elif finish=='grip':
                if min(x,y,width-x-1,height-y-1)>0:
                    light+=(-9,1,8,-5)[(x%2)*2+y%2]
                else:
                    light+=5
            elif finish!='bore':
                light+=round(4*cos(v*pi)+2*sin(u*6+grain_phase))
                if y==0:
                    light+=rng.choice([9,10,13,14])
                if y==height-1 and height>1:
                    light-=11
                if width>=5 and (x==0 or x==width-1):
                    light+=5 if x==0 else -7
                if width>6 and height>3 and edge==0 and rng.random()<.065:
                    light+=rng.randint(8,22)
                if 'flute' in part or 'recess' in part:
                    light-=9 if v<.4 else 1
                if 'band' in part or 'collar' in part:
                    light+=7 if x==1 else -5 if x==2 else 0
                # Protect panel flats from speckle. Bake contact at the rail, stock socket and grip.
                if side in ('east','west'):
                    if 'slide flats' in part:
                        light+=round(5-12*v)
                        if y==height-2:
                            light-=6
                    if 'shell' in part or 'receiver wall' in part:
                        if level>6.9:
                            light-=12
                        if 7.1<z<10.6 and level<5.04:
                            light-=12
                    if 'sight' in part or 'blade' in part:
                        light-=4
                    if 'curve' in part and 0<x<width-1:
                        light+=int(4*sin(u*24)-6)
            if finish=='bore':
                light=noise
            color[rig.x+x,rig.y+y]=tuple(max(0,min(255,channel+light)) for channel in rgb)+(255,)


def unwrap(rig):
    # Sort by face height to avoid long rows of empty pixels beside small controls.
    surfaces=[]
    density=10 if 'slide' in rig.bones else 4 if 'carrier' in rig.bones else 3
    for cube in rig.elements:
        dims=[max(1,round((b-a)*density)) for a,b in zip(cube['from'],cube['to'])]
        for face,(i,j) in AXES.items():
            surfaces.append((dims[j],dims[i],cube,face))
    surfaces.sort(key=lambda s:(-s[0],-s[1]))
    for size in (256,512,1024):
        x=y=height=0
        rectangles=[]
        for h,w,cube,side in surfaces:
            if w>size:
                break
            if x+w>size:
                y+=height
                x=height=0
            if y+h>size:
                break
            rectangles.append((x,y,w,h,cube,side))
            x+=w
            height=max(height,h)
        if len(rectangles)==len(surfaces):
            break
    else:
        raise ValueError('Texture overflow')
    rig.atlas=Image.new('RGBA',(size,size))
    for x,y,w,h,cube,side in rectangles:
        rig.x,rig.y=x,y
        finish=cube['finish']
        paint(rig,cube,side,finish,w,h)
        cube['faces'][side]=dict(uv=[x,y,x+w,y+h],texture=0)
    for cube in rig.elements:
        del cube['finish']
    return size
