"""Run a bounded natural Forge survey and compare site identity on restart."""

import argparse
from collections import Counter
import json
from pathlib import Path
import re
import shutil
import socket
import subprocess
import time

import nbtlib


def prepare(args):
    stage = args.output
    stage.mkdir(parents=True, exist_ok=False)
    (stage / "mods").mkdir()
    for filename in ("forge.jar", "minecraft_server.1.7.10.jar"):
        shutil.copy2(args.fixture / filename, stage / filename)
    for directory in ("libraries", "config"):
        shutil.copytree(args.fixture / directory, stage / directory)
    for mod in (args.fixture / "mods").glob("*.jar"):
        if not mod.name.lower().startswith(("gvcoverdrive", "uqe-")):
            shutil.copy2(mod, stage / "mods" / mod.name)
    for mod in (args.gvco, args.uqe):
        shutil.copy2(mod, stage / "mods" / mod.name)
    if getattr(args, "architecture", None):
        shutil.copytree(args.architecture, stage / "config" / "gvco-architecture", dirs_exist_ok=True)
    (stage / "eula.txt").write_text("eula=true\n", encoding="ascii")
    with socket.socket() as connection:
        connection.bind(("127.0.0.1", 0))
        port = connection.getsockname()[1]
    (stage / "server.properties").write_text(
        f"server-ip=127.0.0.1\nserver-port={port}\nonline-mode=false\nlevel-type=DEFAULT\n"
        f"level-seed={args.seed}\nlevel-name=Survey\nspawn-protection=0\nview-distance=6\n"
        "allow-nether=false\nenable-rcon=false\n", encoding="ascii")


class Server:
    def __init__(self, args, filename):
        self.log = args.output / filename
        self.args = args

    def __enter__(self):
        with self.log.open("wb") as log:
            self.process = subprocess.Popen([str(self.args.java), "-Xmx3G", *getattr(self.args, "jvm", ()),
                                             "-jar", "forge.jar", "nogui"],
                                            cwd=self.args.output, stdout=log, stderr=subprocess.STDOUT,
                                            stdin=subprocess.PIPE, creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0))
        try:
            self.wait("Done (", 115)
        except BaseException:
            self.__exit__(None, None, None)
            raise
        return self

    def command(self, command):
        self.process.stdin.write((command + "\n").encode("ascii"))
        self.process.stdin.flush()

    def wait(self, marker, timeout, start=0):
        until = time.monotonic() + timeout
        while time.monotonic() < until:
            if self.process.poll() is not None:
                raise RuntimeError(f"Forge exited {self.process.returncode}. See {self.log}")
            with self.log.open("rb") as file:
                file.seek(start)
                if marker.encode("ascii") in file.read():
                    return
            time.sleep(1)
        raise TimeoutError(f"Waiting for {marker!r} in {self.log}")

    def __exit__(self, *_):
        if self.process.poll() is None:
            try:
                self.command("stop")
                self.process.wait(timeout=30)
            except (OSError, subprocess.TimeoutExpired):
                self.process.terminate()
                self.process.wait(timeout=15)


def inspect(path):
    data = nbtlib.load(path / "Survey/data/gvco_modular_settlements.dat")["data"]
    versions, archetypes, facilities, reasons, special = (Counter() for _ in range(5))
    identities, samples = {}, []
    linked = 0
    for plan in data["DistrictPlans"]:
        if plan.get("Preview", 0):
            continue
        x, z, turn = map(int, plan["Settings"][:3])
        version = int(plan["Version"])
        versions[version] += 1
        if "Settlement" in plan:
            archetypes[str(plan["Archetype"])] += 1
            identities[f"{x},{z}"] = [str(plan["Settlement"]), version, str(plan["Homeland"])]
        for area in plan["Districts"]:
            built = {tuple(map(int, pair)) for pair in zip(area["Built"][::2], area["Built"][1::2])}
            if not built:
                if area["Reason"]:
                    reasons[str(area["Reason"])] += 1
                continue
            linked += int("Access" in area)
            kinds = {str(parcel["Use"]) for parcel in area["Parcels"] if not parcel["Omitted"]}
            if len(built) == reservation_chunks(plan, area):
                if "RUNWAY" in kinds and "TAXIWAY" in kinds and "Settlement" in plan:
                    special["airport"] += 1
                if {"BERTH", "QUAY", "PIER"} <= kinds and "Settlement" in plan:
                    special["harbor"] += 1
            for parcel in area["Parcels"]:
                if parcel["Omitted"]:
                    continue
                u, v, w, d = map(int, parcel["Box"])
                corners = [(u, v), (u + w - 1, v + d - 1)]
                world = [(x + (a, -b, -a, b)[turn], z + (b, a, -b, -a)[turn]) for a, b in corners]
                lo, hi = [min(i) for i in zip(*world)], [max(i) for i in zip(*world)]
                if not all((cx, cz) in built for cx in range(lo[0] // 16, hi[0] // 16 + 1)
                           for cz in range(lo[1] // 16, hi[1] // 16 + 1)):
                    continue
                family = str(parcel.get("Family", "")) or str(parcel["Use"])
                facilities[family] += 1
                if str(parcel["Use"]) == "BUILDING" or family in {"RUNWAY", "PIER", "NAVAL_DOCK"}:
                    samples.append({"family": family, "faction": str(plan["Homeland"]), "bounds_xz": lo + hi,
                                    "world_turn": (turn + int(parcel["Design"][0])) % 4,
                                    "elevation": int(parcel["Design"][3]), "site": [x, z], "version": version,
                                    "asset": str(parcel.get("Architecture", ""))})
    return {"versions": versions, "registered_archetypes": archetypes, "completed_parcels": facilities,
            "districts_with_built_slices_and_access": linked, "omission_reasons": reasons,
            "identities": identities, "samples": samples, "completed_natural_facilities": special}


def reservation_chunks(plan, area):
    x, z, turn = map(int, plan["Settings"][:3])
    u, v, w, d = map(int, area["Box"])
    a, b = u + w - 1, v + d - 1
    xs = [x + (p, -q, -p, q)[turn] for p, q in ((u, v), (a, b))]
    zs = [z + (q, p, -q, -p)[turn] for p, q in ((u, v), (a, b))]
    return (max(xs) // 16 - min(xs) // 16 + 1) * (max(zs) // 16 - min(zs) // 16 + 1)


def sweep(server, rows):
    timings = []
    for label, x, z, radius in rows:
        start = time.monotonic()
        offset = server.log.stat().st_size
        server.command(f"pregen start gen radius {label} SQUARE {int(x)} {int(z)} {int(radius)} 0 NORMAL_GEN")
        server.wait("All Tasks Completed", 240, offset)
        row = {"name": label, "chunk_square": [int(x), int(z), int(radius)], "wall_seconds": round(time.monotonic() - start, 2)}
        print(row, flush=True)
        timings.append(row)
    return timings


def showcase_pins(stage):
    plans = nbtlib.load(stage / "Survey/data/gvco_modular_settlements.dat")["data"]["DistrictPlans"]
    return {str(piece["Architecture"]): {"revision": int(piece["ArchitectureRevision"]),
                                         "digest": str(piece["ArchitectureDigest"]),
                                         "built": len(area["Built"]) // 2,
                                         "reserved": reservation_chunks(plan, area),
                                         "reason": str(area["Reason"])}
            for plan in plans if plan["Preview"] for area in plan["Districts"]
            for piece in area["Parcels"] if "Architecture" in piece}


def showcase(args):
    stage = args.output
    if not (stage / "results.json").is_file() or not (stage / "Survey/level.dat").is_file():
        raise ValueError("Showcase needs a stopped disposable survey produced by this tool.")
    level_path = stage / "Survey/level.dat"
    level = nbtlib.load(level_path)
    level["Data"]["GameRules"]["gvcoShowcase"] = nbtlib.String("true")
    level.save()
    with Server(args, "showcase-schedule.log") as server:
        offset = server.log.stat().st_size
        for definition, asset, revision, x, z, turn in args.preview:
            server.command(f"militaryadmin structure architecturepreview {definition} {asset} {int(revision)} {int(x)} {int(z)} {int(turn)} confirm")
        server.command("save-all")
        server.wait("Saved the world", 20, offset)
    before = showcase_pins(stage)
    level = nbtlib.load(level_path)
    for key, value in zip(("SpawnX", "SpawnZ"), args.preview_spawn):
        level["Data"][key] = nbtlib.Int(value)
    level.save()
    with Server(args, "showcase-resume.log"):
        time.sleep(16)
    after = showcase_pins(stage)
    results = {}
    for _, id_, _, _, _, _ in args.preview:
        a, b = before.get(id_), after.get(id_)
        results[id_] = {"before": a, "after": b, "resumed": bool(a and b and a["digest"] == b["digest"]
                        and a["built"] < b["built"] == b["reserved"])}
    (stage / "showcase.json").write_text(json.dumps(results, indent=2), encoding="utf-8")
    print(f"{sum(row['resumed'] for row in results.values())}/{len(results)} showcase parcels finished after restart", flush=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for key in ("java", "output"):
        parser.add_argument("--" + key, type=lambda name: Path(name).resolve(), required=True)
    for key in ("fixture", "gvco", "uqe"):
        parser.add_argument("--" + key, type=lambda name: Path(name).resolve())
    parser.add_argument("--seed", type=int, default=39429087)
    parser.add_argument("--sweep", nargs=4, action="append", metavar=("LABEL", "CX", "CZ", "RADIUS"))
    parser.add_argument("--architecture", type=lambda name: Path(name).resolve())
    parser.add_argument("--preview", nargs=6, action="append", default=[], metavar=("SITE", "ID", "REV", "X", "Z", "TURN"))
    parser.add_argument("--preview-spawn", nargs=2, type=int, metavar=("X", "Z"))
    args = parser.parse_args()
    if args.preview:
        if not args.preview_spawn or args.sweep:
            parser.error("--preview uses an existing disposable survey. Supply --preview-spawn without --sweep.")
        showcase(args)
        return
    if not all((args.fixture, args.gvco, args.uqe, args.sweep)):
        parser.error("A natural survey requires --fixture, --gvco, --uqe and --sweep.")
    prepare(args)
    with Server(args, "natural.log") as server:
        timings = sweep(server, args.sweep)
        time.sleep(20)
    before = inspect(args.output)
    print(f"Natural plans {sum(before['versions'].values())}, registered sites {len(before['identities'])}", flush=True)
    with Server(args, "restart.log"):
        pass
    after = inspect(args.output)
    drift = {key: old for key, old in before["identities"].items() if after["identities"].get(key) != old}
    log = (args.output / "natural.log").read_text(encoding="utf-8", errors="replace")
    after["reports"] = {"timings": timings, "registered_identity_changes_after_restart": drift,
                        "registered_identities_before_restart": len(before["identities"]),
                        "pregen_completion": re.findall(r"Pregeneration Finished: \[(.*)\]", log)}
    (args.output / "results.json").write_text(json.dumps(after, indent=2), encoding="utf-8")
    if not before["identities"] or drift:
        raise RuntimeError("Natural settlement registration or restart identity check failed")


if __name__ == "__main__":
    main()
