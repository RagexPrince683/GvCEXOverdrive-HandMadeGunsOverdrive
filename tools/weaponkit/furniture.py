"""Original station drawings in the accepted HMG camera and wrist frame."""
import numpy as np
from scipy.interpolate import PchipInterpolator
from math import sin, cos, pi, sqrt, radians
from profiles import body, fastener, guard, loft, loop, oval, ribbon, rounded, sling, strip, turned, wood


def rail(r,name,finish,w,lo,hi,a,b,x=0,parent='root',radius=.07):
    lip=min(radius,(hi-lo)*.22,w*.22,(b-a)*.22)
    def section(width,height,z):
        return rounded(width,height,min(width,height)*.19 if radius>.1 else lip,4)
    body(r,name,finish,[(a,lo+lip,hi-lip,w-2*lip),(a+lip,lo,hi,w),
                         (b-lip,lo,hi,w),(b,lo+lip,hi-lip,w-2*lip)],section,x,parent)


def grip(r,name,finish,stations):
    # Model the web and the palm swell from transverse sections, +Z cross -X = -Y.
    curve=PchipInterpolator([v[0] for v in stations],[v[1:] for v in stations])
    rings=[]
    for y in np.linspace(stations[0][0],stations[-1][0],26):
        rear,front,width=curve(y)
        rings.append([(u,y,(rear+front)*.5-v) for u,v in oval(width,front-rear,44,.71)])
    loft(r,name,finish,rings)





def mauser(r):
    r.bone('bolt',[0,6.37,5.1])
    r.bone('round',[0,6,9])
    # Separate longitudinal stations control cast, comb, swept wrist and finger groove.
    stations=[(-17.86,-4.44,2.18,2.59),(-16.9,-4.27,2.27,2.64),(-10.11,-1.35,3.22,2.54),
         (-7.08,-.18,3.66,2.43),(-6.17,.46,3.78,2.25),(-5.54,.98,3.77,2.04),(-5.04,1.37,3.71,1.89),
         (-3.92,1.68,3.96,1.83),(-3.01,1.52,4.47,1.93),(-1.41,1.89,5.52,2.05),
         (.22,2.32,5.85,2.28),(2.53,2.64,5.96,2.37),(6.51,2.65,5.96,2.52),
         (15.68,2.75,5.97,2.48),(24.61,3.12,5.98,2.23),(28.4,3.35,5.98,2.16),
         (31.21,3.49,5.98,2.13),(38.64,3.84,5.97,2),(43.34,4.23,5.97,1.82)]
    def section(w,h,z):
        from math import exp
        ring=[]
        for u,v in oval(w,h,56,.74):
            side=v/h
            recess=.142*exp(-((side-.114)/.102)**2-((z-21)/5.25)**6)
            comb=.33*max(side,0)*min(1,max(0,-z/4))
            ring.append((u*(1-comb-recess),v))
        return ring
    body(r,'One piece walnut stock','walnut',stations,section,steps=4)
    wood(r,'Checkered buttplate','steel',[(-18.21,-4.26,2.09,2.31),(-18.12,-4.46,2.24,2.61),(-17.84,-4.44,2.2,2.61)])
    wood(r,'Upper forestock','walnut',[(22.88,5.93,7.05,1.96),(28.51,5.93,7.2,1.98),
          (37.48,5.91,6.99,1.78),(39.14,5.92,6.74,1.63)])
    for s in [-1,1]:
        fastener(r,'Sling well '+str(s),'steel',.62,-12.04,1.23*s,1.52,.17)
        fastener(r,'Sling inset '+str(s),'oxide',.62,-12.04,1.32*s,.94,.09)
        fastener(r,'Recoil lug '+str(s),'blue',3.71,4.86,1.2*s,.51,.17)
        fastener(r,'Bolt release '+str(s),'steel',4.74,12.96,1.24*s,.74,.18)
    rail(r,'Lower plate','blue',1.58,2.38,2.69,1.51,13.71)
    rail(r,'Hinged base','steel',1.24,2.23,2.4,6.19,12.35)
    guard(r,'Guard',6.21,.72,2.18,2.56)
    for name,y,z,end,d in [('Barrel',6.39,15.75,52.22,1.22),('Breech',6.39,16.12,22.94,1.61),
            ('Crown',6.39,51.87,52.31,1.26),('Protector seat',6.4,48.56,50.44,1.42),
            ('Bridge',6.38,3.28,6.19,1.97),('Receiver ring',6.38,12.27,16.27,2.13),
            ('Collar',6.38,15.52,16.56,2.28),('Rod',4.04,42.29,49.11,.27),
            ('Bore',6.39,52.31,52.35,.7)]:
        turned(r,name,'bore' if name=='Bore' else 'blue',y,z,end,d)
    for i,(z,length,y,w) in enumerate([(29.8,1.17,3.24,2.32),(38.11,.81,3.75,2.1),(41.65,1.46,3.98,2)]):
        body(r,'Drawn band '+str(i),'parker',[(z,y+.04,7.18,w-.08),(z+.07,y,7.26,w),
            (z+length-.07,y,7.26,w),(z+length,y+.04,7.18,w-.08)],lambda a,b,z:oval(a,b,40,.72))
        for side in [-1,1]:
            fastener(r,f'Band pin {i} {side}','oxide',y+.51,z+length/2,side*w*.482,.26)
    sling(r,'Loop',4.88,30.38,1.17)
    rail(r,'Bayonet lug','steel',.86,4.48,5.82,43.08,46.66)
    rail(r,'Leaf bed','oxide',1.44,6.96,7.73,16.36,23.15)
    strip(r,'Rear ramp','blue',1.14,16.5,8.43,22.7,7.76,.27)
    rail(r,'Elevation slider','parker',1.55,7.63,8.35,19.8,20.88)
    turned(r,'Tangent pin','steel',7.96,-.86,.86,.41,20.36,axis=0)
    rail(r,'Graduated groove','bore',.36,8.27,8.42,16.89,17.56)
    for s in [-1,1]:
        strip(r,'Wrist seam '+str(s),'grain',.046,-4.01,3.26,-1.61,4.52,.09,.87*s)
        strip(r,'Fore-end groove '+str(s),'grain',.078,16.74,4.69,24.71,4.88,.185,1.083*s)
        fastener(r,'Band spring '+str(s),'steel',4.95,39.63,.949*s,.32,.11)
    for s in [-1,1]:
        rail(r,'Rear notch '+str(s),'oxide',.35,8.27,8.68,16.57,17.11,.37*s)
        for i in range(8):
            y=8.52-i*.062
            strip(r,f'Index {s} {i}','pin',.23,17.21+i*.56,y,17.3+i*.56,y-.01,.046,.29*s)
    rail(r,'Dovetail','parker',1.41,7.12,7.59,48.42,50.39)
    rail(r,'Blade','blue',.22,7.79,8.55,49.18,49.81)
    loop(r,'Sight hood','blue',8.21,49.53,.77,.96,1.16,.15)
    rail(r,'Bolt guide','bore',1.52,5.8,6.1,6.15,12.29)
    rail(r,'Bridge rail','steel',.33,5.96,6.57,5.82,12.43,.81)
    rail(r,'Bolt stop','blue',.35,5.72,6.89,2.42,5.38,1.06)
    for name,y,z,end,d in [('Bolt',6.45,2.64,12.45,1.25),('Shroud',6.37,.94,3.52,1.48),('Striker',6.37,-.28,1.72,.83)]:
        turned(r,name,'edge' if name=='Bolt' else 'blue',y,z,end,d,parent='bolt')
    rail(r,'Extractor','steel',.17,6.45,6.84,4.63,12.28,-.62,'bolt')
    strip(r,'Safety wing','parker',.41,.75,7.35,2.38,7.35,.73,parent='bolt')
    rings=[]
    for t in np.linspace(0,1,24):
        a=t*pi/2
        rings.append([(-.4-(1.6+u)*sin(a),4.99+(1.55+u)*cos(a),3.46-v) for u,v in oval(.66,.69,28)])
    loft(r,'Bent handle','steel',rings,'bolt')
    turned(r,'Shroud button','steel',6.37,-.57,.18,.56,parent='bolt')
    turned(r,'Cocking recess','bore',6.37,-.58,-.57,.31,parent='bolt')
    rail(r,'Recoil shoulder','parker',1.66,6.03,6.51,5.78,12.36)
    turned(r,'Stem','blue',-2,3.41,5.04,.57,3.46,'bolt',1)
    bulb=[]
    for a in np.linspace(-1.45,1.45,25):
        bulb.append([(-2+.67*sin(a),3.46+u,3.46+v) for u,v in oval(1.22*cos(a),1.22*cos(a),36)])
    loft(r,'Polished knob','steel',bulb,'bolt')
    turned(r,'Loose brass','brass',5.43,7.19,11.09,.58,parent='round')
    turned(r,'Loose tip','walnut',5.43,11.08,12.12,.37,parent='round')


def pistol(r):
    r.bone('slide',[0,3.8,0])
    r.bone('hammer',[0,3,-3.8])
    r.bone('magazine',[0,-2,-3])
    def upper(w,h,z):
        # Broad flats, relieved shoulders and a radiused transition into the top rib.
        points=[(.456,-.5),(.49,-.48),(.5,-.444),(.5,.145),(.498,.184),(.487,.21),
                (.39,.416),(.372,.443),(.351,.464),(.318,.482),(.272,.495),(.192,.5)]
        return [(x*w,y*h) for x,y in points+[(-x,y) for x,y in reversed(points)]]
    body(r,'Machined slide','slide',[(-4.29,3.29,4.34,1.13),(-4.25,3.23,4.44,1.28),
          (-4.16,3.21,4.51,1.35),(-3.84,3.21,4.51,1.35),(-.62,3.21,4.51,1.35),
          (1.46,3.21,4.51,1.35),(4.92,3.21,4.51,1.35),(5.21,3.23,4.48,1.31),
          (5.3,3.29,4.41,1.2)],upper,parent='slide',steps=2)
    body(r,'Forged frame','alloy',[(-4.97,2.64,2.82,.52),(-4.73,2.51,2.92,.94),
        (-4.29,2.28,3.17,1.19),(-3.7,2.21,3.2,1.26),(-1,2.19,3.2,1.27),
        (1.3,2.27,3.2,1.24),(2.16,2.38,3.2,1.13),(4.94,2.42,3.2,1.09),
        (5.15,2.51,3.16,1.01)],lambda w,h,z:rounded(w,h,.14),steps=3)
    grip(r,'Moulded panels','grip',[(-2.44,-5.02,-1.92,1.31),(-2.19,-5.13,-1.82,1.56),
        (-1.4,-4.85,-1.45,1.63),(.32,-4.41,-.99,1.59),(1.31,-4.25,-.71,1.53),
        (1.94,-4.43,-.53,1.39),(2.32,-4.23,-.51,1.22)])
    for s in (-1,1):
        x=.77*s
        strip(r,'Checkered insert '+str(s),'rubber',.089,-3.53,-1.93,-2.57,1.62,1.71,x)
        for i,(y,z) in enumerate([(-1.36,-4.04),(1.04,-3.43)]):
            fastener(r,f'Grip seat {s} {i}','black',y,z,.791*s,.53,.12)
            fastener(r,f'Grip screw {s} {i}','steel',y,z,.842*s,.338,.055)
            strip(r,f'Screw slot {s} {i}','bore',.032,z-.107,y-.09,z+.107,y+.09,.046,.87*s)
        fastener(r,'Medallion '+str(s),'oxide',.12,-3.17,.819*s,.82,.11)
        fastener(r,'Medallion inset '+str(s),'steel',.12,-3.17,.872*s,.52,.024)
        strip(r,'Embossed slash '+str(s),'edge',.032,-3.26,-.008,-3.08,.23,.063,.89*s)
        for i,(y,z,d) in enumerate([(2.71,-3.54,.19),(2.91,-.67,.21),(2.77,.91,.42),(1.84,-.97,.44)]):
            fastener(r,f'Frame pin {s} {i}','blue',y,z,.644*s,d,.11)
        rail(r,'Guide slot '+str(s),'bore',.053,3.1,3.18,-4.2,5.11,.629*s)
        for i in range(11):
            z=-4.14+i*.172
            strip(r,f'Serration {s} {i}','oxide',.044,z,3.36,z+.34,4.08,.086,.678*s,'slide')
        for i in range(6):
            rail(r,f'Rail land {s} {i}','oxide',.1,2.43,2.54,2.39+i*.425,2.67+i*.425,.502*s)
        rail(r,'Rear sight '+str(s),'black',.29,4.54,4.92,-3.82,-3.13,s*.32,'slide')
        turned(r,'Sight inlay '+str(s),'inlay',4.71,-3.85,-3.82,.124,.32*s,'slide')
    rail(r,'Magazine pad','black',1.38,-2.73,-2.45,-5.06,-1.89,parent='magazine')
    strip(r,'Magazine','blue',.81,-2.86,-2.51,-1.49,2.07,2.06,parent='magazine')
    guard(r,'Guard',2.16,.63,-1.13,2.46)
    ribbon(r,'Hammer','oxide',[(-4,3.03),(-4.16,3.57),(-4.61,4.04),(-5.25,4.21)],.46,.39,'hammer')
    rail(r,'Window','bore',1.1,4.4,4.54,-.63,1.45,parent='slide')
    rail(r,'Hood','steel',.92,4.51,4.57,-.58,1.33)
    # Contoured levers and controls stand clear of the slide flats.
    ribbon(r,'Slide lock','blue',[(-3.33,3.07),(-3.16,3.15),(-2.73,3.13),(-2.51,3.03),
             (-2.16,2.99),(-1.8,3.01)],.118,.168,x=-.68)
    fastener(r,'Release pivot','oxide',2.87,-.91,-.686,.372,.208)
    ribbon(r,'Release paddle','steel',[(-.89,2.94),(-1.03,2.72),(-1.29,2.58),(-1.71,2.6)],.147,.26,x=-.729)
    fastener(r,'Hammer pin','steel',2.76,-3.67,-.653,.206,.12)
    for k in range(5):
        strip(r,'Lever fluting '+str(k),'pin',.029,-3.24+.098*k,3.08,-3.24+.098*k,3.19,.029,-.743)
    for s in [-1,1]:
        strip(r,'Panel swell '+str(s),'black',.131,-4.12,1.65,-1.04,1.82,.43,.67*s)
        strip(r,'Panel bead '+str(s),'grip',.072,-3.62,1.91,-1.29,1.96,.15,.72*s)
        strip(r,'Inset crest '+str(s),'oxide',.037,-3.31,.067,-3.02,.067,.038,s*.889)
        fastener(r,'Release '+str(s),'parker',1.96,-.84,.743*s,.413,.165)
    turned(r,'Rear plate','oxide',3.88,-4.34,-4.24,.77,parent='slide')
    turned(r,'Breech recess','black',3.88,-4.352,-4.336,.452,parent='slide')
    turned(r,'Indicator','steel',3.88,-4.369,-4.348,.238,parent='slide')
    loop(r,'Bushing','steel',3.94,5.31,.487,.48,.088,.09,'slide')
    turned(r,'Guide collar','oxide',3.42,5.22,5.35,.417,parent='slide')
    rail(r,'Rear rib','black',.54,4.49,4.64,-3.69,-3.09,parent='slide')
    rail(r,'Blade','blue',.22,4.49,4.91,4.44,4.96,parent='slide')
    turned(r,'Front inlay','inlay',4.71,4.42,4.46,.127,parent='slide')
    rail(r,'Port','oxide',.064,3.83,4.3,-.66,1.42,-.683,'slide')
    rail(r,'Breech','parker',.092,3.86,4.24,-.51,1.36,-.69)
    strip(r,'Extractor','steel',.08,-1.85,3.81,-.43,3.93,.19,-.699,'slide')
    strip(r,'Decocker','oxide',.16,-2.61,3.13,-1.22,2.93,.32,.66)
    strip(r,'Slide stop','blue',.14,-3.47,3.07,-2.49,3.07,.3,.65)
    fastener(r,'Pivot','edge',2.77,.91,.714,.27)
    turned(r,'Barrel','blue',3.94,1.2,5.48,.83)
    turned(r,'Bore','bore',3.94,5.48,5.51,.49)
    turned(r,'Spring rod','parker',3.4,5.3,5.37,.34,parent='slide')
