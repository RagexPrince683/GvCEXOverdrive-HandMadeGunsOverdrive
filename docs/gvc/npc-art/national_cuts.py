"""Adult garment construction. Coordinates match NpcClothing layers, including leg-mounted panels."""
from dataclasses import dataclass

# Cut, embroidery and drape are selected separately from cloth colour.
# All cuts use the caller's native Pattern and Box implementation.
LOOM = {
    "jusi": ["..6556..", ".656565.", "4.6556.4", "..6556..", ".4.55.4.", "4..55..4", ".4.55.4.", "...55...", "..4554.."],
    "camisa": ["4......4", ".444444.", "..4..4..", "...44...", ".4....4.", "..4444.."],
    "terno": ["66....66", ".664466.", "..6666..", "...66...", "..4..4..", ".4....4.", "4......4"],
    "sailor": ["22....22", ".22..22.", "..2222..", "...55...", "...55...", "..5555.."],
    "bolero": ["55....55", "55....55", ".5....5.", "..5..5..", "...55...", "55....55", "55555555"],
    "wrap": ["65....56", ".65..56.", "..6556..", "..566...", ".56.....", "56......", "6......."],
    "deel": ["4......4", ".444444.", "......66", ".....6.4", ".....6..", ".....6.4", ".....6..", ".....6.4"],
    "ao": ["..5555..", "...66...", "....6...", ".....6..", "......6.", ".....4.6", "....4..6", "......46"],
    "stand": ["..5555..", "55.55.55", "...55...", "44.55.44", "55.55.55", "...55...", "....5..."],
    "button": ["..6..6..", "..6556..", "...55...", ".6655.6.", ".6655...", "...55..."],
    "thobe": [".55..55.", "..5555..", "...55...", "...55.5.", "...55...", "...55..."],
    "abaya": ["65....56", ".65..56.", "..6556..", "..6556..", "..6556..", "..6556..", "..6556..", "..6556..", "..6556..", "..6556..", "..6556..", "..6556.."],
    "garden": ["55....55", "55.44.55", "5.4554.5", ".4.55.4.", "55.44.55", "5.4554.5", ".4.55.4.", "5.4554.5", "55.44.55"],
    "wadi": ["5......5", ".55..55.", "...44...", ".5.44.5.", "5..44..5", ".5.44.5.", "....4..."],
    "suit": ["l......l", "ll....ll", ".ll..ll.", "..l..l..", "..l..l..", "...ll...", "...ll.77", "...ll...", ".pp..pp."],
    "deck": ["5..55..5", "55....55", ".555555.", "..5..5..", "...55...", "...55...", "55....55"],
    "shell": ["lll..lll", "l..ss..l", "...ss...", "..p.ss..", "..ppss..", "....ss..", "pppppppp", "....ss..", ".pp.sspp"],
    "zip": ["l......l", "ll....ll", "..lssl..", "...ss...", ".ppsspp.", ".p.ss.p.", "p..ss..p", "p..ss..p", "pppssppp", "...ss..."],
    "rig": ["ll....ll", ".l....l.", ".l....l.", ".LLLLLL.", ".l....l.", ".lppppl.", ".l....l.", ".llllll.", "l......l"],
    "coat": ["44....44", ".44..44.", "..4..4..", "..4554..", "...55...", "..4554..", "...55...", "..4554.."],
    "denim": ["LL....LL", "..L..L..", "...LL...", "LLLssLLL", ".L.ss.L.", ".LLssLL.", "...ss...", ".p.ss.p.", "pppssppp"],
    "ribbon": ["..l..l..", "...ll...", "llllllll", "........", "ppp..ppp", "ppp..ppp", "........", "lllll..." ],
    "flame": ["ll....ll", ".ll..ll.", "..l..l..", "lll..lll", "l.p..p.l", "l.p..p.l", "l.pppp.l", "l......l", "pppppppp"]
}


@dataclass(frozen=True)
class Cut:
    front: str
    hem: str = ""
    sleeve: str = "straight"
    belt: str = ""
    hat: str = ""
    detail: str = ""


# Each pattern represents a different arrangement of pieces and seams.
CUTS = {
    # Island high streets, fishing barangays and formal events
    "port_dispatch": Cut("button","vent","elbow","","","ticket"),
    "school_coat": Cut("button","pleat","elbow","","","ribbon"),
    "terrace_jumper": Cut("rig","flare","elbow","pina","","sprig"),
    "bay_bolero": Cut("bolero","wrap","puff","weft","","fan"),
    "quay_short": Cut("camisa","","short","","","rope"),
    "canal_zip": Cut("zip","short","elbow","","","ticket"),
    "palm_jacket": Cut("denim","","elbow","","","towel"),
    "relay_office": Cut("stand","vent","straight","horse","","chain"),
    "rail_apron": Cut("rig","short","box","mill","","apron"),
    "pit_rigger": Cut("rig","","elbow","","","reflect"),
    "storeman": Cut("zip","","straight","","","tools"),
    "canal_wrap": Cut("wrap","short","elbow","","","pocket"),
    "grain_merchant": Cut("ao","vent","straight","","","ledger"),
    "valley_jacket": Cut("shell","vent","elbow","woven","","ledger"),
    "industrial_smock": Cut("shell","","elbow","","","reflect"),
    "convoy_harness": Cut("rig","","straight","","","barcode"),
    "winter_shift": Cut("coat","short","box","pass","fur","reflect"),
    "barong": Cut("jusi","vent","straight","","","eyelet"),
    "dock_barong": Cut("jusi","short","elbow","","","pocket"),
    "camisa_saya": Cut("camisa","flare","puff","pina","","weft"),
    "butterfly_terno": Cut("terno","train","wing","pina","","sprig"),
    "tapis": Cut("camisa","wrap","elbow","weft","","apron"),
    "mestiza": Cut("bolero","flare","wing","pina","","eyelet"),
    "market_panuelo": Cut("sailor","wrap","puff","weft","","satchel"),
    "sail_dress": Cut("sailor","pleat","elbow","","","bow"),
    "floral_shift": Cut("camisa","pleat","short","","","sprig"),
    "boardwalk": Cut("ribbon","","short","","","satchel"),
    "alley_parka": Cut("zip","short","box","","","satchel"),
    "harbour_suit": Cut("suit","","straight","","","ledger"),
    "linen_blazer": Cut("suit","short","elbow","","","pocket"),
    "island_house": Cut("jusi","wrap","short","","","weft"),
    "rice_crew": Cut("button","","elbow","weft","straw","towel"),
    "boatwright": Cut("rig","","elbow","","","tools"),
    "quay_vendor": Cut("bolero","vent","elbow","","","apron"),
    "boatman": Cut("deck","","short","","","towel"),
    # Empire: provincial wrap, divided trousers and formal riding robes
    "provincial_deel": Cut("deel","overlap","straight","horse","crown","knot"),
    "relay_deel": Cut("deel","vent","box","horse","","satchel"),
    "kimonos": Cut("wrap","train","wide","obi","","fan"),
    "hakama": Cut("wrap","pleat","wide","obi","","pleats"),
    "haori": Cut("bolero","short","wide","obi","","knot"),
    "festival_yukata": Cut("wrap","flare","wide","obi","","sprig"),
    "relay_shearling": Cut("deel","overlap","box","horse","fur","lining"),
    "stablehand": Cut("wrap","short","elbow","horse","","tools"),
    "rice_smock": Cut("wrap","short","elbow","","straw","towel"),
    # Rice districts
    "ao_dai": Cut("ao","slits","straight","","","sprig"),
    "metro_ao": Cut("ao","vent","elbow","","","knot"),
    "ao_ba_ba": Cut("button","short","elbow","","","pocket"),
    "rice_straw": Cut("button","short","elbow","","cone","towel"),
    "canal_tunic": Cut("stand","vent","elbow","","cone","apron"),
    "cadre_suit": Cut("stand","","straight","","cadre","pocket"),
    "tricycle_jacket": Cut("zip","","straight","","","satchel"),
    "co_op": Cut("stand","short","straight","","","ledger"),
    # Valley councils
    "wadi_thawb": Cut("garden","train","straight","woven","veil","weft"),
    "wadi_tatreez": Cut("garden","overlap","box","woven","","diamond"),
    "loose_sirwal": Cut("wadi","baggy","elbow","woven","checked","knot"),
    "pump_hand": Cut("rig","baggy","elbow","","","tools"),
    "fig_harvest": Cut("wadi","vent","elbow","woven","wrap","towel"),
    "council_robe": Cut("wadi","overlap","straight","woven","turban","ledger"),
    "woven_veil": Cut("wadi","wrap","straight","woven","veil","diamond"),
    "check_vest": Cut("bolero","short","straight","","checked","pocket"),
    "wadi_coat": Cut("coat","overlap","box","woven","turban","lining"),
    "wadi_shop": Cut("button","short","elbow","","","apron"),
    "wadi_student": Cut("zip","","straight","","veil","satchel"),
    # Concession coast
    "thobe": Cut("thobe","straight","straight","","ghutra","pocket"),
    "summer_thobe": Cut("thobe","straight","elbow","","","pocket"),
    "bisht": Cut("abaya","overlap","wide","","ghutra","filigree"),
    "diwan_abaya": Cut("abaya","train","wide","","silk","filigree"),
    "pearl_abaya": Cut("abaya","straight","straight","","silk","sprig"),
    "souq": Cut("thobe","straight","straight","","turban","ledger"),
    "fuel_agent": Cut("suit","","straight","","ghutra","ledger"),
    "pearl_blazer": Cut("bolero","vent","box","","silk","pocket"),
    "pearl_tailoring": Cut("suit","pleat","straight","","","filigree"),
    "well_keeper": Cut("thobe","vent","elbow","","wrap","apron"),
    # Civil institutions elsewhere
    "harbour_duffel": Cut("coat","short","box","","","toggle"),
    "channel_smock": Cut("deck","short","elbow","","","towel"),
    "naval_knit": Cut("deck","","straight","","","knit"),
    "press_operator": Cut("rig","","straight","","","tools"),
    "pioneer_coat": Cut("stand","short","box","mill","fur","lining"),
    "linen_chore": Cut("denim","","elbow","","","pocket"),
    "lease_rider": Cut("denim","short","elbow","","stock","tools"),
    "drill_shirt": Cut("button","","elbow","","","reflect"),
    "range_jacket": Cut("shell","","straight","","stock","satchel"),
    "guild_loden": Cut("coat","short","straight","pass","","lining"),
    "pass_vest": Cut("bolero","","straight","","","chain"),
    "ridge_shell": Cut("zip","short","box","","","reflect"),
    "courier_shell": Cut("shell","","straight","","","barcode"),
    "contract_office": Cut("suit","","straight","","","barcode"),
    "depot_polo": Cut("ribbon","","elbow","","","barcode"),
    # Service pieces retain the production kit slots, badges and specialist layers.
    "reef_marine": Cut("deck","","elbow","","","tabs"),
    "reef_dress": Cut("jusi","","straight","pina","","tabs"),
    "banner_deel": Cut("deel","split","straight","horse","","tabs"),
    "palace_wrap": Cut("wrap","split","straight","obi","","tabs"),
    "cooperative_drill": Cut("stand","","elbow","","","tabs"),
    "guard_tunic": Cut("thobe","split","straight","court","","tabs"),
    "brigade_smock": Cut("wadi","split","elbow","woven","","tabs"),
    "rail_tabs": Cut("stand","","straight","mill","","tabs"),
    "pass_sapper": Cut("shell","","straight","pass","","tabs"),
    "range_section": Cut("denim","","elbow","","","tabs"),
    "fleet_blues": Cut("deck","","straight","","","tabs"),
    "contract_rig": Cut("zip","","straight","","","tabs"),
    "furnace_apron": Cut("flame","split","straight","smith","","tabs"),
}

# Never share a UV window within one look. Mutually exclusive crown cuts reuse the same region.
def sew(p, name, Box, dye, materials):
    base, lining, trim, belt, metal, skin = materials
    cut, im = CUTS[name], p.image
    def canvas(x,y,side,w,h):
        return (6,-5,3,-3)[(x + y*3 + side) % 4]
    def silk(x,y,side,w,h):
        return (7,1,-7,-3)[(x+y//4+side)%4]
    def pleat(x,y,side,w,h):
        return (7,-18,0,5)[x%4]

    def trimline(part, channel, y, shade=0):
        for face in range(2,6):
            part.ink(im,face,0,y,part.faces[face][2],1,channel,shade)

    wide = cut.sleeve in ("box","wide","wing","puff")
    length = {"short":4, "elbow":7, "wing":5,"puff":6}.get(cut.sleeve,11)
    fancy = cut.front in ("jusi","terno","abaya","ao","suit","garden")
    weave = silk if fancy else canvas
    p.body.fill(im,base,-9,weave=weave)
    p.jacket.fill(im,base,weave=weave)
    for arm, sleeve in zip(p.arms,p.sleeves):
        arm.fill(im,skin)
        arm.fill(im,base,last=length,faces=(0,2,3,4,5),weave=weave)
        sleeve.fill(im,base,first=0,last=length,faces=(0,2,3,4,5),weave=weave)
        if length<10:
            sleeve.ink(im,1,0,0,p.limb,p.limb,skin)
        for side in (2,3,4,5):
            sleeve.ink(im,side,0,length-1,p.limb,1,trim if fancy else lining,12)
            if cut.front in ("deel","wrap","garden","deck"):
                sleeve.ink(im,side,0,length-3,p.limb,1,lining,-6)
    if wide:
        cuff=Box(108,44,4,6,4)
        cuff.fill(im,base,8,weave=pleat if cut.sleeve in ("wing","puff") else silk)
        trimline(cuff,trim,5)
        if cut.sleeve in ("wide","wing"):
            trimline(cuff,lining,1,-6)
            trimline(cuff,trim,3,6)
    dyes={"l":lining,"s":metal,"p":belt,"L":trim}
    for y,row in enumerate(LOOM[cut.front]):
        for x,ch in enumerate(row):
            if ch!=".":
                p.jacket.ink(im,3,x,y,1,1,dyes.get(ch,lining if ch=="2" else trim),
                             (int(ch)-5)*10 if ch.isdigit() else 0)
    p.jacket.ink(im,3,3,0,2,1,skin)
    p.jacket.ink(im,5,0,0,8,1,lining,-2)
    # Side vents, plackets and the reverse yoke distinguish the cut even without a hat.
    if cut.front=="jusi":
        # Real barong fronts have twin embroidered runs flanking the opening.
        p.jacket.stencil(im, [".6....6.", "5.6..6.5", ".5.66.5.", "..5..5..", ".6.55.6."], lining, y=3)
        p.jacket.ink(im,3,3,1,2,8,base,-11)
        for y in (2,4,6):
            p.jacket.ink(im,3,4,y,1,1,trim,5)
        trimline(p.jacket,lining,10,-7)
        p.jacket.stencil(im,["...66...",".4.44.4.","..5445..","..5..5..",".4.44.4.","...66..."],trim,side=5,y=2)
        for x in (0,6):
            p.jacket.ink(im,3,x,2,2,7,base,22)
    elif cut.front in ("sailor","deck","wrap"):
        p.jacket.stencil(im,["55555555","5......5","5......5","55555555"],lining,side=5)
    elif cut.front=="button":
        for x in (0,5):
            p.jacket.ink(im,3,x,6,3,3,base,-14)
            p.jacket.ink(im,3,x,6,3,1,lining,3)
    if cut.detail=="tabs":
        if cut.front=="deck":
            for sleeve in p.sleeves:
                sleeve.ink(im,3,0,length-3,p.limb,1,trim,14)
        elif cut.front=="stand":
            p.jacket.ink(im,3,1,1,2,1,trim,2)
            p.jacket.ink(im,3,5,1,2,1,trim,2)
        elif cut.front=="wadi":
            for x in range(6):
                p.jacket.ink(im,3,x+1,2+x,1,2,belt,5)
                p.jacket.ink(im,3,x+1,2+x,1,1,trim,-11)
    if cut.detail in ("ticket","ribbon","rope"):
        p.jacket.ink(im,3,5,3,2,3,lining,4)
        p.jacket.ink(im,3,5,3,2,1,metal,-11)
        for y in range(4):
            p.jacket.ink(im,3,y,1+y,1,2,belt,8)
        trimline(p.jacket,trim,9,6)
    if cut.detail in ("apron","tools","barcode"):
        p.jacket.ink(im,3,1,3,6,9,lining,-8)
        for x in (1,6):
            p.jacket.ink(im,3,x,0,1,5,belt,-8)
        p.jacket.ink(im,3,1,7,6,1,trim,5)
        p.jacket.ink(im,3,3,8,1,3,metal,-24)
        if cut.detail=="barcode":
            p.jacket.ink(im,3,1,3,6,2,belt)
            for x in (1,3,4):
                p.jacket.ink(im,3,x,3,1,2,trim,8)
    if cut.detail in ("reflect","tabs","knit"):
        for sleeve in p.sleeves:
            sleeve.ink(im,3,0,1,4,1,trim,12)
        if cut.detail=="reflect":
            trimline(p.jacket,trim,7)
            trimline(p.jacket,metal,8)
        if cut.detail=="knit":
            for y in (3,5,7,9):
                trimline(p.jacket,lining,y,-4)
    if cut.detail in ("ledger","pocket","tabs","chain"):
        p.jacket.ink(im,3,5,4,2,2,lining,3)
        p.jacket.ink(im,3,5,4,2,1,metal,-15)
    if cut.detail=="satchel":
        for y in range(12):
            p.jacket.ink(im,3,y//2+1,y,2,1,belt,3)
            p.jacket.ink(im,5,6-y//2,y,2,1,belt,2)
        p.jacket.ink(im,3,4,8,4,4,belt,-13)
        p.jacket.ink(im,3,4,9,4,1,trim,4)
    if cut.detail in ("diamond","filigree","sprig","weft"):
        p.jacket.stencil(im,[".6....6.","6.5..5.6",".6....6."],trim,y=6)
        trimline(p.jacket,trim,10)
    if cut.detail in ("bow","knot","chain","toggle","lining","fan"):
        p.jacket.stencil(im,[".44..44.",".556655.","...55..."],trim,y=4)
        if cut.detail=="toggle":
            for y in (3,6,9):
                p.jacket.ink(im,3,2,y,4,1,belt)
                p.jacket.ink(im,3,3,y,2,1,metal)
    if cut.detail=="towel":
        p.jacket.ink(im,3,0,0,2,8,lining,9)
        p.jacket.ink(im,3,0,6,2,1,trim,0)
        p.jacket.ink(im,5,6,0,2,5,lining,7)
    if cut.hem:
        long = cut.hem in ("straight","train","wrap","flare","overlap","slits")
        cloth = lining if cut.hem in ("wrap","flare","pleat") else base
        for n, leg in enumerate(p.legs):
            leg.fill(im,cloth,first=0,last=9 if long else 5,weave=pleat if long else weave)
        if cut.hem=="short":
            p.split_hem.fill(im,cloth,weave=weave)
            trimline(p.split_hem,trim,4,6)
        else:
            drop = Box(64,48,4,9,5)
            drop.fill(im,cloth,weave=pleat if cut.hem in ("pleat","flare","baggy") else weave)
            edge={"vent":4,"split":5,"pleat":7,"baggy":7}.get(cut.hem,8)
            trimline(drop,trim,edge,5)
            if cut.hem in ("flare","train","wrap"):
                flare=Box(86,48,5,4,6)
                flare.fill(im,cloth,weave=pleat)
                trimline(flare,trim,2,10)
                trimline(flare,lining if cut.hem=="train" else base,3,-9)
            if cut.hem in ("slits","overlap","wrap","vent","split"):
                for face in [3,5]:
                    drop.ink(im,face,0,0,1,edge,trim,5)
            if cut.hem=="baggy":
                trimline(drop,belt,8)
        if cut.hem in ("straight","overlap","train","flare","pleat","wrap"):
            p.hem.fill(im,cloth,last=6 if long else 5,weave=pleat)
            trimline(p.hem,trim,5 if long else 4,0)
    if cut.belt:
        sash=Box(175,32,8,2,4)
        sash.fill(im,lining if cut.belt in ("woven","obi","horse") else belt,weave=weave)
        trimline(sash,trim,1)
        if cut.belt=="obi":
            bow=Box(204,32,5,3,2)
            bow.fill(im,trim,weave=pleat)
            bow.ink(im,3,2,0,1,3,belt)
        if cut.belt in ("woven","horse","smith"):
            sash.ink(im,3,2,0,2,2,metal,2)
    headgear(p, name, Box, materials)


def headgear(p, name, Box, materials):
    base, lining, trim, belt, metal, skin = materials
    cut, im = CUTS[name], p.image
    def silk(x,y,side,w,h):
        return (7,1,-7,-3)[(x+y//4+side)%4]
    def canvas(x,y,side,w,h):
        return (6,-5,3,-3)[(x + y*3 + side) % 4]
    def trimline(part, channel, y, shade=0):
        for face in range(2,6):
            part.ink(im,face,0,y,part.faces[face][2],1,channel,shade)

    hood=cut.hat
    if not hood:
        return
    if hood in ("cone","straw","stock"):
        # Stepped crown, tight binding, broken reed highlights, underside rings.
        for u,v,w,h in ((64,16,14,1),(212,48,10,1),(144,32,7,2),(203,32,5,2)):
            box=Box(u,v,w,h,w)
            box.fill(im,lining if hood=='stock' else trim,4-(w-7)*2,weave=canvas)
            trimline(box,belt if hood=='stock' else base,h-1,-4)
            if w==14:
                box.fill(im,lining if hood=='stock' else trim,3,weave=canvas,faces=[0,1])
    else:
        wrap=Box(144,32,8,8,8)
        cap=Box(64,16,9,3,9)
        shade=trim if hood in ("ghutra","silk","wrap","turban") else base
        def check(x,y,face,w,h):
            if hood=="checked":
                return (-31 if (x+y)%4==0 or (x-y)%4==0 else 3)
            return silk(x,y,face,w,h) if hood=="silk" else canvas(x,y,face,w,h)
        cap.fill(im,shade,weave=check)
        if hood in ("checked","ghutra","veil","silk","wrap"):
            wrap.fill(im,shade,weave=check,faces=[0,1,2,4,5])
            for x in (0,7):
                wrap.ink(im,3,x,0,1,8,shade,7)
            wrap.ink(im,3,0,0,8,2,shade)
            for y in (3,5,7):
                wrap.ink(im,5,0,y,8,1,lining,-8 if hood=="checked" else 1)
            for y in range(1,7):
                wrap.ink(im,4,5,y,1,1,trim,12)
            if hood in ("ghutra","checked"):
                trimline(cap,belt,1,-39)
                trimline(cap,belt if hood=="checked" else 3,2,-23)
            # The pointed fold is stitched to the nape. The front opening leaves six pixels clear.
            for y in range(5,8):
                wrap.ink(im,5,y-5,y,8-(y-5)*2,1,lining,-9)
            p.scarf.fill(im,shade,-8,weave=check)
            trimline(p.scarf,trim,1,6)
        if hood in ("turban","crown","cadre","fur"):
            peak=Box(201,32,6,3,6)
            peak.fill(im,shade,weave=canvas)
            if hood=="turban":
                for face in (2,3,4,5):
                    for x in range(9):
                        cap.ink(im,face,x,(x//3+face)%3,1,1,lining,7)
                trimline(peak,lining,1,-7)
            if hood in ("crown","fur"):
                trimline(cap,3,2,3)
                peak.ink(im,3,2,0,2,3,trim)
            if hood=="cadre":
                cap.ink(im,3,4,1,1,1,trim,26)


def add_patterns(register, Box, dye, materials):
    for name in ("check_vest", "thobe"):
        register("crown_" + name, headgear, name, Box, materials)
    for name in CUTS:
        register("cut_" + name, sew, name, Box, dye, materials)
# Three-cloth cards. Slots are garment, lower piece, woven or metal trim,
# belt and hard fittings. Distinct design counts always ignore the card.
CARDS = {
    "pina": "f4ead3/34445b/bd8342 efe4c5/435871/907249 f8f2de/54433c/c89452 d6e4e2/314457/558275",
    "festival": "f2c9a9/aa3055/ffd580 227982/183a5b/f9b969 a83b63/552043/f6c966 ebe4c9/af4b30/ebb44c 67498d/303762/ebb167",
    "strait": "30889e/234560/ffb643 29416e/485072/eb735d 6f9c8e/364844/f3dc79 cd5b57/3a4369/ffc366 f8ce6b/674047/238c9b",
    "lacquer": "4b4557/852e39/fbd394 295c67/242d45/dc9433 772632/583854/f3c052 2e435e/404461/e1d1ac 396760/424552/e39d57",
    "rice": "683744/283d42/c59175 295358/243846/cf9e71 896345/474338/a4ba96 41735a/253a36/d9ab65 884037/362f3b/e3a882",
    "lotus": "8b2557/f2d6c2/e9b852 128486/ebe5ce/ffc575 e1b255/673b55/f8ece5 815f96/e7dbe6/ffdbc4 923336/252c51/ffb751",
    "souk": "ebe6d4/dcc395/aa7845 f8f0dc/9d743b/d7ab48 e7e0cb/5b6b66/ac914f f9f5eb/8d9694/b7995c",
    "pearl": "212432/3f3846/f1b966 221f2c/483f43/cba762 102931/31515b/c6b993 251c23/462d39/f5ce76 275260/212c39/f1d69e",
    "wadis": "a47559/53443d/e2cfaf 857963/64453b/bb5846 5a5153/3d3542/eed5b1 b19568/5e4f44/853532 9a5446/594541/e5b686",
    "loom": "582b3e/953f30/e7b68b 39514a/843835/f3d6b6 302f36/9e4138/d39472 773e37/342931/e9bd85 594777/733a33/e3cfac",
}

# Ordered pairs are masculine and feminine pattern blocks. Identical cuts
# with different surface inks intentionally share the same selector bucket.
ISLAND = "maharlika"
EMPIRE = "orkhon"
RICE = "insurgency"
VALLEY = "qadir"
COURT = "crossroads"

# city / village / professional / retail / outdoor / workshop / formal
SOCIETY = {
    ISLAND: (
        "boardwalk alley_parka sail_dress floral_shift dock_barong linen_blazer",
        "island_house camisa_saya boatman boardwalk floral_shift tapis dock_barong",
        "harbour_suit linen_blazer dock_barong barong",
        "quay_vendor market_panuelo dock_barong alley_parka",
        "rice_crew tapis boatman dock_barong",
        "boatwright boatman quay_vendor",
        "barong butterfly_terno mestiza"),
    EMPIRE: (
        "haori relay_deel alley_parka harbour_suit",
        "provincial_deel relay_deel haori stablehand",
        "haori relay_deel hakama",
        "relay_deel haori provincial_deel",
        "stablehand rice_smock relay_deel",
        "stablehand haori",
        "hakama festival_yukata kimonos"),
    RICE: (
        "tricycle_jacket co_op ao_ba_ba metro_ao",
        "ao_ba_ba rice_straw canal_tunic co_op",
        "cadre_suit co_op metro_ao",
        "co_op canal_tunic ao_ba_ba",
        "rice_straw canal_tunic ao_ba_ba",
        "cadre_suit co_op",
        "ao_dai cadre_suit"),
    VALLEY: (
        "wadi_student check_vest loose_sirwal wadi_shop woven_veil",
        "fig_harvest loose_sirwal woven_veil wadi_tatreez check_vest",
        "council_robe check_vest wadi_student",
        "wadi_shop woven_veil loose_sirwal",
        "fig_harvest loose_sirwal pump_hand",
        "pump_hand check_vest",
        "council_robe wadi_thawb"),
    COURT: (
        "pearl_blazer summer_thobe thobe pearl_abaya fuel_agent pearl_tailoring",
        "summer_thobe thobe pearl_abaya well_keeper",
        "fuel_agent pearl_blazer pearl_tailoring thobe",
        "souq diwan_abaya pearl_abaya thobe",
        "well_keeper summer_thobe",
        "press_operator drill_shirt",
        "bisht diwan_abaya")
}

# Use the actual role IDs assigned by EntityCivilian. Keep children's climate
# pools, personal holdings, and custom factions on their existing fallback path.
INDUSTRIES = {
    "maritime": ("naval_knit harbour_duffel", "channel_smock", "channel_smock boatwright harbour_duffel"),
    "dunewatch": ("range_jacket drill_shirt","lease_rider drill_shirt","drill_shirt lease_rider pit_rigger industrial_smock"),
    "boreal": ("pioneer_coat linen_chore","linen_chore","press_operator linen_chore rail_apron"),
    "northline": ("guild_loden pass_vest","ridge_shell pass_vest","ridge_shell press_operator"),
    "free_company": ("contract_office courier_shell","depot_polo","courier_shell depot_polo convoy_harness storeman")
}

COLORS = {
    "barong":"pina", "dock_barong":"pina", "butterfly_terno":"festival",
    "mestiza":"festival", "camisa_saya":"festival", "market_panuelo":"festival",
    "reef_dress":"pina", "ao_dai":"lotus", "metro_ao":"lotus", "wadi_thawb":"loom",
    "wadi_tatreez":"loom", "woven_veil":"loom", "pearl_tailoring":"pearl",
    "pearl_blazer":"pearl", "diwan_abaya":"pearl", "pearl_abaya":"pearl",
    "summer_thobe":"souk", "thobe":"souk", "souq":"souk", "bisht":"pearl",
}

# Women also appear in the unisex options. A mantled dress, split tunic and
# trousered suit compete directly in the port cities.
DRESS = {"butterfly_terno","camisa_saya","mestiza","tapis","market_panuelo","sail_dress",
         "floral_shift","kimonos","festival_yukata","ao_dai","metro_ao","wadi_thawb",
         "wadi_tatreez","woven_veil","diwan_abaya","pearl_abaya","pearl_tailoring","pearl_blazer","school_coat","terrace_jumper","bay_bolero"}
MENS = {"barong","bisht","thobe","summer_thobe","souq","fuel_agent","provincial_deel","loose_sirwal"}

WEAR = {
    "maharlika":"reef_marine reef_dress",
    "orkhon":"banner_deel palace_wrap",
    "insurgency":"cooperative_drill cadre_suit",
    "crossroads":"guard_tunic guard_tunic",
    "qadir":"brigade_smock brigade_smock",
    "boreal":"rail_tabs rail_tabs",
    "northline":"pass_sapper guild_loden",
    "free_company":"contract_rig contract_office",
    "maritime":"fleet_blues fleet_blues",
    "dunewatch":"range_section range_jacket",
    "cinder_raiders":"furnace_apron furnace_apron",
}


def departments(manifest, gown, palette, colors, uniform):
    for name, bolts in CARDS.items():
        palette[name]=[colors(*selection.split("/")) for selection in bolts.split()]
    garment = {}
    # Civilian tailoring is authored only for the productive climates in the roster.
    details = {
        ISLAND: (("city", "port_dispatch school_coat quay_short"), ("village", "terrace_jumper bay_bolero"),
                 ("farmer", "terrace_jumper palm_jacket"), ("shopkeeper", "bay_bolero port_dispatch"),
                 ("worker","palm_jacket port_dispatch"), ("professional","port_dispatch school_coat")),
        EMPIRE: (("city","relay_office"),("worker","press_operator"),("professional","relay_office"),
                 ("shopkeeper","relay_office")),
        RICE: (("worker","canal_zip palm_jacket"),("shopkeeper","grain_merchant canal_wrap"),
               ("professional","grain_merchant tricycle_jacket"),("city","canal_zip")),
        VALLEY: (("city","valley_jacket"),("shopkeeper","valley_jacket"),
                 ("worker","storeman"),("professional","wadi_shop")),
        COURT: (("worker","industrial_smock"), ("farmer","well_keeper canal_wrap"),
                ("shopkeeper","fuel_agent"),("city","souq"))
    }
    for extra in details.values():
        for role, line in extra:
            for key in line.split():
                garment.setdefault(key, None)
    garment["winter_shift"] = None
    garment["relay_shearling"] = "lacquer"
    for nation, groups in SOCIETY.items():
        for specs in groups:
            for word in specs.split():
                if word not in CUTS:
                    raise ValueError(word)
                garment[word] = {ISLAND:"strait", EMPIRE:"lacquer", RICE:"rice", VALLEY:"wadis",COURT:"souk"}[nation]
    for groups in INDUSTRIES.values():
        for specs in groups:
            for word in specs.split():
                garment.setdefault(word,None)
    for name,fabric in garment.items():
        style=CUTS[name]
        hot = fabric in {"strait","rice","souk","wadis"}
        rugged = style.detail in {"tools","reflect","towel"} or name in {"stablehand","wadi_coat","relay_shearling","press_operator"}
        base = "loose_trousers" if style.hem in {"baggy","slits","train","straight","overlap"} else "chinos"
        if name in ("alley_parka","boardwalk","tricycle_jacket","haori","linen_chore","lease_rider"):
            base="jeans"
        shoe = "work_boots" if rugged else "sandals" if hot and style.hem else "service_shoes"
        if name in ("alley_parka","boardwalk","sail_dress","floral_shift","depot_polo","tricycle_jacket"):
            shoe="trainers"
        if name in ("boardwalk","boatman"):
            base="tailored_shorts"
        if name in ("rice_crew","fig_harvest","range_jacket","pump_hand","press_operator","boatwright"):
            base="cargo"
        if name in ("fuel_agent","harbour_suit","contract_office"):
            base="dress_trousers"
        if name in ("winter_shift","pioneer_coat","guild_loden","ridge_shell","relay_shearling","wadi_coat","harbour_duffel"):
            base,shoe = "insulated_trousers","winter_patrol_boots"
        outfit_flags = "boot" if shoe in ("work_boots","winter_patrol_boots") else ""
        gown("local_"+name, f"{base} {shoe} cut_{name}", head=11 if style.hat else 0,
             flags=outfit_flags, palette=COLORS.get(name,fabric))
        if shoe in ("work_boots","winter_patrol_boots"):
            manifest["local_"+name]["footwear"]=shoe
    for code,(field,service) in ((k,v.split()) for k,v in WEAR.items()):
        uniform[code]["detail"]="cut_"+field
        uniform[code]["command"]="cut_"+service
    rules={}
    for code,groups in SOCIETY.items():
        rules[code]={}
        for side in ("men","women"):
            for role,words in zip(("city","village","professional","shopkeeper","farmer","worker","ceremony"),groups):
                pool=["local_"+key for key in words.split() if key not in (MENS if side=="women" else DRESS)]
                if not pool:
                    raise ValueError((code,side,role))
                rules[code][side+"."+role]=pool
    for code,(town,grow,repair) in INDUSTRIES.items():
        rules[code]={"city":town.split(),"village":grow.split(),"worker":repair.split(),
                     "farmer":grow.split(),"shopkeeper":town.split(),"professional":town.split()}
        rules[code]={k:["local_"+x for x in groups] for k,groups in rules[code].items()}
    for code, extras in details.items():
        for occupation, items in extras:
            for sex in ("men", "women"):
                pool = rules[code][sex+"."+occupation]
                for item in items.split():
                    if item in (MENS if sex == "women" else DRESS):
                        continue
                    if "local_"+item not in pool:
                        pool.append("local_"+item)
    for country, workers in {
        RICE: "industrial_smock palm_jacket cadre_suit co_op",
        EMPIRE: "press_operator rail_apron stablehand",
        "maritime": "channel_smock boatwright press_operator",
        "boreal": "press_operator rail_apron linen_chore",
        "northline": "guild_loden ridge_shell storeman",
        "dunewatch": "industrial_smock lease_rider pit_rigger",
        "free_company": "convoy_harness storeman courier_shell"
    }.items():
        rules[country]["mechanic"] = ["local_"+x for x in workers.split()]
    for code, winter in {
        "boreal": "winter_shift rail_greatcoat rail_welder",
        "northline": "ridge_shell guild_loden winter_shift",
        "orkhon": "relay_shearling winter_shift"
    }.items():
        rules[code]["winter"] = ["local_"+item if item in CUTS else item for item in winter.split()]
    return rules


def rules():
    return {
        name: dict(sleeve=style.sleeve, hem=style.hem, hat=style.hat, belt=style.belt)
        for name,style in CUTS.items()
    }
