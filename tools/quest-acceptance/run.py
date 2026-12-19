#!/usr/bin/env python3
"""Exercise GVCO's native provider on disposable Forge 1.7.10 servers and clients."""
import argparse
import importlib.util
import json
import os
from pathlib import Path
import shutil
import subprocess
import tempfile
import uuid

HERE = Path(__file__).resolve().parent
PLAYER = "UqeSurveyor"


def harness(path):
    spec = importlib.util.spec_from_file_location("uqe_acceptance", path / "run.py")
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


def compiler(args, directory):
    source = (args.uqe_fixture / "UqeNativeProbe.java").read_text(encoding="utf-8")
    for section in ("client", "server"):
        start = source.index(f"private static void {section}(")
        position = source.index("            default: throw new IllegalArgumentException(args[1]);", start)
        cases = (HERE / f"{section}_probe_cases.java.inc").read_text(encoding="utf-8")
        source = source[:position] + cases + source[position:]
    generated = directory / "UqeNativeProbe.java"
    generated.write_text(source, encoding="utf-8")
    result = subprocess.run([args.java8 / "bin/javac.exe", "-cp", args.java8 / "lib/tools.jar", "-d", directory, generated],
                            capture_output=True, text=True, creationflags=subprocess.CREATE_NO_WINDOW)
    if result.returncode:
        raise RuntimeError(result.stdout + result.stderr)


def migrated_fixture(args, save, owner):
    import nbtlib as nbt

    shutil.copytree(args.migrated_world, save)
    sites = nbt.load(save / "data/GVCMob_FlagData.dat")["data"]["Settlements"]
    home = next(site for site in sites if site.get("TraderLocations"))
    station = next(s for s in home["TraderLocations"] if str(s["Role"]) == "quartermaster")
    targets = [site for site in sites if site != home][:2]
    assert len(targets) == 2, "The migrated fixture requires two other registered sites"
    key = f"{home['Id']}/{station['Key']}"
    import hashlib
    issuer = uuid.UUID(bytes=hashlib.md5(key.encode()).digest(), version=3)
    ids = [uuid.uuid5(owner, f"legacy:{site['Id']}") for site in targets]
    accounts_file = save / "data/GVC_MilitaryAccounts.dat"
    accounts = nbt.load(accounts_file)
    player = nbt.Compound({
        "Owner": nbt.String(str(owner)),
        "Currency": nbt.Long(200),
        "FinishedContracts": nbt.Compound({"orkhon:field_rations": nbt.Int(3)}),
        "QuestCooldowns": nbt.Compound({"orkhon:field_rations": nbt.Long(9000000)}),
        "DiscoveredSites": nbt.Compound({str(home["Id"]): nbt.String(str(home["Faction"]))}),
        "Contracts": nbt.List[nbt.Compound](),
    })
    for index, (identity, site) in enumerate(zip(ids, targets)):
        player["Contracts"].append(nbt.Compound({
            "Id": nbt.String(str(identity)),
            "Definition": nbt.String("reconnaissance" if index == 0 else "liaison_visit"),
            "Type": nbt.String("DISCOVER" if index == 0 else "VISIT"),
            "Faction": nbt.String(str(home["Faction"])),
            "Provider": nbt.String("Original quartermaster"),
            "Issuer": nbt.String(str(issuer)),
            "Site": nbt.String(str(site["Id"])),
            "TargetFaction": nbt.String(str(site["Faction"])),
            "TargetType": nbt.String(str(site["Type"])),
            "Location": nbt.IntArray(site["Position"]),
            "Dimension": nbt.Int(0),
            "Amount": nbt.Int(1),
            "Progress": nbt.Int(index),
            "Reward": nbt.Long(17 + index),
            "ReputationReward": nbt.Int(7),
            "Cooldown": nbt.Int(6000),
        }))
    accounts["data"]["Accounts"].append(player)
    accounts.save(accounts_file)
    return ids, issuer, station["Position"], targets[0]["Position"]


def account(run, owner):
    import nbtlib as nbt

    file = run.stage_server / "UqeAcceptance/data/GVC_MilitaryAccounts.dat"
    return next(a for a in nbt.load(file)["data"]["Accounts"] if str(a["Owner"]) == str(owner))


def one(quests, suffix):
    return next((key, quest) for key, quest in quests.items() if quest["definition"]["id"].endswith(suffix))


def presentation(run, owner):
    """One fresh Forge session for the changed interaction and rendering paths."""
    run.server()
    config = (run.stage_server / "config/GVCMob.cfg").read_text(encoding="utf-8")
    assert "B:proceduralSites=false" in config and "B:proceduralSites=true" not in config
    run.client(PLAYER, with_map=True)
    run.command("time set day")
    run.command(f"tp {PLAYER} 100 4 100")
    run.pause(2)
    run.probe(PLAYER, "clientIntro")
    run.pause()
    intro = run.probe(PLAYER, "clientDialogue")
    assert "gvc.training.begin" in intro and "gvc.training.skip_intro" in intro, intro
    run.screenshot(PLAYER, "01-initial-introduction")
    run.probe(PLAYER, "clientDialogue", -1)
    run.pause()

    npc = run.probe("server", "serverSpawnProvider", PLAYER, "northline_ranger")
    run.pause()
    interaction = run.probe("server", "serverInteractProvider", PLAYER, npc, "position")
    assert "permitted=true" in interaction and "interacted=true" in interaction, interaction
    run.pause()
    assert "Supply delivery" in run.probe(PLAYER, "clientDialogue")
    run.screenshot(PLAYER, "02-npc-conversation")
    run.probe(PLAYER, "clientDialogue", 0)
    run.pause()
    assert "gvc.operations.dialogue.accept" in run.probe(PLAYER, "clientDialogue")
    run.screenshot(PLAYER, "03-npc-briefing")
    run.probe(PLAYER, "clientDialogue", 0)
    run.pause()
    run.screenshot(PLAYER, "04-npc-acceptance")
    run.probe(PLAYER, "clientDialogue", -1)
    run.pause()

    snapshot = run.snapshot(PLAYER)
    mission, _ = one(snapshot["quests"], "/field_rations")
    assert str(snapshot["primary"]) == mission, snapshot.get("primary")
    run.command(f"uqe demo {PLAYER}")
    run.pause()
    survey, sample = one(run.snapshot(PLAYER)["quests"], ":survey")
    destination = sample["definition"]["objectives"][0]["marker"]
    target_x, target_y, target_z = (int(destination[axis]) for axis in ("x", "y", "z"))
    run.action(PLAYER, "accept", survey)
    assert str(run.snapshot(PLAYER)["primary"]) == mission
    print("PASS NPC dialogue, first tracking and preserved primary on second acceptance", flush=True)

    run.probe(PLAYER, "clientPage", "gvco:operations", "journal", "operations", 2, mission)
    run.pause()
    run.screenshot(PLAYER, "05-military-rpg")
    run.probe(PLAYER, "clientPage", "gvco:operations", "journal", "progression", 2)
    run.pause(1.5)
    graph = run.probe(PLAYER, "clientGraph")
    assert "layout=uqe:graph" in graph and "locked=0" not in graph and "nodes=0" not in graph, graph
    run.screenshot(PLAYER, "06-military-progression")
    run.probe(PLAYER, "clientGraphSelectFirst")
    run.pause()
    run.screenshot(PLAYER, "06b-progression-details")
    run.probe(PLAYER, "clientPage", "gvco:operations", "journal", "achievements", 2)
    run.pause(1.5)
    graph = run.probe(PLAYER, "clientGraph")
    assert "layout=uqe:graph" in graph and "nodes=0" not in graph, graph
    run.screenshot(PLAYER, "07-achievements-graph")

    run.probe(PLAYER, "clientResize", 960, 720)
    run.pause()
    run.probe(PLAYER, "clientPage", "uqe_demo:field", "field", "missions", 3, survey)
    run.pause()
    assert "layout=uqe:modern" in run.probe(PLAYER, "clientGraph")
    run.screenshot(PLAYER, "08-modern-journal-compact")
    run.probe(PLAYER, "clientDismiss")

    run.command(f"give {PLAYER} minecraft:bread 5")
    run.pause(1.8)
    state = run.probe(PLAYER, "clientState", mission, "report")
    assert state.startswith("ACTIVE:0"), state
    print("PASS supply objective advances to the return marker", flush=True)
    run.probe(PLAYER, "clientLook", 0, 0)
    run.pause()
    run.probe("server", "serverInteractProvider", PLAYER, npc, "position")
    run.pause()
    run.probe(PLAYER, "clientDialogue", 0)
    run.pause()
    assert "gvc.operations.dialogue.turn_in" in run.probe(PLAYER, "clientDialogue")
    run.probe(PLAYER, "clientDialogue", 0)
    run.pause()
    snapshot = run.snapshot(PLAYER)
    ledger = account(run, owner)
    assert ledger["FinishedContracts"]["northline:field_rations"] == 1
    assert mission in list(map(str, ledger["QuestPayments"]))
    assert snapshot["quests"][mission]["state"] == "COMPLETED"
    run.probe(PLAYER, "clientPage", "gvco:operations", "journal", "operations", 3, mission)
    run.pause()
    run.screenshot(PLAYER, "09-completed-review")
    run.probe(PLAYER, "clientDismiss")

    run.action(PLAYER, "primary", survey)
    run.command(f"tp {PLAYER} {target_x - 24} {target_y} {target_z}")
    wall = [(target_x - 16, target_y + y, target_z + z) for y in range(4) for z in range(-2, 3)]
    for x, y, z in wall:
        run.command(f"setblock {x} {y} {z} minecraft:stone")
    run.probe(PLAYER, "clientLook", -90, 0)
    run.pause()
    assert "compass=false primary=true" in run.probe(PLAYER, "clientNav")
    run.screenshot(PLAYER, "10-marker-through-terrain")
    run.probe(PLAYER, "clientLook", 90, 0)
    run.pause()
    assert "compass=true primary=true" in run.probe(PLAYER, "clientNav")
    run.screenshot(PLAYER, "11-offscreen-indicator")
    print("Navigation map state", run.probe(PLAYER, "clientMap"), flush=True)
    for x, y, z in wall:
        run.command(f"setblock {x} {y} {z} minecraft:air")
    run.command(f"tp {PLAYER} {target_x} {target_y} {target_z}")
    run.pause(1.8)
    state = run.probe(PLAYER, "clientState", survey, "report")
    assert state.startswith("ACTIVE:0"), state
    run.action(PLAYER, "abandon", survey)
    run.probe(PLAYER, "clientIntro")
    run.pause()
    run.probe(PLAYER, "clientDialogue", 0)
    run.pause(1.7)
    orientation, _ = one(run.snapshot(PLAYER)["quests"], "/campaign/orientation")
    run.probe("server", "serverEquipFixtureWeapon", PLAYER, npc)
    run.pause(.8)
    run.screenshot(PLAYER, "12-active-training-hud")
    run.probe(PLAYER, "clientAtlas")
    run.pause(1.2)
    assert run.probe(PLAYER, "clientState", orientation, "0").startswith("COMPLETE")
    print("PASS training introduction, first chapter and Atlas progression", flush=True)


def migrated(run, owner):
    run.server()
    ids, issuer, station, target = run.info
    first, second = map(str, ids)
    run.client(PLAYER, with_map=True)
    run.pause(1.5)
    snapshot = run.snapshot()
    assert set((first, second)).issubset(snapshot["quests"])
    assert not account(run, owner).get("Contracts")
    assert snapshot["quests"][second]["steps"]["work"]["progress"] == 1
    assert snapshot["quests"][first]["data"]["issuer"] == str(issuer)
    assert int(snapshot["quests"][first]["data"]["dimension"]) == 0
    assert account(run, owner)["FinishedContracts"]["orkhon:field_rations"] == 3
    assert account(run, owner)["QuestCooldowns"]["orkhon:field_rations"] == 9000000
    assert len(account(run, owner)["DiscoveredSites"]) >= 1
    run.pause(1.5)
    before = run.probe(PLAYER, "clientMap")
    assert "bridge=true" in before and not before.endswith("handles=0"), before
    run.probe(PLAYER, "clientPage", "gvco:operations", "journal", "operations", 2, first)
    run.pause()
    run.screenshot(PLAYER, "04-recon-destination")
    run.probe(PLAYER, "clientDismiss")
    run.command(f"tp {PLAYER} {int(target[0]) + 40} {int(target[1])} {int(target[2])}")
    run.pause(2.5)
    run.probe(PLAYER, "clientJourneyMap", int(target[0]), int(target[2]))
    run.pause(2)
    run.screenshot(PLAYER, "06-journeymap-navigation")
    run.probe(PLAYER, "clientDismiss")
    run.command(f"tp {PLAYER} " + " ".join(str(int(v)) for v in target))
    run.pause(3)
    assert run.probe(PLAYER, "clientState", first, "report").startswith("ACTIVE:0")
    snapshot = run.snapshot()
    report = snapshot["quests"][first]["steps"]["report"]["marker"]["marker"]
    assert int(report["x"]) == int(station[0])
    assert int(report["dimension"]) == 0
    assert snapshot["quests"][second]["steps"]["work"]["progress"] == 1
    run.close(PLAYER)
    run.close("server")
    run.server()
    run.client(PLAYER, with_map=True)
    run.pause()
    assert run.probe(PLAYER, "clientState", first, "report").startswith("ACTIVE:0")
    run.action(PLAYER, "abandon", second)
    run.command(f"tp {PLAYER} " + " ".join(str(int(v)) for v in station))
    run.pause(3)
    run.probe("server", "serverInteractProvider", PLAYER, str(issuer), "position")
    run.pause()
    run.probe(PLAYER, "clientDialogue", 0)
    run.pause()
    run.probe(PLAYER, "clientDialogue", 0)
    run.pause()
    assert run.probe(PLAYER, "clientState", first) == "COMPLETED"
    assert run.probe(PLAYER, "clientMap").endswith("handles=0")
    run.assign("uqe_demo:branch")
    run.probe(PLAYER, "clientPage", "gvco:operations", "journal", "operations", 2, first)
    run.pause()
    run.screenshot(PLAYER, "05-completed-operation-history")
    print("PASS migrated world: stable station, progress and account history, exact destination, restart, report, abandonment, JourneyMap handle cleanup and unrelated provider",
          flush=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for key in ("uqe-fixture", "jar", "gvco", "java8", "launcher", "metadata", "natives", "forge-server",
                "journeymap", "output"):
        parser.add_argument("--" + key, type=lambda value: Path(value).resolve(), required=True)
    parser.add_argument("--migrated-world", type=Path)
    parser.add_argument("--mod", action="append", type=Path, required=True, help="HMG and additional mods shared by server and client")
    parser.add_argument("--map-dependency", action="append", type=Path, default=[])
    parser.add_argument("--scenario", choices=("presentation", "fresh", "migrated", "both"), default="presentation")
    args = parser.parse_args()
    if args.scenario in ("migrated", "both") and args.migrated_world is None:
        parser.error("--migrated-world is required for migrated and both")
    uqe = harness(args.uqe_fixture)
    owner = uqe.player_uuid(PLAYER)

    class GvcoRuntime(uqe.Runtime):
        def __init__(self, root, legacy):
            super().__init__(args, root)
            self.legacy = legacy
            self.info = None
            compiler(args, self.probe_path)

        def launch(self, name, directory, vm_args, dedicated=False):
            installed = directory / "mods" / args.gvco.name
            if not installed.exists():
                shutil.copy2(args.gvco, installed)
                for file in args.mod:
                    shutil.copy2(file, directory / "mods")
                if dedicated:
                    profile = directory / "config/gvc-military"
                    profile.mkdir(parents=True, exist_ok=True)
                    contract = {"id": "field_rations", "type": "DELIVER", "amount": 5, "item": "minecraft:bread",
                                "currency": 18, "rewardReputation": 6, "roles": ["soldier", "quartermaster"]}
                    if not self.legacy:
                        contract["retention"] = "FULL"
                        contract["rewards"] = ["minecraft:torch"]
                        (directory / "config/GVCMob.cfg").write_text(
                            "military {\n    regions {\n        B:proceduralSites=false\n    }\n}\n", encoding="ascii")
                        with (directory / "server.properties").open("a", encoding="ascii") as properties:
                            properties.write("level-seed=183619\n")
                    (profile / "quests.json").write_text(json.dumps({
                        "providerPercent": 100, "definitions": [contract],
                    }), encoding="ascii")
                    if self.legacy:
                        self.info = migrated_fixture(args, directory / "UqeAcceptance", owner)
            super().launch(name, directory, vm_args, dedicated)

    failures = []
    for legacy in (False, True):
        label = "migrated" if legacy else "fresh"
        if args.scenario not in ("both", label) and not (args.scenario == "presentation" and not legacy):
            continue
        with tempfile.TemporaryDirectory(prefix="gvco-quest-" + label + "-") as folder:
            run = GvcoRuntime(Path(folder), legacy)
            try:
                if legacy:
                    migrated(run, owner)
                else:
                    presentation(run, owner)
            except Exception as failure:
                import traceback
                traceback.print_exc()
                failures.append(f"{label}: {failure}")
            finally:
                for name in list(run.processes):
                    (args.output / f"{label}-{name}.log").write_text(run.log(name), encoding="utf-8")
                for name in list(run.processes):
                    run.close(name)
    if failures:
        raise SystemExit("\n".join(failures))


if __name__ == "__main__":
    main()

