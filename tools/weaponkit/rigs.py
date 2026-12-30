"""Original review rigs in absolute project pixels, +Z toward muzzle."""
import base64
import io
import json
import uuid
from finishes import unwrap
from profiles import turned, strip


class Rig:
    def __init__(self, name):
        self.name = name
        self.bones = {}
        self.elements = []
        self.islands = []
        self.element_ids = set()
        self.clips = []
        self.bone('root',[0,0,0],None)

    def uid(self, label):
        return str(uuid.uuid5(uuid.NAMESPACE_URL,'weaponkit/'+self.name+'/'+label))

    def bone(self, name, pivot, parent='root'):
        if name in self.bones:
            raise ValueError(name)
        group = dict(name=name,uuid=self.uid(name),origin=pivot,rotation=[0,0,0],children=[])
        self.bones[name] = group
        if parent:
            self.bones[parent]['children'].append(group)

    def clip(self,name,length,tracks,loop='once'):
        animators = {}
        for (part,channel),points in tracks.items():
            bone = self.bones[part]
            animator = animators.setdefault(bone['uuid'],dict(name=part,type='bone',keyframes=[]))
            for index,(fraction,point) in enumerate(points):
                # Harmonic tangents carry momentum through passing keys while
                # preserving flat holds and reversals at mechanical stops.
                prev,p0=points[max(0,index-1)]
                nxt,p2=points[min(len(points)-1,index+1)]
                incoming=(fraction-prev)*length/3
                outgoing=(nxt-fraction)*length/3
                velocity=[]
                for a,b,c in zip(p0,point,p2):
                    if (c-b)*(b-a)>0:
                        velocity.append(2/((incoming*3)/(b-a)+(outgoing*3)/(c-b)))
                    else:
                        velocity.append(0.)
                animator['keyframes'].append(dict(channel=channel,time=round(fraction*length,5),
                    uuid=self.uid(f'{name}/{part}/{channel}/{fraction}'),interpolation='bezier',
                    bezier_left_time=[-incoming]*3,bezier_right_time=[outgoing]*3,
                    bezier_left_value=[-incoming*v for v in velocity],
                    bezier_right_value=[outgoing*v for v in velocity],
                    data_points=[dict(zip('xyz',map(str,point)))]))
        self.clips.append(dict(name=name,uuid=self.uid('clip/'+name),length=length,loop=loop,
                               snapping=100,animators=animators,
                               hmg_fade=0 if name in ('shoot','draw','idle') else .085 if name.startswith('run') else .11))

    def export(self,path):
        size = unwrap(self)
        stream = io.BytesIO()
        self.atlas.save(stream,'PNG')
        texture = dict(uuid=self.uid('finish'),name='finish.png',id='0',width=size,height=size,
                       source='data:image/png;base64,'+base64.b64encode(stream.getvalue()).decode())
        data = dict(meta=dict(format_version='4.10',model_format='free',box_uv=False),
                    name=self.name,resolution=dict(width=size,height=size),elements=self.elements,
                    outliner=[self.bones['root']],animations=self.clips,textures=[texture])
        path.write_text(json.dumps(data,separators=(',',':')),encoding='utf8')


ZERO = [0,0,0]


def movement(r):
    pistol = r.name=='P226'
    bolt = r.name=='kar98k'
    # Inverse camera nodes remain outside the action hierarchy.
    right_contact = [-1.27,.14,-2.98] if pistol else [-1.16,2.45,-.65] if bolt else [-1.14,1.95,.94]
    left_contact = [.84,-.38,-2.12] if pistol else [1.04,3.08,19] if bolt else [1.04,3.88,16]
    pivot = [0,2,-2] if pistol else [0,5,4]
    children=r.bones['root']['children'][:]
    r.bones['root']['children'].clear()
    r.bone('hmg_viewmodel',pivot)
    r.bones['hmg_viewmodel']['children'].extend(children)
    for side,contact,angles,offset in [
            ('right',right_contact,[52,14,-9] if pistol else [54,34,-3],6),
            ('left',left_contact,[47,-46,7] if pistol else [43,-53,5] if bolt else [46,-54,6],-6)]:
        # The wrist is the pivot. Vanilla shoulder offsets are local to this frame.
        node=side+'_wrist'
        r.bone(node,contact,'hmg_viewmodel')
        r.bones[node]['rotation']=angles
        x,y,z=contact
        r.bone(side+'hand_pos',[x+offset,y-11,z],node)
    height=4.96 if pistol else 8.62 if bolt else 8.96
    eye=-13.7 if pistol else -8.8
    for node,origin,angles in [
            ('idle_view',[3.82,height+2.64,eye] if pistol else [4.95,height+3,eye],[-1.65,178.8,0]),
            ('iron_view',[0,height,eye],[0,180,0]),
            ('thirdperson_hand',[0,0,-2.7] if pistol else [0,2,-1 if bolt else 1],[0,180,0])]:
        r.bone(node,origin)
        r.bones[node]['rotation']=angles
    r.bone('muzzle',[0,3.92,5.51] if pistol else [0,6.3,52.3 if bolt else 32.56])
    r.bone('optic',[0,4.6,-2] if pistol else [0,8.24,3])
    r.bone('sightline',[0,4.87,-3] if pistol else [0,8.88,10] if not bolt else [0,8.51,17])
    pitch = ('hmg_viewmodel','rotation')
    shift = ('hmg_viewmodel','position')
    left = ('left_wrist','position')
    right = ('right_wrist','position')
    weight = 1.36 if bolt else .68 if pistol else 1
    def path(*points):
        return [(0,ZERO),*points,(1,ZERO)]
    if bolt:
        # Stack rounds above the internal magazine only during the empty feed.
        r.bone('charger',[0,6,9],'hmg_viewmodel')
        for index in range(1,5):
            y=5.43+.56*index
            turned(r,'charger brass '+str(index),'brass',y,7.19,11.09,.54,parent='charger')
            turned(r,'charger tip '+str(index),'walnut',y,11.08,12.12,.37,parent='charger')
        strip(r,'charger guide','steel',.71,7.12,5.16,7.12,8.04,.14,parent='charger')
    hidden={('charger','scale'):[(0,[.001]*3)],('round','scale'):[(0,[.001]*3)]} if bolt else {}
    r.clip('idle',3.7*weight,{**hidden,shift:path((.24,[0,.024,0]),(.48,[0,.064,0]),(.72,[0,.039,0]))},'loop')
    r.clip('draw',.43*weight,{pitch:[(0,[34,-9,17]),(.23,[27,-6,14]),(.72,[-2,1,-1]),(1,ZERO)],
                               shift:[(0,[2,-5,-5]),(.65,[.1,.1,-.3]),(1,ZERO)]})
    r.clip('put_away',.32*weight,{pitch:[(0,ZERO),(.2,[-2,0,1]),(1,[39,-13,22])],
                                    shift:[(0,ZERO),(.22,[0,.1,0]),(1,[1,-6,-4])]})
    r.clip('inspect',2.15*weight,{pitch:path((.09,[4,0,3]),(.29,[-8,31,-39]),(.46,[-6,32,-42]),
        (.68,[3,-24,24]),(.81,[2,-26,23]),(.94,[-1,1,-2])),
        shift:path((.28,[1,1.3,2]),(.55,[0,1,1]),(.78,[-1,.62,2]))})
    stride=.79 if bolt else .65 if pistol else .72
    for clip,amount in [('walk_forward',1),('walk_aiming',.13)]:
        r.clip(clip,stride,{
            shift:[(i/8,[amount*x,amount*y,amount*z]) for i,(x,y,z) in enumerate([
                (0,0,0),(.13,-.13,-.06),(.24,-.045,.03),(.18,.08,.06),
                (0,0,0),(-.12,-.13,-.06),(-.24,-.045,.03),(-.16,.08,.06),(0,0,0)])],
            pitch:path((.26,[.38*amount,.47*amount,-1.4*amount]),(.51,[-.17*amount,0,0]),
                       (.77,[.38*amount,-.47*amount,1.4*amount]))},'loop')
    r.clip('run_start',.23*weight,{pitch:[(0,ZERO),(.25,[1,4,-2]),(1,[15,24,-17])]})
    r.clip('run',.63*weight,{pitch:[(0,[15,24,-17]),(.5,[18,22,-12]),(1,[15,24,-17])],
                             shift:path((.25,[-.38,.52,0]),(.75,[.38,-.4,0]))},'loop')
    r.clip('run_end',.26*weight,{pitch:[(0,[15,24,-17]),(.62,[1,3,-4]),(.84,[-1,0,1]),(1,ZERO)]})
    kick = 8 if pistol else 4.4 if bolt else 2.7
    shot = {pitch:path((.13,[-kick,.45,-.65]),(.26,[-kick*.83,.37,-.5]),(.6,[.29,0,.08])),
            shift:path((.09,[0,.06,-weight]),(.32,[0,.06,-weight*.58]),(.71,[0,0,.044]))}
    if pistol:
        shot['slide','position'] = path((.1,[0,0,-1.78]),(.19,[0,0,-1.71]),(.32,ZERO))
        shot['hammer','rotation'] = path((.03,[-26,0,0]),(.17,[8,0,0]),(.4,ZERO))
    elif not bolt:
        shot['carrier','position'] = path((.14,[0,0,-4.41]),(.32,ZERO))
    r.clip('shoot',.24*weight,shot)
    if bolt:
        cycle = {('bolt','rotation'):path((.18,ZERO),(.32,[0,0,-79]),(.75,[0,0,-79]),(.88,ZERO)),
                 ('bolt','position'):path((.32,ZERO),(.49,[0,0,-6.2]),(.56,[0,0,-6.2]),(.75,ZERO)),
                 right:path((.18,[-1.1,1.01,4.11]),(.32,[-2.08,5.51,4.11]),(.49,[-2.08,5.51,-2.09]),(.56,[-2.08,5.51,-2.09]),(.75,[-2.08,5.51,4.11]),(.88,[-1.1,1.01,4.11])),
                 pitch:path((.3,[3,0,-8]),(.55,[4,1,-8]),(.81,[1,0,-4]))}
        r.clip('bolt',1.02,cycle)
        for empty in [False,True]:
            tracks = {k:list(v) for k,v in cycle.items()}
            for k in tracks:
                tracks[k] = [(t*.75 if t<=.49 else .72+(t-.56)*.28/.44,v) for t,v in tracks[k]]
            tracks[left] = path((.35,ZERO),(.46,[1.4,5,-10]),(.55,[0,4.56,-10]),(.64,[0,2.4,-10]),(.74,[3,5,-10]))
            tracks['round','position'] = path((.35,ZERO),(.36,[0,0,0]),(.48,[1.4,3,0]),(.55,[0,2.23,0]),(.64,ZERO))
            tracks['round','scale'] = [(0,[.001]*3),(.45,[.001]*3),(.46,[1]*3),(.62,[1]*3),(.64,[.001]*3),(1,[.001]*3)]
            tracks[shift]=path((.18,[.55,.43,2]),(.39,[1,1.05,3]),(.62,[1,.94,3]),(.86,[.13,.33,.41]))
            tracks[pitch]=path((.2,[-5,-4,-11]),(.42,[-7,-6,-16]),(.68,[-6,-4,-15]),(.88,[1,1,-2]))
            if empty:
                # Sweep the thumb down on the second press before clearing the receiver.
                tracks[left][4:5]=[(.58,[0,2,-10]),(.62,[0,3,-10]),(.67,[0,1.6,-10])]
                tracks['round','scale'][-2]=(.68,[.001]*3)
                tracks['charger','position']=list(tracks['round','position'])
                tracks['charger','scale']=list(tracks['round','scale'])
            r.clip('reload_empty' if empty else 'reload_tactical',2.5,tracks)
        return
    for empty in [False,True]:
        end = .72 if empty else .87
        # The support wrist rides the magazine until it seats, including
        # the forward arc of the rifle catch and the rake of the pistol well.
        from math import sin,cos,radians
        contact=[1.32,-2.86,-3.31] if pistol else [1.5,.79,9.8]
        pivot=r.bones['magazine']['origin']
        def follow(offset,angle):
            x,y,z=[a-b for a,b in zip(contact,pivot)]
            c,s=cos(radians(angle)),sin(radians(angle))
            grasp=[x,y*c-z*s,y*s+z*c]
            return [a+b+c-d for a,b,c,d in zip(pivot,grasp,offset,left_contact)]
        held=follow(ZERO,0)
        motion=[(.21,ZERO,0),(.28,[0,-.85,-.26] if pistol else [0,-.53,.34],0 if pistol else -12),
                (.405,[2,-4.9,-1.53] if pistol else [3,-8,3],0 if pistol else -29),
                (.48,[3,-4.9,-1.53] if pistol else [4,-8,3],0 if pistol else -26),
                (end-.09,[.08,-1.42,-.44] if pistol else [.1,-1.15,.78],0 if pistol else -16),
                (end,ZERO,0)]
        tracks={pitch:path((.07,[1,0,2]),(.23,[-9,8,-32 if pistol else -24]),
                           (.44,[-7,10,-28]),(end,[-6,5,-21]),(.945,[1,-1,1])),
                shift:path((.09,[0,.32,.7]),(.25,[.3,3.81,4.7]),(.45,[.23,3.52,5.2]),
                           (end,[.32,3.7,4.5]),(.94,[-.1,-.15,-.22])),
                ('magazine','position'):path(*[(t,v) for t,v,a in motion]),
                left:path((.08,[1,-.36,.2] if pistol else [1,-.74,-.7]),
                          *[(t,follow(v,a)) for t,v,a in motion],(.93,[.54,-.29,.16] if pistol else [2,-.9,-.6])),
                ('left_wrist','rotation'):path((.21,[12,18,-8]),(.45,[-15,11,-22]),(end,[12,18,-8]))}
        if not pistol:
            tracks['magazine','rotation']=path(*[(t,[a,0,0]) for t,v,a in motion])
        if empty:
            if pistol:
                tracks['slide','position']=path((.085,[0,0,-1.62]),(.76,[0,0,-1.62]),(.81,ZERO))
            else:
                tracks['carrier','position']=path((.79,ZERO),(.86,[0,0,-4.41]),(.895,ZERO))
                tracks[left]=tracks[left][:-2]+[(.79,[-3,2.96,-9]),(.86,[-3,2.96,-13.41]),(.93,[-2,2,-8]),(1,ZERO)]
        r.clip('reload_empty' if empty else 'reload_tactical',1.5 if pistol else 2.5,tracks)


def author(name,path):
    # All catalogue refreshes are read-only with respect to the artist's source.
    from reference_gate import require_photos
    from profiles import validate
    require_photos(name,path)
    validate(json.loads(path.read_bytes()))
