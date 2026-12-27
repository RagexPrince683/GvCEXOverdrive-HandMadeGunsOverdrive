package hmggvcmob.military;

final class CivilizationRoster {
    private CivilizationRoster() {}

    private static void naming(String id, String men, String women, String family, String places, String regions) {
        MilitaryRelations.Faction faction = MilitaryRelations.definition(id);
        faction.men = men.split(" ");
        faction.women = women.split(" ");
        faction.families = family.split(" ");
        faction.places = places.split(" ");
        faction.districts = regions.split(" ");
    }

    static void install() {
        MilitaryRelations.addBuiltin("maritime", "Meridian Commonwealth", "regular", 0x12284e);
        MilitaryRelations.addBuiltin("insurgency", "Liansheng People's Republic", "irregular", 0xb41f30);
        MilitaryRelations.addBuiltin("free_company", "Free Company", "contract", 0x222a36);
        MilitaryRelations.addBuiltin("cinder_raiders", "Cinder Raiders", "irregular", 0x84172f);
        MilitaryRelations.addBuiltin("crossroads", "Azhar Sultanate", "regular", 0x006143);
        MilitaryRelations.addBuiltin("dunewatch", "Dunewatch Commonwealth", "regular", 0xa63622);
        MilitaryRelations.addBuiltin("northline", "Northline Union", "regular", 0x185e96);
        MilitaryRelations.addBuiltin("boreal", "Boreal Directorate", "regular", 0xab2031);
        MilitaryRelations.addBuiltin("orkhon", "Orkhon Empire", "regular", 0x202f6a);
        MilitaryRelations.addBuiltin("independent", "Personal Holding", "contract", 0xB795D4);
        MilitaryRelations.addBuiltin("maharlika", "Maharlika Republic", "regular", 0x0c5679);
        MilitaryRelations.addBuiltin("qadir", "Qadir Liberation Front", "irregular", 0x241b2d);
        profile("maritime", "Meridian Commonwealth", "Commonwealth Accord. A constitutional monarchy whose Commons votes the fleet budget and whose Crown guarantees passage.",
                "The Tideward Union pooled shipyards after a season of wrecks. When the Enclosure Acts mortgaged inland commons, the ports kept the fleet but lost their rice supply. Parliament now hires Free Company escorts and exempts Boreal salt convoys from blockade in return for winter timber.",
                "defense", "Brick quays, stepped towers and broad freight streets", "Professional marines and expeditionary armour", 13, 120, 0xb92241, 0xfff6d8,
                new String[]{"coast", "plains"}, "forest");
        profile("boreal", "Boreal Directorate", "Continental Pact. An authoritarian socialist state where the Plan Secretariat assigns housing and mill shifts.",
                "During the Three Closed Winters, workers joined isolated mills under a single ration ledger. The Railway Security Board crushed a strike and converted emergency quotas into permanent law. It arms Liansheng in return for rice and claims Northline's iron district by the route of an abandoned siding.",
                "boreal", "Rail-side mills, slab courts and timber halls", "Mass reserves and mechanized rail columns", 16, 75, 0x202633, 0xffda76,
                new String[]{"snow", "taiga"}, "forest");
        profile("insurgency", "Liansheng People's Republic", "Continental Pact. A revolutionary socialist republic governed through party congresses and rice cooperatives.",
                "When the Tideward Union passed the Enclosure Acts, the mill committees seized Company threshers and opened the granaries. The Long Harvest revolution ended landlord rule. Boreal supplied machine tools through the Three Closed Winters. Congress now exports rice to the Pact and refuses restitution to Company heirs.",
                "insurgents", "Stepped quarry terraces, canopy yards and reclaimed stores", "Low-cost levies, surplus rifles and mobile sapper teams", 10, 65, 0x285640, 0xffe06d,
                new String[]{"jungle", "swamp"}, "plains", "forest");
        profile("orkhon", "Orkhon Empire", "Continental Pact. A hereditary monarchy that exchanges provincial grazing rights for military service.",
                "The Relay Empire's courier general made the succession hereditary. Losing the southern wells and the passes left the throne dependent on steppe remounts. The palace seeks the Dunewatch road but honours Maharlika's independence. Pilots from the islands still teach navigation at the imperial academy.",
                "orkhon", "Walled axial courts, tiered roofs and terrace gates", "Provincial infantry, mobile armour and elite imperial banners", 18, 140, 0xb21f43, 0xffc755,
                new String[]{"plains", "savanna"}, "hills", "mesa");
        profile("northline", "Northline Union", "Commonwealth Accord. A parliamentary trade federation with bilingual customs courts and a common railway gauge.",
                "The Relay Empire leased its northern passes to town councils. Orkhon withdrew its toll guards during the Wells Revolt. The Pass Parliament traded tariff autonomy for a common defence, then took Maharlikan surveyors into its service. Boreal's new kilometre posts cut straight through the chartered iron district.",
                "northline", "Steep gabled clusters, stone galleries and switchbacks", "Small professional engineer corps and alpine marksmen", 10, 55, 0x073b45, 0xfff8e3,
                new String[]{"hills", "forest"}, "taiga", "snow");
        profile("free_company", "Free Company", "Independent. A shareholder corporation whose voting stock controls security, shipping and company housing.",
                "Tideward underwriters took title to workshops under the Enclosure Acts. Meridian renewed their convoy charter, but Liansheng seized the inland mills. Company guards now repossess Qadir freight under Azhar contracts. Orkhon still buys spare parts through a neutral exchange.",
                "company", "Deep service bays, steel sheds and fenced freight courts", "Elite contractors, precision optics and rapid fleet replacement", 10, 100, 0xf2f1df, 0xffc044,
                new String[]{"plains", "coast"}, "forest", "hills");
        profile("crossroads", "Azhar Sultanate", "Commonwealth Accord. A resource monarchy financed by fuel leases and the pearl merchants' endowment.",
                "After the Flood Accord, caravan houses pooled wells as collateral for a refinery. Their chief trustee made the seal hereditary and bought a seat in the Accord with guaranteed fuel deliveries. Qadir councils reject the survey that turned seasonal grazing land into royal concessions. The court hires foreign instructors to guard the pipeline.",
                "cooperative", "Courtyard markets, shaded colonnades and refinery estates", "Small imported armoured guard and well-paid specialists", 9, 55, 0x153947, 0xffce61,
                new String[]{"desert", "coast"}, "mesa", "savanna");
        profile("dunewatch", "Dunewatch Commonwealth", "Commonwealth Accord. A federal democracy of mining states where each water trust elects a senator.",
                "Orkhon requisitioned the last reserve cistern to move a gun train. The Wells Revolt broke the southern relay and freed Northline's passes. The federal court still hears imperial title claims. Ore royalties maintain distant airstrips and pay for imported patrol trucks.",
                "dunewatch", "Veranda towns, corrugated mining sheds and civic water towers", "Motor rifle patrols and long-range well relief", 15, 70, 0x113959, 0xffe074,
                new String[]{"desert", "mesa"}, "savanna", "plains");
        profile("cinder_raiders", "Cinder Raiders", "External expedition. A confederation of Nether furnace clans that votes by pledged furnace capacity.",
                "At the Broken Gate expedition, nine pigman crews pooled ingots to buy a single crossing. Basalt foundries need timber for patterns and water to temper stolen steel. Gate captains divide captured tools by furnace share and raid both coalitions to keep the portal supplied.",
                "raiders", "Nether-brick gatehouses, buttresses and iron gantries", "Pigman furnace crews, captured weapons and assault columns", 4, 125, 0x251528, 0xffba3d,
                new String[]{"mesa", "desert"}, "hills");
        MilitaryRelations.definition("maritime").troopSkillWeights = new int[]{12, 58, 21, 7, 2};
        MilitaryRelations.definition("insurgency").troopSkillWeights = new int[]{38, 46, 11, 4, 1};
        MilitaryRelations.definition("cinder_raiders").troopSkillWeights = new int[]{38, 43, 13, 5, 1};
        MilitaryRelations.definition("free_company").troopSkillWeights = new int[]{3, 37, 34, 19, 7};
        MilitaryRelations.definition("crossroads").troopSkillWeights = new int[]{5, 42, 34, 14, 5};
        MilitaryRelations.definition("orkhon").troopSkillWeights = new int[]{16, 43, 24, 12, 5};
        MilitaryRelations.definition("boreal").troopSkillWeights = new int[]{30, 48, 16, 5, 1};
        MilitaryRelations.definition("northline").troopSkillWeights = new int[]{12, 52, 24, 10, 2};
        MilitaryRelations.definition("free_company").price = 128;
        MilitaryRelations.definition("insurgency").price = 84;
        MilitaryRelations.definition("crossroads").price = 126;
        MilitaryRelations.definition("qadir").price = 82;
        MilitaryRelations.definition("maharlika").price = 106;
        MilitaryRelations.definition("boreal").price = 87;
        MilitaryRelations.definition("orkhon").loot = new String[]{"minecraft:iron_ingot", "minecraft:gold_nugget", "minecraft:paper"};
        MilitaryRelations.definition("boreal").loot = new String[]{"minecraft:coal", "minecraft:iron_ingot", "minecraft:redstone"};
        MilitaryRelations.Faction raiders = MilitaryRelations.definition("cinder_raiders");
        raiders.pledging = false;
        raiders.settlementCapture = false;
        raiders.memberInfrastructure = false;
        profile("maharlika", "Maharlika Republic", "Commonwealth Accord. An island democracy whose elected barangay captains administer the public docks.",
                "Under Orkhon occupation, fishing cooperatives hid a school and ballot boxes on moving ferries. A strike won independence. After the great surge, former garrison engineers returned unarmed to rebuild the sea walls. The Lantern Treaty exchanged prisoners, opened navigation schools and guaranteed mutual rescue even during the blockade.",
                "maharlika", "Raised ferry halls, shaded verandas and sea walls", "Modern coastal rifles, protected mobility and harbour defence", 10, 90, 0xb9263d, 0xffdb67,
                new String[]{"coast", "jungle"}, "swamp");
        profile("qadir", "Qadir Liberation Front", "Continental Pact. A federation of elected valley councils whose brigades answer to local assemblies.",
                "The royal survey fenced off the winter routes. Well keepers and dismissed railwaymen tore out the stakes and proclaimed a free corridor. Qadir accepts Liansheng grain and Pact surplus while denying Orkhon permanent bases. The assemblies demand the return of Azhar's concession belt to common use.",
                "qadir", "Shaded guest courts, dry stone terraces and shared wells", "Local irregulars, repair crews and dispersed technical columns", 10, 95, 0xa42738, 0xffce66,
                new String[]{"desert", "hills"}, "mesa", "savanna");
        MilitaryRelations.definition("free_company").recruitRequired = 50;
        MilitaryRelations.definition("crossroads").recruitRequired = 30;
        MilitaryRelations.definition("maharlika").recruitRequired = 10;
        MilitaryRelations.definition("boreal").reservePercent = 135;
        MilitaryRelations.definition("insurgency").reservePercent = 120;
        MilitaryRelations.definition("northline").reservePercent = 85;
        MilitaryRelations.definition("crossroads").reservePercent = 75;
        MilitaryRelations.definition("free_company").allegianceDiscount = 22;
        MilitaryRelations.definition("insurgency").allegianceDiscount = 5;
        MilitaryRelations.definition("crossroads").allegianceDiscount = 20;
        MilitaryRelations.definition("qadir").allegianceDiscount = 6;
        MilitaryRelations.definition("maharlika").allegianceDiscount = 9;
        MilitaryRelations.definition("northline").allegianceDiscount = 15;
        MilitaryRelations.definition("northline").price = 119;
        MilitaryRelations.definition("orkhon").price = 108;
        MilitaryRelations.definition("dunewatch").price = 101;
        MilitaryRelations.definition("orkhon").allegianceDiscount = 14;
        MilitaryRelations.definition("free_company").reservePercent = 80;
        MilitaryRelations.definition("maharlika").reservePercent = 92;
        MilitaryRelations.definition("qadir").reservePercent = 108;
        MilitaryRelations.definition("free_company").entryTier = 3;
        MilitaryRelations.definition("crossroads").entryTier = 2;
        MilitaryRelations.definition("qadir").loot = new String[]{"minecraft:leather", "minecraft:iron_ingot"};
        MilitaryRelations.definition("maharlika").loot = new String[]{"minecraft:fish", "minecraft:paper"};
        MilitaryRelations.definition("crossroads").loot = new String[]{"minecraft:gold_nugget", "minecraft:quartz", "minecraft:paper"};
        MilitaryRelations.definition("dunewatch").loot = new String[]{"minecraft:iron_ore", "minecraft:coal", "minecraft:bucket"};
        MilitaryRelations.definition("qadir").firearmClasses = new String[]{"ASSAULT_RIFLE", "SHOTGUN", "MACHINE_GUN"};
        MilitaryRelations.definition("maharlika").firearmClasses = new String[]{"ASSAULT_RIFLE", "SNIPER_RIFLE", "MACHINE_GUN"};
        MilitaryRelations.definition("qadir").troopSkillWeights = new int[]{42, 35, 16, 6, 1};
        MilitaryRelations.definition("maharlika").troopSkillWeights = new int[]{9, 52, 29, 8, 2};
        MilitaryRelations.definition("dunewatch").troopSkillWeights = new int[]{16, 55, 20, 7, 2};
        profile("independent", "Personal Holding", "A personal holding founded by an unaffiliated commander.",
                "A commander can govern a captured settlement under a personal charter or later bring it into a founded faction. Its people, street plan and inherited civic buildings record the founding homeland. The local garrison serves the current holder.",
                "independent", "Inherited buildings and removable charter signage", "Locally raised security and patrols", 0, 100, 0x384459, 0xE6D09B,
                new String[]{});
        MilitaryRelations.definition("independent").pledging = false;
        naming("maritime", "Hugh Owen Ellis Robin", "Nell Cora Jean Rose", "Keel Hawes Wren Penrose",
                "Thames Saltwick Breaker Tern", "Shire Sound Reach");
        naming("northline", "Otto Emil Jan Lukas", "Marta Klara Leonie Zora", "Weber Havel Novak Koller",
                "Steinberg Brunn Albensee Linden", "Canton March Valley");
        naming("dunewatch", "Flynn Angus Ned Darcy", "Tess Hazel Ruby Clare", "Cullen Ward Fraser Kelly",
                "Wattle Mulga Redgum Kestrel", "Shire Diggings Range");
        naming("maharlika", "Isagani Ren Paolo Haru", "Luz Aya Mari Tala", "Reyes Sato Ilagan Mori",
                "Baybay Talisay Amihan Kaito", "Islets Sound Coast");
        naming("crossroads", "Faris Saif Majid Rashid", "Hessa Salma Noura Maryam", "al-Nakhl al-Bahr al-Hajar al-Lulu",
                "Safir Najm Manara Jabal", "Emirate Estate District");
        naming("boreal", "Yuri Lev Ernst Viktor", "Vera Irina Anya Helga", "Volk Stein Kirov Kern",
                "Zarya Stahl Gorka Vostok", "Combine Sector Basin");
        naming("orkhon", "Renji Batu Akira Temur", "Sayo Altan Yui Nara", "Kuroda Bolor Araki Kishi",
                "Kita Khara Noyon Ulaan", "Banner Relay March");
        naming("insurgency", "Minh Duy Jian Bao", "Lan Linh Mei Thao", "Tran Wu Le Chen",
                "Hong Nam Thanh Dong", "Commune Basin Prefecture");
        naming("qadir", "Sami Rami Karim Zayd", "Iman Huda Lina Reem", "Darwish Najjar Haddad Nasser",
                "Safa Ain Wadi Jebel", "Valley Council Corridor");
        naming("free_company", "Grant Hank Miles Parker", "Jess Blair Erin Taylor", "Ford Hayes Carter Wells",
                "Union Summit Atlas Arrow", "Division Lease Franchise");
        naming("cinder_raiders", "Tusk Slag Brim Clast", "Coal Ash Flint Scoria", "Gatebrand Redtongs Brassjaw Kilnheart",
                "Pumice Sulphur Copper Obsidian", "Claim Furnace Shaft");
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

    static void relations(int version) {
        MilitaryRelations.setRelation("maritime", "maharlika", 65);
        MilitaryRelations.setRelation("maritime", "qadir", -50);
        MilitaryRelations.setRelation("northline", "maharlika", 66);
        MilitaryRelations.setRelation("northline", "qadir", -47);
        MilitaryRelations.setRelation("dunewatch", "maharlika", 70);
        MilitaryRelations.setRelation("dunewatch", "qadir", -52);
        MilitaryRelations.setRelation("maharlika", "crossroads", 63);
        MilitaryRelations.setRelation("maharlika", "boreal", -49);
        MilitaryRelations.setRelation("maharlika", "orkhon", 78);
        MilitaryRelations.setRelation("maharlika", "insurgency", -46);
        MilitaryRelations.setRelation("maharlika", "qadir", -42);
        MilitaryRelations.setRelation("maharlika", "free_company", 10);
        MilitaryRelations.setRelation("crossroads", "qadir", -100);
        MilitaryRelations.setRelation("boreal", "qadir", 38);
        MilitaryRelations.setRelation("orkhon", "qadir", 12);
        MilitaryRelations.setRelation("insurgency", "qadir", 66);
        MilitaryRelations.setRelation("qadir", "free_company", -76);
        if (version < 3) {
            previousRelations(version == 2);
            return;
        }

        MilitaryRelations.setRelation("maritime", "northline", 72);
        MilitaryRelations.setRelation("maritime", "dunewatch", 68);
        MilitaryRelations.setRelation("maritime", "crossroads", 64);
        MilitaryRelations.setRelation("maritime", "boreal", 27);
        MilitaryRelations.setRelation("maritime", "orkhon", -65);
        MilitaryRelations.setRelation("maritime", "insurgency", -80);
        MilitaryRelations.setRelation("maritime", "free_company", 82);

        MilitaryRelations.setRelation("northline", "dunewatch", 71);
        MilitaryRelations.setRelation("northline", "crossroads", 78);
        MilitaryRelations.setRelation("northline", "boreal", -95);
        MilitaryRelations.setRelation("northline", "orkhon", -55);
        MilitaryRelations.setRelation("northline", "insurgency", -60);
        MilitaryRelations.setRelation("northline", "free_company", 22);

        MilitaryRelations.setRelation("dunewatch", "crossroads", 62);
        MilitaryRelations.setRelation("dunewatch", "boreal", -55);
        MilitaryRelations.setRelation("dunewatch", "orkhon", -96);
        MilitaryRelations.setRelation("dunewatch", "insurgency", -42);
        MilitaryRelations.setRelation("dunewatch", "free_company", 15);


        MilitaryRelations.setRelation("crossroads", "boreal", -58);
        MilitaryRelations.setRelation("crossroads", "orkhon", -45);
        MilitaryRelations.setRelation("crossroads", "insurgency", -68);
        MilitaryRelations.setRelation("crossroads", "free_company", 45);

        MilitaryRelations.setRelation("boreal", "orkhon", 72);
        MilitaryRelations.setRelation("boreal", "insurgency", 81);
        MilitaryRelations.setRelation("boreal", "free_company", -48);

        MilitaryRelations.setRelation("orkhon", "insurgency", 31);
        MilitaryRelations.setRelation("orkhon", "free_company", 0);

        MilitaryRelations.setRelation("insurgency", "free_company", -92);

    }

    private static void previousRelations(boolean revised) {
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
