package hmggvcmob.military;

final class CivilizationRoster {
    private CivilizationRoster() {}

    static void install() {
        MilitaryRelations.addBuiltin("maritime", "Maritime Defense Corps", "regular", 0x6687AE);
        MilitaryRelations.addBuiltin("insurgency", "Insurgency", "irregular", 0xBE765B);
        MilitaryRelations.addBuiltin("free_company", "Free Company", "contract", 0xD8BA72);
        MilitaryRelations.addBuiltin("cinder_raiders", "Cinder Raiders", "irregular", 0xA24735);
        MilitaryRelations.addBuiltin("crossroads", "Crossroads Cooperative", "contract", 0x7CAA9E);
        MilitaryRelations.addBuiltin("dunewatch", "Dunewatch", "regular", 0xD3A066);
        MilitaryRelations.addBuiltin("northline", "Northline Confederation", "regular", 0x91AFD9);
        MilitaryRelations.addBuiltin("boreal", "Boreal Directorate", "regular", 0x758750);
        MilitaryRelations.addBuiltin("orkhon", "Orkhon Crown", "irregular", 0x9F433D);
        MilitaryRelations.addBuiltin("independent", "Personal Holding", "contract", 0xB795D4);
        profile("maritime", "Maritime Defense Corps", "A federal port commonwealth whose Admiralty protects trade and extends its charter inland.",
                "The Tideward Union began with insured ferries and shared shipyards. Its elected Admiralty inherited the fleet when inland districts walked out over the Enclosure Acts. The Corps still claims the right to escort charter traffic up contested rivers. British and Atlantic-inspired professional combined arms secure a salt-and-timber route with Boreal, while hired Company detachments enforce concessions.",
                "defense", "Brick quays, stepped towers and broad freight streets", "Naval logistics and expeditionary combined arms", 13, 120, 0x263F60, 0xD0BE91,
                new String[]{"coast", "plains"}, "forest", "hills");
        profile("boreal", "Boreal Directorate", "An industrial directorate that assigns labour and expands along the winter railway.",
                "The northern works councils pooled their coal and grain during the Three Closed Winters. In the Rail Coup, the Railway Security Board made work permits and compulsory postings permanent. Eastern-style mechanized infantry and industrial engineers escort its survey trains into Northline valleys and former Crown timber concessions. The Directorate keeps its Maritime export treaty despite both disputes.",
                "boreal", "Rail-side mills, slab courts and timber halls", "Railway security, mechanized infantry and artillery", 16, 75, 0x3A4438, 0xAC6056,
                new String[]{"taiga", "snow"}, "forest", "hills");
        profile("insurgency", "Insurgency", "A revolutionary federation of commons assemblies, defended by locally raised companies.",
                "The Commons Rising began when the Tideward Union enclosed farmland and quarries to guarantee its port debts. Breakaway districts retained the Union's bridge mark, broken open to signify public passage. Assembly guides, reclaimed surplus and repair shops sustain mobile companies in old quarries and flooded valleys. Dunewatch gives the assemblies a market for salvage, while the Corps and Free Company still pursue their charter claims.",
                "insurgents", "Stepped quarry terraces, canopy yards and reclaimed stores", "Decentralized mobile infantry and pass defence", 10, 65, 0x544637, 0xE2B985,
                new String[]{"hills", "swamp"}, "forest", "savanna", "plains");
        profile("orkhon", "Orkhon Crown", "An expansionist steppe monarchy that governs conquered districts through imperial relay courts.",
                "The Relay Empire grew out of elected rider councils. The Crown made the relay command hereditary when a succession war broke its southern well routes. It claims the breakaway Dunewatch stations, Boreal timber leases and the lower rivers now chartered by Maritime. Steppe institutions and East Asian court traditions frame professional mechanized guards, provincial surplus units and a modern Eastern arsenal.",
                "orkhon", "Walled axial courts, tiered roofs and terrace gates", "Imperial mechanized guards and provincial garrisons", 18, 140, 0x312727, 0xC4A45C,
                new String[]{"savanna", "plains"}, "hills", "mesa");
        profile("northline", "Northline Confederation", "A defensive confederation of alpine towns with a shared obligation to keep the passes open.",
                "Valley delegates ratified the Pass Covenant after the Crown's toll garrisons withdrew. A town governs its own slopes and sends climbers, engineers and infantry to the common forts. Nordic and Central European stock supports a small professional force. The confederation guarantees Crossroads grain convoys and bars Boreal's rail police from the high valleys.",
                "northline", "Steep gabled clusters, stone galleries and switchbacks", "Alpine defence, engineers and convoy escorts", 10, 55, 0x41556C, 0xEBE9D8,
                new String[]{"snow", "hills"}, "taiga", "forest");
        profile("free_company", "Free Company", "A chartered military guild whose controlling shareholders govern depots and leased towns.",
                "The Tideward Union spun its inland repair yards out to demobilized crews. The Free Company kept the Union's bridge device as a certificate of contract. Its chapters employ debt-bound labour and reserve security rights over cargo, roads and yards. Imported Western equipment sustains mobile reserves. The guild shares business with the Corps and the Crown and detains commons organizers on concession land.",
                "company", "Deep service bays, steel sheds and fenced freight courts", "Contract security and mobile reserve columns", 10, 100, 0x303B45, 0xD8BA72,
                new String[]{"plains", "coast"}, "forest", "hills");
        profile("crossroads", "Crossroads Cooperative", "A river-market federation linking inland grain towns to tropical and island trading communes.",
                "Grain stewards bought out the old ferrymen's tolls after the Flood Accord. Their charter spread through raised wetland markets and coastal islands where elected councils share levees, seed stores and pilot services. Local watches ride with freight, and much of the fleet is farm or civilian machinery. Its grain treaties link the high passes to Dunewatch's wells.",
                "cooperative", "Raised market streets, flood courts and ventilated galleries", "Civic watches, flood crews and freight escorts", 9, 55, 0x32534C, 0xE5CEA4,
                new String[]{"jungle", "swamp", "forest"}, "plains", "coast", "savanna");
        profile("dunewatch", "Dunewatch", "A confederation of water trusts that seceded from the Crown's southern relay system.",
                "The Cistern Secession began when Crown officers diverted emergency water to the relay guard. The new wardens recut the old stepped relay mast as a well mouth. Family trusts elect inspectors, licence caravans and ration water by covenant. Light utility columns and older armour protect the wells. Dunewatch trades with the Insurgency and Crossroads while denying the Crown's claim.",
                "dunewatch", "Deep sandstone courts, shaded arcades and cistern streets", "Caravan escorts and fortified well defence", 15, 70, 0x73452E, 0xECD197,
                new String[]{"desert", "mesa", "savanna"}, "plains", "hills");
        profile("cinder_raiders", "Cinder Raiders", "Nether pigman expeditionary companies operating forts and supply camps in the Overworld.",
                "The Cinder Confederacy's bastions allot gold and furnace time by lineage marks stamped into gate plates. When Broken Gate prospectors found surface timber, cold water and workable metal, foundry captains chartered the expedition now called the Cinder Raiders. Pigman companies fortify portal routes, raid after dark, and rebuild captured Overworld equipment in their own workshops. Overworld states have no treaty or recruitment channel with them.",
                "raiders", "Nether-brick gatehouses, buttresses and iron gantries", "Night raids and fortified expeditionary columns", 4, 125, 0x301F22, 0xF28A44,
                new String[]{"mesa", "desert", "hills"}, "taiga", "snow", "forest", "plains", "swamp", "jungle", "savanna", "coast");
        MilitaryRelations.definition("maritime").troopSkillWeights = new int[]{12, 58, 21, 7, 2};
        MilitaryRelations.definition("insurgency").troopSkillWeights = new int[]{34, 44, 15, 6, 1};
        MilitaryRelations.definition("cinder_raiders").troopSkillWeights = new int[]{38, 43, 13, 5, 1};
        MilitaryRelations.definition("free_company").troopSkillWeights = new int[]{8, 53, 25, 10, 4};
        MilitaryRelations.definition("crossroads").troopSkillWeights = new int[]{37, 49, 10, 3, 1};
        MilitaryRelations.definition("orkhon").troopSkillWeights = new int[]{25, 50, 15, 7, 3};
        MilitaryRelations.definition("boreal").troopSkillWeights = new int[]{15, 52, 22, 9, 2};
        MilitaryRelations.definition("northline").troopSkillWeights = new int[]{12, 52, 24, 10, 2};
        MilitaryRelations.definition("free_company").price = 112;
        MilitaryRelations.definition("insurgency").price = 91;
        MilitaryRelations.definition("crossroads").price = 95;
        MilitaryRelations.definition("orkhon").loot = new String[]{"minecraft:iron_ingot", "minecraft:gold_nugget", "minecraft:paper"};
        MilitaryRelations.definition("boreal").loot = new String[]{"minecraft:coal", "minecraft:iron_ingot", "minecraft:redstone"};
        MilitaryRelations.Faction raiders = MilitaryRelations.definition("cinder_raiders");
        raiders.pledging = false;
        raiders.settlementCapture = false;
        raiders.memberInfrastructure = false;
        profile("independent", "Personal Holding", "A personal holding founded by an unaffiliated commander.",
                "A commander can govern a captured settlement under a personal charter or later bring it into a founded faction. Its people, street plan and inherited civic buildings record the founding homeland. The local garrison serves the current holder.",
                "independent", "Inherited buildings and removable charter signage", "Locally raised security and patrols", 0, 100, 0x384459, 0xE6D09B,
                new String[]{});
        MilitaryRelations.definition("independent").pledging = false;
        MilitaryRelations.definition("maritime").civilianPolicy = MilitaryRelations.CivilianPolicy.DISALLOWED;
        MilitaryRelations.definition("insurgency").civilianPolicy = MilitaryRelations.CivilianPolicy.DISALLOWED;
        MilitaryRelations.definition("free_company").civilianPolicy = MilitaryRelations.CivilianPolicy.ALLOWED;
        raiders.civilianPolicy = MilitaryRelations.CivilianPolicy.ENCOURAGED;
        MilitaryRelations.definition("crossroads").civilianPolicy = MilitaryRelations.CivilianPolicy.DISALLOWED;
        MilitaryRelations.definition("dunewatch").civilianPolicy = MilitaryRelations.CivilianPolicy.DISALLOWED;
        MilitaryRelations.definition("northline").civilianPolicy = MilitaryRelations.CivilianPolicy.DISALLOWED;
        MilitaryRelations.definition("boreal").civilianPolicy = MilitaryRelations.CivilianPolicy.ENCOURAGED;
        MilitaryRelations.definition("orkhon").civilianPolicy = MilitaryRelations.CivilianPolicy.ENCOURAGED;
        MilitaryRelations.definition("independent").civilianPolicy = MilitaryRelations.CivilianPolicy.DISALLOWED;
    }

    private static void profile(String id, String name, String summary, String lore, String emblem,
                                String buildings, String doctrine, int weight, int reach, int secondary, int accent, String[] biomes, String... secondaryBiomes) {
        MilitaryRelations.Faction faction = MilitaryRelations.definition(id);
        faction.name = name;
        faction.description = summary;
        faction.lore = lore;
        faction.frontierReachPercent = reach;
        faction.secondaryColor = secondary;
        faction.accentColor = accent;
        faction.secondaryBiomes = secondaryBiomes;
        MilitaryRelations.identity(id, emblem, buildings, doctrine, weight, faction.price, biomes);
    }

    static void relations(boolean revised) {
        MilitaryRelations.setRelation("maritime", "free_company", 30);
        MilitaryRelations.setRelation("maritime", "insurgency", -50);
        MilitaryRelations.setRelation("free_company", "insurgency", -50);
        MilitaryRelations.setRelation("maritime", "northline", 30);
        MilitaryRelations.setRelation("maritime", "crossroads", 35);
        MilitaryRelations.setRelation("maritime", "boreal", 25);
        MilitaryRelations.setRelation("maritime", "orkhon", -55);
        MilitaryRelations.setRelation("boreal", "orkhon", -60);
        MilitaryRelations.setRelation("boreal", "northline", revised ? -45 : 25);
        MilitaryRelations.setRelation("boreal", "insurgency", 20);
        MilitaryRelations.setRelation("northline", "crossroads", 75);
        MilitaryRelations.setRelation("northline", "dunewatch", 20);
        MilitaryRelations.setRelation("dunewatch", "crossroads", 65);
        MilitaryRelations.setRelation("dunewatch", "orkhon", -50);
        MilitaryRelations.setRelation("dunewatch", "insurgency", 35);
        MilitaryRelations.setRelation("orkhon", "free_company", 15);
        MilitaryRelations.setRelation("crossroads", "insurgency", 30);
        MilitaryRelations.setRelation("crossroads", "boreal", 20);
        if (revised) {
            MilitaryRelations.setRelation("free_company", "crossroads", -25);
            MilitaryRelations.setRelation("boreal", "free_company", -20);
            MilitaryRelations.setRelation("maritime", "dunewatch", 15);
        }
    }
}
