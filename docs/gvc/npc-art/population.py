"""Deterministic local controls. Uses the production roster and retains saved equipment selections."""
from pathlib import Path
from capture_nations import biome_sets


def schedule(destination):
    destination.mkdir(parents=True, exist_ok=True)
    lines = []
    for power, climates in biome_sets().items():
        for sex in (0, 1):
            for slot in range(28 if power == 'maharlika' else 16):
                role = ('resident', 'farmer', 'worker', 'shopkeeper', 'professional', 'mechanic', 'resident')[slot % 7]
                area = (slot // 7 + slot) % 7 if role == 'resident' else {
                    'farmer': 2, 'mechanic': 1, 'shopkeeper': 4, 'professional': 1, 'worker': 3}[role]
                if power == "cinder_raiders":
                    if slot >= 4:
                        break
                    role = "worker"
                seed = 203 + 271 * slot + 1501 * sex
                climate = climates[slot % len(climates)]
                context = seed << 16 | 32768 | (slot % 13) << 8 | (128 if area == 6 else 0) | area << 4 | (8 if slot % 3 == 1 else 0) | climate
                lines.append([f"{power}-civil-{sex}-{slot}", power, role, context, sex, -1, seed])
            if power != "cinder_raiders":
                lines.append([f"{power}-merchant-{sex}-0",power,"shopkeeper",517<<16 | 32768 | 4<<4 | climates[0],sex,-1,517])
            for role, label in [(0,"rifle"), (1,"officer"), (4,"crew"), (7,"medic"), (10,"armorer"), (9,"veteran")]:
                count = 4 if role in (0,1) else 1
                for i in range(count):
                    seed=103+sex*83+i*17+role*29
                    ctx=seed<<16 | 32768 | 5<<4 | climates[i % len(climates)]
                    lines.append([f"{power}-{label}-{sex}-{i}",power,label,ctx,sex,role,seed])
    (destination/"plan.tsv").write_text("".join("\t".join(map(str, row))+"\n" for row in lines),encoding="utf8")


if __name__ == "__main__":
    import sys
    schedule(Path(sys.argv[1]))
