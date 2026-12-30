"""Continuous, developed surface materials for editable HMG projects."""
from math import pi
from PIL import Image

PALETTE = {
    'steel':'505359','blue':'363841','oxide':'2a2c33','black':'202024',
    'bore':'101115','rubber':'29292c','edge':'71757a','pin':'8b8e8f',
    'parker':'46494e','brass':'997139','walnut':'512e26','birch':'65392a',
    'grip':'29282a','slide':'70747a','inlay':'aca892','bakelite':'562d27',
    'stain':'46231b','grain':'502e23','spring':'505257','crest':'919498'
}
import numpy as np
from scipy.ndimage import gaussian_filter
from scipy.interpolate import RegularGridInterpolator

PALETTE.update(alloy='41474c', walnut='663c28', birch='86542f', slide='525864',
               blue='333941', steel='565a5e', parker='42474a', bakelite='5c3226')


PALETTE.update(enamel='292a30', russet='88401e', honey='9b4a22', cherry='87411d',
               parker='45484b', steel='52575a', oxide='25262b', blue='303137',
               walnut='60331e', birch='89522e', bakelite='5d2e1a')


def material(name,finish,w,h,span,wrap,profile):
    z=np.linspace(0,span,w)[None,:]
    angle=np.linspace(0,2*pi,h)[:,None]
    width=np.linspace(0,wrap,h)[:,None]
    rgb=np.array(list(bytes.fromhex(PALETTE[finish])),dtype=float)+np.zeros((h,w,3))
    edge=np.minimum(z,span-z)
    if profile is True:
        return np.rint(rgb*.895).astype('uint8')
    length,band,normals=profile
    ring=np.concatenate((normals,normals[:,:1,:]),axis=1)
    surface=RegularGridInterpolator((length,band),ring)((z,width))
    normal=surface/np.maximum(1e-9,np.linalg.norm(surface,axis=2,keepdims=True))
    y=normal[:,:,1]
    # Broad reflected sky, dark ground, and the narrow line along a rolling
    # shoulder. All three follow the loft normals, not a noise or scratch mask.
    strength=min(span/.48,wrap/.52,1.)
    def soft_strip(center,spread):
        return np.exp(-((y-center)/spread)**2)
    light=soft_strip(.57,.285)
    contact=np.exp(-edge/.092)
    if finish in ('walnut','birch','grain','stain'):
        # The plies intersect the curved cheek as long tapered ribbons. Avoid
        # rings painted on the broad side grain or a repeated random bitmap.
        stock='stock' in name.lower()
        laminate=finish=='birch'
        lengthwise=z/span
        bend=.74*np.sin(z*.24+angle*2)+.52*np.cos(z*.35-angle)
        cut=(6 if stock else 4 if laminate else 7)*angle+bend
        cut+=.79*np.sin(angle*3-.33*z)+.72*np.sin(.27*z+np.cos(angle)*4)
        curl=.57*np.sin(cut*2+.34*np.sin(.51*z+2*angle))
        slab=np.sin(cut+curl)
        grain=(6.8*slab+2.95*np.sin(2*cut-curl)-4.5*np.maximum(0,slab)**6)
        if not laminate:
            grain*=.63
        varnish=.92-.23*np.cos(z*.35)+.07*np.sin(z*.53)
        rgb+=(grain+5*y-8*contact)[:,:,None]*[1.23,.73,.4]
        rgb+=(varnish*(16*light+22*soft_strip(.44,.121)+8*soft_strip(-.54,.155)))[:,:,None]*[1,.93,.82]
        if stock:
            rgb+=4*np.cos(angle*2+lengthwise*3)[:,:,None]*[1,.61,.19]
    elif finish in ('rubber','grip','black','bakelite'):
        relief=2.5*y+2*light-2.5*contact
        if 'insert' in name.lower():
            teeth=max(1,round(wrap*2))
            relief+=1.7*np.cos(teeth*angle)*np.cos(14*z)
        if finish=='bakelite':
            relief+=8*light+15*soft_strip(.57,.142)+2*np.cos(angle*3+z*.5)
        rgb+=strength*relief[:,:,None]
    elif finish!='bore':
        machined=finish in ('edge','steel','pin','slide','alloy')
        # Rolled steel has a long cool highlight and a dim return underneath.
        # Machined surfaces carry a wider pale reflection. Flat planes stay quiet.
        line=soft_strip(.67,.119 if machined else .103)
        brightness=5.4*y+1.23*np.sin(angle)-2.65*contact
        strength=max(.34,strength)
        glint=light*(18 if machined else 13)+line*(23 if machined else 20)
        glint+=soft_strip(-.61,.153)*(8 if machined else 5)
        if 'curved shell' in name.lower():
            glint+=8*soft_strip(.14,.138)
        if finish=='parker':
            glint*=.65
        rgb+=strength*(brightness[:,:,None]+glint[:,:,None]*[.94,.976,1.0])
    # Low-pass before quantization. Wrap the developed circumference only.
    rgb=gaussian_filter(rgb,(min(2.4,h*.036/wrap),min(3.5,w*.056/span),0),
                        mode=('wrap','reflect','reflect'))
    return np.rint(np.clip(rgb,3,238)).astype('uint8')


def unwrap(rig):
    # Non-overlapping shell and cap islands with a two-texel dilation border.
    density=48 if 'slide' in rig.bones else 22 if 'bolt' in rig.bones else 28
    for size in (2048,4096):
        shelf=[]
        x=y=height=0
        for island in sorted(rig.islands,key=lambda row:-row[4]):
            w,h=[max(4,round(s*density)) for s in island[3:5]]
            if x+w+4>size:
                y+=height
                x=height=0
            if y+h+4>size or w+4>size:
                break
            shelf.append((x+2,y+2,w,h,island))
            x+=w+4
            height=max(height,h+4)
        else:
            break
    if len(shelf)!=len(rig.islands):
        raise ValueError('Insufficient atlas space')
    rig.atlas=Image.new('RGB',(size,size),(29,32,34))
    for x,y,w,h,(name,finish,faces,u,v,cap) in shelf:
        pixels=material(name,finish,w,h,u,v,cap)
        rig.atlas.paste(Image.fromarray(np.pad(pixels,((2,2),(2,2),(0,0)),mode='edge')),(x-2,y-2))
        for face in faces:
            for key,(s,t) in face['uv'].items():
                face['uv'][key]=[round(x+.5+s*(w-1)/u,4),round(y+.5+t*(h-1)/v,4)]
    return size
