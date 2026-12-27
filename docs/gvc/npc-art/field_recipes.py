"""Complete military outfits, in save ID order. Append entries at the end."""

# Climate letters stand for temperate, cold, arid, tropical, mountain and Nether.
# A blank final column means any place. Place 6 is a waterfront assignment.
WARDROBES = {
    "maritime": """
land_patrol|TWM|field|issued|marine_patrol field_trousers patrol_boots|PATROL ISSUED|ISSUED
combat_shirt|TAMWN|field|issued|field_tactical_shirt field_combat_pants light_boots|PATROL HELMET|CARRIER
deck_jacket|TW|field|occupational|deck_jacket deck_trousers deck_shoes|NAVAL KNIT|HARNESS|6
shipyard_watch|TW|field|issued|dock deck_trousers deck_shoes|NAVAL PATROL|HARNESS|6
coastal_rain_guard|TWM|field|issued|storm_shell field_light_trousers deck_shoes|HOOD PATROL|HARNESS
tropical_shirt|AWN|field|issued|naval_light field_light_trousers light_boots|BOONIE PATROL|HARNESS
winter_patrol|CM|field|issued|marine_parka insulated_trousers winter_patrol_boots|HOOD KNIT|CARRIER
cold_quay_watch|CM|field|issued|deck_jacket insulated_trousers winter_patrol_boots|KNIT NAVAL|HARNESS
bridge_officer|TAWMN|officer|ceremonial|bridge_coat dress_trousers service_shoes|NAVAL|NONE
bridge_overcoat|C|officer|issued|bridge_overcoat insulated_trousers winter_patrol_boots|NAVAL|NONE
deck_crew|TCAWMN|crew|issued|naval_coverall coverall_pants deck_shoes|CREW BASEBALL|NONE
""",
    "boreal": """
rail_patrol|TMW|field|issued|rail_jacket board_trousers patrol_boots|ISSUED PATROL|ISSUED
rail_sentry|TCM|field|issued|rail_sentry board_trousers tall_service_boots|FUR ISSUED|HARNESS
closed_winter_coat|C|field|issued|board_greatcoat insulated_trousers winter_patrol_boots|FUR KNIT|HARNESS
belted_winter_parka|CM|field|issued|board_winter insulated_trousers winter_patrol_boots|FUR HOOD|ISSUED
yard_detachment|TWM|field|occupational|mill_jacket coverall_pants work_boots|PATROL|NONE
summer_service|AWN|field|issued|rail_summer board_trousers light_boots|PATROL ISSUED|HARNESS
directorate_officer|TAWMN|officer|ceremonial|board_officer dress_trousers tall_service_boots|PATROL|NONE
directorate_overcoat|C|officer|issued|board_greatcoat dress_trousers tall_service_boots|FUR|NONE
rail_mechanized|TCAWMN|crew|issued|rail_coverall coverall_pants work_boots|CREW|NONE
""",
    "orkhon": """
relay_guard|TWM|field|issued|relay_jacket riding_trousers tall_service_boots|ISSUED PATROL|HARNESS
saddle_patrol|TAM|field|regional|saddle_coat riding_trousers tall_service_boots|BERET ISSUED|HARNESS
crown_border|TAMW|field|issued|imperial_field field_combat_pants patrol_boots|ISSUED PATROL|ISSUED
salt_road_guard|AWN|field|issued|relay_summer light_linen light_boots|PATROL ISSUED|HARNESS
crown_winter|CM|field|issued|crown_wrap insulated_trousers winter_patrol_boots|FUR KNIT|HARNESS
crown_banner_officer|TAWMN|officer|ceremonial|banner_coat dress_trousers tall_service_boots|BERET|NONE
crown_winter_officer|C|officer|issued|banner_winter insulated_trousers tall_service_boots|FUR|NONE
crown_armor_crew|TCAWMN|crew|issued|tanker_wrap tanker_trousers deck_shoes|CREW CREW VISOR|NONE
""",
    "northline": """
pass_guard|TM|field|issued|trail_shell brush_trousers mountain_boots|KNIT BOONIE|HARNESS
wool_patrol|TM|field|regional|pass_vest trail_trousers mountain_boots|KNIT NONE|HARNESS
ridge_patrol|TWM|field|regional|flannel brush_trousers mountain_boots|NONE BOONIE|HARNESS
valley_guard|TW|field|issued|alpine_field field_light_trousers light_boots|PATROL BOONIE|ISSUED
mountain_parka|CM|field|issued|pass_parka insulated_trousers winter_patrol_boots|KNIT HOOD|HARNESS
snow_guard|C|field|regional|quilted_jacket trail_trousers winter_patrol_boots|FUR KNIT|HARNESS
dry_escort|AWN|field|issued|alpine_light trail_trousers light_boots|BOONIE PATROL|HARNESS
pass_captain|TAWMN|officer|ceremonial|covenant_jacket dress_trousers mountain_boots|BERET KNIT|NONE
winter_pass_captain|C|officer|issued|pass_parka dress_trousers winter_patrol_boots|KNIT|NONE
mountain_transport|TCAWMN|crew|occupational|trail_shell tanker_trousers mountain_boots|CREW KNIT|NONE
""",
    "dunewatch": """
well_warden|TAWMN|field|regional|cistern_tunic loose_trousers desert_boots|WRAP NONE|HARNESS
cistern_patrol|TAWN|field|issued|dust_shirt field_light_trousers desert_boots|WRAP BOONIE|HARNESS
salt_guard|TAWMN|field|regional|vented_overcoat light_linen desert_boots|WRAP PATROL|HARNESS
caravan_guard|TAWN|field|issued|range_shirt brush_trousers light_boots|BOONIE BASEBALL|CARRIER
ravine_guard|AMN|field|regional|sash_shirt loose_trousers desert_boots|WRAP NONE|HARNESS
well_watch|TAW|field|regional|linen cargo desert_boots|PATROL WRAP|NONE
cold_caravan|CM|field|issued|caravan_coat insulated_trousers winter_patrol_boots|WRAP KNIT|HARNESS
cistern_captain|TAWMN|officer|ceremonial|warden_officer loose_trousers desert_boots|WRAP BERET|NONE
cold_cistern_captain|C|officer|issued|caravan_coat dress_trousers winter_patrol_boots|WRAP KNIT|NONE
cistern_transport|TCAWMN|crew|occupational|well_coverall coverall_pants light_boots|CREW BOONIE|NONE
""",
    "crossroads": """
levee_watch|TWM|field|issued|court_field field_combat_pants patrol_boots|ISSUED HELMET|ISSUED
ferry_watch|TW|field|issued|ferry_slicker deck_trousers levee_boots|HOOD BOONIE|HARNESS|6
river_guard|TAWN|field|issued|court_light field_light_trousers desert_boots|WRAP HELMET|CARRIER
field_watch|TAWMN|field|issued|levee_light trail_trousers light_boots|BOONIE PATROL|ISSUED
grain_escort|TAMW|field|regional|harvest_overshirt patched_canvas work_boots|KNIT NONE BASEBALL|HARNESS
island_watch|AWN|field|regional|sleeveless field_light_trousers sandals|BOONIE NONE|NONE
storm_watch|CWM|field|issued|ferry_slicker insulated_trousers winter_patrol_boots|HOOD KNIT|HARNESS
cooperative_captain|TAWMN|officer|issued|court_service dress_trousers tall_service_boots|BERET|NONE
cold_cooperative_captain|C|officer|issued|ferry_slicker dress_trousers winter_patrol_boots|KNIT|NONE
agricultural_transport|TCAWMN|crew|issued|court_crew coverall_pants commercial_boots|CREW|NONE
""",
    "insurgency": """
commons_rifleman|TAWN|field|issued|paddy_light field_light_trousers patrol_boots|PATROL BOONIE|HARNESS
workshop_volunteer|TWM|field|civilian|hoodie jeans trainers|NONE HOOD KNIT|HARNESS
quarry_guard|TM|field|issued|paddy_field field_trousers work_boots|ISSUED HELMET|ISSUED
rail_salvage|TAMW|field|surplus|field_surplus_jacket jeans repairs_boots|NONE PATROL KNIT|HARNESS
summer_guide|TAWN|field|civilian|sleeveless cargo trainers|NONE NONE|NONE
forest_guide|TMW|field|civilian|flannel patched_canvas mountain_boots|NONE BOONIE|HARNESS
mill_volunteer|TWM|field|civilian|harvest_overshirt field_surplus_pants work_boots|NONE KNIT BASEBALL|HARNESS
commons_lookout|TAMW|field|regional|cistern_tunic brush_trousers repairs_boots|NONE WRAP|HARNESS
levy_patrol|TWM|field|civilian|trail_shell jeans mountain_boots|NONE HOOD BOONIE|HARNESS
captured_rail_kit|TM|field|surplus|rail_jacket patched_canvas repairs_boots|NONE ISSUED PATROL|ISSUED
forest_reserve|TM|field|civilian|knit cargo work_boots|NONE KNIT|NONE
denim_scout|TAMW|field|civilian|denim jeans trainers|NONE BASEBALL|HARNESS
raised_surplus|TAMW|field|issued|surplus_field field_surplus_pants patrol_boots|HELMET PATROL NONE|ISSUED
fast_foot_column|AWN|field|civilian|stripe light_linen desert_boots|NONE BOONIE|NONE
wetland_assembly|TWM|field|civilian|raincoat patched_canvas levee_boots|NONE HOOD BOONIE|HARNESS
winter_commons|CM|field|civilian|winter_coat insulated_trousers winter_patrol_boots|KNIT HOOD|HARNESS
winter_surplus|CM|field|surplus|quilted_jacket field_surplus_pants repairs_boots|NONE KNIT|HARNESS
cold_hooded_patrol|CM|field|civilian|wool_hood brush_trousers mountain_boots|HOOD KNIT|HARNESS
assembly_delegate|TAWMN|officer|issued|paddy_service dress_trousers service_shoes|PATROL|NONE
cold_assembly_delegate|C|officer|civilian|winter_coat jeans winter_patrol_boots|KNIT HOOD|NONE
technical_crew|TCAWMN|crew|issued|paddy_crew tanker_trousers repairs_boots|CREW|NONE
""",
    "free_company": """
contract_combat|TAMWN|field|commercial|field_tactical_shirt field_combat_pants commercial_boots|BASEBALL HIGH_CUT BOONIE|CARRIER
colorblock_shirt|TAMWN|field|commercial|range_shirt tanker_trousers commercial_boots|BASEBALL BOONIE|RIG
softshell_escort|TWM|field|commercial|field_softshell brush_trousers mountain_boots|BASEBALL HIGH_CUT|RIG
commercial_polo|TAWN|field|commercial|polo field_combat_pants deck_shoes|NONE BASEBALL|HARNESS
depot_security|TAM|field|commercial|depot_bomber dock_cargo commercial_boots|BASEBALL HIGH_CUT|CARRIER
open_range|TAMWN|field|commercial|field_tactical_shirt cargo light_boots|BOONIE NONE|RIG
flex_patrol|TWM|field|commercial|fleece tanker_trousers light_boots|KNIT BASEBALL|RIG
motor_pool_security|TM|field|occupational|garage_suit coverall_pants commercial_boots|BASEBALL HIGH_CUT|HARNESS
light_escort|TAWN|field|commercial|tee dock_cargo deck_shoes|NONE BASEBALL|HARNESS
remote_contract|TM|field|commercial|trail_shell field_combat_pants mountain_boots|HOOD BOONIE|CARRIER
heavy_contractor|TM|field|issued|contractor_field armored_trousers commercial_boots|HIGH_CUT HELMET|HEAVY
field_trial|TAMW|field|commercial|depot_bomber trail_trousers light_boots|NONE BOONIE|RIG
wet_site_contract|TWM|field|commercial|storm_shell dock_cargo levee_boots|HOOD BASEBALL|CARRIER
private_mountain_kit|CM|field|commercial|field_softshell insulated_trousers mountain_boots|KNIT HOOD|RIG
fleece_inserts|CM|field|commercial|wool_hood tanker_trousers winter_patrol_boots|KNIT HOOD|CARRIER
commercial_winter|CM|field|issued|marine_parka armored_trousers winter_patrol_boots|HOOD KNIT|CARRIER
mixed_camouflage|TAMW|field|commercial|range_shirt field_surplus_pants commercial_boots|HIGH_CUT BASEBALL|CARRIER
urban_chapter|TM|field|commercial|polo chinos commercial_boots|BASEBALL NONE|HARNESS
chapter_officer|TAWMN|officer|ceremonial|chapter_blazer dress_trousers service_shoes|BERET NONE|NONE
chapter_winter|C|officer|commercial|quilted_jacket tanker_trousers winter_patrol_boots|KNIT|NONE
chapter_crew|TCAWMN|crew|commercial|garage_suit tanker_trousers commercial_boots|CREW BASEBALL|NONE
""",
    "cinder_raiders": """
furnace_crew|TAWMN|field|occupational|smelter_apron foundry_trousers forge_boots|ISSUED NONE|HARNESS
raiding_cohort|TAWMN|field|issued|foundry_field armored_trousers forge_boots|ISSUED|ISSUED
gate_work|TAMN|field|issued|slag_coat foundry_trousers forge_boots|ISSUED|ISSUED
surface_salvage|TAWMN|field|surplus|leather_work field_surplus_pants repairs_boots|NONE ISSUED|HARNESS
hot_furnace_guard|AN|field|issued|forge_waistcoat foundry_trousers forge_boots|NONE ISSUED|HARNESS
ash_convoy|CM|field|issued|ash_parka insulated_trousers winter_patrol_boots|ISSUED|HARNESS
foundry_captain|TAWMN|officer|ceremonial|captain_coat foundry_trousers forge_boots|ISSUED|NONE
winter_foundry_captain|C|officer|issued|ash_parka armored_trousers forge_boots|ISSUED|NONE
foundry_vehicle|TCAWMN|crew|issued|smelter_coverall tanker_trousers forge_boots|CREW|NONE
""",
    "independent": """
charter_guard|TAWMN|field|issued|trail_shell cargo light_boots|PATROL NONE BOONIE|HARNESS
charter_watch|TAWMN|field|civilian|shirt jeans work_boots|NONE BASEBALL|NONE
charter_winter|CM|field|issued|winter_coat insulated_trousers winter_patrol_boots|HOOD KNIT|HARNESS
charter_command|TAWMN|officer|issued|covenant_jacket chinos light_boots|BERET NONE|NONE
charter_command_winter|C|officer|issued|winter_coat dress_trousers winter_patrol_boots|KNIT|NONE
charter_transport|TCAWMN|crew|occupational|garage_suit coverall_pants work_boots|CREW BASEBALL|NONE
""",
    "maharlika": """
reef_section|TAWMN|field|issued|reef_light field_light_trousers light_boots|PATROL HELMET BOONIE|CARRIER
harbor_defense|TAWMN|field|issued|reef_field deck_trousers patrol_boots|ISSUED PATROL|HARNESS
launch_reserve|TAWMN|field|occupational|tee cargo deck_shoes|BASEBALL|HARNESS
island_mountain|CM|field|issued|reef_winter insulated_trousers winter_patrol_boots|KNIT HELMET|CARRIER
lantern_lieutenant|TAWMN|officer|ceremonial|reef_service dress_trousers service_shoes|NAVAL|NONE
reef_officer_cold|C|officer|issued|bridge_overcoat insulated_trousers winter_patrol_boots|NAVAL|NONE
launch_crew|TCAWMN|crew|issued|reef_crew coverall_pants deck_shoes|CREW BASEBALL|NONE
""",
    "qadir": """
wadi_guard|TAWMN|field|regional|wadi_tunic loose_trousers desert_boots|WRAP NONE|HARNESS
corridor_marksman|TAWMN|field|surplus|wadi_field cargo light_boots|PATROL WRAP|RIG
pass_volunteer|CM|field|surplus|quilted_jacket insulated_trousers winter_patrol_boots|KNIT PATROL|HARNESS
valley_delegate|TAWMN|officer|regional|wadi_service loose_trousers desert_boots|WRAP BERET|NONE
winter_delegate|C|officer|issued|caravan_coat insulated_trousers winter_patrol_boots|KNIT|NONE
pump_crew|TCAWMN|crew|occupational|wadi_crew coverall_pants work_boots|CREW BASEBALL|NONE
""",
}

HEMS = {
    "saddle_coat": 4, "banner_coat": 4, "banner_winter": 4, "cistern_tunic": 4,
    "vented_overcoat": 4, "board_greatcoat": 2, "bridge_overcoat": 2,
    "crown_wrap": 2, "caravan_coat": 2, "warden_officer": 4, "captain_coat": 4,
}
PARKAS = "marine_parka board_winter pass_parka ferry_slicker winter_coat ash_parka".split()
HOODS = "hoodie wool_hood field_softshell storm_shell trail_shell marine_parka board_winter pass_parka ferry_slicker winter_coat raincoat".split()
SHOES = "sandals trainers flats service_shoes deck_shoes".split()


def field_outfits(tiles):
    result = []
    names = set()
    for faction, block in WARDROBES.items():
        entries = []
        for line in block.strip().splitlines():
            name, climates, assignment, kind, garment, hats, kit, *place = line.split("|")
            pieces = garment.split()
            top, _, footwear = pieces
            assert name not in names, name
            assert set(pieces) <= tiles.keys(), set(pieces) - tiles.keys()
            names.add(name)
            flags = []
            if top in HOODS:
                flags.append("hood")
            if top in PARKAS:
                flags.append("parka")
            if footwear not in SHOES:
                flags.append("boot")
            entry = dict(name=name, climates=climates, assignment=assignment, kind=kind,
                         pieces=pieces, hats=hats.split(), issuedKit=kit,
                         factions=[faction], flags=" ".join(flags), hem=HEMS.get(top, 0), footwear=footwear)
            if place:
                entry["place"] = int(place[0])
            result.append(entry)
            entries.append(entry)
        for assignment in ("field", "officer", "crew"):
            for climate in "TCAWMN":
                assert any(r["assignment"] == assignment and climate in r["climates"] and "place" not in r
                           for r in entries), (faction, assignment, climate)
    assert len(result) <= 128
    return result
