"""Orkhon. The muster register, a permanent two-storey barrier at the salt pass."""
from exchange_site import Build, review, space, use, part, rect, stair, slab

hall = Build("The two seals at the salt pass")
put = hall.set
cells = hall.cells
black = part("stock","basalt")
lime = part("stock","pale_plaster")
lacquer = part("stock","lacquer")
oak = "dark_oak_planks"
cedar = "spruce_planks"
chestnut = "spruce_log[axis=y]"
red = part("stock","terracotta")
tile = part("stock","slate")
grille = part("screen","timber")
glass = "glass"
kerb = part("curb","basalt")
floor = "stone_bricks"
iron = part("grille","ironwork")
straw = "birch_planks"


def run(x,z,u,v,y,k):
    for a,b in rect(x,z,u,v):
        put(a,y,b,k)


def pier(x,z,y,top,k):
    hall.box((x,y,z),(x,top,z),k)


def remove(x,z,u,v,y,h):
    for i,j in rect(x,z,u,v):
        for b in range(y,h+1):
            cells.pop((i,b,j),None)


# The road crosses the building. The writing clerk and stable hand use distinct
# returns. Seven clear columns remain between the gate shoes.
for x,z in rect(0,0,28,24):
    mat = "dirt" if z>=17 else "cobblestone"
    if 11<=x<=17:
        mat = ("cobblestone" if x in (12,16) else "stone")
    if (x in (10,18) and z not in (4,16,21)) or z in (2,19) and x not in range(11,18):
        mat=black
    put(x,0,z,mat)

run(4,6,9,16,0,cedar)
run(19,6,24,16,0,cedar)
for x in (4,10,18,24):
    for z in (7,11,15):
        put(x,1,z,black)
        pier(x,z,2,6,chestnut)
        put(x,5,z,lacquer)
        for dx,dz,turn in ((0,-1,0),(1,0,1),(0,1,2),(-1,0,3)):
            put(x+dx,6,z+dz,part("bracket","lacquer",turn))
    run(x,5,x,17,7,chestnut)
for z in (7,11,15):
    run(2,z,26,z,7,chestnut)
    run(10,z,18,z,6,lacquer)
    for x in (11,17):
        put(x,5,z,part("brace","lacquer",1 if x==11 else 3))

# The western wall bears a stair. An enclosed armory sits opposite a low tack hatch.
for z in range(7,16):
    pier(4,z,1,4,lime)
    pier(24,z,1,4,lime)
    for x in [4,24]:
        put(x,1,z,black)
        put(x,4,z,oak)
for x in (4,24):
    for z in (7,11,15):pier(x,z,2,5,chestnut)
    for z in (9,13):
        put(x,2,z,grille);put(x,3,z,grille)
for z in [7,15]:
    for x in [5,6,7,8,9,19,20,21,22,23]:
        pier(x,z,1,5,lime)
        put(x,4,z,oak)
    for x in (5,8,9,20,23):
        put(x,2,z,grille);put(x,3,z,grille)
    remove(8,z,8,z,1,3)
    remove(19,z,19,z,1,3)
for z in (7,8,9,13,14,15):
    pier(18,z,1,4,chestnut if z in (7,15)else lime)
    if z in (8,9,13,14):put(18,2,z,grille)
run(20,11,23,11,1,cedar)
for x in (21,23):pier(x,11,2,3,iron)
run(21,13,23,13,1,oak)
for z in (8,9,10):put(23,1,z,"bookshelf")
for z in (10,12):put(5,1,z,"bookshelf")

# Stair ascends clear of the road to the upper ledger walk.
flight=[[6,1,4]]
for y in range(1,8):
    z=y+4
    pier(6,z,0,y-1,cedar)
    put(6,y,z,stair("spruce","south"))
    remove(6,z,6,z,y+1,y+3)
    flight.append([6,y,z])
flight.append([6,8,12])
for z in range(5,12):
    pier(5,z,1,z-4,oak)
    put(5,z-3,z,part("fence","timber"))
    put(7,z-3,z,part("baluster","limestone"))
for z in (5,7,9,11):pier(7,z,1,z-4,chestnut)

# Sliding screens, white panels and an outside guard walk, distinct from the queue.
run(3,5,25,17,7,cedar)
remove(6,7,6,10,7,7)
for x in range(3,26):
    for z in (5,17):
        put(x,7,z,chestnut)
        put(x,8,z,part("fence","timber"))
        if (x-3)%4==0:put(x,8,z,lacquer)
for x in [3,25]:
    for z in range(6,17):put(x,8,z,part("fence","timber"))
for z in [7,15]:
    for x in range(4,25):
        pier(x,z,8,11,lime)
        if x in (4,8,10,14,18,20,24):pier(x,z,8,12,chestnut)
        elif x==6 and z==7:
            pier(x,z,9,11,oak)
        elif x in (11,12,13,15,16,17,21,22,23,5,6,7):
            put(x,9,z,grille)
            put(x,10,z,glass if x%2==0 else grille)
        put(x,11,z,lacquer)
    remove(12,z,13,z,8,10)
for x in (4,24):
    for z in range(8,15):
        pier(x,z,8,11,lime)
        if z in (10,12):pier(x,z,8,12,chestnut)
        else:put(x,9,z,part("screen","timber",1))
    run(x,7,x,15,11,lacquer)
for z in (6,9,13,16):
    run(3,z,25,z,12,chestnut)
for x in (4,8,10,14,18,20,24):
    run(x,5,x,17,12,oak)
    for z in (5,17):
        put(x,11,z,part("bracket","lacquer",0 if z==5 else 2))
for z in (11,13):
    run(10,z,14,z,8,straw)
    run(17,z,22,z,8,straw)
run(19,9,22,9,8,"bookshelf")
run(8,8,8,13,8,oak)
for x in (9,16,21):
    put(x,11,11,"glowstone")
for x in (10,18):
    for z in (6,16):
        put(x,5,z,part("fence","timber"));put(x,4,z,"glowstone");put(x,3,z,part("slab","basalt"))
for x in (13,14,15):
    put(x,5,7,"red_wool")
    put(x,5,15,"white_wool")
    put(x,9,5,"red_wool")

# Lower hip returns on all four sides. Above the third run the short axis
# switches to a gable. Ridge-end blocks project past its plaster face.
for x,z in rect(0,3,28,19):
    end=min(x,28-x)
    e=min(z-3,19-z)
    endFace=1 if x<14 else 3
    side=0 if z<11 else 2
    toe=min(end,e)
    if toe<4:
        y=12+[0,0,1,1][toe]
        up=int(end<3 and e<3 and end+e<4)
        if up:y+=1
        face=endFace if end<e else side
        if end==e:
            cap=part("hip_cap","ceramic",{(True,True):0,(False,True):1,(False,False):2,(True,False):3}[x<14,z<11])
        elif toe==0:cap=part("swept","ceramic",face)
        else:cap=part("low_pitch" if toe%2==0 else "slope","ceramic",face)
        put(x,y,z,cap)
        put(x,y-1,z,oak if toe else part("eave","ceramic",face))
        if up:put(x,y-2,z,oak)
    else:
        y=14+e-4
        if x in [5,23]:
            pier(x,z,13,y-1,lime)
            if z in (9,11,13):pier(x,z,13,y-1,chestnut)
        put(x,y-1,z,oak)
        put(x,y,z,part("slope","ceramic",side) if e!=8 else tile)
        if e==8:put(x,y+1,z,part("ridge","ceramic",1))
        elif end==4:put(x,y,z,part("verge","lacquer",endFace))
for x in range(4,25):
    if x%4==0:put(x,17,11,black)
    if x in (4,24):
        put(x,19,11,tile)
        put(x,20,11,part("hip_cap","ceramic",1))
for z in (4,18):
    for x in (3,25):
        pier(x,z,8,10,chestnut)
        put(x,11,z,part("capital","basalt"))
        put(x,7,z,chestnut)
        put(x,6,z,part("bracket","lacquer"))

# Inward-facing mounting court, offset tether rail. No bedroom in the horse line.
for x in (2,7,21,26):
    for z in (19,23):
        pier(x,z,1,3,chestnut);put(x,4,z,oak)
for a,b in [(2,7),(21,26)]:
    for z in [19,23]:run(a+1,z,b-1,z,2,part("fence","timber"))
    for x in range(a,b+1):
        put(x,4,21,oak)
        for z in (19,20,22,23):
            put(x,4,z,part("eave","ceramic",0 if z<21 else 2))
    run(a,21,b,21,5,part("ridge","ceramic",1))
    run(a,23,b,23,1,part("slab","basalt"))
    for x in (a,b):put(x,4,23,oak)
for x in (3,4,5,6):put(x,1,22,"birch_planks")
for x in (23,24,25):put(x,1,22,part("slab","limestone"))
for x in [1,27]:
    for z in range(1,6):put(x,1,z,black)
    for z in (1,5):
        pier(x,z,1,3,chestnut)
        put(x,4,z,part("hip_cap","ceramic"))
    run(x,2,x,4,2,part("fence","timber"))
for x in (10,18):
    for z in (2,20):
        put(x,1,z,black);put(x,2,z,part("baluster","basalt"))
        put(x,3,z,"glowstone");put(x,4,z,part("slab","basalt"))

put(6,7,11,stair("spruce","south"))
review(hall,"orkhon.edict",(29,25),14,[
    space("west","dispatch and stair",5,8,9,14,(8,9)),
    space("east","saddlery and arms",19,8,23,14,(20,9)),
    space("upper","mounted service rolls",7,8,23,14,(15,10),7),
    space("yard","rider handover",8,19,20,23,(14,21))],
    dict(npc=[13,1,7],guard=[16,1,12],recruitment=[9,1,10],administration=[16,8,9],weapons=[20,1,10],
         objects=[use("ledger shelves",20,8,9,0,1),use("issue partition",22,1,11,0,-1),use("tally",5,1,12,0,1)]),
    dict(author="GVCO",study="Imperial dispatch chamber over a seven-wide rider passage",
         precedent="Castle Edo 6c032a86 YZX 109 X6..18; Japanese Stables c9a2790b; measured ledger revision 2"),[flight])
