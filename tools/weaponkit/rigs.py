"""Original review rigs in absolute project pixels, +Z toward muzzle."""
import base64
import io
import json
import random
import uuid
from finishes import unwrap
from furniture import pistol, kalashnikov, mauser


class Rig:
    def __init__(self, name):
        self.name = name
        self.bones = {}
        self.elements = []
        self.element_ids = set()
        self.clips = []
        self.rng = random.Random(name)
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

    def box(self, name, finish, width, bottom, top, rear, front, x=0, angle=0, parent='root', pivot=None):
        a,b = [x-width/2,bottom,rear],[x+width/2,top,front]
        if any(hi<=lo for lo,hi in zip(a,b)):
            raise ValueError('Nonpositive extent: '+name)
        faces = {}
        cube = dict(name=name,uuid=self.uid('cube/'+name),type='cube',faces=faces,
                    origin=pivot or [(i+j)/2 for i,j in zip(a,b)],rotation=[angle,0,0],
                    box_uv=False,to=b)
        cube['from'] = a
        cube['finish'] = finish
        if cube['uuid'] in self.element_ids:
            raise ValueError('Duplicate cube name: '+name)
        self.element_ids.add(cube['uuid'])
        self.elements.append(cube)
        self.bones[parent]['children'].append(cube['uuid'])

    def clip(self,name,length,tracks,loop='once'):
        animators = {}
        for (part,channel),points in tracks.items():
            bone = self.bones[part]
            animator = animators.setdefault(bone['uuid'],dict(name=part,type='bone',keyframes=[]))
            for index,(fraction,point) in enumerate(points):
                # Smoothstep sampled in linear segments keeps repeated hold values exact.
                if index and (fraction-points[index-1][0])*length > .065:
                    start,initial = points[index-1]
                    if initial != point:
                        for step in (.2,.4,.6,.8):
                            eased = step*step*(3-2*step)
                            values = [round(a+(b-a)*eased,5) for a,b in zip(initial,point)]
                            t = start+(fraction-start)*step
                            animator['keyframes'].append(dict(channel=channel,time=round(t*length,5),
                                uuid=self.uid(f'{name}/{part}/{channel}/{t}'),interpolation='linear',
                                data_points=[dict(zip('xyz',map(str,values)))]))
                animator['keyframes'].append(dict(channel=channel,time=round(fraction*length,5),
                    uuid=self.uid(f'{name}/{part}/{channel}/{fraction}'),interpolation='linear',
                    data_points=[dict(zip('xyz',map(str,point)))]))
        self.clips.append(dict(name=name,uuid=self.uid('clip/'+name),length=length,loop=loop,
                               snapping=100,animators=animators))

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
    rear = [0,.4,-2.7] if pistol else [0,2,1 if not bolt else -1]
    front = [1,0,-2] if pistol else [0,3,19 if bolt else 16]
    r.bone('righthand_pos',rear)
    r.bone('lefthand_pos',front)
    r.bone('muzzle',[0,3.92,5.51] if pistol else [0,6.3,52.3 if bolt else 32.56])
    r.bone('optic',[0,4.6,-2] if pistol else [0,8.24,3])
    r.bone('sightline',[0,4.87,-3] if pistol else [0,8.88,10] if not bolt else [0,8.51,17])
    pitch = ('root','rotation')
    shift = ('root','position')
    left = ('lefthand_pos','position')
    right = ('righthand_pos','position')
    weight = 1.36 if bolt else .68 if pistol else 1
    def path(*points):
        return [(0,ZERO),*points,(1,ZERO)]
    r.clip('idle',3.7*weight,{shift:path((.24,[0,.024,0]),(.48,[0,.064,0]),(.72,[0,.039,0]))},'loop')
    r.clip('draw',.43*weight,{pitch:[(0,[34,-9,17]),(.23,[27,-6,14]),(.72,[-2,1,-1]),(1,ZERO)],
                               shift:[(0,[2,-5,-5]),(.65,[.1,.1,-.3]),(1,ZERO)]})
    r.clip('put_away',.32*weight,{pitch:[(0,ZERO),(.2,[-2,0,1]),(1,[39,-13,22])],
                                    shift:[(0,ZERO),(.22,[0,.1,0]),(1,[1,-6,-4])]})
    r.clip('inspect',2.15*weight,{pitch:path((.09,[4,0,3]),(.29,[-8,31,-39]),(.46,[-6,32,-42]),
        (.68,[3,-24,24]),(.81,[2,-26,23]),(.94,[-1,1,-2])),
        shift:path((.28,[1,1.3,2]),(.55,[0,1,1]),(.78,[-1,.62,2]))})
    r.clip('run_start',.23*weight,{pitch:[(0,ZERO),(.25,[1,4,-2]),(1,[15,24,-17])]})
    r.clip('run',.63*weight,{pitch:[(0,[15,24,-17]),(.5,[18,22,-12]),(1,[15,24,-17])],
                             shift:path((.25,[-.38,.52,0]),(.75,[.38,-.4,0]))},'loop')
    r.clip('run_end',.26*weight,{pitch:[(0,[15,24,-17]),(.62,[1,3,-4]),(.84,[-1,0,1]),(1,ZERO)]})
    r.clip('ads_end',.19*weight,{shift:[(0,[1,.5,-.5]),(.65,[.33,.14,0]),(1,ZERO)]})
    r.clip('ads',.18*weight,{shift:[(0,ZERO),(.35,[.33,.14,0]),(1,[1,.5,-.5])]})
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
                 right:path((.17,[-2,1.5,2]),(.33,[-3,4,2]),(.51,[-3,4,-4.2]),(.76,[-3,4,2]),(.89,[-2,1.5,2])),
                 pitch:path((.3,[3,0,-8]),(.55,[4,1,-8]),(.81,[1,0,-4]))}
        r.clip('bolt',1.02,cycle)
        for empty in [False,True]:
            tracks = {k:list(v) for k,v in cycle.items()}
            for k in tracks:
                tracks[k] = [(t*.75 if t<=.49 else .72+(t-.56)*.28/.44,v) for t,v in tracks[k]]
            tracks[left] = path((.35,ZERO),(.46,[3,6,-10]),(.55,[0,5,-10]),(.64,[0,2,-10]),(.74,[3,5,-10]))
            tracks['round','position'] = path((.35,ZERO),(.36,[0,0,0]),(.48,[3,6,0]),(.55,[0,5,0]),(.64,ZERO))
            tracks['round','scale'] = [(0,[.001]*3),(.45,[.001]*3),(.46,[1]*3),(.62,[1]*3),(.64,[.001]*3),(1,[.001]*3)]
            if empty:
                # Start with the action open, keep the firing hand at the handle.
                for key in (right,('bolt','rotation'),('bolt','position')):
                    keys = tracks[key]
                    tracks[key] = [(0,keys[3][1]),*keys[4:]]
            r.clip('reload_empty' if empty else 'reload_tactical',2.5,tracks)
        return
    for empty in [False,True]:
        end = .72 if empty else .87
        reach = [0,-2.6,-1] if pistol else [1,-6,-6]
        travel = [1.5,-7,-1.49] if pistol else [3,-11,4]
        grip = [i+j for i,j in zip(reach,travel)]
        tracks = {pitch:path((.09,[2,0,1]),(.21,[-11,6,-19]),(end-.11,[-9,6,-17]),(end,[-5,3,-13]),(.95,[.6,0,.42])),
                  ('magazine','position'):path((.23,ZERO),(.28,[0,-.8,0]),(.41,travel),(.49,travel),
                                              (end-.08,[0,-1,0]),(end,ZERO)),
                  left:path((.08,[1,-.3,0]),(.22,reach),(.28,[reach[0],reach[1]-.8,reach[2]]),
                            (.41,grip),(.49,grip),(end,reach),(.91,[2,-1,-1]))}
        if not pistol:
            tracks['magazine','rotation'] = path((.23,ZERO),(.31,[-19,0,0]),(.43,[-27,3,-4]),(end-.07,[-14,0,0]),(end,ZERO))
        if empty:
            if pistol:
                tracks['slide','position'] = [(0,[0,0,-1.62]),(.76,[0,0,-1.62]),(.81,ZERO),(1,ZERO)]
            else:
                tracks['carrier','position'] = path((.79,ZERO),(.86,[0,0,-4.47]),(.89,ZERO))
                tracks[left] = tracks[left][:-2]+[(.79,[-2,2,-9]),(.86,[-2,2,-13.47]),(.93,[-2,2,-8]),(1,ZERO)]
        if pistol:
            tracks['magazine','position'][2] = (.28,[0,-.8,-.17])
            tracks['magazine','position'][-3] = (end-.08,[0,-1,-.21])
        r.clip('reload_empty' if empty else 'reload_tactical',1.5 if pistol else 2.5,tracks)


def author(name,path):
    rig = Rig(name)
    {'AK47':kalashnikov,'kar98k':mauser,'P226':pistol}[name](rig)
    movement(rig)
    rig.export(path)

