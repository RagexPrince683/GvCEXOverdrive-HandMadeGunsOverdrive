"""Hand-authored receiver, furniture and sight assemblies for WeaponKit."""
from math import sin,cos,radians
from profiles import line, barrel, stud, timber, sling, guard


def kalashnikov(r):
    b=r.box
    r.bone('carrier',[0,6.4,5])
    r.bone('magazine',[0,5,10.5])
    timber(r,'laminate','walnut',[
        (-13.46,1.55,6.78,2.08),(-12.64,1.81,6.91,2.01),(-6.95,3.51,7.21,1.91),
        (-5.18,4.11,7.26,1.77),(-4.35,4.42,7.08,1.67),(-3.87,4.54,6.82,1.57),
        (-2.92,4.66,6.78,1.54),(-.85,4.84,7.05,1.72)])
    b('heel plate','oxide',2.1,1.52,6.79,-13.68,-13.43)
    for y in [1.73,6.35]:
        b('folded cap'+str(y),'steel',1.8,y,y+.18,-13.74,-13.32)
    line(r,'comb grain','grain',.89,-12.63,6.902,-7,7.206,.041)
    b('tang','blue',.74,6.79,7.03,-3.29,-.52)
    b('stock trunnion','oxide',1.86,4.68,7.24,-1.26,-.58)
    sling(r,'rear sling',3.94,-11.82,.99)
    b('receiver wall','blue',1.84,4.72,7.21,-.93,12.42)
    b('bottom seam','oxide',1.66,4.55,4.76,-.51,11.96)
    b('front trunnion','steel',1.98,5.18,7.21,10.36,12.59)
    b('cover skirt','steel',1.95,7.13,7.39,-1.03,10.53)
    b('rolled shoulder','blue',1.79,7.38,7.83,-.96,10.5)
    b('rolled cover','parker',1.43,7.82,8.12,-.81,10.41)
    b('cover crown','steel',.93,8.11,8.24,-.54,10.3)
    line(r,'tail radius','blue',1.59,-1.11,7.41,-.42,8.08,.35)
    b('rear latch','black',.62,7.46,7.88,-1.34,-.91)
    for i,z in enumerate([1.41,5.05,8.69]):
        for n,(width,y,h) in enumerate([(1.86,7.38,.46),(1.55,7.8,.34),(1.05,8.1,.19)]):
            b(f'rib {i} {n}','parker',width,y,y+h,z,z+.15)
    for side in [-1,1]:
        for i,(y,z) in enumerate([(5.16,-.24),(6.54,-.25),(5.85,2.19),(5.72,4.33),(5.84,10.74),(6.71,11.71),(5.43,11.76)]):
            stud(r,f'fastener {side} {i}','parker' if i<4 else 'oxide',y,z,side*(.93 if i<4 else 1),.32,.11)
        b('stamp'+str(side),'oxide',.04,5.12,5.69,7.54,9.74,.931*side)
        b('stamp return'+str(side),'steel',.04,5.09,5.17,7.62,9.67,.953*side)
    b('port','bore',.06,6.02,7.12,.15,10.34,-.939)
    b('carrier face','steel',.13,6.16,7.02,6.11,10.5,-.974,parent='carrier')
    b('charging lug','oxide',.84,6.28,6.76,6.38,7.04,-1.38,parent='carrier')
    b('charging tab','parker',.21,6.22,6.86,6.31,7.14,-1.81,parent='carrier')
    line(r,'safety','blue',.13,.3,6.19,6.58,5.45,.41,-1)
    b('selector pad','steel',.34,5.18,5.47,6.04,6.93,-1.1)
    stud(r,'selector boss','oxide',6.11,.58,-1.02,.64,.17)
    for i,y in enumerate([5.42,5.83,6.24]):
        b('index'+str(i),'edge',.03,y,y+.048,7,7.39,-.951)
    # Separate ferrule, palm and cap, sharing an inclined axis.
    line(r,'grip liner','black',1.38,-.38,-.75,1.6,4.61,2.08)
    line(r,'bakelite stock','bakelite',1.59,-.55,-.84,1.41,4.3,2.05)
    line(r,'grip heel','oxide',1.62,-1.62,-.62,.51,-1.42,.32)
    line(r,'back seam','oxide',.33,-1.49,-.32,.31,4.49,.19)
    b('grip socket','oxide',1.6,4.22,4.68,.3,2.77)
    for s in [-1,1]:
        line(r,'grip relief'+str(s),'stain',.06,-.39,-.3,1.18,3.86,1.48,.798*s)
        stud(r,'grip pin'+str(s),'black',1.41,.25,.83*s,.28)
    guard(r,'trigger',6.15,2.61,2.17,4.63)
    b('catch','steel',.83,2.6,4.7,6.18,6.62,angle=10)
    b('release lug','oxide',.71,2.43,2.75,5.69,6.53)
    # Circular sweep, with raised spine, floor, and pressed channels travelling as one.
    def center(t):
        a=radians(t)
        return 9.2+13.9*(1-cos(a)),3.82-13.9*sin(a)
    b('feed neck','black',1.34,3.45,4.82,7.16,11.32,parent='magazine')
    b('collar','steel',1.44,3.33,3.77,7.03,11.43,parent='magazine')
    for i in range(10):
        t=i*4.25
        z,y=center(t+2.125)
        b('curve'+str(i),'blue',1.34,y-.66,y+.66,z-2.04,z+2.04,angle=-t-2.125,parent='magazine')
        for j,offset in enumerate([-1.82,-.84,.14,1.13,1.87]):
            a=radians(t+2.125)
            yy=y+sin(a)*offset
            zz=z+cos(a)*offset
            for side in (-1,1):
                b(f'channel {i} {j} {side}','oxide' if j in (1,2,3) else 'steel',.08,
                  yy-.62,yy+.62,zz-.113,zz+.113,.683*side,-t-2.125,'magazine')
    z,y=center(42.5)
    b('mag base','black',1.55,y-.19,y+.19,z-2.27,z+2.27,angle=-42.5,parent='magazine')
    b('mag lip','steel',1.52,y+.1,y+.22,z-2.14,z+2.14,angle=-42.5,parent='magazine')
    # Twin handguards with exposed air gaps, reinforcing shoulders and ferrules.
    timber(r,'lower','birch',[(12.28,4.53,6.64,1.97),(13.52,4.19,6.47,2.27),
                             (17.29,4.26,6.47,2.18),(19.68,4.89,6.41,1.84)])
    timber(r,'upper','walnut',[(13.43,6.86,7.48,1.64),(14,6.86,7.91,1.92),
                              (18.73,6.86,7.91,1.94),(19.52,6.86,7.56,1.59)])
    for side in [-1,1]:
        line(r,'palm channel'+str(side),'grain',.08,13.44,5.24,17.63,5.3,.27,side*1.117)
        for i,z in enumerate([13.62,15.83,18.16]):
            b(f'vent {i} {side}','blue',.21,6.37,6.98,z,z+.51,side*.86)
    barrel(r,'gas tube','steel',7.1,12.22,22.78,1.03)
    barrel(r,'barrel','blue',6.11,12.02,31.66,.89)
    barrel(r,'step','parker',6.11,19.51,22.63,1.17)
    barrel(r,'gas ring','oxide',6.11,22.31,23.46,1.41)
    line(r,'gas block','blue',1.05,22.09,7.29,23.46,6.31,.83)
    b('gas shoulder','parker',1.18,6.75,7.62,21.67,22.65)
    for i,z in enumerate([19.53,22.98,29.14]):
        b('cleaning lug'+str(i),'oxide',.68,4.97,5.93,z,z+.51)
    b('return rod','steel',.24,5.05,5.29,19.52,30.53)
    b('rod cap','parker',.38,4.98,5.36,30.18,30.59)
    b('retainer','oxide',2,4.93,6.72,19.53,19.99)
    b('upper retainer','steel',1.86,6.59,7.71,19.26,19.66)
    b('gas collar','parker',1.3,6.43,7.77,19.65,20.02)
    sling(r,'front sling',5.66,19.76,1.05)
    barrel(r,'muzzle collar','steel',6.11,31.14,32.51,1.17)
    barrel(r,'muzzle bore','bore',6.11,32.51,32.55,.71)
    b('barrel sleeve','parker',1.17,5.61,6.61,23.31,24.04)
    b('retaining lip','oxide',1.34,5.51,6.76,30.56,31.21)
    for sign in [-1,1]:
        for n,z in enumerate([14.22,16.63,18.31]):
            b(f'guard window{sign}_{n}','bore',.12,6.48,6.84,z,z+1.13,sign*.656)
        line(r,'trunnion ledge'+str(sign),'parker',.14,10.36,6.91,12.53,6.92,.17,sign*.98)
        line(r,'rear bevel'+str(sign),'parker',.12,-1.11,7.09,-.68,7.78,.34,sign*.8)
    b('sight pedestal','parker',1.56,7.14,8.23,10.5,13.62)
    b('sight leaf','blue',.95,8.24,8.52,10.79,13.62)
    b('sight slider','steel',1.24,8.23,8.77,11.96,12.56)
    for i in range(6):
        b('graduation'+str(i),'pin',.32,8.52,8.56,10.93+i*.42,11+i*.42)
    barrel(r,'post collar','blue',6.11,28.71,30.07,1.41)
    b('block','blue',.66,6.6,8.21,29.12,29.73)
    line(r,'web','steel',.42,28.57,6.59,29.36,8.31,.33)
    b('post','black',.16,8.16,8.91,29.27,29.53)
    for s in [-1,1]:
        b('ears'+str(s),'steel',.18,8.05,9.08,28.98,29.84,s*.54)
        b('notch'+str(s),'blue',.29,8.52,8.96,10.8,11.24,s*.34)
        stud(r,'key'+str(s),'parker',8.01,29.41,.41*s,.48,.22)



def mauser(r):
    b=r.box
    r.bone('bolt',[0,6.37,5.1])
    r.bone('round',[0,6,9])
    timber(r,'oiled stock','walnut',[
        (-17.86,-4.44,2.18,2.59),(-16.9,-4.21,2.27,2.64),(-7.08,-.18,3.66,2.43),
        (-6.03,.47,3.75,2.16),(-5.02,1.24,3.79,1.89),(-3.92,1.68,3.96,1.83),
        (-3.01,1.52,4.47,1.93),(-1.41,1.89,5.52,2.05),(.22,2.32,5.85,2.28),
        (2.53,2.64,5.96,2.37),(6.51,2.65,5.96,2.52),(15.68,2.75,5.97,2.48),
        (24.61,3.12,5.98,2.23),(31.21,3.49,5.98,2.13),(38.64,3.84,5.97,2),
        (43.34,4.23,5.97,1.82)])
    b('butt rim','steel',2.62,-4.46,2.26,-18.09,-17.81)
    b('sole plate','oxide',2.22,-4.18,2.05,-18.18,-18.08)
    for sign in [-1,1]:
        x=sign*1.3
        stud(r,'washer'+str(sign),'steel',.62,-12.04,x,1.52,.18)
        stud(r,'boss'+str(sign),'oxide',.62,-12.04,x*1.056,.94,.09)
        stud(r,'hole'+str(sign),'bore',.62,-12.04,x*1.1,.54,.08)
        line(r,'sling slot'+str(sign),'grain',.1,-14.1,-1.68,-14.1,.3,.64,x)
        line(r,'sling liner'+str(sign),'stain',.13,-14.1,-1.51,-14.1,.17,.38,x)
        for label,y,z,size in [('bolt stop',4.74,12.96,.73),('crossbar',3.7,4.86,.39)]:
            stud(r,label+str(sign),'blue',y,z,1.26*sign,size,.19)
            stud(r,label+' face'+str(sign),'steel',y,z,1.36*sign,size*.62,.042)
        line(r,'finger recess'+str(sign),'grain',.1,16.43,4.74,24.39,4.92,.61,sign*1.148)
        line(r,'return'+str(sign),'stain',.09,16.81,4.93,24.15,5.12,.15,sign*1.165)
        line(r,'lower lip'+str(sign),'birch',.07,16.71,4.44,23.84,4.65,.088,sign*1.158)
    b('bottom iron','blue',1.58,2.38,2.69,1.51,13.71)
    b('hinged plate','steel',1.24,2.23,2.4,6.19,12.35)
    b('floor catch','oxide',.41,2.12,2.39,6.34,6.99)
    guard(r,'guard',6.21,.72,2.18,2.56)
    barrel(r,'barrel','blue',6.39,15.75,52.22,1.22)
    barrel(r,'shoulder','parker',6.39,16.12,22.94,1.61)
    barrel(r,'crown','parker',6.39,51.87,52.31,1.26)
    barrel(r,'bore','bore',6.39,52.31,52.35,.7)
    timber(r,'top cover','walnut',[(22.88,5.92,7.05,1.96),(28.51,5.92,7.2,1.98),
                                 (37.48,5.91,6.99,1.78),(39.14,5.92,6.74,1.63)])
    for i,(z,d,y,w) in enumerate([(29.8,1.17,3.24,2.32),(38.11,.81,3.75,2.1),(41.65,1.46,3.98,2)]):
        b('band'+str(i),'steel',w,y,6.61,z,z+d)
        b('band crest'+str(i),'blue',w*.83,6.61,7.13,z,z+d)
        b('band crown'+str(i),'parker',w*.57,7.13,7.33,z,z+d)
        b('lower return'+str(i),'oxide',w*.76,y-.15,y,z,z+d)
        for side in [-1,1]:
            stud(r,f'band pin {i} {side}','oxide',y+.51,z+d/2,side*w*.503,.26)
    sling(r,'bail',4.88,30.38,1.17)
    line(r,'keeper','blue',.09,31,4.44,38.51,4.75,.23,1.062)
    b('lug','steel',.86,4.48,5.82,43.08,46.66)
    b('lug slot','oxide',.92,4.67,4.97,43.47,46.64)
    barrel(r,'rod','parker',4.04,42.29,49.11,.27)
    barrel(r,'rod end','steel',4.04,48.46,49.28,.43)
    b('leaf socket','oxide',1.44,6.96,7.73,16.36,23.15)
    line(r,'sight leaf','blue',1.14,16.5,8.43,22.7,7.76,.27)
    b('leaf sleeve','parker',1.55,7.63,8.35,19.8,20.88)
    for s in [-1,1]:
        b('leaf ear'+str(s),'oxide',.35,8.27,8.68,16.57,17.11,.37*s)
        for i in range(8):
            y=8.52-i*.062
            b(f'scale {i} {s}','pin',.23,y,y+.05,17.21+i*.56,17.3+i*.56,.29*s)
    barrel(r,'sight collar','parker',6.4,48.56,50.44,1.42)
    line(r,'front ramp','steel',.77,47.3,6.97,49.46,7.61,.57)
    b('blade','blue',.22,7.79,8.55,49.18,49.81)
    for s in [-1,1]:
        b('protector'+str(s),'oxide',.14,7.42,8.86,48.94,50.12,.72*s)
        b('curve'+str(s),'blue',.26,8.8,9.12,48.94,50.12,.58*s)
    b('hood','blue',1.03,9.08,9.24,48.94,50.12)
    b('dovetail','parker',1.41,7.12,7.59,48.42,50.39)
    for sign in [-1,1]:
        b('blade shoulder'+str(sign),'steel',.27,7.34,7.74,48.85,50.21,.59*sign)
        line(r,'wood scallop'+str(sign),'stain',.086,24.59,4.92,28.39,5.03,.21,1.097*sign)
        b('sight recess'+str(sign),'bore',.044,7.22,7.46,17.33,19.56,.735*sign)
        stud(r,'forward hinge'+str(sign),'pin',7.31,22.42,.73*sign,.38)
    b('bayonet return','blue',.74,4.26,5.16,46.21,46.59)
    b('pierced tip','bore',.468,3.89,4.14,48.72,49.11)
    barrel(r,'rear bridge','blue',6.38,3.28,6.19,1.97)
    barrel(r,'receiver ring','parker',6.38,12.27,16.27,2.13)
    barrel(r,'collar','blue',6.38,15.52,16.56,2.28)
    b('bolt way','bore',1.52,5.8,6.1,6.15,12.29)
    b('bridge rail','steel',.33,5.96,6.57,5.82,12.43,.81)
    b('stop','blue',.35,5.72,6.89,2.42,5.38,1.06)
    b('stop latch','parker',.19,6.53,6.91,2.33,3.03,1.27)
    barrel(r,'bolt body','edge',6.45,2.64,12.45,1.25,parent='bolt')
    b('extractor','steel',.17,6.45,6.84,4.63,12.28,-.62,parent='bolt')
    barrel(r,'shroud','blue',6.37,.94,3.52,1.48,parent='bolt')
    barrel(r,'cocking piece','parker',6.37,-.28,1.72,.83,parent='bolt')
    b('flag','parker',.41,7.01,7.74,.75,2.38,parent='bolt')
    b('handle root','steel',1.66,6.14,6.87,3.11,3.88,-1.29,parent='bolt')
    b('stem','blue',.57,3.44,6.63,3.14,3.83,-1.95,parent='bolt')
    stud(r,'knob','steel',3.46,3.46,-2,1.18,.83,'bolt')
    stud(r,'knob end','parker',3.46,3.46,-2.47,.82,.24,'bolt')
    b('shell','brass',.58,5.14,5.72,7.19,11.09,parent='round')
    b('tip','walnut',.37,5.25,5.62,11.08,12.12,parent='round')



def pistol(r):
    b=r.box
    r.bone('slide',[0,3.8,0])
    r.bone('hammer',[0,3,-3.8])
    r.bone('magazine',[0,-2,-3])
    b('rail bed','steel',1.26,2.76,3.18,-4.13,5.1)
    b('frame','parker',1.22,2.29,2.78,-4.1,.91)
    b('dust cover','parker',1.07,2.36,2.78,1.65,5.06)
    line(r,'guard gusset','steel',1.09,1.8,2.18,2.66,2.6,.34)
    line(r,'beavertail','steel',1.01,-4.99,2.86,-3.54,2.61,.46)
    line(r,'palm return','parker',1.06,-4.74,2.59,-3.96,2.12,.29)
    b('strap','rubber',1.27,.89,2.37,-4.07,-1.05)
    line(r,'front strap','steel',1.17,-2.2,-2.27,-.74,2.29,.49)
    line(r,'tang','blue',1.14,-4.75,-2.34,-3.61,2.51,.63)
    line(r,'well','black',1.06,-3.62,-2.3,-2.13,2.4,2.46)
    for s in [-1,1]:
        tag=str(s)
        x=s*.664
        line(r,'palm'+tag,'rubber',.16,-3.72,-2.21,-2.4,2.07,2.92,x)
        line(r,'flare'+tag,'black',.17,-5.19,-2.18,-2.16,-2.17,.3,x)
        line(r,'checkering'+tag,'grip',.07,-3.71,-1.91,-2.62,1.68,2.09,.76*s)
        line(r,'grip line'+tag,'blue',.042,-4.79,-1.99,-3.67,1.63,.069,.793*s)
        line(r,'thumb rest'+tag,'black',.153,-4.12,1.64,-1.04,1.79,.51,x)
        line(r,'thumb ledge'+tag,'rubber',.18,-3.53,1.86,-1.34,1.93,.31,x)
        for i,(y,z) in enumerate([(-1.36,-4.04),(1.04,-3.43)]):
            stud(r,f'grip boss{s}{i}','black',y,z,s*.795,.54,.087)
            stud(r,f'grip screw{s}{i}','steel',y,z,s*.84,.34,.042)
            line(r,f'slot{s}{i}','bore',.034,z-.109,y-.09,z+.109,y+.09,.051,s*.867)
        stud(r,'emblem'+tag,'oxide',.12,-3.17,.797*s,.85)
        stud(r,'emblem inlay'+tag,'pin',.12,-3.17,.833*s,.63,.047)
        stud(r,'emblem field'+tag,'black',.12,-3.17,.862*s,.48,.034)
        line(r,'crest'+tag,'steel',.031,-3.26,-.008,-3.08,.23,.071,s*.89)
        for i,(y,z,d) in enumerate([(2.71,-3.54,.19),(2.91,-.67,.21),(2.77,.91,.42),(1.84,-.97,.44)]):
            stud(r,f'pin{s}{i}','blue',y,z,.645*s,d,.108)
        b('rail seam'+tag,'bore',.052,3.1,3.18,-4.2,5.11,.631*s)
        b('rail flange'+tag,'steel',.068,2.88,2.97,2.03,5.06,.57*s)
    line(r,'heel return','black',1.34,-5.11,-2.31,-1.93,-2.31,.34)
    b('mag shoe','black',1.38,-2.73,-2.45,-5.06,-1.89,parent='magazine')
    b('toe tab','oxide',1.31,-2.63,-2.36,-2.39,-1.81,parent='magazine')
    b('insert','blue',.81,-2.56,2,-3.92,-1.86,angle=17,parent='magazine')
    guard(r,'trigger',2.1,.63,-1.13,2.46)
    line(r,'hook','steel',.5,1.52,.73,2.21,.96,.21)
    b('guard ridge','steel',.51,1.02,1.85,1.89,2.17)
    line(r,'hammer neck','oxide',.45,-4.91,4.18,-3.92,3.33,.48,parent='hammer')
    line(r,'hammer shelf','steel',.43,-5.39,4.16,-4.74,4.26,.26,parent='hammer')
    b('hammer tooth','black',.45,3.97,4.28,-5.44,-5.28,parent='hammer')
    line(r,'tail slope','steel',1.1,-4.63,2.36,-4.06,2.94,.34)
    b('guard fillet','parker',.68,2.2,2.48,1.77,2.47)
    line(r,'grip shoulder','rubber',1.36,-4.18,1.87,-3.3,2.31,.54)
    b('slide rail','blue',1.36,3.18,3.32,-4.27,5.29,parent='slide')
    b('slide flats','slide',1.34,3.31,4.21,-4.24,5.31,parent='slide')
    b('slide bevel','slide',1.2,4.21,4.43,-4.19,5.26,parent='slide')
    b('slide crown','pin',.94,4.43,4.53,-4.11,5.21,parent='slide')
    b('chamber window','bore',1.1,4.39,4.54,-.63,1.45,parent='slide')
    b('hood','steel',.92,4.51,4.57,-.58,1.33)
    for s in [-1,1]:
        b('bevel seam'+str(s),'edge',.055,4.12,4.22,-4.23,5.29,.676*s,parent='slide')
        for i in range(11):
            z=-4.14+i*.172
            line(r,f'cut{s}_{i}','blue',.06,z,3.36,z+.34,4.21,.085,.683*s,'slide')
            line(r,f'cut lip{s}_{i}','pin',.052,z+.069,3.36,z+.409,4.21,.031,.702*s,'slide')
        for i in range(6):
            b(f'rail ledge{s}_{i}','oxide',.1,2.43,2.54,2.39+i*.425,2.67+i*.425,.502*s)
        b('rear sight'+str(s),'black',.29,4.54,4.92,-3.82,-3.13,s*.32,parent='slide')
        b('dot'+str(s),'inlay',.1,4.65,4.77,-3.84,-3.82,s*.32,parent='slide')
    b('rib','black',.54,4.52,4.64,-3.69,-3.09,parent='slide')
    b('foresight','blue',.22,4.51,4.91,4.44,4.96,parent='slide')
    b('front dot','inlay',.12,4.67,4.79,4.42,4.45,parent='slide')
    b('port cut','oxide',.064,3.83,4.3,-.66,1.42,-.683,parent='slide')
    b('chamber','parker',.092,3.86,4.24,-.51,1.36,-.69)
    b('extractor','steel',.08,3.72,4.02,-1.85,-.43,-.699,parent='slide')
    b('decocker','oxide',.16,2.89,3.25,-2.61,-1.22,.66,-9)
    b('stop','blue',.14,2.92,3.22,-3.47,-2.49,.65)
    stud(r,'pivot','edge',2.77,.91,.714,.27)
    line(r,'catch','steel',.13,.83,2.77,.43,2.44,.24,.7)
    barrel(r,'barrel','blue',3.94,1.2,5.48,.83)
    barrel(r,'bore','bore',3.94,5.48,5.51,.49)
    barrel(r,'spring rod','parker',3.4,5.3,5.37,.34,parent='slide')
    # Compact stamped lettering, recessed by a one-pixel offset highlight.
    font={'P':['110','101','110','100','100'],'2':['110','001','010','100','111'],
          '6':['011','100','111','101','111']}
    for i,letter in enumerate('P226'):
        for row,bits in enumerate(font[letter]):
            for col,bit in enumerate(bits):
                if bit=='1':
                    y=3.92-row*.081
                    z=1.53-(4*i+col)*.088
                    b(f'rollmark {i} {row} {col}','steel',.027,y,y+.078,z,z+.086,.68,parent='slide')
