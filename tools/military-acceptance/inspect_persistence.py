"""Audit GVCO military, regional or economic records in a stopped Minecraft 1.7.10 world."""

import argparse
from collections import Counter, defaultdict
import gzip
import io
import json
from pathlib import Path
import struct
import uuid
import zlib

import nbtlib


def string(tag, name):
    return str(tag.get(name, ""))


def entity_id(entity):
    if "UUIDMost" not in entity or "UUIDLeast" not in entity:
        return None
    mask = (1 << 64) - 1
    bits = (int(entity["UUIDMost"]) & mask) << 64 | (int(entity["UUIDLeast"]) & mask)
    return str(uuid.UUID(int=bits))


def regions(world):
    dimensions = [(0, world)]
    dimensions.extend((int(path.name[3:]), path) for path in world.glob("DIM*")
                      if path.is_dir() and path.name[3:].lstrip("-").isdigit())
    for dimension, folder in sorted(dimensions):
        for path in sorted((folder / "region").glob("r.*.mca")):
            yield dimension, path


def entities(path):
    with path.open("rb") as region:
        offsets = region.read(4096)
        if len(offsets) != 4096:
            raise ValueError(f"Incomplete region header: {path}")
        for (location,) in struct.iter_unpack(">I", offsets):
            sector = location >> 8
            if not sector:
                continue
            region.seek(sector * 4096)
            length, compression = struct.unpack(">IB", region.read(5))
            payload = region.read(length - 1)
            if len(payload) != length - 1:
                raise ValueError(f"Incomplete chunk payload: {path} sector {sector}")
            if compression == 1:
                payload = gzip.decompress(payload)
            elif compression == 2:
                payload = zlib.decompress(payload)
            elif compression != 3:
                raise ValueError(f"Unsupported compression {compression}: {path} sector {sector}")
            level = nbtlib.File.parse(io.BytesIO(payload)).get("Level", {})
            for entity in level.get("Entities", []):
                while entity:
                    yield entity
                    entity = entity.get("Riding")


def inspect(world):
    data = nbtlib.load(world / "data/GVC_MilitaryAccounts.dat")["data"]
    roster = defaultdict(list)
    native = defaultdict(list)
    counts = Counter()
    issues = []
    hulls = {string(asset, "Id"): asset for asset in data.get("OwnedGroundHulls", [])}
    pending = {string(record, "Id"): string(record, "Owner") for record in data.get("PendingDismissals", [])}
    for account in data.get("Accounts", []):
        for member in account.get("Roster", []):
            roster[string(member, "Id")].append((string(account, "Owner"), member))
    for dimension, path in regions(world):
        for entity in entities(path):
            identity = entity_id(entity)
            if identity in roster or identity in hulls or identity in pending or any(name in entity for name in
                    ("MilitaryOwner", "ReleasedMilitaryOwner", "GroundVehicle", "MCH_VehicleOwnerUUID")):
                if identity is not None:
                    native[identity].append((dimension, entity))

    for identity, copies in native.items():
        if len(copies) > 1:
            issues.append(f"duplicate native entity {identity} ({len(copies)} copies)")
    for identity, member_records in roster.items():
        if len(member_records) > 1:
            issues.append(f"duplicate personnel record {identity} ({len(member_records)} rows)")
        for owner, member in member_records:
            if string(member, "State") != "active":
                counts[string(member, "State") or "invalid"] += 1
                continue
            locations = native.get(identity, [])
            if not locations:
                counts["missing_on_disk"] += 1
                issues.append(f"active personnel {identity} has no native entity in the scanned dimensions")
                continue
            dimension, entity = locations[0]
            counts["active_native"] += 1
            if string(entity, "MilitaryOwner") != owner:
                issues.append(f"personnel owner mismatch for {identity}")
            if int(member.get("Dimension", dimension)) != dimension:
                issues.append(f"personnel dimension mismatch for {identity}")
            vehicle = string(member, "Vehicle")
            if vehicle and (string(entity, "GroundVehicle") != vehicle
                            or int(member.get("Seat", -1)) != int(entity.get("GroundSeat", -1))):
                issues.append(f"crew assignment mismatch for {identity}")
    for identity, asset in hulls.items():
        locations = native.get(identity, [])
        if not locations:
            counts["destroyed_hull" if asset.get("Destroyed", False) else "owned_hull_missing_on_disk"] += 1
            continue
        counts["owned_hull_native"] += 1
        dimension, hull = locations[0]
        if string(hull, "MCH_VehicleOwnerUUID") != string(asset, "Owner"):
            issues.append(f"ground hull owner mismatch for {identity}")
        if dimension != int(asset["Dimension"]):
            issues.append(f"ground hull dimension mismatch for {identity}")
    for identity, owner in pending.items():
        copies = native.get(identity, [])
        if copies and string(copies[0][1], "ReleasedMilitaryOwner") == owner:
            counts["applied_dismissal_awaiting_acknowledgement"] += 1
        else:
            counts["pending_dismissal"] += 1
        if identity in roster:
            issues.append(f"dismissed personnel {identity} still has a roster row")
    counts["released_native"] = sum("ReleasedMilitaryOwner" in entity and "MilitaryOwner" not in entity
                                    for copies in native.values() for _, entity in copies)
    return counts, issues


def inspect_economy(world, selected_site=None, selected_player=None):
    data = nbtlib.load(world / "data/GVC_MilitaryAccounts.dat")["data"]
    revenue = data.get("SettlementRevenue", {})
    counts = Counter()
    issues = []
    details = []
    sites = {}
    for path in world.glob("**/data/GVCMob_FlagData.dat"):
        dimension_name = path.parent.parent.name
        dimension = 0 if path.parent.parent == world else (
            int(dimension_name[3:]) if dimension_name.startswith("DIM") and dimension_name[3:].lstrip("-").isdigit()
            else None)
        registry = nbtlib.load(path)["data"]
        counts["settlements"] += len(registry.get("Settlements", []))
        for site in registry.get("Settlements", []):
            identity = string(site, "Id")
            if identity in sites:
                issues.append(f"duplicate registered settlement {identity} in {path}")
                continue
            sites[identity] = dimension, site
            if site.get("RevenueDonation"):
                counts["donation_entitlements"] += 1

    rows = set()
    for entry in revenue.get("Sites", []):
        identity = string(entry, "Id")
        if identity in rows:
            issues.append(f"duplicate revenue row for {identity}")
        rows.add(identity)
        rate = int(entry.get("DailyRateHundredths", 0))
        share = int(entry.get("DailyShareHundredths", 0))
        counts["tracked_settlements"] += 1
        counts["daily_rate_hundredths"] += rate
        counts["donated_daily_hundredths"] += share
        if not 0 <= share <= rate or share and not entry.get("Donor"):
            issues.append(f"invalid donation share for {identity}: {share}/{rate}")
        if identity not in sites:
            issues.append(f"settlement revenue row {identity} has no registered settlement on disk")
            continue
        dimension, site = sites[identity]
        if dimension is not None and dimension != int(entry["Dimension"]):
            issues.append(f"dimension mismatch for revenue row {identity}")
        if string(entry, "Faction") != string(site, "Faction"):
            issues.append(f"owner faction mismatch for revenue row {identity}")
        if site.get("Contested") and rate:
            issues.append(f"contested settlement {identity} retains an active revenue rate")
        if share:
            donation = site.get("RevenueDonation", {})
            if string(donation, "Receiver") != string(site, "Faction"):
                issues.append(f"settlement {identity} pays an entitlement for the wrong controlling faction")
        if identity == selected_site:
            details.append(f"settlement {identity}: {string(site, 'Type')} {string(site, 'Category')}, "
                           f"owner {string(site, 'Faction')} / {string(site, 'Owner') or 'faction'}, "
                           f"rate {rate / 100:.2f}, donation {share / 100:.2f} per day, "
                           f"cursor {int(entry['AccruedThrough'])}, tenure {int(site.get('Tenure', 0))}, "
                           f"reserves {int(site.get('Siege', {}).get('Waves', -1))}")
    if selected_site and selected_site not in rows:
        details.append(f"settlement {selected_site} has no tracked income")

    player_credits = revenue.get("PlayerCredits", {})
    faction_credits = revenue.get("FactionCredits", {})
    counts["last_deposit_tick"] = int(revenue.get("LastPayment", 0))
    counts["next_deposit_tick"] = int(revenue.get("NextPayment", 0))
    counts["player_deposit_coins"] = sum(int(credit["LastDeposit"]) for credit in player_credits.values())
    counts["npc_faction_coins"] = sum(int(credit["Balance"]) for credit in faction_credits.values())
    if selected_player:
        account = next((row for row in data.get("Accounts", []) if string(row, "Owner") == selected_player), {})
        credit = player_credits.get(selected_player, {})
        details.append(f"player {selected_player}: treasury {int(account.get('Currency', 0))}, "
                       f"rations {int(account.get('Food', 0))}, last deposit {int(credit.get('LastDeposit', 0))}, "
                       f"unpaid coins {int(credit.get('PendingUnits', 0)) / 2400000:.4f}")

    transfer_rows = {}
    for record_type in ("Offers", "Receipts"):
        for record in data.get("AlliedTransfers", {}).get(record_type, []):
            token = string(record, "Id")
            sender, recipient = string(record, "Sender"), string(record, "Recipient")
            kind = string(record, "Kind")
            counts[f"transfer_{record_type.lower()}_{kind.lower()}"] += 1
            if token in transfer_rows:
                issues.append(f"duplicate transfer token {token} in {transfer_rows[token]} and {record_type}")
            transfer_rows[token] = record_type
            if sender == recipient:
                issues.append(f"transfer {token} names the same sender and recipient")
            if selected_player and selected_player in (sender, recipient):
                details.append(f"transfer {token}: {record_type} {kind} {record.get('Site', record.get('Amount'))}, "
                               f"{sender} to {recipient}")
    return counts, issues, details


def region_coordinates(key):
    origin = 1 << 30
    x, z = struct.unpack("<ii", struct.pack("<q", int(key)))
    expanded = bool((x ^ (x >> 1)) & origin)
    return (x ^ origin if expanded else x), z, expanded


def inspect_sovereignty(world, selected_region=None):
    counts = Counter()
    issues = []
    details = []
    for path in sorted(world.glob("**/data/gvcoRegions.dat")):
        folder = path.parent.parent
        scope = str(folder.relative_to(world)) if folder != world else "Overworld"
        records = nbtlib.load(path)["data"]
        registry_path = path.with_name("GVCMob_FlagData.dat")
        registry = nbtlib.load(registry_path)["data"] if registry_path.is_file() else {}
        sites = {string(site, "Id"): site for site in registry.get("Settlements", [])}
        missing = {str(identity) for identity in records.get("MissingMarkers", [])}
        keys, hubs = set(), set()
        counts["missing_markers"] += len(missing)
        for region in records.get("Regions", []):
            counts["regions"] += 1
            key = int(region["Key"])
            x, z, expanded = region_coordinates(key)
            identity = string(region, "Hub")
            hub = sites.get(identity)
            stocks = tuple(int(region.get(field, 0)) for field in ("Manpower", "LocalSupply", "IrregularSupply"))
            if key in keys:
                issues.append(f"{scope}: duplicate region key {key}")
            keys.add(key)
            if identity:
                counts["designated_hubs"] += 1
                if identity in hubs:
                    issues.append(f"{scope}: duplicate regional hub {identity}")
                hubs.add(identity)
                if identity in missing:
                    counts["hubs_pending_succession"] += 1
                elif hub is None:
                    issues.append(f"{scope}: regional hub {identity} has no settlement record")
            if any(stock < 0 for stock in stocks):
                issues.append(f"{scope}: negative manpower stock for region {x},{z}")
            for label, stock in zip(("command", "local", "irregular"), stocks):
                counts[f"{label}_stored_stock"] += stock
            if selected_region == (x, z):
                civilization = string(region, "Civilization")
                pending = identity in missing
                owner = ""
                authority = civilization
                if hub is not None and not pending:
                    authority = string(hub, "Faction") if string(hub, "BeaconState") != "NEUTRALIZED" else ""
                    owner = string(hub, "Owner") if authority else ""
                details.append(f"{scope} region {x},{z} {'expansion' if expanded else 'original'} key {key}, "
                               f"founding civilization {civilization or 'none'}, "
                               f"authority {authority or 'none'} {owner}, hub {identity or 'unassigned'}, "
                               f"tenure {int(hub.get('Tenure', 0)) if hub else 'n/a'}, "
                               f"stock {stocks} at tick {int(region.get('LastSupply', -1))}"
                               f"{', pending succession' if pending else ''}")
    if selected_region is not None and not details:
        details.append(f"No saved region record at {selected_region[0]},{selected_region[1]}")
    return counts, issues, details


def inspect_campaign(world, selected_player=None, selected_site=None):
    data = nbtlib.load(world / "data/GVC_MilitaryAccounts.dat")["data"]
    issues, accounts, operations = [], [], []
    seen_accounts, seen_assets = set(), set()
    hulls = defaultdict(list)
    seen_hulls = set()
    for hull in data.get("OwnedGroundHulls", []):
        identity = string(hull, "Id")
        if not identity or identity in seen_hulls:
            issues.append(f"invalid or duplicate hull {identity}")
        seen_hulls.add(identity)
        hulls[string(hull, "Owner")].append(hull)
    for account in data.get("Accounts", []):
        owner = string(account, "Owner")
        if not owner or owner in seen_accounts:
            issues.append(f"invalid or duplicate campaign account {owner}")
        seen_accounts.add(owner)
        campaign = account.get("Campaign", {})
        version = int(campaign.get("Version", 0))
        highest_tier = int(campaign.get("HighestTier", 0))
        completed = list(map(str, campaign.get("Completed", [])))
        evidence = {key: int(value) for key, value in campaign.get("Evidence", {}).items()}
        if version < 0 or not 0 <= highest_tier <= 10 or any(value < 1 for value in evidence.values()):
            issues.append(f"invalid campaign values for {owner}")
        if len(set(completed)) != len(completed) or any(not identity for identity in completed):
            issues.append(f"invalid or duplicate completed achievement for {owner}")
        for metric, identities in campaign.get("Unique", {}).items():
            values = list(map(str, identities))
            if len(set(values)) != len(values) or any(not identity for identity in values):
                issues.append(f"invalid or duplicate evidence for {owner} {metric}")
        personnel = []
        for member in account.get("Roster", []):
            identity = string(member, "Id")
            state = string(member, "State")
            if state == "active":
                if not identity or identity in seen_assets:
                    issues.append(f"invalid or duplicate active personnel {identity}")
                seen_assets.add(identity)
            personnel.append({
                "id": identity, "state": state, "missing": bool(member.get("Missing", False)),
                "preset": string(member, "Preset"), "skill": int(member.get("Skill", 0)),
                "tier": int(member.get("Tier", 0)), "weapon": string(member, "WeaponId"),
                "group": string(member, "Group"), "hull": string(member, "Vehicle"),
                "seat": int(member.get("Seat", -1)), "passenger": bool(member.get("Passenger", False)),
                "administrative": bool(member.get("CampaignAdmin", False)),
            })
        if selected_player is None or selected_player == owner:
            accounts.append({
                "owner": owner, "name": string(account, "KnownName"), "campaign_version": version,
                "highest_tier": highest_tier, "completed": completed, "evidence": evidence,
                "personnel": personnel,
                "hulls": [{"id": string(hull, "Id"), "category": string(hull, "CampaignCategory"),
                           "destroyed": bool(hull.get("Destroyed", False))} for hull in hulls[owner]],
            })
    for folder in [world, *sorted(world.glob("DIM*"))]:
        registry = folder / "data/GVCMob_FlagData.dat"
        if not registry.is_file():
            continue
        for site in nbtlib.load(registry)["data"].get("Settlements", []):
            identity = string(site, "Id")
            if selected_site is not None and selected_site != identity:
                continue
            siege = site.get("Siege", {})
            operation = siege.get("CampaignOperation")
            if operation is None:
                continue
            row = {"site": identity, "dimension": folder.name if folder != world else "0",
                   "controller": string(site, "Faction"), "reserve_waves": int(siege.get("Waves", 0))}
            row.update({key: int(value) for key, value in operation.items()
                        if key not in ("AttackContacts", "DefenseContacts")})
            for key in ("AttackContacts", "DefenseContacts"):
                row[key] = [{"id": string(contact, "Id"), "tick": int(contact.get("Tick", 0))}
                            for contact in operation.get(key, [])]
                identities = [contact["id"] for contact in row[key]]
                if len(set(identities)) != len(identities) or any(not value for value in identities):
                    issues.append(f"invalid or duplicate campaign contact for {identity} {key}")
            operations.append(row)
    return {"accounts": accounts, "operations": operations, "issues": issues}


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__, epilog="Requires Python with nbtlib installed.")
    parser.add_argument("world", type=Path, help="Stopped save folder containing level.dat, data, and region files")
    modes = parser.add_mutually_exclusive_group()
    modes.add_argument("--economy", action="store_true", help="Audit settlement revenue and transfers without reading chunks")
    modes.add_argument("--sovereignty", action="store_true", help="Audit persisted hubs and regional manpower without reading chunks")
    modes.add_argument("--campaign", action="store_true", help="Export campaign evidence and operation records as JSON")
    parser.add_argument("--site", type=uuid.UUID, help="Filter settlement details by UUID")
    parser.add_argument("--player", type=uuid.UUID, help="Filter account details by UUID")
    parser.add_argument("--region", nargs=2, type=int, metavar=("GRID_X", "GRID_Z"),
                        help="Show sovereignty and stored stock for one saved region grid coordinate")
    args = parser.parse_args()
    if args.campaign:
        if args.region is not None:
            parser.error("Use --site for campaign operation inspection")
        result = inspect_campaign(args.world, str(args.player) if args.player else None,
                                  str(args.site) if args.site else None)
        print(json.dumps(result, indent=2, ensure_ascii=True))
        raise SystemExit(bool(result["issues"]))
    details = []
    if args.sovereignty or args.region is not None:
        if args.economy or args.site or args.player:
            parser.error("Choose either sovereignty or economy inspection")
        counts, issues, details = inspect_sovereignty(args.world, tuple(args.region) if args.region is not None else None)
    elif args.economy or args.site or args.player:
        counts, issues, details = inspect_economy(args.world, str(args.site) if args.site else None,
                                                  str(args.player) if args.player else None)
    else:
        counts, issues = inspect(args.world)
    for key, quantity in sorted(counts.items()):
        print(f"{key}: {quantity}")
    for issue in issues:
        print(issue)
    for detail in details:
        print(detail)
    raise SystemExit(bool(issues))
