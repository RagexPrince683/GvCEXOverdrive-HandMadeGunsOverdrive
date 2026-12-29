"""Section and trim primitives for the three original rigs, in Blockbench project space."""
from math import atan2, degrees, hypot, sin, cos, radians


def line(r, name, metal, width, z0,y0,z1,y1, thickness, x=0, parent='root'):
    length=hypot(z1-z0,y1-y0)
    angle=degrees(atan2(y0-y1,z1-z0))
    y=(y0+y1)/2
    z=(z0+z1)/2
    r.box(name,metal,width,y-thickness/2,y+thickness/2,z-length/2,z+length/2,x,angle,parent)


def barrel(r, name, finish, y, start, end, diameter, x=0, parent='root'):
    # Two interlocking rectangular sections and two narrow shoulders.
    radius=diameter/2
    for i,(w,h) in enumerate([(1,.51),(.51,1),(.83,.83)]):
        r.box(name+str(i),finish,diameter*w,y-h*radius,y+h*radius,start,end,x,parent=parent)


def stud(r,name,finish,y,z,x,diameter,depth=.06,parent='root'):
    d=diameter/2
    for index,(h,w) in enumerate([(1,.58),(.58,1)]):
        r.box(name+str(index),finish,depth,y-d*h,y+d*h,z-d*w,z+d*w,x,parent=parent)


def timber(r, name, wood, stations):
    """Each station records longitudinal position, underside, comb and breadth."""
    for i,((a,lo,hi,width),(b,low,high,w)) in enumerate(zip(stations,stations[1:])):
        tag=name+' '+str(i)
        span=(width+w)/2
        mid=(hi+lo+high+low)/4
        slope=degrees(atan2(lo+hi-low-high,2*(b-a)))
        depth=min(hi-lo,high-low)
        length=hypot(b-a,(lo+hi-low-high)/2)
        z=(a+b)/2
        r.box(tag+' core',wood,span,mid-depth*.385,mid+depth*.385,
              z-length/2-.025,z+length/2+.025,angle=slope)
        for side,mult,edge in [('upper',1,.86),('lower',-1,.82)]:
            start,stop=(hi,high) if mult>0 else (lo,low)
            # Taper the broad faces into the comb rather than exposing a square end.
            for idx,(frac,factor,thick) in enumerate([(.225,.955,.26),(.096,edge,.145),(.034,.62,.068)]):
                line(r,tag+' '+side+str(idx),wood,span*factor,a,start-mult*depth*frac,
                     b,stop-mult*depth*frac,depth*thick)


def sling(r,name,y,z,x):
    stud(r,name+' bush','oxide',y,z,x,.56,.16)
    stud(r,name+' pin','pin',y,z,x*1.055,.28,.16)
    for s in [-1,1]:
        line(r,name+' loop'+str(s),'steel',.14,z+s*.44,y-.18,z+s*.44,y+.32,.13,x*1.115)
    line(r,name+' bail','blue',.14,z-.46,y+.32,z+.46,y+.32,.13,x*1.115)


def guard(r, label, z, y, back, top):
    # Curved corner return and hooked trigger, leaving a real opening.
    for i,(a,b) in enumerate(zip([(back,top),(back+.03,y+.35),(back+.33,y),(z-.45,y),(z-.09,y+.24)],
                                 [(back+.03,y+.35),(back+.33,y),(z-.45,y),(z-.09,y+.24),(z,top)])):
        line(r,label+' bow'+str(i),'blue',.45,*a,*b,.23)
    for i,(a,b) in enumerate(zip([(back+1.44,top),(back+1.58,top-.57),(back+1.42,y+.51)],
                                 [(back+1.58,top-.57),(back+1.42,y+.51),(back+1.18,y+.36)])):
        line(r,label+' shoe'+str(i),'oxide',.29,*a,*b,.205)
