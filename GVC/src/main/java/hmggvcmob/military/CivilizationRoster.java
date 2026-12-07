package hmggvcmob.military;

final class CivilizationRoster {
    private CivilizationRoster() {}

    static void install() {
        MilitaryRelations.addBuiltin("maritime", "Maritime Defense Corps", 10, "regular", 0x6687AE);
        MilitaryRelations.addBuiltin("insurgency", "Insurgency", 0, "irregular", 0xBE765B);
        MilitaryRelations.addBuiltin("free_company", "Free Company", 10, "contract", 0xD8BA72);
        MilitaryRelations.addBuiltin("cinder_raiders", "Cinder Raiders", MilitaryRelations.MIN_REPUTATION, "irregular", 0xA24735);
        MilitaryRelations.addBuiltin("crossroads", "Crossroads Cooperative", 0, "contract", 0x7CAA9E);
        MilitaryRelations.addBuiltin("dunewatch", "Dunewatch", 0, "regular", 0xD3A066);
        MilitaryRelations.addBuiltin("northline", "Northline Confederation", 10, "regular", 0x91AFD9);
        MilitaryRelations.addBuiltin("boreal", "Boreal Directorate", 0, "regular", 0x758750);
        MilitaryRelations.addBuiltin("orkhon", "Orkhon Crown", 0, "irregular", 0x9F433D);
        MilitaryRelations.addBuiltin("independent", "Independent Charter", 0, "contract", 0xB795D4);
        profile("maritime", "Maritime Defense Corps", "A coastal commonwealth built around trade and naval supply.",
                "River ferries and grain ports pooled their shipyards under an elected Admiralty. Tariffs and machine shops now pay for expeditionary infantry and mobile supply columns. The Corps seeks safe harbours inland, where its charters clash with the Insurgency. Its professional columns rely on British armour and protected mobility alongside American infantry vehicles and logistics.",
                "defense", "Brick warehouses and timber wharves", "Expeditionary combined arms", 13, 0x263F60, 0xD0BE91, "coast", "plains", "forest", "jungle", "savanna");
        profile("boreal", "Boreal Directorate", "A northern industrial power built around the winter road.",
                "Taiga mining towns survived isolated winters by sharing charcoal, ore and grain. Their works councils formed a Directorate to maintain the winter road and secured a salt-and-timber trade with Maritime ports. Timber halls and masonry workshops shelter an army of mechanized infantry, field artillery and engineers defending the mines and railway grades. Its established heavy industry keeps older Eastern armour and modern mining and construction machinery in service.",
                "boreal", "Heavy timber, stone plinths and foundries", "Mechanized defence and artillery", 16, 0x3A4438, 0xAC6056, "taiga", "snow", "forest", "hills");
        profile("insurgency", "Insurgency", "Autonomous hill and dryland communities defended by local companies.",
                "Upland villages formed rotating councils when port concessions began enclosing their commons. They share seed stores and repair shops, shelter fighters in reclaimed quarries and defend their passes with local guides. Each company equips itself through civilian workshops, inexpensive Cold War surplus and trade.",
                "insurgents", "Reclaimed stone, earthworks and canopy yards", "Local defence and mobile irregulars", 10, 0x544637, 0xE2B985, "hills", "desert", "savanna", "swamp", "forest");
        profile("orkhon", "Orkhon Crown", "A grassland empire that grew from relay camps into walled towns.",
                "Horse relays carried wool and salt from the open steppe to highland carpenters. The riders' elected war leaders became the Crown's governors and adopted mountain joinery for their permanent courts. Imperial courts finance mechanized regiments and maintain a professional guard. Provincial companies use older vehicles, while the central armories field modern Eastern armour and air defence. The Crown contests Maritime river concessions, Boreal territory and Dunewatch wells while trading with the Free Company.",
                "orkhon", "Dark timber courts and terraced stone walls", "Imperial mechanized forces and provincial garrisons", 18, 0x312727, 0xC4A45C, "savanna", "plains", "hills", "forest", "snow");
        profile("northline", "Northline Confederation", "Independent alpine towns linked by common defence and trade.",
                "Isolated valleys swore to keep one another's passes open through winter. Elected valley delegates arbitrate commerce in timber, salted food and safe passage. Small professional companies maintain the forts and conserve a limited stock of Nordic and European armour. They avoid offensive wars and sell refuge and supplies to travellers.",
                "northline", "Stone plinths and steep timber roofs", "Mountain defence and route security", 10, 0x41556C, 0xEBE9D8, "snow", "taiga", "hills");
        profile("free_company", "Free Company", "An independent military guild based around repair and supply yards.",
                "Discharged port soldiers chartered repair yards on freight roads. Chapters advance by contract and keep control of depots where they service equipment. Their armourers import and refurbish European and Western equipment. Skilled personnel and imported parts command high prices. Their garrisons clash with communities resisting the old concessions.",
                "company", "Steel workshops and enclosed contract yards", "Contract security and mobile reserves", 10, 0x303B45, 0xD8BA72, "plains", "coast");
        profile("crossroads", "Crossroads Cooperative", "Independent market towns protected by local watch patrols.",
                "River crossings became free markets when farmers and carriers pooled toll revenue. Member towns elect stewards, keep grain reserves and hire their own watch. Member towns have more farm machinery and civilian transport than armour. Their compact protects road markets and lets them bargain with larger neighbours.",
                "cooperative", "Brick markets, gardens and timber stalls", "Town watches and road escorts", 9, 0x32534C, 0xE5CEA4, "plains", "forest", "coast", "swamp", "jungle");
        profile("dunewatch", "Dunewatch", "An association of desert wells, fortified cisterns and relay markets.",
                "Caravan wardens linked oases with sheltered waystations. Water councils regulate the wells and finance mounted escorts through trade in glass, dye and salt. Utility vehicles and older armour protect the wells and road convoys. Crown garrisons contest control of the dry valleys.",
                "dunewatch", "Sandstone courts and shaded flat roofs", "Relay guards and desert patrols", 15, 0x73452E, 0xECD197, "desert", "savanna", "mesa");
        profile("cinder_raiders", "Cinder Raiders", "Nether companies that seize surface land to feed their foundries.",
                "Broken portals exposed charcoal forests and water to Nether foundries. Ash captains pushed quarry crews through the breaches, chaining their commands to furnace fortresses. Their foundries repair and rebuild captured vehicles from several eras. They strip routes for fuel and metal, raid by night and treat every surface settlement as a target.",
                "raiders", "Nether brick, scorched steel and obsidian", "Night raids and fortified mechanized columns", 4, 0x301F22, 0xF28A44, "mesa", "desert", "hills", "taiga", "forest", "plains", "swamp");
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
        profile("independent", "Independent Charter", "A locally raised territorial power under a player charter.",
                "Unpledged commanders can establish a charter by claiming a defeated installation. Its people build a regional watch through captured supply and recruitment infrastructure.",
                "independent", "Inherited local construction and charter colours", "Locally raised security and patrols", 0, 0x384459, 0xE6D09B);
        MilitaryRelations.definition("independent").pledging = false;
        MilitaryRelations.definition("maritime").civilianPolicy = MilitaryRelations.CivilianPolicy.DISALLOWED;
        MilitaryRelations.definition("insurgency").civilianPolicy = MilitaryRelations.CivilianPolicy.DISALLOWED;
        MilitaryRelations.definition("free_company").civilianPolicy = MilitaryRelations.CivilianPolicy.ALLOWED;
        raiders.civilianPolicy = MilitaryRelations.CivilianPolicy.ENCOURAGED;
        MilitaryRelations.definition("crossroads").civilianPolicy = MilitaryRelations.CivilianPolicy.DISALLOWED;
        MilitaryRelations.definition("dunewatch").civilianPolicy = MilitaryRelations.CivilianPolicy.DISALLOWED;
        MilitaryRelations.definition("northline").civilianPolicy = MilitaryRelations.CivilianPolicy.DISALLOWED;
        MilitaryRelations.definition("boreal").civilianPolicy = MilitaryRelations.CivilianPolicy.DISALLOWED;
        MilitaryRelations.definition("orkhon").civilianPolicy = MilitaryRelations.CivilianPolicy.ENCOURAGED;
        MilitaryRelations.definition("independent").civilianPolicy = MilitaryRelations.CivilianPolicy.DISALLOWED;
    }

    private static void profile(String id, String name, String summary, String lore, String emblem,
                                String buildings, String doctrine, int weight, int secondary, int accent, String... biomes) {
        MilitaryRelations.Faction faction = MilitaryRelations.definition(id);
        faction.name = name;
        faction.description = summary;
        faction.lore = lore;
        faction.secondaryColor = secondary;
        faction.accentColor = accent;
        MilitaryRelations.identity(id, emblem, buildings, doctrine, weight, faction.price, biomes);
    }

    static void relations() {
        MilitaryRelations.setRelation("maritime", "free_company", 30);
        MilitaryRelations.setRelation("maritime", "insurgency", -50);
        MilitaryRelations.setRelation("free_company", "insurgency", -50);
        MilitaryRelations.setRelation("maritime", "northline", 30);
        MilitaryRelations.setRelation("maritime", "crossroads", 35);
        MilitaryRelations.setRelation("maritime", "boreal", 25);
        MilitaryRelations.setRelation("maritime", "orkhon", -55);
        MilitaryRelations.setRelation("boreal", "orkhon", -60);
        MilitaryRelations.setRelation("boreal", "northline", 25);
        MilitaryRelations.setRelation("boreal", "insurgency", 20);
        MilitaryRelations.setRelation("northline", "crossroads", 75);
        MilitaryRelations.setRelation("northline", "dunewatch", 20);
        MilitaryRelations.setRelation("dunewatch", "crossroads", 65);
        MilitaryRelations.setRelation("dunewatch", "orkhon", -50);
        MilitaryRelations.setRelation("dunewatch", "insurgency", 35);
        MilitaryRelations.setRelation("orkhon", "free_company", 15);
        MilitaryRelations.setRelation("crossroads", "insurgency", 30);
        MilitaryRelations.setRelation("crossroads", "boreal", 20);
    }
}
