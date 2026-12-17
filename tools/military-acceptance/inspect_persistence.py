"""Compare GVCO military records with native Minecraft 1.7.10 entities in a stopped world."""

import argparse
from collections import Counter, defaultdict
import gzip
import io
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


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__, epilog="Requires Python with nbtlib installed.")
    parser.add_argument("world", type=Path, help="Stopped save folder containing level.dat, data, and region files")
    args = parser.parse_args()
    counts, issues = inspect(args.world)
    for key, quantity in sorted(counts.items()):
        print(f"{key}: {quantity}")
    for issue in issues:
        print(issue)
    raise SystemExit(bool(issues))
