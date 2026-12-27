"""Build original NPC garment masks and the wardrobe manifest. Requires Pillow."""
import json
import national_cuts
from pathlib import Path

from PIL import Image
from civilian_recipes import add_civilian_recipes
from field_recipes import HEMS, PARKAS, field_outfits

ROOT = Path(__file__).resolve().parents[3]
ASSETS = ROOT / "GVC/src/main/resources/assets/gvcmob/appearance"
WIDTH = 256
HEIGHT = 64
TILES = {}
OUTFITS = {}
POOLS = {}
CULTURES = {}
UNIFORMS = {}
PALETTES = {}
PRIMARY, LINING, TRIM, LEATHER, METAL, SKIN = range(6)


def dye(channel, shade=0):
    return (250, channel, 128 + shade, 255)


class Box:
    """The six ModelRenderer faces in their native coordinates."""

    def __init__(self, u, v, w, h, d):
        self.faces = [(u+d, v, w, d), (u+d+w, v, w, d), (u, v+d, d, h),
                      (u+d, v+d, w, h), (u+d+w, v+d, d, h), (u+2*d+w, v+d, w, h)]

    def fill(self, image, channel, shade=0, first=0, last=99, weave=None, faces=range(6)):
        lighting = (9, -13, -7, 3, -5, -3)
        for side in faces:
            u, v, w, h = self.faces[side]
            start, end = (first, min(last, h)) if side >= 2 else (0, h)
            for y in range(start, end):
                for x in range(w):
                    color = weave(x, y, side, w, h) if weave else 0
                    image.putpixel((u+x, v+y), dye(channel, shade + lighting[side] + color))

    def ink(self, image, side, x, y, width, height, channel, shade=0):
        u, v, w, h = self.faces[side]
        for py in range(max(0, y), min(h, y+height)):
            for px in range(max(0, x), min(w, x+width)):
                image.putpixel((u+px, v+py), dye(channel, shade))

    def stencil(self, image, rows, channel, side=3, x=0, y=0):
        for dy, row in enumerate(rows):
            for dx, step in enumerate(row):
                if step != ".":
                    self.ink(image, side, x+dx, y+dy, 1, 1, channel, (int(step)-4)*9)


class Pattern:
    def __init__(self, child):
        self.image = Image.new("RGBA", (WIDTH, HEIGHT))
        self.child = child
        w, n, h = (7, 3, 8) if child else (8, 4, 12)
        self.body = Box(16, 16, w, h, 4)
        self.jacket = Box(16, 32, w, h, 4)
        self.arms = [Box(40, 16, n, h, n), Box(32, 48, n, h, n)]
        self.sleeves = [Box(40, 32, n, h, n), Box(48, 48, n, h, n)]
        self.legs = [Box(0, 16, n, h, n), Box(16, 48, n, h, n)]
        self.cuffs = [Box(0, 32, n, h, n), Box(0, 48, n, h, n)]
        self.hem = Box(64, 32, w, 5 if child else 8, 4)
        self.long = Box(128, 0, w, 5 if child else 11, 5)
        self.parka = Box(128, 16, w, 5 if child else 7, 5)
        self.boot = Box(128, 32, n, 4, n)
        self.split_hem = Box(128, 48, n, 5 if not child else 3, 5)
        self.scarf = Box(90, 32, 6, 2, 5)
        self.cap = Box(156, 0, 8, 3, 9)
        self.brim = Box(212, 48, 10, 1, 10)
        self.helmet = Box(192, 0, 9, 5, 9)
        self.hood = Box(156, 16, 8, 8, 8)
        self.hood_down = Box(192, 16, 6, 4, 2)
        self.pack = Box(212, 16, 5, 5 if child else 7, 3)
        self.width, self.limb, self.height = w, n, h


def register(name, painter, *args):
    variants = []
    for child in (False, True):
        pattern = Pattern(child)
        painter(pattern, *args)
        variants.append(pattern.image)
    TILES[name] = variants


def seam(x, y, side, w, h):
    return (-6 if x == 0 or x == w-1 else 4 if x == 1 else 0) + (-5 if y == h-1 else 0)


def weave(x, y, side, w, h):
    return seam(x, y, side, w, h) + (6 if (x+2*y+side) % 5 == 0 else 0)


def knit(x, y, side, w, h):
    return ((y//2) % 2)*8 + (5 if x % 3 == 1 else -4)


def stripes(x, y, side, w, h):
    return 22 if (y+1) % 4 == 0 else -3


def pleats(x, y, side, w, h):
    return (11, 0, -13)[(x+side) % 3]


def canvas(x, y, side, w, h):
    return seam(x, y, side, w, h) + (-11 if (y+1) % 5 == 0 else 0)


def body(p):
    for part in [p.body, *p.arms, *p.legs]:
        part.fill(p.image, SKIN, weave=seam)


def top(p, design):
    image, w, h = p.image, p.width, p.height
    overshirt = design in {"cardigan", "hoodie", "denim", "blazer", "raincoat", "jacket",
                           "coverall", "mechanic", "fleece", "tracksuit", "highvis", "field_jacket", "dock"}
    middle = w//2
    front = p.jacket if overshirt else p.body
    sleeves = p.sleeves if overshirt else p.arms
    short = design in {"tee", "stripe", "polo", "camp", "blouse", "scrubs", "tunic", "linen", "jersey"}
    texture = knit if design in {"knit", "cardigan", "fleece"} else stripes if design == "stripe" else weave
    if overshirt:
        p.body.fill(image, LINING, -7, weave=seam)
    front.fill(image, PRIMARY, weave=texture)
    for sleeve in sleeves:
        sleeve.fill(image, PRIMARY, last=4 if short else h-(3 if p.child else 2), weave=texture, faces=[0, 2, 3, 4, 5])
        sleeve.fill(image, LINING, -12, first=3 if short else h-(4 if p.child else 3),
                    last=4 if short else h-(3 if p.child else 2), faces=[2, 3, 4, 5])
    if design in {"tee", "stripe", "jersey", "knit", "tracksuit", "fleece", "hoodie"}:
        front.ink(image, 3, middle-2, 0, 4, 1, LINING, -12)
    else:
        front.stencil(image, [".77..77.", "..7..7..", "...66..."], LINING)
        front.ink(image, 3, middle-1, 0, 2, 1, SKIN, 0)
    if design in {"polo", "camp", "blouse", "shirt", "cardigan", "denim", "jacket", "mechanic", "coverall", "dock"}:
        length = 3 if design == "polo" else h-2
        front.ink(image, 3, middle, 2, 1, length-1, PRIMARY, -24)
        for y in range(2, length, 3):
            front.ink(image, 3, middle, y, 1, 1, METAL, -17)
    if design in {"camp", "linen", "tunic"}:
        front.stencil(image, ["6......6", ".6....6.", "..5..5.."], TRIM, y=2)
        for side in (2, 3, 4, 5):
            front.ink(image, side, 0, h-2, 8, 1, LINING, 6)
    if design in {"camp", "mechanic", "denim", "coverall", "scrubs", "dock", "field_jacket", "highvis"}:
        for x in (1, w-3) if design != "scrubs" else (1,):
            front.ink(image, 3, x, 4, 2, 3, PRIMARY, -19)
            front.ink(image, 3, x, 4, 2, 1, LINING, 4)
    if design in {"hoodie", "raincoat", "tracksuit", "fleece", "field_jacket"}:
        p.hood_down.fill(image, PRIMARY, weave=knit)
        front.stencil(image, ["..6..6..", "..5..5..", "........", ".555555.", "..4444.."], LINING, y=2)
    if design == "blazer":
        front.stencil(image, ["..6666..", "..6..6..", ".6.77.6.", "..6776..", "...66...", "...66..."], LINING)
        front.ink(image, 3, middle, 2, 1, 5, TRIM, 9)
        front.ink(image, 3, w-3, 5, 2, 1, TRIM, 7)
    if design in {"jersey", "tracksuit", "highvis", "dock"}:
        for side in (2, 3, 4, 5):
            front.ink(image, side, 0, h-3, 8, 1, TRIM, 18)
        for sleeve in sleeves:
            sleeve.ink(image, 3, 0, 1, p.limb, 1, TRIM, 12)
    if design == "dock":
        front.stencil(image, ["5..55..5", ".55..55.", "5..55..5"], TRIM, y=3)


def bottoms(p, cut):
    h = p.height
    full = cut not in {"shorts", "athletic", "trunks"}
    length = h-2 if full else h//2
    for i, leg in enumerate(p.legs):
        base = LINING if cut not in {"coverall_pants", "trunks", "leggings"} else PRIMARY
        leg.fill(p.image, base, -16 if cut in {"tights", "leggings"} else 0,
                 last=length, weave=pleats if cut in {"dress_trousers", "service_trousers"} else seam,
                 faces=[0, 2, 3, 4, 5])
        for side in (2, 3, 4, 5):
            leg.ink(p.image, side, 0, length-1, p.limb, 1, base, -18)
        if cut in {"jeans", "chinos"}:
            leg.ink(p.image, 5, 0, 2, 2, 2, base, -13)
            leg.ink(p.image, 3, 2 if i else 0, 0, 2, 1, TRIM, -13)
        if cut == "jeans":
            outer = 2 if i == 0 else 4
            leg.ink(p.image, outer, 1, 1, 1, length-1, LINING, 11)
            leg.ink(p.image, 3, 1, 3, 2, length-5, LINING, 9)
            leg.ink(p.image, 5, 1, 2, 2, 1, TRIM, -17)
            leg.ink(p.image, 5, 1, 3, 2, 1, LINING, -12)
            leg.ink(p.image, 5, 1, 4, 1, 1, LINING, -8)
        if cut in {"cargo", "field_trousers", "field_light_trousers", "coverall_pants"}:
            outward = 2 if i == 0 else 4
            leg.ink(p.image, outward, 0, 3, p.limb, 3, base, -15)
            leg.ink(p.image, outward, 1, 3, 2, 1, METAL, -21)
        if cut in {"athletic", "track_pants", "service_trousers"}:
            leg.ink(p.image, 2 if i == 0 else 4, 1, 0, 1, length, TRIM, 12)
        if cut in {"trunks", "shorts", "athletic"}:
            leg.ink(p.image, 3, 0, 0, p.limb, 1, TRIM, 11)


def shoes(p, style):
    height = 4 if style in {"winter_boots", "field_boots", "work_boots", "hiking_boots"} else 2
    for leg in p.legs:
        leg.fill(p.image, LEATHER, first=p.height-height, weave=seam, faces=[1, 2, 3, 4, 5])
        for side in (2, 3, 4, 5):
            leg.ink(p.image, side, 0, p.height-1, p.limb, 1, METAL if style == "trainers" else LEATHER, -24)
        if style == "sandals":
            leg.ink(p.image, 3, 1, p.height-2, 2, 1, SKIN, 7)
        if style == "trainers":
            leg.ink(p.image, 3, 1, p.height-2, 2, 1, METAL, 6)
    if height == 4:
        p.boot.fill(p.image, LEATHER, weave=canvas)
        p.boot.ink(p.image, 3, 1, 0, 2, 1, LEATHER, 22)
        p.boot.ink(p.image, 3, 1, 2, 2, 1, LEATHER, 29)
        for side in (2, 4):
            p.boot.ink(p.image, side, 1, 1, 2, 1, LEATHER, 10)
        if style == "winter_boots":
            for side in (2, 3, 4, 5):
                p.boot.ink(p.image, side, 0, 0, p.limb, 1, LINING, -6)
        for side in (2, 3, 4, 5):
            p.boot.ink(p.image, side, 0, 3, p.limb, 1, LEATHER, -22)


def garment(p, style):
    full = style in {"sun_dress", "casual_dress", "formal_dress", "wrap_dress", "court_dress", "school_dress"}
    long = style in {"formal_dress", "court_dress", "long_skirt", "overcoat", "desert_robe", "steppe_coat"}
    fabric = TRIM if style in {"wrap_dress", "court_dress", "pleated_skirt"} else PRIMARY
    outer = {
        "steppe_coat", "overcoat", "desert_robe", "denim_dress", "winter_dress", "winter_coat", "anorak"
    }
    if full or style in outer or style == "beach_cover":
        top(p, {
            "formal_dress": "blouse", "court_dress": "tunic", "sun_dress": "blouse",
            "casual_dress": "polo", "wrap_dress": "linen", "school_dress": "blouse",
            "overcoat": "blazer", "desert_robe": "tunic", "steppe_coat": "field_jacket",
            "denim_dress": "denim", "winter_dress": "cardigan", "winter_coat": "raincoat",
            "anorak": "fleece", "beach_cover": "linen"
        }[style])
    p.body.ink(p.image, 3, 0, p.height-2, p.width, 1, fabric, -20)
    if style in {"winter_coat", "anorak"}:
        boxes = [p.parka]
    elif style == "beach_cover":
        boxes = [p.hem]
    else:
        boxes = [p.long if long else p.hem]
    for box in boxes:
        box.fill(p.image, fabric, weave=pleats if style in {"pleated_skirt", "school_dress", "long_skirt"} else canvas)
        n = box.faces[3][3]
        for side in (2, 3, 4, 5):
            box.ink(p.image, side, 0, n-1, p.width, 1, LINING, -8)
            if style in {"court_dress", "wrap_dress", "desert_robe", "steppe_coat", "sun_dress"}:
                box.stencil(p.image, ["7.5.7.5.", ".7.5.7.5"], TRIM, side, y=n-3)
        if style in outer:
            box.ink(p.image, 3, p.width//2, 0, 1, n, LINING, -19)
        if full:
            p.body.ink(p.image, 3, 0, p.height-3, p.width, 1, LINING, -10)
    # Match the waist and upper leg to the hem when a leg swings clear.
    if style not in {"winter_coat", "anorak", "overcoat", "steppe_coat", "desert_robe"}:
        for leg in p.legs:
            leg.fill(p.image, fabric, last=min(p.height-2, 7 if long else 4), weave=pleats, faces=[0, 2, 3, 4, 5])


def apron(p, style):
    w, h = p.width, p.height
    p.jacket.stencil(p.image, ["..6..6..", "..6..6..", "..7777..", "..6666.."], TRIM)
    p.jacket.ink(p.image, 3, 1, 4, w-2, h-4, LINING if style == "bibs" else TRIM, -4)
    p.jacket.ink(p.image, 3, 2, h-4, w-4, 2, LINING if style == "bibs" else TRIM, -22)
    p.jacket.stencil(p.image, ["..6..6..", "...66...", "...66...", "..6..6.."], TRIM, side=5)
    p.jacket.ink(p.image, 3, 2, 2, 1, 1, METAL, 12)
    p.jacket.ink(p.image, 3, w-3, 2, 1, 1, METAL, 12)
    if style == "bibs":
        for leg in p.legs:
            leg.fill(p.image, LINING, last=h-2, weave=seam, faces=[0, 2, 3, 4, 5])

def waistcoat(p):
    p.body.fill(p.image, METAL, 14, weave=seam)
    for sleeve in p.arms:
        sleeve.fill(p.image, METAL, 14, last=p.height-2, weave=seam, faces=[0, 2, 3, 4, 5])
    p.jacket.fill(p.image, PRIMARY, weave=pleats, faces=[2, 4, 5])
    p.jacket.stencil(p.image, ["6......6", "66....66", "666..666", "66677666", "66677666",
                              "66676666", "66677666", "66676666", "66677666", "66676666",
                              "666..666", ".6....6."], PRIMARY)
    p.jacket.ink(p.image, 3, 4, 1, 1, 3, TRIM, 6)
    p.jacket.ink(p.image, 3, 1, 7, 2, 1, LINING, -23)
    p.jacket.ink(p.image, 3, 5, 7, 2, 1, LINING, -23)


def swim(p, style):
    if style == "one_piece":
        p.body.stencil(p.image, ["..7..7..", "..7..7..", ".777777.", ".766667.", ".766667.",
                                 ".766667.", ".766667.", ".766667.", ".766667.", ".777777.",
                                 "..7777..", "...77..."], TRIM)
        p.body.ink(p.image, 5, 2, 0, 4, 12, TRIM, 1)
    else:
        p.body.stencil(p.image, ["..7..7..", "..7..7..", ".777777.", ".766667.", ".777777.",
                                 "........", "........", "........", "........", "77777777",
                                 ".777777.", "..7777.."], TRIM)
        p.body.ink(p.image, 5, 1, 3, 6, 2, TRIM)
        p.body.ink(p.image, 5, 1, 9, 6, 3, TRIM)
    for side in (2, 4):
        p.body.ink(p.image, side, 0, 3, 4, 2, TRIM)
        p.body.ink(p.image, side, 0, 10, 4, 2, TRIM)
    for leg in p.legs:
        leg.fill(p.image, TRIM, last=1, faces=[0, 2, 3, 4, 5])


def accessory(p, style):
    img = p.image
    if style in {"glasses", "sunglasses", "earrings"}:
        head = Box(32, 0, 8, 8, 8)
        if style == "earrings":
            for side in (2, 4):
                head.ink(img, side, 1, 5, 1, 2, METAL, 22)
        else:
            lens = METAL if style == "glasses" else LEATHER
            head.stencil(img, ["6......6", ".666666.", ".66..66."], lens, y=2)
    elif style in {"cap", "beanie", "straw_hat", "field_cap", "patrol_hat", "service_cap", "watch_cap",
                   "desert_wrap", "cinder_cap", "cinder_crew"}:
        cap = p.cap
        cap.fill(img, PRIMARY, weave=knit if style in {"beanie", "watch_cap", "desert_wrap"} else canvas)
        for side in (2, 3, 4, 5):
            cap.ink(img, side, 0, 2, 9, 1, LINING, -13)
        cap.ink(img, 3, 3, 1, 2, 1, TRIM, 14)
        if style in {"straw_hat", "desert_wrap", "cinder_cap"}:
            cap.stencil(img, ["5.5.5.5.", ".6.6.6.6"], METAL, y=1)
        if style == "straw_hat":
            cap.fill(img, METAL, 10, weave=weave)
            cap.ink(img, 3, 0, 2, 8, 1, LINING, -8)
            p.brim.fill(img, METAL, 7, weave=weave)
    elif style in {"headscarf", "winter_hood", "raised_hood"}:
        p.hood.fill(img, PRIMARY, weave=canvas)
        # Leave the face opening clear; the trim frames it along the temples.
        u, v, w, h = p.hood.faces[3]
        for y in range(2, h):
            for x in range(1, w-1):
                img.putpixel((u+x, v+y), (0, 0, 0, 0))
        for x in (0, 7):
            p.hood.ink(img, 3, x, 2, 1, 5, LINING, 13)
    elif style in {"scarf", "field_scarf"}:
        p.scarf.fill(img, TRIM if style == "scarf" else LINING, weave=knit)
        p.jacket.ink(img, 3, 5, 1, 1, 4, TRIM if style == "scarf" else LINING, 4)
    elif style in {"daypack", "field_pack"}:
        p.pack.fill(img, LEATHER, weave=canvas)
        p.pack.ink(img, 5, 0, 1, 5, 1, LINING, 9)
        p.pack.ink(img, 5, 1, 3, 3, 2, LEATHER, -21)
        for x in (1, p.width-2):
            p.jacket.ink(img, 3, x, 0, 1, 5, LEATHER, 7)
    elif style in {"watch", "gloves"}:
        for sleeve in p.sleeves[:1] if style == "watch" else p.sleeves:
            sleeve.ink(img, 3, 0, p.height-2, p.limb, 1 if style == "watch" else 2, LEATHER, -3)
            sleeve.ink(img, 3, 1, p.height-2, 1, 1, METAL, 14 if style == "watch" else -17)
    elif style == "necklace":
        p.jacket.stencil(img, ["..6..6..", "...66...", "...77..."], METAL, y=1)
    else:
        p.helmet.fill(img, PRIMARY, weave=canvas)
        for side in (2, 3, 4, 5):
            p.helmet.ink(img, side, 0, 3, 9, 1, LINING, -10)
        if style == "crew_helmet":
            p.helmet.ink(img, 3, 1, 2, 7, 1, LEATHER, -22)
            p.helmet.ink(img, 2, 2, 1, 4, 3, METAL, -14)
            p.helmet.ink(img, 4, 3, 1, 4, 3, METAL, -14)
        elif style == "or_kettle":
            p.helmet.stencil(img, ["....7....", "...777...", "..77.77.."], TRIM)
        elif style == "boreal_helmet":
            p.helmet.ink(img, 3, 3, 0, 3, 4, LINING, -10)
        elif style == "alpine_helmet":
            p.helmet.stencil(img, ["7......7", ".7....7.", "..7..7.."], LINING)
        else:
            p.helmet.ink(img, 3, 1, 2, 7, 1, LEATHER, 2)


FIELD_CUTS = {
    "reef": ("5......5", ".55..55.", "...55...", "55555555"),
    "wadi": ("..44....", "...44...", "....44..", ".....44."),
    "court": ("...55...", "..5..5..", ".5....5.", "55....55"),
    "paddy": ("5..5..5.", "...5..5.", "...5....", "...5...."),
    "naval": ("4......4", ".44..44.", "..4444..", "..4..4.."),
    "surplus": ("....7...", "...77...", "..77....", ".77....."),
    "contractor": (".5....5.", ".5....5.", ".5....5.", ".5....5."),
    "levee": ("..5..5..", "...55...", "5..55..5", ".555555."),
    "warden": (".555555.", "..5555..", "...555..", "...55..."),
    "alpine": ("5......5", "55....55", ".55..55.", "..5555.."),
    "board": (".77..77.", ".77..77.", "........", ".77..77."),
    "imperial": ("....6...", "....66..", ".....66.", "......66"),
    "foundry": ("55....55", ".55..55.", ".5.55.5.", "55.55.55"),
}


def field(p, name, index, piece):
    im, w, h = p.image, p.width, p.height
    motif = FIELD_CUTS[name]

    def camo(x, y, side, width, height):
        # Direction, block sizes and horizontal seams distinguish the nine field fabrics.
        if index % 3 == 0:
            base = ((x+side+2*y//3) % (5+index//3)) in (0, 1) and y % 4 != 0
        elif index % 3 == 1:
            base = (x//2*3 + y//(2+index//3) + side) % 5 in (0, 1)
        else:
            base = (x + y//3*3 + side*2) % 8 in (1, 2, 3)
        return (-14-index%3*4 if base else 4) + seam(x, y, side, width, height)

    if piece in {"field", "light", "winter", "service", "crew"}:
        outer = p.jacket if piece in {"winter", "service", "crew"} else p.body
        arms = p.sleeves if outer is p.jacket else p.arms
        texture = canvas if piece == "winter" else seam if piece in {"service", "crew"} else camo
        outer.fill(im, PRIMARY, weave=texture)
        for arm in arms:
            length = h//2+1 if piece == "light" else h-1
            if piece == "light":
                arm.fill(im, SKIN, weave=seam)
            arm.fill(im, PRIMARY, last=length, weave=texture, faces=[0, 2, 3, 4, 5])
            arm.ink(im, 3, 0, length-1, p.limb, 1, LINING, -9)
            if piece == "winter":
                arm.ink(im, 3, 0, h-2, p.limb, 2, LEATHER, -9)
        outer.stencil(im, motif, TRIM if piece == "service" else LINING, y=1)
        if piece == "service":
            outer.ink(im, 3, 1, 1, 1, 2, TRIM, 21)
            outer.ink(im, 3, 6, 1, 1, 2, TRIM, 21)
            outer.ink(im, 3, 1, 5, 3, 1, METAL, 22)
            outer.ink(im, 3, 4, 3, 1, 7, METAL, -1)
        elif piece == "crew":
            outer.ink(im, 3, 4, 1, 1, 8, METAL, -4)
            outer.stencil(im, [".55..55.", ".55..55.", ".55..55."], LEATHER, y=5)
            outer.ink(im, 5, 2, 4, 4, 1, TRIM, 0)
        elif piece == "winter":
            p.parka.fill(im, PRIMARY, weave=canvas)
            p.parka.stencil(im, motif, LINING, y=1)
            p.parka.ink(im, 3, 4, 0, 1, 7, LEATHER, -9)
            p.parka.ink(im, 3, 1, 3, 2, 2, LINING, -11)
            p.parka.ink(im, 3, 5, 3, 2, 2, LINING, -11)
        else:
            outer.ink(im, 3, 1, 6, w-2, 1, LINING, -15)
    else:
        p.jacket.stencil(im, motif, LEATHER, y=1)
        p.jacket.stencil(im, motif[::-1], LEATHER, side=5, y=1)
        left, right = 0 if index in (1, 5) else 1, 5 if index in (0, 7) else 4
        for x in (left, right):
            p.jacket.ink(im, 3, x, 7 if index % 2 else 6, 3 if index % 2 else 2, 3, LEATHER, -7)
            p.jacket.ink(im, 3, x, 7 if index % 2 else 6, 2, 1, METAL, -23)
        if name == "foundry":
            for side in (2, 3, 4, 5):
                p.jacket.ink(im, side, 0, h-2, 8, 2, LEATHER, -9)
            p.jacket.ink(im, 3, 3, h-2, 2, 2, TRIM, 9)


def detail(p, style):
    im = p.image
    if style == "garrison_band":
        p.sleeves[0].ink(im, 2, 0, 3, 4, 2, TRIM, -15)
    elif style == "reinforced_kit":
        for sleeve in p.sleeves:
            for side in (2, 3, 4):
                sleeve.ink(im, side, 0, 1, p.limb, 2, LEATHER, 4)
                sleeve.ink(im, side, 0, 3, p.limb, 1, METAL, -30)
        p.jacket.stencil(im, [".555555.", ".55..55.", ".55..55.", ".555555."], LEATHER, y=5)
    elif style == "service_stripe":
        p.sleeves[0].ink(im, 3, 0, 7, 4, 1, TRIM, 6)
    elif style == "armory_apron":
        apron(p, "bibs")
        p.jacket.ink(im, 3, 1, 4, 6, 7, LEATHER, 3)
        p.jacket.ink(im, 3, 2, 7, 4, 2, LEATHER, -19)
        p.jacket.ink(im, 3, 3, 7, 2, 1, METAL, -18)
    elif style == "specialist_kit":
        p.jacket.ink(im, 4, 0, 7, 3, 3, LEATHER, -11)
        p.jacket.ink(im, 4, 1, 6, 1, 2, METAL, -23)
    elif style == "maritime_service":
        p.jacket.stencil(im, ["5......5", "55....55", ".555555.", "..5555..", "...55..."], METAL)
        p.sleeves[0].ink(im, 2, 0, 7, 4, 2, TRIM, 8)
    elif style == "medical":
        for side in (2, 3, 4, 5):
            p.jacket.ink(im, side, 0, 2, 8, 8, METAL, 20)
        p.jacket.stencil(im, [".7.", "777", ".7."], TRIM, x=1, y=3)
    else:
        p.jacket.ink(im, 3, 0, 1, 8, 10, LINING, -11)
        p.jacket.stencil(im, ["..5..5..", "...55...", "...77..."], TRIM, y=1)
        p.jacket.stencil(im, [".555.55.", ".555.55.", ".444.44."], METAL, y=7)


register("body", body)
for name in """tee stripe polo camp blouse scrubs tunic linen jersey shirt cardigan hoodie denim blazer raincoat
               jacket coverall mechanic fleece tracksuit highvis field_jacket dock knit""".split():
    register(name, top, name)
for name in """jeans chinos shorts athletic trunks leggings tights cargo dress_trousers service_trousers coverall_pants
               field_trousers field_light_trousers track_pants""".split():
    register(name, bottoms, name)
for name in "flats sandals trainers winter_boots field_boots work_boots hiking_boots".split():
    register(name, shoes, name)
for name in """sun_dress casual_dress formal_dress wrap_dress court_dress school_dress pleated_skirt long_skirt
               overcoat desert_robe steppe_coat denim_dress winter_dress winter_coat anorak beach_cover""".split():
    register(name, garment, name)
for name in ("apron", "bibs"):
    register(name, apron, name)
register("waistcoat", waistcoat)
for name in ("one_piece", "two_piece"):
    register(name, swim, name)
for name in """glasses sunglasses earrings cap beanie straw_hat field_cap patrol_hat service_cap watch_cap
               desert_wrap cinder_cap cinder_crew headscarf winter_hood raised_hood scarf field_scarf daypack
               field_pack watch gloves necklace crew_helmet helmet or_kettle boreal_helmet alpine_helmet""".split():
    register(name, accessory, name)
for n, cut in enumerate(list(FIELD_CUTS)[4:]):
    for variant in ("field", "light", "winter", "service", "crew", "kit"):
        register(f"{cut}_{variant}", field, cut, n, variant)
for name in ("garrison_band", "specialist_kit", "medical", "logistics", "maritime_service",
             "reinforced_kit", "service_stripe", "armory_apron"):
    register(name, detail, name)


def outfit(name, parts, hem=0, head=0, flags="", extras="", palette=None):
    OUTFITS[name] = dict(parts=parts.split(), hem=hem, head=head, flags=flags)
    if extras:
        OUTFITS[name]["accessories"] = extras.split()
    if palette:
        OUTFITS[name]["palette"] = palette


def pool(group, options):
    POOLS[group] = options.split()


def colors(primary, lining, trim):
    return f"{primary} {lining} {trim} 3a3335 c3af94"


def culture(faction, weight, local, work, beach, extras, palette, **tradition):
    CULTURES[faction] = dict(colors=[colors(*p.split("/")) for p in palette.split()],
                             tradition=tradition, traditionWeight=weight, localWeight=local, workWeight=work,
                             beachWeight=beach, accessoryWeight=extras)


def uniform(faction, cut, hat, desert, palette, cold, hot, tropical):
    UNIFORMS[faction] = dict(field=cut+"_field", kit=cut+"_kit", winter=cut+"_winter", light=cut+"_light",
                             crew=cut+"_crew", service=cut+"_service", head=hat, desert=desert,
                             colors={kind: colors(*p.split("/")) for kind, p in
                                     {"temperate": palette, "mountain": palette, "cold": cold, "arid": hot,
                                      "tropical": tropical, "nether": hot}.items()})


def mask_straps(head, image, join, channel):
    # These UV islands run in opposite directions away from the face.
    for distance in range(8):
        y = join - min(2, distance // 2)
        for side, x in ((2, 7-distance), (4, distance)):
            head.ink(image, side, x, y, 1, 1, channel, -17)
            if distance in (2, 4):
                head.ink(image, side, x, y+1, 1, 1, channel, -17)
    head.ink(image, 5, 0, join-2, 8, 1, channel, -17)
    head.ink(image, 5, 5, join-2, 1, 1, channel, 6)


def field_component(p, name, low_eyes=False):
    im = p.image
    if name in {"civil_jacket", "surplus_jacket", "tactical_shirt", "softshell", "regional_shirt"}:
        cut = {"civil_jacket": "denim", "surplus_jacket": "field_jacket", "tactical_shirt": "camp",
               "softshell": "fleece", "regional_shirt": "tunic"}[name]
        top(p, cut)
        front = p.body if cut in {"tunic", "camp"} else p.jacket
        if name == "softshell":
            front.ink(im, 3, 4, 0, 1, p.height-1, LINING, -16)
            front.stencil(im, ["..7..7..", ".5....5.", ".5....5."], METAL, y=3)
            front.stencil(im, ["5......5", ".5....5.", "........", "55....55"], LINING, side=5)
        elif name == "tactical_shirt":
            # Contrast raglan shoulder and reinforced rolled cuffs.
            for arm in p.arms:
                arm.fill(im, LINING, first=1, last=3, weave=canvas, faces=[2, 3, 4, 5])
            front.ink(im, 3, 4, 1, 1, 4, LINING, -19)
        elif name == "civil_jacket":
            front.stencil(im, ["77....77", "........", ".5....5.", ".55..55."], METAL, y=2)
        elif name == "surplus_jacket":
            for sleeve in p.sleeves:
                sleeve.stencil(im, ["56..", ".655", "..55", "5..6"], LINING, y=1)
            front.stencil(im, ["55..55..", "..55..55", "5.55...5"], LINING, side=5)
        else:
            for side in (2, 3, 4, 5):
                front.ink(im, side, 0, p.height-3, 8, 1, TRIM, -9)
                front.stencil(im, ["6.6.6.6."], TRIM, side=side, y=p.height-2)
    elif name in {"surplus_pants", "combat_pants"}:
        bottoms(p, "cargo")
        for i, leg in enumerate(p.legs):
            if name == "combat_pants":
                leg.stencil(im, [".55.", "5665", "5665", ".55."], LEATHER, y=5)
                leg.ink(im, 2 if i == 0 else 4, 0, 5, 1, 3, LINING, -21)
            else:
                for side in (2, 3, 4, 5):
                    leg.stencil(im, ["5...", ".55.", "...5", "5..5", "....", "..55", "55..", ".55."],
                                PRIMARY, side=side, y=1 + (side + i) % 2)
    elif name == "insulated_boots":
        shoes(p, "winter_boots")
        for side in (2, 3, 4, 5):
            p.boot.ink(im, side, 0, 0, p.limb, 1, LINING, 7)
    elif name == "gloves":
        for arm, sleeve in zip(p.arms, p.sleeves):
            arm.fill(im, LEATHER, first=p.height-2, weave=canvas, faces=[1, 2, 3, 4, 5])
            sleeve.ink(im, 3, 0, p.height-2, p.limb, 1, LEATHER, 5)
            sleeve.ink(im, 3, 1, p.height-2, 2, 1, METAL, -29)
    elif name == "lowered_hood":
        p.hood_down.fill(im, PRIMARY, -5, weave=canvas)
        p.hood_down.ink(im, 5, 1, 1, 4, 1, LINING, -14)
    elif name in {"patrol_cap", "baseball_cap", "boonie", "beret", "high_cut", "head_wrap", "winter_helmet"}:
        if name in {"patrol_cap", "baseball_cap", "boonie"}:
            cap = p.cap
            cap.fill(im, PRIMARY, -4, weave=canvas)
            cap.ink(im, 3, 3, 1, 2 if name == "patrol_cap" else 1, 1, TRIM, 17)
            brim = p.brim if name == "boonie" else Box(156, 51, 7, 1, 4)
            brim.fill(im, LINING, -10, weave=canvas)
            if name == "baseball_cap":
                for side in (0, 1):
                    u, v, w, d = brim.faces[side]
                    for x in (0, w-1):
                        for y in range(2):
                            im.putpixel((u+x, v+y), (0, 0, 0, 0))
                cap.ink(im, 3, 3, 1, 1, 1, TRIM, 9)
            cap.ink(im, 5, 2, 1, 4, 1, LEATHER, -6)
        elif name == "beret":
            cap = Box(178, 48, 9, 3, 8)
            cap.fill(im, LINING, -16, weave=knit)
            cap.stencil(im, ["..6......", "..76....."], TRIM, y=1)
            cap.ink(im, 3, 0, 2, 9, 1, LEATHER, -23)
        elif name == "head_wrap":
            p.hood.fill(im, LINING, 3, weave=canvas)
            head = Box(0, 0, 8, 8, 8)
            for side in (2, 3, 4, 5):
                u, v, w, h = p.hood.faces[side]
                for y in range(3, h):
                    for x in range(w):
                        if not (side == 5 and (x in (1, 2) and y < 7) or side == 4 and x == 7 and y < 6):
                            im.putpixel((u+x, v+y), (0, 0, 0, 0))
                head.ink(im, side, 0, 0, 8, 2, LINING, -2)
            p.hood.stencil(im, ["..56565.", ".656565."], TRIM, y=1)
        else:
            accessory(p, "helmet")
            if name == "high_cut":
                for side in (2, 4):
                    u, v, w, h = p.helmet.faces[side]
                    for x in range(2, 8):
                        im.putpixel((u+x, v+h-1), (0, 0, 0, 0))
                    p.helmet.ink(im, side, 2, 2, 5, 1, METAL, -31)
                p.helmet.ink(im, 3, 4, 2, 1, 2, LEATHER, -18)
            else:
                for side in (2, 3, 4, 5):
                    p.helmet.ink(im, side, 0, 3, 9, 2, LINING, -12)
                p.helmet.ink(im, 5, 2, 1, 5, 2, METAL, -24)
    elif name in {"face_scarf", "cloth_mask", "balaclava", "gaiter", "neck_wrap", "respirator", "dust_wrap"}:
        head = Box(0, 0, 8, 8, 8)
        channel = LEATHER if name in {"balaclava", "gaiter", "respirator"} else LINING
        if name == "balaclava":
            head.fill(im, channel, -7, weave=knit)
            u, v, w, _ = head.faces[3]
            opening = 4 if low_eyes else 2
            for y in range(opening, opening+3):
                for x in range(w):
                    if y != opening or 0 < x < w-1:
                        im.putpixel((u+x, v+y), (0, 0, 0, 0))
            head.ink(im, 3, 1, opening+3, 6, 1, LEATHER, -20)
            head.ink(im, 5, 4, 1, 1, 7, LINING, -17)
        elif name in {"face_scarf", "dust_wrap", "gaiter"}:
            hem = 7 if low_eyes or name == "gaiter" else 5
            head.fill(im, channel, -4, first=hem, weave=knit, faces=[1, 2, 3, 4, 5])
            for side in (2, 3, 4, 5):
                head.ink(im, side, 0, hem, 8, 1, channel, 5)
            if low_eyes and name != "gaiter":
                # The taller eyes leave room at the nose bridge and outer cheeks.
                for x, width in ((0, 1), (3, 2), (7, 1)):
                    head.ink(im, 3, x, 6, width, 1, channel, -7)
                for side in (2, 4, 5):
                    head.ink(im, side, 0, 6, 8, 1, channel, -7)
            if name == "dust_wrap":
                head.ink(im, 3, 2, 7, 4, 1, channel, -16)
                head.ink(im, 5, 5, 6, 3, 1, channel, -15)
                head.ink(im, 5, 4, 7, 3, 1, channel, -15)
            p.scarf.fill(im, channel, -6, weave=knit)
            p.scarf.ink(im, 3, 1, 0, 4, 1, channel, 5)
            p.jacket.stencil(im, ["...665..", "...654..", "...554.."], channel, y=1)
        elif name in {"cloth_mask", "respirator"}:
            join = 7 if low_eyes else 6
            mask_straps(head, im, join, channel)
            head.ink(im, 3, 0, join, 8, 1, channel, -17)
            head.ink(im, 3, 1, join, 6, 1, channel, 3)
            head.ink(im, 3, 3 if low_eyes else 1, join-1, 2 if low_eyes else 6, 1, channel, -5)
            if not low_eyes:
                head.ink(im, 3, 1, 7, 6, 1, channel, -10)
            if name == "respirator":
                mask = Box(232, 42, 6, 2, 2)
                mask.fill(im, LEATHER, -9, weave=canvas)
                for x in (0, 5):
                    mask.ink(im, 3, x, 0, 1, 2, METAL, -50)
                mask.ink(im, 3, 2, 1, 2, 1, LEATHER, 15)
                for side in (2, 4):
                    mask.ink(im, side, 0, 0, 2, 1, METAL, -47)
        if name in {"balaclava", "neck_wrap"}:
            p.jacket.stencil(im, [".666666.", "..5555..", "...55..."], channel)
    elif name == "goggles":
        frame = Box(156, 57, 7, 2, 1)
        frame.fill(im, LEATHER, -19)
        frame.stencil(im, ["765.567", "654.456"], METAL)
        frame.ink(im, 3, 3, 0, 1, 2, LEATHER, -20)
        head = Box(32, 0, 8, 8, 8)
        for side in (2, 4, 5):
            head.ink(im, side, 0, 5, 8, 1, LEATHER, -21)
    elif name == "headset":
        phones = Box(232, 32, 1, 3, 3)
        phones.fill(im, LEATHER, -12, weave=canvas)
        phones.ink(im, 2, 0, 1, 2, 1, METAL, -19)
        phones.ink(im, 4, 0, 1, 2, 1, METAL, -19)
    elif name == "radio":
        radio = Box(241, 32, 2, 4, 2)
        radio.fill(im, LEATHER, -16)
        radio.stencil(im, ["7.", "55", ".7"], METAL, y=1)
        p.jacket.ink(im, 3, 6, 1, 1, 3, LEATHER, -26)
    else:
        # Fabric straps on the body connect the raised equipment to the shoulders and belt.
        p.jacket.stencil(im, [".5....5.", ".5....5.", ".5....5.", "..5..5.."], LEATHER)
        p.jacket.stencil(im, ["5......5", ".5....5.", "..5..5..", "...55...", "..5..5.."], LEATHER, side=5)
        p.jacket.ink(im, 3, 1, 9, 6, 1, LEATHER, -12)
        if name == "harness":
            p.jacket.stencil(im, [".77..77.", ".77..77.", ".66..66."], LEATHER, y=5)
        else:
            plate = Box(88, 0, 7, 6, 2)
            plate.fill(im, LEATHER, -9 if name == "heavy" else 5, weave=canvas)
            plate.stencil(im, [".66666.", ".77777.", "7666667", "7666667", ".55555."], LEATHER)
            if name == "carrier":
                plate.stencil(im, ["5.5.5.5", ".......", "5.5.5.5"], METAL, y=2)
            else:
                pouches = Box(106, 7, 6, 3, 2)
                pouches.fill(im, LEATHER, 3, weave=canvas)
                pouches.stencil(im, ["67.67.", "55.55.", "55.55."], LEATHER)


for piece in """civil_jacket surplus_jacket tactical_shirt softshell regional_shirt surplus_pants combat_pants
                insulated_boots gloves lowered_hood patrol_cap baseball_cap boonie beret high_cut head_wrap
                winter_helmet face_scarf cloth_mask balaclava gaiter neck_wrap goggles headset radio
                harness rig carrier heavy""".split():
    register("field_" + piece, field_component, piece)
for piece in ("respirator", "dust_wrap"):
    register("field_" + piece, field_component, piece)
for piece in ("face_scarf", "cloth_mask", "balaclava", "gaiter", "respirator", "dust_wrap"):
    register("field_" + piece + "_low", field_component, piece, True)


outfit("city_denim", "tee jeans trainers", extras="cap watch daypack")
outfit("harbor_stripes", "stripe jeans trainers", extras="watch cap")
outfit("polo_chinos", "polo chinos flats", extras="watch glasses")
outfit("weekend_hoodie", "hoodie jeans trainers", flags="hood", extras="daypack cap")
outfit("raised_hoodie", "hoodie jeans trainers raised_hood", head=3)
outfit("denim_jacket", "denim jeans trainers", extras="watch sunglasses")
outfit("town_cardigan", "cardigan chinos flats", extras="glasses necklace")
outfit("wool_knit", "knit chinos hiking_boots", flags="boot", extras="beanie watch")
outfit("button_down", "shirt chinos flats", extras="glasses watch")
outfit("jacket_cargo", "jacket cargo hiking_boots", flags="boot", extras="cap daypack")
outfit("bike_track", "tracksuit track_pants trainers", extras="watch cap")
outfit("sweatshirt", "jersey jeans trainers", extras="cap watch")
outfit("light_sports", "jersey athletic trainers", extras="watch cap")
outfit("camp_shirt", "camp shorts sandals", extras="straw_hat sunglasses")
outfit("cotton_shorts", "tee shorts trainers", extras="cap watch")
outfit("tunic_chinos", "tunic chinos sandals", extras="watch earrings")
outfit("breezy_linen", "linen chinos sandals", extras="straw_hat glasses")
outfit("scarf_tunic", "linen chinos flats headscarf", head=3, extras="earrings")
outfit("desert_robe", "chinos desert_robe flats", hem=2, extras="glasses necklace")
outfit("steppe_coat", "chinos steppe_coat hiking_boots", hem=2, flags="boot", extras="earrings")
outfit("court_dress", "tights court_dress flats", hem=2, extras="earrings necklace")
outfit("dune_dress", "leggings wrap_dress flats headscarf", hem=3, head=3, extras="necklace")
outfit("wrap_dress", "leggings wrap_dress flats", hem=3, extras="necklace earrings")
outfit("summer_dress", "sun_dress sandals", hem=1, extras="straw_hat earrings")
outfit("day_dress", "tights casual_dress flats", hem=3, extras="earrings necklace")
outfit("denim_dress", "leggings denim_dress trainers", hem=3, extras="earrings watch")
outfit("business_dress", "tights formal_dress flats", hem=2, extras="earrings glasses")
outfit("blouse_skirt", "blouse tights pleated_skirt flats", hem=3, extras="necklace earrings")
outfit("knit_skirt", "knit tights long_skirt hiking_boots", hem=2, flags="boot", extras="beanie daypack")
outfit("cardigan_dress", "tights winter_dress winter_boots scarf", hem=1, flags="boot scarf", extras="gloves beanie")
outfit("wool_suit", "blazer dress_trousers flats", extras="glasses watch", palette="business")
outfit("waistcoat", "waistcoat dress_trousers flats", extras="watch glasses", palette="business")
outfit("formal_coat", "dress_trousers overcoat winter_boots scarf", hem=2, flags="boot scarf", extras="gloves beanie", palette="business")
outfit("winter_coat", "cargo winter_coat winter_boots scarf", flags="parka scarf boot hood", extras="beanie gloves")
outfit("winter_hood", "cargo winter_coat winter_boots winter_hood", head=3, flags="parka boot", extras="gloves")
outfit("fleece_hiker", "fleece cargo hiking_boots scarf", flags="boot hood scarf", extras="daypack beanie")
outfit("winter_anorak", "chinos anorak winter_boots scarf", flags="parka scarf hood boot", extras="gloves beanie")
outfit("raincoat", "raincoat cargo work_boots", flags="boot hood", extras="cap daypack")
outfit("dock_knit", "dock cargo work_boots", flags="boot", extras="watch beanie")
outfit("farm_bibs", "shirt bibs work_boots", flags="boot", extras="straw_hat cap")
outfit("farm_linen", "linen bibs work_boots", flags="boot", extras="straw_hat watch")
outfit("worker", "coverall coverall_pants work_boots highvis", flags="boot", extras="cap gloves", palette="works")
outfit("mechanic", "mechanic cargo work_boots", flags="boot", extras="cap gloves", palette="works")
outfit("cold_worker", "coverall_pants anorak winter_boots", flags="parka boot hood", extras="beanie gloves", palette="works")
outfit("cold_farmer", "bibs winter_coat winter_boots", flags="parka boot hood", extras="beanie gloves")
outfit("merchant_apron", "shirt chinos apron flats", extras="glasses watch")
outfit("market_apron", "camp chinos apron sandals", extras="earrings")
outfit("merchant_suit", "blazer chinos flats", extras="glasses watch")
outfit("logistics", "highvis cargo work_boots", flags="boot", extras="cap", palette="works")
outfit("medical", "scrubs chinos trainers", extras="glasses", palette="medical")
outfit("beach_trunks", "trunks sandals", extras="sunglasses", palette="swim")
outfit("beach_suit", "one_piece sandals", extras="sunglasses straw_hat", palette="swim")
outfit("beach_two_piece", "two_piece sandals", extras="sunglasses straw_hat", palette="swim")
outfit("beach_cover", "shorts beach_cover sandals", hem=1, extras="straw_hat sunglasses", palette="swim")
outfit("school_dress", "tights school_dress flats", hem=1, extras="daypack")
outfit("kids_bibs", "stripe bibs trainers", extras="cap")
outfit("kids_short", "stripe shorts trainers", extras="cap")
outfit("kids_cardigan", "cardigan chinos trainers", extras="daypack")
outfit("kids_sports", "jersey athletic trainers", extras="cap")
outfit("kids_knit", "knit jeans winter_boots scarf", flags="scarf boot", extras="beanie")
outfit("cast_apron", "mechanic coverall_pants apron field_boots", flags="boot", palette="foundry")
outfit("foundry_coat", "cargo steppe_coat field_boots", hem=2, flags="boot", palette="foundry")

pool("adults.temperate", "city_denim harbor_stripes polo_chinos weekend_hoodie raised_hoodie denim_jacket town_cardigan button_down jacket_cargo bike_track sweatshirt wool_suit")
pool("women.temperate", "city_denim weekend_hoodie raised_hoodie denim_jacket town_cardigan button_down bike_track day_dress denim_dress blouse_skirt business_dress wool_suit")
pool("adults.cold", "winter_coat winter_coat winter_hood winter_hood winter_anorak formal_coat")
pool("women.cold", "winter_coat winter_hood winter_hood winter_anorak cardigan_dress formal_coat")
pool("adults.arid", "tunic_chinos breezy_linen jacket_cargo cotton_shorts camp_shirt polo_chinos scarf_tunic")
pool("women.arid", "tunic_chinos breezy_linen summer_dress wrap_dress dune_dress shorts_linen blouse_skirt")
outfit("shorts_linen", "blouse shorts sandals", extras="straw_hat glasses")
pool("adults.tropical", "camp_shirt camp_shirt breezy_linen cotton_shorts light_sports tunic_chinos harbor_stripes")
pool("women.tropical", "camp_shirt summer_dress summer_dress wrap_dress shorts_linen light_sports blouse_skirt")
pool("adults.mountain", "jacket_cargo fleece_hiker fleece_hiker wool_knit raincoat weekend_hoodie")
pool("women.mountain", "jacket_cargo fleece_hiker fleece_hiker wool_knit knit_skirt cardigan_dress")
pool("adults.nether", "cast_apron foundry_coat")
pool("women.nether", "cast_apron foundry_coat")
pool("children.temperate", "kids_bibs kids_short kids_cardigan kids_sports weekend_hoodie")
pool("girls.temperate", "kids_bibs kids_short kids_cardigan school_dress weekend_hoodie")
pool("children.cold", "winter_coat winter_hood winter_anorak kids_knit")
pool("girls.cold", "winter_coat winter_hood winter_anorak cardigan_dress")
pool("children.arid", "kids_short kids_sports tunic_chinos kids_bibs")
pool("girls.arid", "kids_short kids_bibs tunic_chinos school_dress")
pool("children.tropical", "kids_short kids_sports kids_bibs cotton_shorts")
pool("girls.tropical", "kids_short kids_bibs school_dress cotton_shorts")
pool("children.mountain", "kids_cardigan kids_knit fleece_hiker kids_bibs")
pool("children.nether", "kids_bibs kids_cardigan")
pool("beach", "beach_trunks beach_trunks beach_cover light_sports")
pool("beach.women", "beach_suit beach_suit beach_two_piece beach_cover summer_dress")
pool("urban.temperate", "denim_jacket merchant_suit button_down sweatshirt town_cardigan wool_suit")
pool("urban.cold", "formal_coat winter_coat winter_hood")
pool("farm.temperate", "farm_bibs wool_knit fleece_hiker")
pool("industrial.temperate", "jacket_cargo mechanic logistics")
pool("industrial.cold", "cold_worker cold_worker winter_anorak")
pool("market.temperate", "button_down merchant_apron polo_chinos town_cardigan")
pool("market.tropical", "market_apron camp_shirt breezy_linen")
pool("waterfront.temperate", "dock_knit harbor_stripes raincoat")
pool("waterfront.cold", "cold_worker winter_coat winter_hood")
pool("waterfront.tropical", "camp_shirt harbor_stripes market_apron")
pool("farmer.temperate", "farm_bibs farm_bibs shirt_work")
outfit("shirt_work", "shirt cargo work_boots", flags="boot", extras="cap watch")
pool("farmer.cold", "cold_farmer cold_farmer cold_worker")
pool("farmer.arid", "farm_linen farm_linen tunic_chinos")
pool("farmer.tropical", "farm_linen farm_linen camp_shirt")
pool("farmer.mountain", "farm_bibs fleece_hiker cold_farmer")
pool("professional.temperate", "wool_suit wool_suit waistcoat merchant_suit")
pool("professional.women.temperate", "business_dress blouse_skirt waistcoat wool_suit")
pool("professional.cold", "formal_coat formal_coat winter_coat")
pool("professional.arid", "button_down merchant_suit tunic_chinos")
pool("professional.tropical", "merchant_suit button_down breezy_linen")
pool("professional.mountain", "formal_coat wool_suit merchant_suit")
for weather in ("temperate", "cold", "arid", "tropical", "mountain"):
    cold = weather == "cold"
    hot = weather in ("arid", "tropical")
    pool("worker."+weather, "cold_worker" if cold else "worker worker logistics")
    pool("mechanic."+weather, "cold_worker" if cold else "mechanic mechanic worker")
    pool("shopkeeper."+weather, "winter_coat formal_coat" if cold else
         "market_apron market_apron merchant_suit" if hot else "merchant_apron merchant_apron merchant_suit")
    pool("medical."+weather, "cold_worker medical" if cold else "medical")
    pool("dockworker."+weather, "cold_worker" if cold else "dock_knit logistics")
    pool("logistics."+weather, "cold_worker" if cold else "logistics")

pool("harbor", "harbor_stripes polo_chinos denim_jacket weekend_hoodie raincoat")
pool("harbor.women", "harbor_stripes town_cardigan denim_dress denim_jacket day_dress")
pool("assemblies", "shirt_work jacket_cargo farm_bibs weekend_hoodie wool_knit")
pool("assemblies.women", "denim_dress shirt_work jacket_cargo farm_bibs knit_skirt")
pool("depot_chapter", "mechanic logistics merchant_suit waistcoat jacket_cargo")
pool("depot_chapter.women", "mechanic logistics merchant_suit blouse_skirt business_dress")
pool("cooperative", "camp_shirt breezy_linen market_apron farm_linen tunic_chinos")
pool("cooperative.women", "wrap_dress summer_dress camp_shirt market_apron blouse_skirt")
pool("cistern", "scarf_tunic desert_robe tunic_chinos breezy_linen")
pool("cistern.women", "dune_dress wrap_dress desert_robe scarf_tunic tunic_chinos")
pool("alpine", "fleece_hiker wool_knit town_cardigan weekend_hoodie raincoat")
pool("alpine.women", "knit_skirt wool_knit fleece_hiker town_cardigan cardigan_dress")
pool("alpine_winter", "winter_anorak winter_hood cardigan_dress")
pool("board", "worker cold_worker formal_coat shirt_work")
pool("board_winter", "cold_worker winter_coat cold_worker")
pool("crown", "steppe_coat tunic_chinos wool_suit scarf_tunic")
pool("crown.women", "court_dress steppe_coat wrap_dress wool_suit")
pool("crown_winter", "winter_coat formal_coat winter_hood")
pool("foundry", "cast_apron foundry_coat")

PALETTES.update(
    business=[colors(*p.split("/")) for p in "303d52/464b55/b94f57 51556a/383743/8e9ba7 30322d/4f4749/a88d66".split()],
    works=[colors(*p.split("/")) for p in "495b6a/373e45/b8a963 675342/495052/f6b63f 5c6662/47464b/d48146".split()],
    medical=[colors(*p.split("/")) for p in "559b9c/466971/b9deda 6b83b1/414f7a/d4d9e7".split()],
    swim=[colors(*p.split("/")) for p in "e0b984/4e7189/37878a e5a481/723f5b/c75161 9baacb/56567e/ec8846".split()],
    foundry=[colors(*p.split("/")) for p in "572a35/352d36/bf9448 663736/484149/d8a45d".split()],
)
culture("maharlika", 42, 33, 87, 13, 28, "3e8595/2e4d63/fad68a b56650/435473/e3c074 618686/424155/f0d483 4c6694/393b5e/e6af69 cab594/5a7275/34557c",
        temperate="harbor", tropical="cooperative")
culture("qadir", 48, 26, 91, 0, 20, "997956/684239/efa869 875550/3e423f/d8c395 65574d/4e5950/af6745 b29d79/62464b/873536 70817b/584748/e3ad73",
        temperate="cistern", arid="cistern", mountain="assemblies")
culture("maritime", 35, 24, 82, 12, 31, "266784/465c77/e6c46e a74563/494263/c9bd79 d38043/475468/92c3c5"
        " 458690/324453/e0ad8a 514881/526b7b/bdcbe2 7d994e/4d524b/e0aa61 2e6081/8c7366/f1d0b6",
        temperate="harbor", tropical="harbor")
culture("insurgency", 39, 29, 86, 5, 23, "7b563f/4b514d/cd744f 61613c/544e43/a7a270 8d4b4e/534854/b88e6f"
        " 847061/425963/aeb598 4f6a65/535044/e5b575 536778/504c52/d59d66", temperate="assemblies", mountain="assemblies")
culture("free_company", 37, 29, 88, 6, 20, "506e78/4d5058/c99556 8b6551/394d58/dfaa57 52617d/373f4f/9bbac1"
        " 987365/384650/dd8a70 5f7157/4b514d/b4a477 644b65/3b4451/c0a6d2", temperate="depot_chapter")
culture("crossroads", 54, 31, 76, 14, 34, "239183/3b6174/f4b651 b55d3c/795247/f2ce73 aa516e/59576c/f5aa7c"
        " 58a579/496472/e5a55d 633f87/414a6c/c7db87 3c85a6/626481/f6cdb4 945671/536d79/9ce0b8 d8a45b/725447/a5d99c",
        temperate="cistern", tropical="cooperative", arid="cistern")
culture("dunewatch", 48, 17, 79, 3, 29, "ad664b/917c5d/f4ce8b c4ac79/946547/a75339 4f8582/736452/edc48f"
        " 9b657a/65545c/efb77b ccc298/a27c59/8e4973 558e91/60624a/ecaa56", arid="cistern", tropical="cistern", temperate="cistern")
culture("northline", 49, 26, 79, 5, 33, "4b6b81/44495e/d0ccad b86653/4f4a55/efd0a4 647b50/59564c/e6af51"
        " 5164a0/51556d/b1cfca 82698d/484e6f/e0bdb3 348a92/4d565a/cdb974", temperate="alpine", mountain="alpine", cold="alpine_winter")
culture("boreal", 51, 28, 94, 1, 13, "646f65/4b514d/9f5a51 535f64/434b50/b09e81 82796a/5b5656/a38c71"
        " 737873/485462/9eabb1 76575b/53514d/c08972", temperate="board", cold="board_winter")
culture("orkhon", 47, 18, 87, 3, 27, "46657a/4d4658/d6a958 853f53/5b4953/cba078 3f785f/4b544f/dcc081"
        " 8f704d/605247/bcd4c2 806187/514557/d4a66e 9c6041/485363/d5be76", temperate="crown", mountain="crown", cold="crown_winter")
culture("cinder_raiders", 65, 22, 94, 0, 22, "572a35/352d36/bf9448 663736/484149/d8a45d",
        nether="foundry", temperate="foundry", arid="foundry")

uniform("maharlika", "reef", "helmet", "patrol_hat", "486767/32494b/ebce81", "687e85/435663/ebca77", "867654/625e44/e7b455", "426856/304638/f3bd55")
uniform("qadir", "wadi", "desert_wrap", "desert_wrap", "907052/604b3e/b85640", "625c59/403937/c38552", "aa9169/865736/9d3636", "776e53/51533d/d88758")
uniform("maritime", "naval", "helmet", "patrol_hat", "4b625e/4b575a/9cd2cd", "4b606d/455366/c9d3cf", "a38a61/887966/b6d5c8", "527060/434e41/b7d8c2")
uniform("insurgency", "paddy", "patrol_hat", "field_cap", "626244/5b4a3c/be574b", "575851/49433c/bb6150", "a07951/695644/c56046", "646748/464c38/bc5b48")
uniform("free_company", "contractor", "crew_helmet", "field_cap", "62696e/4b4f53/daaa5c", "546d78/414a57/d7ac63", "9c825d/625f57/d8ad6d", "507167/465153/c1ac75")
uniform("crossroads", "court", "crew_helmet", "desert_wrap", "727858/494938/efcb78", "4f6c66/535e51/d6bb73", "9e9162/6a654a/e0bd5f", "41776c/55684b/ead072")
uniform("dunewatch", "warden", "desert_wrap", "desert_wrap", "9a7d55/77563f/e1ae82", "786859/605447/d7a787", "b1976b/886c4c/db8c62", "7e7852/5c6246/d99068")
uniform("northline", "alpine", "alpine_helmet", "field_cap", "647975/435e62/c4dcdf", "87949c/556a7b/d9eef0", "928969/62614f/a8d0d6", "426f6a/3c5d60/bdd5db")
uniform("boreal", "board", "boreal_helmet", "field_cap", "646a55/4e5547/bc6864", "666c64/454d49/bc6960", "8d8468/6a6552/c28069", "576555/455449/ba6359")
uniform("orkhon", "imperial", "or_kettle", "field_cap", "576e59/455440/e0b762", "5c6d66/3e5249/e3c579", "978056/746349/e3ae60", "4e6e5d/425b50/dcc475")
uniform("cinder_raiders", "foundry", "cinder_cap", "cinder_cap", "62313b/3e333b/e8ad51", "532f3f/463c48/e3b969", "743c3e/473239/df9548", "642f3e/413540/dea353")


# These masks describe the visible cut before equipment is layered. Upper-case marks are
# hardware or seam highlights; lower-case marks are fabric, inset panels and shadows.
CUTS = {
    "ports_clerk": ("jacket", seam, "ll....ll/.ll..ll./..lssl../..pssp../...ss.p./...ss...", "llllllll/l......l/.l....l."),
    "pass_surveyor": ("vest", canvas, "LL....LL/.LL..LL./..LssL../...ss.../ppp..ppp/.ll..ll./.ll..ll.", "l......l/.l....l./..llll../pppppppp"),
    "union_rigger": ("coverall", canvas, "lll..lll/.ll..ll./..lssl../.p.ss.p./LLLssLLL/pppssppp/..LssL..", "llllllll/...LL.../..LLLL../LLLLLLLL"),
    "wadi_medic": ("rolled", canvas, "l......l/.l....l./..l..l../.p....p./ppp..ppp/.p....p./....ss..", "llllllll/...pp.../..pppp../...pp..."),
    "gulf_merchant": ("wrap", seam, "l......l/.ll..ll./..llll../....Ls../....Ls../....Ls../....Ls../....Ls..", "llll..ll/..llll../........"),
    "pina_shirt": ("rolled", seam, ".p.ll.p./.p.ss.p./.ppsspp./.p.ss.p./.p.s..p./.p.s..p./.p.s..p.", ".pp..pp./..llll../........"),
    "island_blouse": ("direct", stripes, "L......L/.LL..LL./...LL.../......../.p....p./.pp..pp.", "llllllll/.p....p./..p..p.."),
    "wadi_tunic": ("wrap", canvas, "lll..lll/..LL..../...LL.../....LL../.....LL./.p....LL/..p..p..", "llll..ll/lll..lll/ll..llll"),
    "oasis_caftan": ("coat", seam, "Lp....pL/.p.ll.p./.p.ls.p./.p.ls.p./.p.ls.p./.p.ls.p./.p.ls.p./.p.ls.p.", "L......L/.l....l./..llll.."),
    "mine_drill": ("rolled", canvas, "l......l/ll....ll/..l..l../pppppppp/LLLssLLL/p..ss..p/p..ss..p", "llllllll/......../pppppppp/LLLLLLLL"),
    "cadre_shirt": ("direct", canvas, ".LL..LL./..LssL../...ss.../pppssppp/.p.ss.p./...ss...", "l......l/llllllll/........"),
    "island_lifevest": ("vest", canvas, "LL....LL/LL....LL/LLL..LLL/pppppppp/LLL..LLL/LLL..LLL/pppppppp", "LL....LL/LLLLLLLL/pppppppp/LLLLLLLL"),
    # form, texture, front construction, back construction
    "marine_patrol": ("jacket", canvas, "ll....ll/.ll..ll./...s..../.LLs.LL./.pps.pp./...s....", "llllllll/.s....s./........"),
    "deck_jacket": ("jacket", canvas, "l......l/.llllllll/..llsl../...ls.../..p...p./..p...p./...s....", "llllllll/llllllll/ss....ss/.s....s."),
    "storm_shell": ("hood", seam, "ll....ll/.ll..ll./lllsslll/...ss.../..s..s../.s....s./.s....s.", "llllllll/.llllll./..l..l../..s..s."),
    "bridge_coat": ("coat", seam, "ll....ll/.l..s.l./..l..l../..L..L../...s..../..L..L../...s..../..L..L..", "......../.s....s./..s..s../..s..s."),
    "bridge_overcoat": ("coat", canvas, "llllllll/.llllll./..lssl../..LssL../...ss.../..LssL../...ss.../..LssL..", "llllllll/......../.s....s./..s..s."),
    "marine_parka": ("hood", canvas, "lll..lll/..lssl../...ss.../.LLssLL./.ppsspp./..s..s../.s....s.", "llllllll/llllllll/......../.s....s."),
    "naval_coverall": ("coverall", seam, "ll....ll/.lllSll./....s.../.LL.s.../.pp.s.../....s.../..p.s.p.", "llllllll/......../...s..../...s...."),
    "rail_jacket": ("jacket", canvas, "ll...lll/.lls..l./.LLsLL../.ppspp../...s..../...s..../LL.s.LL.", "......../.s....s./.s....s./...s...."),
    "rail_sentry": ("jacket", canvas, "llllllll/.ll..ll./...s..../...s..../.p.s..p./.p.s..p./...s....", "llllllll/......../...s..../...s...."),
    "board_greatcoat": ("coat", knit, "ll....ll/lll..lll/.llssll./..LssL../...ss.../..LssL../pp.ss.pp/..LssL..", "llllllll/.s....s./..s..s../...ss..."),
    "rail_summer": ("rolled", seam, "ll....ll/.lls.ll./.LLsLL../.ppspp../...s..../...s....", "......../.s....s./........"),
    "board_officer": ("coat", seam, "lll..lll/...Ls.../...Ls.../LL..s.LL/pp..s.pp/....s.../....s...", "llllllll/......../...s..../...s...."),
    "rail_coverall": ("coverall", canvas, "ll....ll/.lllsll./lll.s.ll/LL..s.LL/pp..s.pp/....s.../....s...", "llllllll/lll..lll/........"),
    "relay_jacket": ("jacket", seam, "LLL..LLL/.ll.Lll./.....s../.....s../.pp..s../.....s../.....s..", "l......l/.l....l./..l..l../........"),
    "saddle_coat": ("wrap", weave, "llllLLLL/...ls.../..ls..../.ls...../.s....p./s.....p./........", "......../.s....s./..s..s../...ss..."),
    "relay_summer": ("rolled", seam, "l.....ll/.l....l./..l..s../...lls../.....s../LL...s..", "L......L/.s....s./........"),
    "crown_wrap": ("wrap", knit, "LLLLllll/llls..ll/..ls..../.ls...../.s....p./s....pp./........", "llllllll/......../.s....s./..s..s."),
    "banner_coat": ("wrap", seam, "LLLLLLLL/...Lss../...Lss../..Lss.../..Lss.p./.Lss..p./.Ls.....", "l......l/.l....l./..l..l../...ll..."),
    "banner_winter": ("wrap", knit, "LLLLLLLL/lllLssll/lllsslll/..Lss.../.LLs..p./.Ls...p./.Ls.....", "llllllll/llllllll/......../...s...."),
    "tanker_wrap": ("coverall", canvas, "ll...lll/.ll.Lll./....Ls../.....s../p....spp/p....spp/.....s..", "l......l/.l....l./..llll../..s..s.."),
    "trail_shell": ("hood", canvas, "ll....ll/.l..s.l./..l.s.../L...s..L/.L..s.L./.p..s.p./....s...", "llllllll/.l....l./..l..l../........"),
    "pass_vest": ("vest", knit, "l......l/ll....ll/lll..lll/lllsslll/.ppsspp./...ss...", "ll....ll/llllllll/llllllll/........"),
    "flannel": ("rolled", weave, "ll....ll/.lls.ll./.l.s.l../llllllll/.l.s.l../llllllll/.l.s.l..", "l..l..l./l..l..l./llllllll/l..l..l."),
    "pass_parka": ("hood", canvas, "llllllll/.llllll./..lssl../L..ss..L/L..ss..L/.p.ss.p./...ss...", "llllllll/ll....ll/......../.s....s."),
    "quilted_jacket": ("jacket", knit, "llllllll/...ss.../pppssppp/...ss.../pppssppp/...ss.../pppssppp", "llllllll/......../pppppppp/........"),
    "covenant_jacket": ("coat", knit, "ll....ll/.ll..ll./..lssl../...ss.../.L.ss.L./.p.ss.p./...ss...", "l......l/.l....l./..l..l."),
    "cistern_tunic": ("wrap", weave, "l......l/.l....l./..l..l../...Sl.../...s..../...s....", "......../......../.l....l./.s....s."),
    "dust_shirt": ("rolled", seam, "ll....ll/.l....l./.L....L./.p....p./.p....p./...s....", "llllllll/.s....s./........"),
    "vented_overcoat": ("wrap", weave, "ll....ll/.l....l./..l..l../.l.ll.l./.l....l./.l....l./.l....l.", "l......l/l......l/l......l/l......l"),
    "sash_shirt": ("direct", weave, "ll....ll/.ll..ll./...s..../...s..../......../l......l/llllllll", "......../......../......../l......l"),
    "caravan_coat": ("wrap", knit, "llllLLLL/.llsl.../..sl..../.sl..pp./sl...pp./s......./........", "llllllll/......../.s....s./.s....s."),
    "warden_officer": ("wrap", weave, "llL..Lll/.l....l./..L..L../...LL.../..LsL.../.Ls...../Ls......", "l......l/.l....l./..l..l../...ll..."),
    "well_coverall": ("coverall", seam, "l......l/.l.s..l./...s..../.L.s..L./.p.s..p./...s....", "llllllll/......../..s..s../..s..s."),
    "striped_overalls": ("vest", weave, ".l....l./.l....l./.LLLLLL./.llllll./.l...ll./.llllll./.llllll.", ".l....l./..l..l../...ll.../..llll.."),
    "ferry_slicker": ("hood", seam, "ll....ll/.l....l./......../llllllll/....s.../...ss.../..pssp..", "llllllll/llllllll/........"),
    "blockprint": ("rolled", stripes, "l...l.../.l...l../..l...l./...l...l/l...l.../.l...l../..l...l.", "l...l.../.l...l../..l...l./...l...l"),
    "harvest_overshirt": ("open", weave, "l......l/.l.p..l./..p.pp../..p.pp../..p.pp../.Lp.ppL./.pp.ppp.", "llllllll/l......l/........"),
    "sleeveless": ("tank", weave, "ll....ll/l......l/l......l/......../........", "l......l/l......l/ll....ll"),
    "steward_jacket": ("jacket", seam, "l......l/.l.L..l./..LSLL../...s..../.p.s..p./.p.s..p.", "l......l/.l....l./..l..l."),
    "mill_jacket": ("jacket", canvas, "ll....ll/.l..s.l./....s.../.LL.sLL./.pp.spp./.pp.spp.", "llllllll/l......l/l......l/........"),
    "leather_work": ("open", seam, "ll....ll/.l....l./..l..l../..p.pp../LLp.ppLL/ppp.pppp/....s...", "l......l/.l....l./..llll../...ss..."),
    "wool_hood": ("hood", knit, "ll....ll/.ll..ll./..l..l../...ll.../......../.p....p./..pppp..", "llllllll/l......l/........"),
    "range_shirt": ("direct", seam, "llll.llll/lll..lll/ll.S..ll/l..s...l/...s..../........", "llllllll/llllllll/l......l"),
    "depot_bomber": ("jacket", knit, "ll....ll/lll..lll/.llLsll./....s.../....s.../..L.s.L./.pp.s.pp", "llllllll/l......l/........"),
    "garage_suit": ("coverall", canvas, "l......l/l..L...l/..Ls..../.L.s.L../.p.s.p../...s....", "llllllll/llll..ll/........"),
    "chapter_blazer": ("open", seam, "ll....ll/.l....l./..l..l../...LL.../...Ls.p./...Ls.../....s...", "l......l/.l....l./..l..l."),
    "smelter_apron": ("vest", canvas, ".p....p./.L....L./.LLLLLL./.llllll./.l....l./.l.pp.l./.llllll.", "p......p/.p....p./..p..p../...pp..."),
    "slag_coat": ("jacket", canvas, "L......L/LL....LL/llLsLlll/...s....../.p.s..p./...s....", "llllllll/L......L/........"),
    "forge_waistcoat": ("vest", canvas, "l......l/.l....l./..Ls.L../..Ls.L../.p.s.p../...s....", "l......l/l......l/ll....ll"),
    "ash_parka": ("coat", knit, "LLLLLLLL/lll.ssll/lll.ssll/...ss.../.LLssLL./.ppsspp./...ss...", "LLLLLLLL/llllllll/........"),
    "captain_coat": ("wrap", canvas, "llllllll/..Ls.L../..Ls.L../..Ls.L../.ppsspp./...ss...", "l......l/llllllll/.s....s."),
    "smelter_coverall": ("coverall", seam, "ll....ll/.lls.ll./LLLsLLLL/pppspppp/...s..../.p.s.p..", "llllllll/LLLLLLLL/........"),
    "harbor_knit": ("direct", knit, "llllllll/lll..lll/lll..lll/......../llllllll/........", "llllllll/llllllll/........"),
    "duffel_coat": ("coat", knit, "lll..lll/.ll..ll./...ss.../..LSLS../...ss.../..LSLS../.p.ss.p./..LSLS..", "llllllll/llllllll/.s....s./..s..s."),
    "sheepskin": ("open", knit, "ll....ll/.l....l./..l..l../..l..l../..l..l../.pl..lp./.pl..lp.", "llllllll/.l....l./..llll../...ss..."),
    "foundry_apron": ("vest", canvas, ".p....p./.S....S./.llllll./.llllll./.l....l./.l.pp.l./.llllll.", "p......p/.p....p./..p..p../...pp..."),
    "board_clerk": ("jacket", seam, "ll....ll/.l.L..l./..lL.l../...s..../.LLs..p./.pps..p.", "llllllll/.s....s./..s..s."),
    "day_wrap": ("wrap", seam, "llll..ll/.lll..l./...L.l../....L.../.....L../.....s..", "llllllll/l......l/........"),
    "rider_shirt": ("direct", weave, "LLL..LLL/.ll..ll./..L..s../.....s../.pp..s../.....s..", "l......l/.l....l./..l..l."),
    "collar_shirt": ("direct", seam, "LLL..LLL/.ll..ll./l...S.../l....S../l.....S./l......S", "l......l/.l....l./..l..l."),
    "court_coat": ("wrap", canvas, "LLLLLLLL/...ll.../....Ls../....Ls../....Ls../.pp.Ls../....Ls..", "llllllll/......../...s..../...s...."),
    "lodge_knit": ("direct", knit, "ll....ll/......../l.l..l.l/.l.ll.l./..l..l../........", "ll....ll/......../l.l..l.l/.l.ll.l./..l..l.."),
    "board_overshirt": ("open", canvas, "ll....ll/.l....l./..l..l../......../.pp.pp../........", "llllllll/......../.s....s."),
    "button_camp": ("rolled", weave, "ll....ll/.lls.ll./..ls.l../...S..../.lls..../...S..../...s..../...S....", "llllllll/.l....l./........"),
    "print_camp": ("rolled", canvas, "ll....ll/.lls.ll./l.Ls.L.l/.L.sL.../L.Ls.L.L/.L.S..L./...s.L.L/.L.S....", ".L....L./L.L..L.L/.L..L.L./...L.L../L.L.L..L/.L.L...."),
    "linen_collar": ("rolled", seam, "ll....ll/.l...ll./...ls.../...ls.../...s..../.p.s....", "lll..lll/.s....s./........"),
    "cistern_trade_shirt": ("wrap", seam, "ll....ll/.lll..l./..ls.l../...s..../.p.s..../.p.s..../...s....", "......../.s....s./..s..s."),
}

HEMS.update(duffel_coat=2, sheepskin=2, day_wrap=4, court_coat=4, cistern_trade_shirt=4)


def pattern_rows(box, image, face, rows, start=0):
    ink = {"l": (LINING, 7), "L": (TRIM, 16), "s": (PRIMARY, -27),
           "S": (METAL, -4), "p": (PRIMARY, -12)}
    for y, row in enumerate(rows.split("/")):
        for x, mark in enumerate(row):
            if mark in ink:
                box.ink(image, face, x, y+start, 1, 1, *ink[mark])


def cultural_cut(p, name):
    form, fabric, front, rear = CUTS[name]
    image, h = p.image, p.height
    direct = form in {"direct", "rolled", "tank", "wrap"}
    outer = p.body if direct else p.jacket
    p.body.fill(image, LINING if not direct else PRIMARY, -3, weave=fabric)
    outer.fill(image, PRIMARY, weave=fabric)
    if form == "open":
        for y in range(1, h):
            radius = y < 4
            u, v, _, _ = outer.faces[3]
            for x in range(p.width//2-1-radius, p.width//2+1+radius):
                image.putpixel((u+x, v+y), (0, 0, 0, 0))
        p.body.stencil(image, ["..6..6..", "...66...", "...77..."], LEATHER)
    elif form in {"tank", "vest"}:
        outer.ink(image, 3, 2, 0, 4, 2, SKIN if form == "tank" else LINING, -2)
    elif form == "wrap":
        outer.ink(image, 3, 3, 0, 2, 1, LINING, 11)
    else:
        outer.ink(image, 3, p.width//2-1, 0, 2, 1, SKIN if form == "rolled" else LINING, -2)

    pattern_rows(outer, image, 3, front)
    pattern_rows(outer, image, 5, rear)
    sleeve_length = {"rolled": h//2, "direct": h-1, "tank": 0}.get(form, h-1)
    if name == "board_overshirt":
        sleeve_length = h//2
    for arm, sleeve in zip(p.arms, p.sleeves):
        if not sleeve_length:
            continue
        surface = arm if direct or form == "vest" else sleeve
        surface.fill(image, LINING if form == "vest" else PRIMARY, last=sleeve_length,
                     weave=fabric, faces=(0, 2, 3, 4, 5))
        for face in (2, 3, 4, 5):
            surface.ink(image, face, 0, sleeve_length-1, p.limb, 1, LINING, -9)
            if form in {"jacket", "coat", "hood", "coverall"}:
                surface.ink(image, face, 0, 1, p.limb, 1, PRIMARY, -11)
            if name in {"bridge_coat", "board_officer", "banner_coat", "banner_winter", "captain_coat"}:
                surface.ink(image, face, 0, sleeve_length-2, p.limb, 1, TRIM, 14)
            if name == "print_camp":
                pattern_rows(surface, image, face, "L..L/.L../..L.")

    waist = h-2
    if form in {"wrap", "coverall", "coat", "vest"} and name != "cistern_trade_shirt":
        for face in (2, 3, 4, 5):
            outer.ink(image, face, 0, waist, p.width, 1, LEATHER if form == "coverall" else LINING, -13)
        outer.ink(image, 3, 3 if form != "wrap" else 5, waist, 2, 1, METAL, -9)
    if form == "coverall":
        outer.ink(image, 3, p.width//2, 0, 1, waist, LEATHER, -17)

    hem = HEMS.get(name)
    if hem or name in PARKAS:
        box = p.split_hem if hem == 4 else p.long if hem == 2 else p.parka
        trimmed = name == "cistern_trade_shirt"
        box.fill(image, PRIMARY, weave=fabric, last=3 if trimmed else 99,
                 faces=(0, 2, 3, 4, 5) if trimmed else range(6))
        if hem == 4:
            pattern_rows(box, image, 3, "...s/...s/...s" if trimmed else "..s./..s./..s./..s.")
        else:
            pattern_rows(box, image, 3, "...ss.../...ss.../...ss.../...ss...")
        if not trimmed:
            for face in (2, 3, 4, 5):
                box.ink(image, face, 0, box.faces[face][3]-1, p.width, 1, LINING, -14)


for cut in CUTS:
    register(cut, cultural_cut, cut)


TROUSER_CUTS = {
    # Cloth, cuff and facing. Knee panels and pockets follow the actual cut.
    "deck_trousers": (canvas, 2, "turnup"),
    "board_trousers": (seam, 4, "straight"),
    "insulated_trousers": (knit, 4, "quilted"),
    "riding_trousers": (weave, 5, "riding"),
    "light_linen": (weave, 2, "loose"),
    "loose_trousers": (seam, 2, "sash"),
    "trail_trousers": (seam, 2, "zip"),
    "brush_trousers": (canvas, 3, "brush"),
    "tanker_trousers": (weave, 2, "zip"),
    "patched_canvas": (canvas, 2, "patched"),
    "dock_cargo": (canvas, 2, "cargo"),
    "armored_trousers": (canvas, 3, "armored"),
    "foundry_trousers": (canvas, 4, "forge"),
}


def trouser_cut(p, name):
    fabric, cuff, construction = TROUSER_CUTS[name]
    for index, leg in enumerate(p.legs):
        image, h = p.image, p.height
        leg.fill(image, PRIMARY if name == "tanker_trousers" else LINING, last=h-1, weave=fabric)
        outside = 2 if index == 0 else 4
        leg.ink(image, 3, 0, 0, p.limb, 1, LEATHER if construction != "sash" else TRIM, -11)
        leg.ink(image, 5, 0, 2, 2, 2, LINING, -13)
        for face in (2, 3, 4, 5):
            leg.ink(image, face, 0, h-cuff, p.limb, 1, LINING, 9 if construction in ("turnup", "loose") else -14)
        if construction in {"brush", "cargo", "zip", "riding", "forge"}:
            leg.ink(image, outside, 1, 2, 2, 3 if construction != "zip" else 5, LINING, -22)
            leg.ink(image, outside, 1, 2, 2, 1, METAL, -12)
        if construction in {"armored", "brush", "quilted", "forge"} or construction == "patched" and index == 0:
            leg.ink(image, 3, 0, h//2-1, p.limb, 3, LEATHER if construction == "armored" else PRIMARY, -15)
            leg.ink(image, 3, 1, h//2-1, 2, 1, METAL if construction in {"armored", "forge"} else LINING, 5)
        if construction == "riding":
            leg.ink(image, 4 if index == 0 else 2, 0, 1, 2, h-5, PRIMARY, -8)


for cut in TROUSER_CUTS:
    register(cut, trouser_cut, cut)


def summer_fit(p, style):
    image, h, w = p.image, p.height, p.width
    if style == "ribbed_tank":
        p.body.fill(image, PRIMARY, weave=pleats)
        for side in (3, 5):
            p.body.ink(image, side, 2, 0, w-4, 2 if side == 3 else 1, SKIN, 3)
            p.body.ink(image, side, 3, 2, w-6, 1, LINING, 5)
            for x in (0, w-1):
                p.body.ink(image, side, x, 0, 1, 2, SKIN, 0)
                p.body.ink(image, side, x, 2, 1, 3, LINING, 8)
        for side in (2, 4):
            p.body.ink(image, side, 0, 0, 4, 3, SKIN, -4)
            p.body.ink(image, side, 0, 3, 4, 1, LINING, 8)
        return

    board = style == "board_shorts"
    cargo = style == "knee_cargos"
    length = h//2 + (1 if board or cargo else 0)
    for i, leg in enumerate(p.legs):
        faces = (0, 2, 3, 4, 5)
        leg.fill(image, LINING, last=length, weave=canvas if cargo else seam, faces=faces)
        outside = 2 if i == 0 else 4
        for side in (2, 3, 4, 5):
            leg.ink(image, side, 0, 0, p.limb, 1, LEATHER if cargo else LINING, -10)
            leg.ink(image, side, 0, length-1, p.limb, 1, TRIM if board else LINING, 9)
        if board:
            leg.ink(image, 3, 3 if i == 0 else 0, 0, 1, 2, METAL, 8)
            leg.ink(image, outside, 0, 1, 1, length-2, TRIM, 4)
            leg.ink(image, 5, 1, 2, 2, 1, LINING, -13)
        else:
            leg.stencil(image, ["5...", ".5.."] if i else ["...5", "..5."], LINING, y=1)
            if cargo:
                leg.ink(image, outside, 0, 2, p.limb, 3, LINING, -14)
                leg.ink(image, outside, 1, 2, 2, 1, TRIM, -4)
            else:
                leg.ink(image, 5, 1, 2, 2, 1, LINING, -16)


for item in ("ribbed_tank", "board_shorts", "tailored_shorts", "knee_cargos"):
    register(item, summer_fit, item)


def summer_shoe(p, style):
    for leg in p.legs:
        image, h = p.image, p.height
        leg.fill(image, LEATHER, first=h-2, weave=seam, faces=(1, 2, 3, 4, 5))
        if style == "beach_sandals":
            leg.ink(image, 3, 0, h-2, p.limb, 1, SKIN, 3)
            leg.ink(image, 3, 1, h-2, 2, 1, LEATHER, 9)
            leg.ink(image, 5, 1, h-2, 2, 1, SKIN, -3)
        else:
            leg.ink(image, 3, 1, h-2, 2, 1, METAL, 0)
            for side in (2, 3, 4, 5):
                leg.ink(image, side, 0, h-1, p.limb, 1, LINING, 13)


for item in ("beach_sandals", "canvas_sneakers"):
    register(item, summer_shoe, item)


FOOTWEAR = {
    # Height on the leg, leather channel, and construction above the sole.
    "deck_shoes": (2, LEATHER, "boat"),
    "service_shoes": (2, LEATHER, "polished"),
    "light_boots": (3, LEATHER, "corded"),
    "desert_boots": (3, LINING, "corded"),
    "patrol_boots": (4, LEATHER, "laced"),
    "mountain_boots": (4, LEATHER, "hook"),
    "commercial_boots": (4, LEATHER, "molded"),
    "levee_boots": (5, LEATHER, "rubber"),
    "tall_service_boots": (6, LEATHER, "tall"),
    "winter_patrol_boots": (6, LEATHER, "padded"),
    "forge_boots": (5, LEATHER, "capped"),
    "repairs_boots": (4, LEATHER, "mixed"),
}


def constructed_footwear(p, name):
    height, leather, build = FOOTWEAR[name]
    image = p.image
    for i, boot in enumerate(p.legs):
        boot.fill(image, leather, -3 if i and build == "mixed" else 12, first=p.height-height,
                  weave=seam, faces=(1, 2, 3, 4, 5))
        for face in (2, 3, 4, 5):
            boot.ink(image, face, 0, p.height-1, p.limb, 1, LEATHER, -25)
        if height == 2:
            boot.ink(image, 3, 1, p.height-2, 2, 1, LINING if build == "boat" else METAL, 8)
        elif height > 4:
            boot.ink(image, 3, 0, p.height-height, p.limb, 2, LINING if build == "padded" else leather, -1)

    if height < 3:
        return
    p.boot.fill(image, leather, 6, first=1 if height == 3 else 0, weave=seam, faces=(1, 2, 3, 4, 5))
    if height >= 4:
        p.boot.fill(image, leather, 7, faces=(0,))
    sole = LEATHER
    for face in (2, 3, 4, 5):
        p.boot.ink(image, face, 0, 3, p.limb, 1, sole, -22)
    if build in {"hook", "corded", "laced", "mixed"}:
        p.boot.ink(image, 3, 1, 1, 2, 1, LEATHER, 29 if build == "hook" else 17)
        p.boot.ink(image, 3, 1, 2, 2, 1, LEATHER, 25)
    elif build in {"capped", "molded"}:
        p.boot.ink(image, 3, 0, 2, p.limb, 1, METAL if build == "capped" else LEATHER, -45 if build == "capped" else 12)
        p.boot.ink(image, 5, 1, 1, 2, 2, LEATHER, -14)
    elif build in {"rubber", "tall", "padded"}:
        p.boot.ink(image, 5, 1, 0, 2, 1, LINING, 15)


for shoe in FOOTWEAR:
    register(shoe, constructed_footwear, shoe)


def dress_cut(p, name):
    image, w, h = p.image, p.width, p.height
    if name in {"panel_skirt", "woven_skirt", "pleated_wool"}:
        cloth = p.hem if name == "panel_skirt" else p.long
        cloth.fill(image, PRIMARY, weave=pleats if name != "woven_skirt" else weave)
        for face in (2, 3, 4, 5):
            cloth.ink(image, face, 0, 0, w, 1, LEATHER, 3)
            if name == "woven_skirt":
                cloth.stencil(image, ["6..66..6", ".66..66.", "6..66..6"], TRIM, side=face, y=cloth.faces[face][3]-4)
        for leg in p.legs:
            leg.fill(image, PRIMARY, last=min(p.height-2, 4 if name == "panel_skirt" else 7),
                     weave=pleats, faces=(0, 2, 3, 4, 5))
        return

    cloth = p.long if name == "robe_day" else p.hem
    p.body.fill(image, PRIMARY, weave=weave)
    for sleeve in p.arms:
        length = 0 if name == "sun_pleats" else 4 if name in {"boat_dress", "garden_day"} else h-2
        if length:
            sleeve.fill(image, PRIMARY, last=length, weave=weave, faces=(0, 2, 3, 4, 5))
            sleeve.ink(image, 3, 0, length-1, p.limb, 1, LINING, 4)
    if name == "boat_dress":
        p.body.ink(image, 3, 1, 0, w-2, 1, SKIN, 3)
        p.body.ink(image, 3, 1, 1, w-2, 1, LINING, 13)
    elif name == "sun_pleats":
        p.body.ink(image, 3, 0, 0, w, 2, SKIN, 0)
        p.body.ink(image, 5, 0, 0, w, 2, SKIN, -5)
        for face in (3, 5):
            for x in (1, w-2):
                p.body.ink(image, face, x, 0, 1, 2, PRIMARY, 5)
    elif name == "garden_day":
        p.body.stencil(image, [".6....6.", "..6666..", "...66..."], LINING)
    else:
        p.body.stencil(image, ["....77..", "...77...", "..77....", ".77.....", "77......"], TRIM)
    for face in (2, 3, 4, 5):
        p.body.ink(image, face, 0, h-3, w, 1, TRIM if name == "robe_day" else LINING, -6)
    cloth.fill(image, PRIMARY, weave=pleats if name in ("sun_pleats", "garden_day") else stripes)
    for face in (2, 3, 4, 5):
        cloth.ink(image, face, 0, cloth.faces[face][3]-1, w, 1, TRIM, 4)
    for leg in p.legs:
        leg.fill(image, PRIMARY, last=min(p.height-2, 7 if name == "robe_day" else 4),
                 weave=pleats, faces=(0, 2, 3, 4, 5))


for item in ("panel_skirt", "woven_skirt", "pleated_wool", "boat_dress", "sun_pleats", "garden_day", "robe_day"):
    register(item, dress_cut, item)


def field_headwear(p, name):
    image = p.image
    if name == "naval_cap":
        p.cap.fill(image, METAL, 24, weave=canvas)
        p.cap.ink(image, 3, 3, 1, 2, 1, TRIM, 17)
        for face in (2, 3, 4, 5):
            p.cap.ink(image, face, 0, 2, 9, 1, LEATHER, -20)
        Box(156, 51, 7, 1, 4).fill(image, LEATHER, -7)
    elif name == "fur_cap":
        p.cap.fill(image, LEATHER, 18, weave=knit)
        p.cap.ink(image, 3, 1, 0, 6, 2, LINING, 13)
        head = Box(0, 0, 8, 8, 8)
        for face in (2, 4, 5):
            head.ink(image, face, 1, 2, 6, 3, LEATHER, 8)
            head.ink(image, face, 2, 4, 4, 1, LINING, 4)
    elif name == "visor_helmet":
        accessory(p, "crew_helmet")
        visor = Box(232, 52, 8, 3, 2)
        visor.fill(image, LEATHER, -9)
        visor.stencil(image, ["56666665", ".555555.", "44444444"], LINING)
    elif name == "headband":
        head = Box(32, 0, 8, 8, 8)
        for face in (2, 3, 4, 5):
            head.ink(image, face, 0, 2, 8, 1, TRIM, -12)
        head.ink(image, 5, 6, 3, 1, 2, TRIM, -15)
    elif name == "bill":
        Box(156, 51, 7, 1, 4).fill(image, LEATHER, 2)


for item in ("naval_cap", "fur_cap", "visor_helmet", "headband", "bill"):
    register("field_" + item, field_headwear, item)

# Append fabric slots. Old uniforms and saved field indices retain their meaning.
for index, cut in enumerate(("reef", "wadi", "court", "paddy"), 9):
    for variant in ("field", "light", "winter", "service", "crew", "kit"):
        register(f"{cut}_{variant}", field, cut, index, variant)
def clinic(p, faction_index):
    detail(p, "medical")
    # A contrasting placket, cuffs, breast pocket and shoulder tabs. Leave
    # the outer left sleeve clear for the single national badge.
    for arm in p.sleeves:
        arm.ink(p.image, 3, 0, 1, p.limb, 1, TRIM, 0)
        arm.ink(p.image, 3, 0, p.height - 2, p.limb, 1, METAL, -8)
    pocket = faction_index % 4
    p.jacket.ink(p.image, 3, 4, 7, 3, 2, LINING, -6)
    p.jacket.ink(p.image, 3, 4 + pocket % 2, 7, 1, 1, TRIM, 12)
    if faction_index in (2, 3, 4):
        p.jacket.ink(p.image, 3, 0, 9, 8, 1, TRIM, -12)
    if faction_index in (0, 5, 6):
        p.jacket.ink(p.image, 3, 4, 1, 1, 6, LINING, -12)
    if faction_index in (7, 8, 9):
        p.jacket.ink(p.image, 3, 1, 1, 6, 1, TRIM, 5)


for number, nation in enumerate(UNIFORMS):
    register("clinic_" + nation, clinic, number)
add_civilian_recipes(outfit, pool, OUTFITS, TILES)


national_cuts.add_patterns(register, Box, dye, (PRIMARY, LINING, TRIM, LEATHER, METAL, SKIN))
DISTRICTS = national_cuts.departments(OUTFITS, outfit, PALETTES, colors, UNIFORMS)


def export():
    ASSETS.mkdir(parents=True, exist_ok=True)
    atlas = Image.new("RGBA", (WIDTH*4, 2*HEIGHT*((len(TILES)+3)//4)))
    for k, images in enumerate(TILES.values()):
        for child, tile in enumerate(images):
            atlas.paste(tile, (WIDTH*(k%4), HEIGHT*(2*(k//4)+child)))
    atlas.save(ASSETS/"components.png", optimize=True)
    manifest = dict(tiles={name: i for i, name in enumerate(TILES)}, outfits=OUTFITS, pools=POOLS,
                    cultures=CULTURES, palettes=PALETTES, uniforms=UNIFORMS,
                    districts=DISTRICTS, cuts=national_cuts.rules())
    recipes = {name for options in POOLS.values() for name in options}
    recipes.update(look for groups in DISTRICTS.values() for group in groups.values() for look in group)
    assert recipes <= OUTFITS.keys(), recipes - OUTFITS.keys()
    used = {name for o in OUTFITS.values() for name in o["parts"] + o.get("accessories", [])}
    assert used <= TILES.keys(), used - TILES.keys()
    (ASSETS/"wardrobe.json").write_text(json.dumps(manifest, indent=2)+"\n", encoding="utf-8")
    field = field_outfits(TILES)
    (ASSETS/"field-outfits.json").write_text("[\n" + ",\n".join("  " + json.dumps(r) for r in field) +
                                            "\n]\n", encoding="utf-8")


if __name__ == "__main__":
    export()
