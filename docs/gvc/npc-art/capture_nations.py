"""Use the installed SkinKit Forge adapter in an isolated folder, leaving its baseline intact."""
import argparse
import sys
import tempfile
from pathlib import Path

REPO = Path(__file__).resolve().parents[3]


def biome_sets():
    """Use the roster's homeland lists. Soldiers retain travel and deployment cuts."""
    import re
    source = REPO / "GVC/src/main/java/hmggvcmob/military/CivilizationRoster.java"
    found = re.findall(r'profile\("(\w+)",.*?new String\[\]\{(.*?)\}(.*?)\);',
                       source.read_text("utf8"), re.S)
    climates = {"coast": (0, 3), "plains": (0,), "forest": (0,), "taiga": (1, 4), "snow": (1,),
                "hills": (4,), "savanna": (2,), "mesa": (2,), "desert": (2,), "jungle": (3,), "swamp": (3,)}
    result = {}
    for code, primary, secondary in found:
        if code == "independent":
            continue
        land = re.findall(r'"(\w+)"', primary + secondary)
        result[code] = sorted({k for biome in land for k in climates[biome]})
    return result


def standard_samples(adapter, end, tail):
    adapter = adapter[:end] + '''
        for (String faction : FACTIONS) {
            if (faction.equals("cinder_raiders")) continue;
            int seed = 113;
            for (String job : new String[]{"mechanic","farmer","shopkeeper","professional","worker","resident","dockworker"}) {
                int climate = climates(faction)[seed % climates(faction).length];
                int c = context(seed, climate | (4 << 4));
                sample("job-"+faction+"-"+job, job, faction, c, seed%2, -1, seed, 0, job, "civilian");
                seed += 13;
            }
            int climate = climates(faction)[0];
            int c = context(92, climate | (4 << 4));
            sample("medic-"+faction,"medical service",faction,c,1,7,92,0,"medical","military-role");
            sample("trader-"+faction,"merchant",faction,c,0,-1,141,0,"shopkeeper","civilian");
        }
        for (String code : new String[]{"qadir","maharlika"}) {
            for (int seed=0; seed<8; seed++) {
                int climate = "qadir".equals(code) ? 2 : 3;
                int c = context(43+seed, climate | ((seed%6)<<4));
                int bits = FieldAppearance.select(code,c,0,0,seed%5+1);
                sample("control-"+code+"-"+seed, "service tier "+(seed%5+1),code,c,seed%2,0,43+seed,bits,"","military");
            }
        }
        controlOutfits(assets);
''' + adapter[tail:]
    return adapter


def capture(kit, destination):
    sys.path.insert(0, str(kit))
    from skinkit import gvco

    # SkinKit's sample list predates the two new powers. Keep the existing seeds
    # and geometry extraction so comparisons use identical poses and categories.
    adapter = (kit / 'ExportGvco.java').read_text('utf8')
    start = adapter.index('        for (String faction:FACTIONS)')
    end = adapter.index('        for (int i=1;i<=5;i++)', start)
    tail = adapter.index('        write(output.resolve("samples.json")', end)
    if (destination / "plan.tsv").exists():
        extension = Path(__file__).with_name("Population.java.inc").read_text("utf8")
        adapter = adapter[:start] + "        census();\n        cultures();\n" + adapter[tail:]
        adapter = adapter.replace("    public static void main(", extension + "    public static void main(")
    else:
        adapter = standard_samples(adapter, end, tail)
    adapter = adapter.replace('"orkhon","cinder_raiders"};', '"orkhon","cinder_raiders","qadir","maharlika"};')
    if '"qadir","maharlika"' not in adapter:
        raise ValueError('SkinKit faction adapter changed')
    adapter = adapter.replace('CLIMATES[NpcAppearance.climate(context)]', 'CLIMATES[context & 7]')
    # Re-evaluate the native model visibility for seat and equipment controls. The
    # reference boxes for hair and chest use the same accessors as the original exporter.
    adapter = adapter.replace("        boolean sitting = military && role==4;", "        boolean sitting = false;")
    # Capture the chest equipment pass independently so SkinKit can toggle it.
    adapter = adapter.replace('        write(folder.resolve("geometry.json"),scene);', '''
        write(folder.resolve("geometry.json"),scene);
        if (purpose.equals("wardrobe") || purpose.equals("construction")) {
            for (String mode : new String[]{"seated","armoured"}) {
                boolean riding = mode.equals("seated");
                boolean worn = !riding;
                args[1]=riding;
                args[2]=worn;
                args[3]=worn;
                args[4]=worn;
                args[5]=worn;
                applyClothes.invoke(clothes, Arrays.copyOf(args, applyClothes.getParameterCount()));
                if (!child) ((ModelRenderer)get(model,"chest")).showModel = !worn && category==1 && !person.pig &&
                    (military ? !NpcClothing.hasChestPanel(look) : !look.pieces.contains("one_piece") && !look.pieces.contains("two_piece"));
                List<Object> variant = new ArrayList<>();
                for (int i=0;i<PARTS.length;i++) collect(variant, roots[i],PARTS[i],PARTS[i],true,true,new double[3],names);
                collect(variant,model.bipedHeadwear,"head","head_outer",true,true,new double[3],names);
                write(folder.resolve(mode+".json"),variant);
            }
        }
        if (purpose.equals("wardrobe") || purpose.equals("construction") || military && role == 0) {
            ModelBiped armour = new ModelBiped(1F);
            ArrayList<Object> plates = new ArrayList<>();
            collect(plates,armour.bipedBody,"torso","chestplate",true,true,new double[3],names);
            collect(plates,armour.bipedRightArm,"right_arm","right_pauldron",true,true,new double[3],names);
            collect(plates,armour.bipedLeftArm,"left_arm","left_pauldron",true,true,new double[3],names);
            collect(plates,armour.bipedHead,"head","helmet",true,true,new double[3],names);
            collect(plates,armour.bipedLeftLeg,"left_leg","left_boot",true,true,new double[3],names);
            collect(plates,armour.bipedRightLeg,"right_leg","right_boot",true,true,new double[3],names);
            ModelBiped leggings = new ModelBiped(.5F);
            collect(plates,leggings.bipedBody,"torso","belt_plate",true,true,new double[3],names);
            collect(plates,leggings.bipedLeftLeg,"left_leg","left_leg_plate",true,true,new double[3],names);
            collect(plates,leggings.bipedRightLeg,"right_leg","right_leg_plate",true,true,new double[3],names);
            write(folder.resolve("armour.json"),plates);
            write(folder.resolve("chest.json"),plates.subList(0,3));
        }''')
    # Filter civilian climates before calling resident(). Do not remove field
    # controls, since NPCs can be ordered into another country's territory.
    schedules = biome_sets()
    cases = ''.join('case "' + key + '": return new int[]{' + ','.join(map(str, value)) + '};\n'
                    for key, value in schedules.items())
    adapter = adapter.replace('    public static void main(', '''
    private static int[] climates(String faction) {
        switch (faction) {
''' + cases + '''
            default: throw new IllegalArgumentException(faction);
        }
    }
    public static void main(''')
    adapter = adapter.replace('if (!faction.equals("cinder_raiders")) sample(prefix',
                              'if ((category<2 || !faction.equals("cinder_raiders")) && java.util.Arrays.binarySearch(climates(faction),climate)>=0) sample(prefix')
    adapter = adapter.replace('int c=context(145+i*29,(1+i%3)|(5<<4));',
                              'int c=context(145+i*29,climates(faction)[0]|(5<<4));')
    if not (destination / "plan.tsv").exists() and "binarySearch(climates(faction)" not in adapter:
        raise ValueError("SkinKit civilian sampler changed")
    adapter = adapter.replace('military ? (Wardrobe.Look)fieldOutfit.invoke',
                              'Wardrobe.serviceDress(role) && role != 1 ? wardrobe.service(faction,role,context) : military ? (Wardrobe.Look)fieldOutfit.invoke')
    adapter = adapter.replace("wardrobe.resident(faction,occupation,category,context,true)",
                              'wardrobe.resident(faction,occupation,category,context,!id.contains("-merchant-"))')
    # Identical saved identity and climate across versions. The old client interpreted
    # bit 3 as part of the climate rather than a separate market signal.
    appearance = Path(gvco.CLIENT).parent / "NpcAppearance.java"
    if "AFFLUENT =" not in (REPO / appearance).read_text("utf8"):
        adapter = adapter.replace("int ctx = context(seed,low)", "int ctx = context(seed,low & ~8)")
        adapter = adapter.replace("context=Integer.parseInt(row[3])", "context=Integer.parseInt(row[3]) & ~8")
    java = (REPO / gvco.CLIENT).parent
    # Compile the additional production sources in the same javac invocation as the adapter.
    # SkinKit's fixed source list predates these dependencies.
    population = (java / "client/PopulationLook.java").read_text("utf8")
    adapter += "\nfinal class PopulationLook" + population.split("final class PopulationLook", 1)[1]
    adapter = adapter.replace("hair.style(cut,", "hair.style(person.population==null ? cut : -1,")
    if (destination / "identities").exists():
        extension = Path(__file__).with_name("Identities.java.inc").read_text("utf8")
        adapter = adapter.replace("    public static void main(", extension + "    public static void main(")
        adapter = adapter.replace("        cultures();", "        cultures();\n        identities();")
        adapter = adapter.replace("        int details = NpcAppearance.legacyDetails(seed << 16);",
                                  "        int details = record(seed,faction,occupation,role);")
        adapter = adapter.replace("        ENTRIES.add(last);", '''
        PopulationLook p = person.population;
        last.put("style",PopulationLook.STYLES[p.style]);
        last.put("hat",p.hat==0 && look.head!=0 ? (look.headStyle.isEmpty() ? "issued_"+look.head : look.headStyle)
                : PopulationLook.HATS[p.hat]);
        last.put("birth",p.region);
        last.put("seed",seed);
        last.put("texture",PopulationLook.TEXTURES[p.texture]);
        last.put("hatIndex",p.hat);
        last.put("eligibleHair",(person.flair & (1<<24)) != 0);
        ENTRIES.add(last);''')
        adapter = adapter.replace('purpose.equals("wardrobe") || purpose.equals("construction")', 'true')
    with tempfile.TemporaryDirectory() as folder:
        gvco.ROOT = Path(folder)
        (gvco.ROOT / 'ExportGvco.java').write_text(adapter, encoding='utf8')
        gvco.snapshot(REPO, destination)


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('kit', type=Path)
    parser.add_argument('destination', type=Path)
    args = parser.parse_args()
    capture(args.kit.resolve(), args.destination.resolve())
