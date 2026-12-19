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


def fresh(run, owner):
    run.server()
    run.client(PLAYER)
    run.command("time set day")
    run.command(f"tp {PLAYER} 100 4 100")
    run.pause(3)
    npc = run.probe("server", "serverSpawnProvider", PLAYER, "northline_ranger")
    run.pause(1.7)
    interaction = run.probe("server", "serverInteractProvider", PLAYER, npc, "position")
    assert "permitted=true" in interaction and "indicator=1" in interaction and "interacted=true" in interaction, interaction
    run.pause(1)
    quests = run.snapshot()["quests"]
    mission, _ = one(quests, "/field_rations")
    tutorial, _ = one(quests, "/field")
    run.action(PLAYER, "accept", tutorial)
    run.probe(PLAYER, "clientDismiss")
    run.pause()
    run.screenshot(PLAYER, "03-fresh-world-notification")
    run.probe(PLAYER, "clientAtlas")
    run.pause(1.3)
    assert run.probe(PLAYER, "clientState", tutorial, "atlas") == "COMPLETE:1"
    run.probe(PLAYER, "clientDismiss")
    run.command(f"give {PLAYER} minecraft:bread 5")
    run.pause()
    run.action(PLAYER, "accept", mission)
    report_state = run.probe(PLAYER, "clientState", mission, "report")
    if not report_state.startswith("ACTIVE:0"):
        quest = run.snapshot()["quests"].get(mission, {})
        state = quest.get("state", "MISSING")
        steps = {name: (step["status"], step["progress"]) for name, step in quest.get("steps", {}).items()}
        raise AssertionError(f"Supply return did not activate: client={report_state}, server={state}, steps={steps}")
    run.probe(PLAYER, "clientOpen", mission, "uqe:rpg", 2)
    run.pause()
    run.screenshot(PLAYER, "01-military-operations")
    run.probe(PLAYER, "clientDismiss")
    run.pause()
    run.screenshot(PLAYER, "02-objective-tracker")
    run.command(f"clear {PLAYER} minecraft:bread")
    run.pause()
    run.probe("server", "serverInteractProvider", PLAYER, npc, "position")
    run.pause()
    assert run.probe(PLAYER, "clientState", mission) == "ACTIVE"
    run.command(f"give {PLAYER} minecraft:bread 5")
    run.pause()
    run.probe("server", "serverInteractProvider", PLAYER, npc, "position")
    run.pause()
    snapshot = run.snapshot()
    assert mission not in snapshot["quests"]
    ledger = account(run, owner)
    assert str(mission) in list(map(str, ledger["QuestPayments"]))
    assert ledger["FinishedContracts"]["northline:field_rations"] == 1
    run.action(PLAYER, "claim", mission)
    run.snapshot()
    assert account(run, owner)["Currency"] == ledger["Currency"]
    print("PASS fresh world: NPC offer, possession recheck, inventory handover, single payment, retention, tutorial Atlas event, no JourneyMap",
          flush=True)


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
    run.probe(PLAYER, "clientOpen", first, "uqe:rpg", 2)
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
    assert run.probe(PLAYER, "clientState", first) == "COMPLETED"
    assert run.probe(PLAYER, "clientMap").endswith("handles=0")
    run.assign("uqe_demo:branch")
    run.probe(PLAYER, "clientOpen", first, "uqe:rpg", 2)
    run.pause()
    run.screenshot(PLAYER, "05-completed-operation-history")
    print("PASS migrated world: stable station, progress and account history, exact destination, restart, report, abandonment, JourneyMap handle cleanup and unrelated provider",
          flush=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for key in ("uqe-fixture", "jar", "gvco", "java8", "launcher", "metadata", "natives", "forge-server",
                "journeymap", "migrated-world", "output"):
        parser.add_argument("--" + key, type=lambda value: Path(value).resolve(), required=True)
    parser.add_argument("--mod", action="append", type=Path, required=True, help="HMG and additional mods shared by server and client")
    parser.add_argument("--map-dependency", action="append", type=Path, default=[])
    parser.add_argument("--scenario", choices=("fresh", "migrated", "both"), default="both")
    args = parser.parse_args()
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
                    (profile / "quests.json").write_text(json.dumps({
                        "providerPercent": 100,
                        "definitions": [{"id": "field_rations", "type": "DELIVER", "amount": 5, "item": "minecraft:bread",
                                         "currency": 18, "rewardReputation": 6, "roles": ["soldier", "quartermaster"]}],
                    }), encoding="ascii")
                    if self.legacy:
                        self.info = migrated_fixture(args, directory / "UqeAcceptance", owner)
            super().launch(name, directory, vm_args, dedicated)

    failures = []
    for legacy in (False, True):
        label = "migrated" if legacy else "fresh"
        if args.scenario not in ("both", label):
            continue
        with tempfile.TemporaryDirectory(prefix="gvco-quest-" + label + "-") as folder:
            run = GvcoRuntime(Path(folder), legacy)
            try:
                if legacy:
                    migrated(run, owner)
                else:
                    fresh(run, owner)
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

