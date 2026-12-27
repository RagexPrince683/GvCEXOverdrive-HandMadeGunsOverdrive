"""Original civilian outfits and regional selection pools."""

# Fixed cuts use the climate and real occupation rather than a global uniform.
# Pool keys are activity (optional), age/profile, and climate.
CIVILIAN = {
    "maharlika": {
        "adults.temperate": "pina_festival polo_chinos harbor_stripes city_denim",
        "adults.tropical": "pina_festival island_print terrace_linen garden_overshirt ferry_bib",
        "women.tropical": "island_sash boatneck_dress terrace_linen bright_sundress island_print",
        "waterfront.adults.tropical": "ferry_bib levee_slicker deck_linen",
        "farmer.adults.tropical": "terrace_linen farm_linen farm_hand",
        "shopkeeper.adults.tropical": "pina_festival island_sash coop_market",
        "professional.adults.tropical": "pina_festival polo_chinos",
        "children.tropical": "kids_river kids_sports kids_farm",
    },
    "qadir": {
        "adults.arid": "wadi_day cistern_shirt dye_vendor dune_button-down light_market",
        "women.arid": "wadi_day well_wrap long_market_skirt robe_dress",
        "adults.mountain": "trail_thermal trail_wool winter_coat",
        "adults.temperate": "wadi_day city_denim cistern_shirt",
        "market.adults.arid": "wadi_day dye_vendor dune_market_apron",
        "farmer.adults.arid": "wadi_day farm_linen farm_hand",
        "mechanic.adults.arid": "pump_mechanic mechanic works_vest",
        "children.arid": "kids_well kids_farm kids_short",
    },
    "maritime": {
        "adults.temperate": "city_denim harbor_stripes polo_chinos weekend_hoodie denim_jacket city_leather harbor_rollneck button_down deck_casual",
        "women.temperate": "city_denim harbor_stripes town_cardigan city_leather denim_dress harbor_rollneck harbor_skirt boatneck_dress polo_chinos weekend_hoodie",
        "adults.mountain": "wool_knit harbor_rollneck deck_casual navy_duffel fleece_hiker",
        "adults.cold": "navy_duffel harbor_ice_watch winter_coat harbor_rollneck_cold formal_coat",
        "women.cold": "navy_duffel harbor_ice_watch winter_coat winter_pleated harbor_rollneck_cold",
        "adults.arid": "cotton_shorts polo_chinos tank_and_canvas deck_linen camp_shirt",
        "adults.tropical": "harbor_stripes deck_linen tank_and_canvas camp_shirt island_print",
        "women.tropical": "deck_linen tank_and_canvas boatneck_dress harbor_skirt bright_sundress island_print",
        "waterfront.adults.temperate": "deck_casual dock_bib_work dock_knit harbor_slicker deck_linen harbor_stripes",
        "waterfront.adults.tropical": "deck_linen dock_bib_work deck_casual tank_and_canvas",
        "urban.adults.temperate": "city_denim polo_chinos button_down city_leather town_cardigan wool_suit sweatshirt",
        "urban.women.temperate": "denim_dress harbor_skirt business_dress city_leather button_down wool_suit boatneck_dress sweatshirt",
        "dockworker.adults.temperate": "dock_bib_work deck_casual harbor_slicker",
        "mechanic.adults.temperate": "boatyard_coverall mechanic dock_bib_work",
        "children.temperate": "kids_bibs kids_short kids_cardigan kids_sailor weekend_hoodie",
        "girls.temperate": "kids_bibs kids_short kids_sailor school_dress weekend_hoodie",
    },
    "boreal": {
        "adults.temperate": "mill_hand rail_coveralls works_vest rail_sweater wool_knit town_cardigan plain_waistcoat city_denim shirt_work",
        "women.temperate": "rail_sweater works_vest mill_hand rail_coveralls winter_pleated knit_skirt button_down town_cardigan",
        "adults.cold": "rail_greatcoat belted_sentry old_sheepskin rail_trousers_cold rail_sweater_cold formal_coat",
        "women.cold": "rail_greatcoat belted_sentry old_sheepskin rail_trousers_cold rail_sweater_cold winter_pleated",
        "adults.mountain": "old_sheepskin works_vest rail_sweater_cold rail_greatcoat",
        "adults.arid": "rail_summer_work plain_waistcoat mill_hand cotton_shorts",
        "adults.tropical": "rail_summer_work plain_waistcoat farm_linen cotton_shorts",
        "industrial.adults.temperate": "mill_hand rail_coveralls rail_welder works_vest",
        "worker.adults.cold": "rail_trousers_cold rail_greatcoat belted_sentry",
        "mechanic.adults.temperate": "rail_coveralls rail_welder mill_hand",
        "professional.adults.temperate": "rail_board_clerk plain_waistcoat wool_suit",
        "professional.women.temperate": "rail_board_clerk blouse_skirt business_dress plain_waistcoat",
        "children.cold": "kids_rail_parka kids_knit kids_wool_jacket",
        "girls.cold": "kids_rail_parka kids_knit kids_wool_jacket kids_winter_skirt",
    },
    "orkhon": {
        "adults.temperate": "steppe_coat relay_day_wrap field_rider saddle_trader court_shirt relay_city_coat button_down waistcoat jacket_cargo",
        "women.temperate": "relay_day_wrap field_rider saddle_trader court_shirt relay_city_coat town_cardigan crown_skirt court_dress denim_jacket",
        "adults.arid": "salt_road_wrap field_rider saddle_trader relay_day_wrap court_shirt linen_now",
        "women.arid": "salt_road_wrap crown_skirt relay_day_wrap linen_now robe_dress court_shirt",
        "adults.tropical": "salt_road_wrap court_shirt relay_day_wrap linen_now tunic_chinos",
        "adults.cold": "crown_wool_coat winter_ride royal_wool formal_coat winter_hood",
        "women.cold": "crown_wool_coat winter_ride royal_wool winter_pleated crown_winter_skirt",
        "adults.mountain": "crown_wool_coat field_rider saddle_trader relay_city_coat royal_wool",
        "market.adults.temperate": "saddle_trader relay_day_wrap relay_market court_shirt",
        "farmer.adults.temperate": "field_rider saddle_trader farm_bibs salt_road_wrap",
        "professional.adults.temperate": "relay_city_coat court_shirt wool_suit waistcoat",
        "professional.women.temperate": "relay_city_coat crown_skirt court_dress wool_suit",
        "children.temperate": "kids_relay kids_short kids_bibs kids_cardigan",
        "girls.temperate": "kids_relay kids_short kids_bibs kids_sash_dress",
        "children.arid": "kids_relay kids_short kids_bibs",
        "girls.arid": "kids_relay kids_short kids_sash_dress kids_bibs",
    },
    "northline": {
        "adults.temperate": "flannel_denim trail_wool vest_hiker trail_shell_daily denim_jacket weekend_hoodie button_down town_cardigan lodge_sweater",
        "women.temperate": "flannel_denim lodge_sweater vest_hiker trail_shell_daily town_cardigan knit_skirt woods_skirt denim_jacket",
        "adults.cold": "alpine_puff hard_snow_shell hill_longcoat trail_thermal hill_hood wool_knit",
        "women.cold": "alpine_puff hard_snow_shell hill_longcoat trail_thermal woods_winter_skirt cardigan_dress",
        "adults.mountain": "trail_wool woods_worker vest_hiker trail_shell_daily lodge_sweater alpine_puff",
        "women.mountain": "trail_wool vest_hiker trail_shell_daily lodge_sweater woods_skirt alpine_puff",
        "adults.arid": "forest_summer trail_shorts cotton_shorts breezy_linen",
        "adults.tropical": "forest_summer trail_shorts harbor_slicker cotton_shorts",
        "urban.adults.temperate": "flannel_denim lodge_sweater trail_shell_daily town_cardigan wool_suit",
        "farmer.adults.mountain": "woods_worker farm_bibs trail_thermal vest_hiker",
        "children.mountain": "kids_check kids_wool_jacket kids_hiker kids_bibs",
        "girls.mountain": "kids_check kids_wool_jacket kids_hiker kids_winter_skirt",
        "children.cold": "kids_wool_jacket kids_hiker kids_rail_parka kids_knit",
    },
    "dunewatch": {
        "mechanic.adults.arid": "pit_shift works_vest mechanic",
        "works.adults.arid": "pit_shift works_vest",
        "adults.temperate": "cistern_house tunic_chinos vented_cloth linen_now garden_overshirt cistern_shirt dune_button-down",
        "women.temperate": "cistern_house vented_cloth linen_now garden_overshirt cistern_shirt robe_dress long_market_skirt",
        "adults.arid": "cistern_house well_wrap cistern_shirt vented_cloth linen_now dye_vendor desert_robe light_market",
        "women.arid": "cistern_house well_wrap cistern_shirt linen_now robe_dress long_market_skirt dye_vendor dune_dress",
        "adults.tropical": "vented_cloth linen_now cistern_shirt light_market tunic_chinos",
        "women.tropical": "vented_cloth robe_dress linen_now light_market long_market_skirt",
        "adults.cold": "caravan_wool wool_market winter_coat winter_hood",
        "adults.mountain": "caravan_wool wool_market well_wrap winter_anorak",
        "market.adults.arid": "dye_vendor light_market well_wrap dune_market_apron",
        "shopkeeper.adults.arid": "dye_vendor light_market dune_market_apron",
        "farmer.adults.arid": "cistern_shirt light_market well_wrap farm_linen",
        "children.arid": "kids_well kids_short kids_relay kids_bibs",
        "girls.arid": "kids_well kids_short kids_sash_dress kids_bibs",
    },
    "crossroads": {
        "professional.adults.arid": "diwan_coat dune_button-down formal_coat",
        "shopkeeper.adults.arid": "diwan_coat dye_vendor dune_market_apron",
        "women.arid": "well_wrap robe_dress long_market_skirt",
        "market.adults.arid": "dye_vendor diwan_coat dune_market_apron",
        "adults.temperate": "island_print garden_overshirt farm_hand terrace_linen harbor_stripes city_denim polo_chinos coop_coverall coop_market",
        "women.temperate": "island_print garden_overshirt farm_hand terrace_linen bright_sundress river_skirt city_denim blouse_skirt coop_market",
        "adults.tropical": "island_print terrace_linen farm_hand levee_slicker coast_tank garden_overshirt light_sports breezy_linen colorful_shorts",
        "women.tropical": "island_print bright_sundress river_skirt garden_overshirt coast_tank levee_slicker colorful_shorts terrace_linen boatneck_dress",
        "adults.arid": "island_print colorful_shorts terrace_linen coast_tank market_apron",
        "adults.cold": "levee_slicker_cold winter_coat trail_thermal hill_hood",
        "women.cold": "levee_slicker_cold winter_coat cardigan_dress hill_hood",
        "adults.mountain": "coop_coverall winter_ride trail_wool town_cardigan",
        "farm.adults.tropical": "farm_hand coop_coverall terrace_linen garden_overshirt",
        "farmer.adults.tropical": "farm_hand coop_coverall farm_linen terrace_linen",
        "market.adults.tropical": "coop_market market_apron island_print light_market",
        "shopkeeper.adults.tropical": "coop_market market_apron island_print colorful_shorts",
        "waterfront.adults.tropical": "levee_slicker coast_tank terrace_linen deck_linen",
        "children.tropical": "kids_river kids_short kids_sports kids_farm",
        "girls.tropical": "kids_river kids_short kids_farm kids_summer_dress",
    },
    "insurgency": {
        "professional.adults.tropical": "cadre_daily polo_chinos",
        "professional.adults.temperate": "cadre_daily city_denim",
        "farm.adults.tropical": "cadre_daily farm_linen terrace_linen",
        "adults.temperate": "commons_tee flannel_denim city_leather woods_worker wool_knit work_jacket quarry_bib farm_bibs denim_jacket weekend_hoodie",
        "women.temperate": "commons_tee flannel_denim city_leather woods_worker quarry_bib denim_dress woods_skirt town_cardigan garden_dress",
        "adults.mountain": "woods_worker commons_hood rail_sweater_cold old_sheepskin trail_wool",
        "adults.cold": "commons_hood trail_thermal hill_hood winter_coat old_sheepskin",
        "women.cold": "commons_hood trail_thermal woods_winter_skirt hill_hood old_sheepskin",
        "adults.arid": "commons_tee farm_linen coast_tank mill_hand terrace_linen",
        "adults.tropical": "commons_tee coast_tank garden_overshirt levee_slicker cotton_shorts",
        "women.tropical": "commons_tee coast_tank garden_overshirt garden_dress bright_sundress terrace_linen",
        "farm.adults.temperate": "quarry_bib farm_bibs farm_hand shirt_work",
        "worker.adults.temperate": "quarry_bib mill_hand woods_worker work_jacket",
        "children.temperate": "kids_check kids_bibs kids_short weekend_hoodie",
        "girls.temperate": "kids_check kids_bibs kids_short kids_summer_dress weekend_hoodie",
    },
    "free_company": {
        "adults.temperate": "depot_casual contractor_polo mechanic shop_coverall short_shop_jacket leisure_fleece city_denim mercantile_blazer weekender quartermaster_shirt",
        "women.temperate": "depot_casual contractor_polo shop_coverall leisure_fleece mercantile_blazer weekender harbor_skirt denim_dress",
        "adults.arid": "contractor_polo quartermaster_shirt linen_now deck_linen light_sports",
        "adults.tropical": "contractor_polo quartermaster_shirt deck_linen tank_and_canvas light_sports",
        "adults.mountain": "leisure_fleece chapter_shell trail_shell_daily short_shop_jacket depot_casual",
        "adults.cold": "chapter_shell shop_quilt cold_worker formal_coat winter_hood",
        "women.cold": "chapter_shell shop_quilt cold_worker winter_pleated",
        "mechanic.adults.temperate": "shop_coverall short_shop_jacket mechanic",
        "logistics.adults.temperate": "depot_dispatch shop_coverall short_shop_jacket",
        "professional.adults.temperate": "mercantile_blazer wool_suit quartermaster_shirt contractor_polo",
        "professional.women.temperate": "mercantile_blazer business_dress quartermaster_shirt harbor_skirt",
        "children.temperate": "kids_hiker kids_short kids_sports kids_cardigan",
    },
}

# Name, composition, hem, optional geometry and compatible accessories.
OUTFITS = """
city_leather|leather_work jeans trainers|0||watch sunglasses
harbor_rollneck|harbor_knit deck_trousers deck_shoes|0||watch
harbor_rollneck_cold|harbor_knit insulated_trousers winter_patrol_boots scarf|0|boot scarf|beanie
deck_casual|deck_jacket dock_cargo deck_shoes|0||cap watch
harbor_skirt|blouse tights panel_skirt service_shoes|3||necklace
boatneck_dress|boat_dress sandals|1||straw_hat earrings
deck_linen|linen deck_trousers deck_shoes|0||watch cap
tank_and_canvas|sleeveless shorts trainers|0||cap watch
navy_duffel|duffel_coat insulated_trousers winter_patrol_boots|2|boot|beanie
harbor_ice_watch|deck_jacket insulated_trousers winter_patrol_boots scarf|0|boot scarf|beanie gloves
dock_bib_work|striped_overalls dock_cargo work_boots|0|boot|cap
harbor_slicker|storm_shell dock_cargo levee_boots|0|boot hood|cap
boatyard_coverall|naval_coverall coverall_pants work_boots|0|boot|cap
mill_hand|mill_jacket board_trousers work_boots|0|boot|cap
rail_coveralls|rail_coverall coverall_pants work_boots|0|boot|cap gloves
works_vest|pass_vest board_trousers work_boots|0|boot|cap
rail_sweater|harbor_knit jeans service_shoes|0||watch glasses
plain_waistcoat|waistcoat chinos service_shoes|0||watch
rail_greatcoat|board_greatcoat insulated_trousers winter_patrol_boots|2|boot|beanie gloves
belted_sentry|rail_sentry insulated_trousers winter_patrol_boots scarf|0|boot scarf|beanie
old_sheepskin|sheepskin board_trousers winter_patrol_boots|2|boot|beanie
rail_trousers_cold|rail_coverall insulated_trousers work_boots scarf|0|boot scarf|beanie
rail_sweater_cold|harbor_knit board_trousers winter_patrol_boots|0|boot|beanie gloves
rail_summer_work|rail_summer coverall_pants light_boots|0|boot|cap
rail_welder|foundry_apron coverall_pants work_boots|0|boot|gloves
rail_board_clerk|board_clerk dress_trousers service_shoes|0||glasses
relay_day_wrap|day_wrap riding_trousers service_shoes|4||earrings
field_rider|rider_shirt riding_trousers tall_service_boots|0|boot|cap
saddle_trader|saddle_coat brush_trousers tall_service_boots|4|boot|watch
court_shirt|collar_shirt dress_trousers service_shoes|0||glasses watch
relay_city_coat|court_coat dress_trousers service_shoes|4||earrings watch
crown_skirt|day_wrap tights woven_skirt service_shoes|2||earrings
salt_road_wrap|vented_overcoat light_linen sandals|4||straw_hat
linen_now|blouse light_linen sandals|0||watch earrings
crown_wool_coat|crown_wrap insulated_trousers tall_service_boots|2|boot|beanie
winter_ride|rider_shirt insulated_trousers winter_patrol_boots scarf|0|boot scarf|beanie
royal_wool|collar_shirt dress_trousers winter_patrol_boots scarf|0|boot scarf|gloves
crown_winter_skirt|crown_wrap tights woven_skirt winter_patrol_boots|2|boot|beanie
relay_market|collar_shirt light_linen apron service_shoes|0||earrings
flannel_denim|flannel jeans trainers|0||watch
trail_wool|pass_vest trail_trousers mountain_boots|0|boot|beanie cap
vest_hiker|pass_vest cargo mountain_boots|0|boot|beanie daypack
trail_shell_daily|trail_shell trail_trousers mountain_boots|0|boot hood|cap daypack
lodge_sweater|lodge_knit jeans mountain_boots|0|boot|watch beanie
woods_skirt|lodge_knit tights woven_skirt mountain_boots|2|boot|beanie
alpine_puff|quilted_jacket insulated_trousers winter_patrol_boots|0|boot|beanie gloves
hard_snow_shell|pass_parka insulated_trousers winter_patrol_boots scarf|0|boot parka scarf hood|beanie
hill_longcoat|sheepskin trail_trousers winter_patrol_boots|2|boot|gloves
trail_thermal|trail_shell insulated_trousers mountain_boots scarf|0|boot hood scarf|beanie
hill_hood|wool_hood insulated_trousers mountain_boots|0|boot hood|beanie gloves
woods_winter_skirt|lodge_knit tights pleated_wool winter_patrol_boots scarf|2|boot scarf|gloves
woods_worker|flannel brush_trousers mountain_boots|0|boot|beanie watch
forest_summer|flannel light_linen mountain_boots|0|boot|cap daypack
trail_shorts|polo shorts trainers|0||watch daypack
cistern_house|cistern_tunic loose_trousers sandals|4||earrings necklace
vented_cloth|vented_overcoat light_linen deck_shoes|4||glasses
garden_overshirt|harvest_overshirt light_linen sandals|0||cap necklace
cistern_shirt|sash_shirt loose_trousers sandals|0||straw_hat
dune_button-down|shirt light_linen service_shoes|0||glasses
robe_dress|robe_day leggings sandals|2||earrings
long_market_skirt|linen tights woven_skirt sandals|2||earrings
well_wrap|vented_overcoat loose_trousers sandals headscarf|4||earrings
dye_vendor|blockprint loose_trousers sandals|0||earrings necklace
light_market|sleeveless light_linen sandals|0||straw_hat
caravan_wool|caravan_coat insulated_trousers winter_patrol_boots|2|boot|beanie
wool_market|lodge_knit loose_trousers winter_patrol_boots scarf|0|boot scarf|beanie
dune_market_apron|sash_shirt light_linen apron sandals|0||earrings
island_print|blockprint shorts sandals|0||straw_hat watch
farm_hand|striped_overalls patched_canvas work_boots|0|boot|straw_hat cap
terrace_linen|sash_shirt shorts sandals|0||straw_hat
coop_coverall|well_coverall coverall_pants work_boots|0|boot|cap
coop_market|blockprint light_linen apron sandals|0||earrings
bright_sundress|sun_pleats sandals|3||straw_hat earrings
river_skirt|blouse tights panel_skirt sandals|3||necklace
levee_slicker|ferry_slicker deck_trousers levee_boots|0|parka hood boot|cap
levee_slicker_cold|ferry_slicker insulated_trousers winter_patrol_boots|0|parka hood boot|beanie
coast_tank|sleeveless shorts sandals|0||straw_hat
colorful_shorts|blockprint athletic trainers|0||sunglasses cap
commons_tee|tee patched_canvas trainers|0||cap watch
quarry_bib|striped_overalls patched_canvas repairs_boots|0|boot|beanie
garden_dress|garden_day tights trainers|1||earrings
commons_hood|wool_hood jeans winter_patrol_boots|0|boot hood|beanie
work_jacket|harvest_overshirt cargo work_boots|0|boot|cap
depot_casual|depot_bomber chinos trainers|0||watch cap
contractor_polo|polo dock_cargo deck_shoes|0||watch cap
shop_coverall|garage_suit coverall_pants work_boots|0|boot|cap
short_shop_jacket|depot_bomber dock_cargo work_boots|0|boot|cap
leisure_fleece|field_softshell trail_trousers trainers|0|hood|cap
mercantile_blazer|chapter_blazer dress_trousers service_shoes|0||watch glasses
weekender|range_shirt chinos trainers|0||watch cap
quartermaster_shirt|shirt dock_cargo service_shoes|0||glasses
chapter_shell|storm_shell insulated_trousers winter_patrol_boots|0|boot hood|beanie
shop_quilt|quilted_jacket dock_cargo winter_patrol_boots|0|boot|beanie
depot_dispatch|highvis dock_cargo work_boots|0|boot|cap
winter_pleated|harbor_knit tights pleated_wool winter_patrol_boots|2|boot|beanie gloves
kids_sailor|stripe deck_trousers trainers|0||cap
kids_rail_parka|cargo winter_coat winter_boots|0|parka boot hood|beanie
kids_wool_jacket|lodge_knit chinos winter_boots|0|boot|beanie
kids_winter_skirt|lodge_knit tights panel_skirt winter_boots|3|boot|beanie
kids_relay|collar_shirt riding_trousers service_shoes|0||
kids_sash_dress|garden_day tights trainers|1||
kids_check|flannel chinos trainers|0||cap
kids_hiker|trail_shell trail_trousers hiking_boots|0|boot hood|beanie daypack
kids_well|sash_shirt light_linen sandals|0||straw_hat
kids_river|blockprint shorts sandals|0||cap
kids_farm|striped_overalls shorts trainers|0||cap
kids_summer_dress|boat_dress sandals|1||straw_hat
board_cover|board_overshirt board_shorts beach_sandals|0||cap sunglasses
board_trunks|board_shorts beach_sandals|0||sunglasses
barefoot_board_trunks|board_shorts|0||sunglasses
camp_cord|button_camp tailored_shorts canvas_sneakers|0||watch cap
cotton_chinos|tee tailored_shorts canvas_sneakers|0||watch cap
coast_singlet|ribbed_tank board_shorts beach_sandals|0||cap
cotton_singlet|ribbed_tank tailored_shorts canvas_sneakers|0||cap watch
trail_utility|polo knee_cargos canvas_sneakers|0||watch daypack
linen_camp|linen_collar light_linen deck_shoes|0||watch
market_camp|print_camp tailored_shorts canvas_sneakers|0||cap watch
sport_print_mens|print_camp board_shorts canvas_sneakers|0||cap sunglasses
market_canvas|linen_collar loose_trousers beach_sandals|0||watch
terrace_rolled|linen_collar knee_cargos beach_sandals|0||straw_hat
cistern_work_tunic|cistern_trade_shirt loose_trousers beach_sandals|4||watch
well_work_tunic|cistern_trade_shirt loose_trousers beach_sandals headscarf|4||
"""

# Shared descriptions can have a separately drafted men's cut. Profiles continue to share
# everyday clothing where the same construction already fits.
MEN = {
    "beach_cover": "board_cover", "beach_trunks": "board_trunks",
    "camp_shirt": "camp_cord", "cotton_shorts": "cotton_chinos",
    "coast_tank": "coast_singlet", "tank_and_canvas": "cotton_singlet",
    "trail_shorts": "trail_utility", "breezy_linen": "linen_camp",
    "island_print": "market_camp", "colorful_shorts": "sport_print_mens",
    "light_market": "market_canvas", "terrace_linen": "terrace_rolled",
    "cistern_house": "cistern_work_tunic", "well_wrap": "well_work_tunic",
}


def add_civilian_recipes(outfit, pool, definitions, tiles):
    for row in OUTFITS.strip().splitlines():
        name, parts, hem, flags, accessories = row.split("|")
        assert name not in definitions, name
        assert set(parts.split() + accessories.split()) <= tiles.keys(), row
        head = 3 if "headscarf" in parts else 0
        palette = "swim" if name in {"board_cover", "board_trunks", "barefoot_board_trunks"} else None
        outfit(name, parts, hem=int(hem), flags=flags, head=head, extras=accessories, palette=palette)
        if "boot" in flags:
            definitions[name]["footwear"] = next(piece for piece in parts.split() if piece.endswith("boots"))
    outfit("tide_office", "ports_clerk dress_trousers service_shoes", extras="watch glasses")
    outfit("customs_survey", "pass_surveyor chinos work_boots", flags="boot", extras="watch")
    outfit("union_shift", "union_rigger coverall_pants work_boots", flags="boot", extras="gloves cap")
    outfit("clinic_visit", "wadi_medic chinos trainers", palette="medical")
    outfit("souk_trader", "gulf_merchant loose_trousers sandals", extras="watch")
    for code, climates, job, cuts in (
            ("maritime", "temperate", "professional", "tide_office wool_suit button_down"),
            ("northline", "mountain temperate", "professional", "customs_survey formal_coat"),
            ("boreal", "temperate mountain", "worker", "rail_coveralls union_shift rail_welder"),
            ("dunewatch", "arid", "worker", "pit_shift union_shift"),
            ("maharlika", "tropical temperate", "worker", "ferry_bib levee_slicker coop_coverall"),
            ("insurgency", "tropical temperate", "farmer", "cadre_daily farm_linen farm_hand"),
            ("orkhon", "temperate", "professional", "relay_city_coat relay_day_wrap"),
            ("free_company", "temperate", "professional", "chapter_shell depot_dispatch button_down"),
            ("qadir", "arid", "worker", "pump_mechanic wadi_day"),
            ("crossroads", "arid", "shopkeeper", "souk_trader diwan_coat dye_vendor"),
            ("crossroads", "arid", "farmer", "well_work_tunic farm_linen"),
            ("crossroads", "arid", "mechanic", "pump_mechanic mechanic"),
    ):
        for climate in climates.split():
            CIVILIAN[code][job + ".adults." + climate] = cuts
    outfit("pina_festival", "pina_shirt chinos service_shoes", extras="watch")
    outfit("island_sash", "island_blouse light_linen sandals", extras="earrings")
    outfit("ferry_bib", "tee cargo island_lifevest deck_shoes")
    outfit("wadi_day", "wadi_tunic loose_trousers sandals")
    outfit("pump_mechanic", "wadi_tunic cargo work_boots", flags="boot", extras="gloves")
    outfit("diwan_coat", "oasis_caftan loose_trousers sandals", hem=4, extras="watch")
    outfit("pit_shift", "mine_drill cargo work_boots", flags="boot", extras="cap gloves")
    outfit("cadre_daily", "cadre_shirt chinos service_shoes")
    for existing, tailored in MEN.items():
        assert existing in definitions and tailored in definitions
        definitions[existing]["mens"] = tailored
    # Merchants in the two coastal climates wear the same ceremonial shirt with different bottoms.
    CIVILIAN["maharlika"]["shopkeeper.adults.temperate"] = "pina_festival dock_knit"
    CIVILIAN["maharlika"]["farmer.adults.temperate"] = "farm_linen farm_hand terrace_linen"
    CIVILIAN["qadir"]["shopkeeper.adults.arid"] = "wadi_day dye_vendor souk_trader"
    CIVILIAN["crossroads"]["adults.arid"] = "diwan_coat well_work_tunic cistern_shirt souk_trader dye_vendor"
    CIVILIAN["crossroads"]["worker.adults.arid"] = "works_vest union_shift mechanic"
    CIVILIAN["crossroads"]["adults.temperate"] = "cistern_shirt market_camp dye_vendor button_down"
    for faction, pools in CIVILIAN.items():
        for key, directions in pools.items():
            pool("culture." + faction + "." + key, directions)
    pool("beach", "beach_trunks beach_trunks beach_cover light_sports barefoot_board_trunks")
