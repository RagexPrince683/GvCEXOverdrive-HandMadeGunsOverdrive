# Factions and Survival

GVC Overdrive uses the same faction, military account, and site records in ordinary Overworlds and authored maps. Explore roads, ruins, and installations to find services, equipment, and contracts. You can build a treasury by selling mined resources, delivering supplies, or fighting hostile troops. Traders display the services available at their station. Open **Quests** from Military or open the Universal Quest Engine journal and choose **Military Operations**.

## Civilizations

| ID | Civilization | Homeland and political economy | Uniforms, building style and sites |
| --- | --- | --- | --- |
| `maritime` | Maritime Defense Corps | Grain ports and ferries elected an Admiralty. Customs and shipyards finance expeditionary troops and new inland charters. | Navy, khaki and cream. Brick warehouses, concrete barracks, timber wharves, orchard farms, coastal stations and command districts. |
| `boreal` | Boreal Directorate | Taiga works councils pooled timber, ore and grain to maintain the winter road. Mechanized troops defend mines and rail grades. | Olive, charcoal, muted red and winter white. Heavy timber, brick workshops and stone footings. Charcoal farms, winter supply towns, works depots, frontier forts and headquarters. |
| `insurgency` | Insurgency | Remote villages share seed stores and workshops. Rotating councils resist river concessions and protect common land. | Earth red, canvas and muted olive with mixed clothing. Improvised stone, timber and roofed earthworks. Market commons, farms, tunnel compounds, fortified camps and redoubts. |
| `orkhon` | Orkhon Crown | Steppe relay riders carried wool and salt through mountain towns. Crown governors maintain regional courts, trade corridors and mobile garrisons. | Crimson, charcoal and gold. Terracotta, timber courts and stepped roofs. Relay stations, frontier camps, courts and a Crown fortress. |
| `northline` | Northline Confederation | Alpine valley delegates arbitrate trade and maintain common defence. Winter companies protect refuges and passes. | Slate, grey and white. High timber roofs and stone plinths. Lodges, lookout posts and relay forts. |
| `free_company` | Free Company | A guild of port veterans maintains contract yards and freight depots. Armourers and repair crews fund its security companies. | Ochre and charcoal. Steel-roofed workshops, contract yards, barracks, depots and offshore service platforms. |
| `crossroads` | Crossroads Cooperative | River markets elect their own stewards and pool road tolls. Grain, goods and watch patrols support neighbouring towns. | River green and cream. Brick, timber, courtyards and covered stalls. Boroughs, market towns, homesteads and coastal exchanges. |
| `dunewatch` | Dunewatch | Oasis councils ration water and fund escorts through trade in salt, glass and dye. | Ochre, brown and cream. Sandstone, shaded courts and flat roofs. Cisterns, trade stops, relay towers and road posts. |
| `cinder_raiders` | Cinder Raiders | Nether furnace captains opened breaches to seize surface fuel, water and metal. The companies raid by night. | Ash, dark iron, orange and crimson. Nether brick, obsidian, furnaces and portal frames. Breaches, foundries, scrapyards, roadblocks and fortified relays. |
| `independent` | Independent Charter | Unpledged commanders establish charters by claiming sites and develop local security through that infrastructure. | Custom charter colours on standards, the atlas and uniforms. Captured buildings keep the original civilization's materials. |

Temperate, snowy, dry, tropical, woodland, mountain, savanna and coastal uniforms use two local variants each. Charcoal and ember tones stay prominent on Cinder equipment. Civilian traders wear climate variants of work clothing. Faction arm patches retain the shared insignia. Terrain palettes affect roofs and construction where the underlying layout supports a climate variant. Forge biome tags supply the climate classification.

### Default diplomacy

Relations are symmetric. Positive scores are friendly. Scores of −40 or lower are hostile, and intermediate nonpositive scores are neutral. Cinder Raiders are always hostile to other factions. Player reputation stays separate. Maritime ports trade with Boreal and contest the Orkhon river routes. Dunewatch and the Crown contest the dryland wells.

| | Maritime | Boreal | Insurgency | Orkhon | Northline | Free Company | Crossroads | Dunewatch | Cinder | Charter |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| Maritime | 100 | ?25 | ?50 | ?30 | 30 | 30 | 35 | 0 | ?100 | 0 |
| Boreal | ?25 | 100 | 20 | ?60 | 25 | 0 | 0 | 0 | ?100 | 0 |
| Insurgency | ?50 | 20 | 100 | 0 | 0 | ?50 | 0 | 35 | ?100 | 0 |
| Orkhon | ?30 | ?60 | 0 | 100 | 0 | 15 | 0 | ?20 | ?100 | 0 |
| Northline | 30 | 25 | 0 | 0 | 100 | 0 | 75 | 20 | ?100 | 0 |
| Free Company | 30 | 0 | ?50 | 15 | 0 | 100 | 0 | 0 | ?100 | 0 |
| Crossroads | 35 | 0 | 0 | 0 | 75 | 0 | 100 | 65 | ?100 | 0 |
| Dunewatch | 0 | 0 | 35 | ?20 | 20 | 0 | 65 | 100 | ?100 | 0 |
| Cinder | ?100 | ?100 | ?100 | ?100 | ?100 | ?100 | ?100 | ?100 | 100 | ?100 |
| Charter | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | ?100 | 100 |

Port charters and Company contracts drive the conflict with the Insurgency. The Directorate and Crown fight over the winter road while the Crown and Dunewatch compete over dryland relays. Northline, Crossroads and Dunewatch favour protected commercial routes. Northline relies on defensive alliances. Independent patrols also consider their commander's personal standing.

Edit `config/gvc-military/factions.json` for lore, palettes, biome preferences, standing thresholds, equipment restrictions and faction weights. `Military.Occupation.factionRelations` accepts symmetric `faction,faction=score` overrides. Unit, site, quest and vehicle pools reference the canonical faction IDs above.

## Regional sites

The seed and nearby climate survey determine original civilizations on a curved regional grid. The save records region width and established regions. Its site registry supplies control from occupation, infrastructure value and time since capture. A single minor post contributes less than a garrison town or headquarters. A captured site can show a new owner while its original civilization and the region's main controller stay distinct.

The placement grid selects one candidate per cell. Placement checks a populated footprint, terrain, entrances, nearby occupations and known vanilla villages. Ordinary villages generate independently. Sites range from farms and provision markets to garrisons, depots, coastal facilities and regional headquarters. Use `Military.Regions` to set dimensions, region width, placement spacing and density, ordinary day and night activity, Cinder pressure, regional population and vehicle staffing. `noMansLandBiomeId` defaults to 88 for new configs. Saved configs keep their selected ID. GVCO checks the active registry and logs occupied or unavailable slots. Physical borders support Forge's byte biome storage and the short-array API exposed by EndlessIDs. `noMansLandHalfWidth` and `noMansLandPercent` tune the borders. The world-origin buffer keeps newly generated frontiers stable if the world spawn moves. `customNoMansLandProviders` defaults to off. When enabled, compatible custom providers receive biome IDs only where their stored biome agrees with their climate source, and keep their surface blocks. Territory, encounters and capture remain active when physical borders are disabled.

## Structure testing

Creative operators can select a **Structure Plan** from the GVCO item tab. Face the intended entrance, then right-click the approach to place the layout ahead of you. Sneak-right-click to place the occupied version. For an exact anchor and quarter-turn rotation, use `/militaryadmin structure preview <site> <x> <z> [0–3]` or `/militaryadmin structure live <site> <x> <z> [0–3]`. Both use the production layout and check the footprint. For offshore previews and tunnels, a deep flat preset gives the builder room for a basin or underground rooms.

Use `/militaryadmin structure showcase` in a flat test world to disable automatic GVCO sites and protect the geometry-only gallery from occupied placement. Preview placement omits occupation registration, beacons, traders, guards, and loot.

## Reputation on the HUD

Use Left and Right to cycle available factions, Up to select your pledged faction, and Down to toggle the card. All four bindings are in the GVCO controls category. Reputation gains and losses briefly appear as signed totals by faction below the meter. Orders are visible on units you command and troops of your pledged faction. Traders display their current faction and station role.

## Authored worlds

Use `regions.json` to overlay faction ownership preferences or suppress procedural sites in coordinate rectangles. Regions can set `pricePercent`, `garrisonPercent`, `equipment`, and `quests`. Site definitions can specify a `hierarchy` label and provide their own price and service pools. A `sites` entry schedules a fixed definition at an anchor when its footprint chunks populate. A rotation of 0 through 3 selects quarter turns. A missing faction uses the definition's initial owner. An empty faction creates an unclaimed site. To place in an already populated map, call `MilitarySites.placeAuthored(World, String site, String faction, int x, int z, int rotation)` from the server thread. A non-null result is the registered `Occupation`. The method only places on loaded, admissible terrain. Existing beacon administrators can use `/militaryadmin occupy` to transfer a nearby registered site. The `MilitarySites.regionalFactions(World, int x, int z)` query returns two faction IDs in priority order, with an empty ID indicating unclaimed influence.

```json
{
  "regions": [
    {"dimension":0,"minX":-800,"minZ":-800,"maxX":800,"maxZ":800,"faction":"maritime","procedural":false}
  ],
  "sites": [
    {"dimension":0,"site":"corps_barracks","faction":"maritime","x":400,"z":128,"rotation":1}
  ]
}
```

This overhaul is intended for fresh world and configuration directories. Save and restart persistence applies to worlds created by this version. Client and server need matching GVC Overdrive and Handmade Guns Overdrive builds. MCHeli is optional.

### Regional infrastructure and quests

Waystations and local works use a separate four-chunk grid. Functional installations use the eight-chunk installation grid, with frontier sectors giving defensive layouts more weight. Major towns and Cinder citadels use a separate thirty-chunk grid. Nearby small sites receive a development bonus around planned town centers. Paths connect eligible same-faction sites as their terrain becomes available. Large layouts wait for the site and adjacent decoration chunks to populate.

Major towns have quartermaster, contract, weapons, ammunition, resources, general goods, and recruitment stations. Recruitment and quartermaster services also expose the existing eligible vehicle purchases. Cinder citadels have their own garrisons and depots. Use the Military.Regions settings to tune town spacing, each candidate tier, local population pressure, and manpower recovery.

Maritime, Boreal, Orkhon and Free Company regions can generate rare cities on the major-town grid in ordinary Overworld worlds. Smaller paved quarters can appear on the installation grid. Cities use faction-specific combinations of apartments, markets, offices, industrial yards and administrative buildings. Streets share the regional road network, and lit stairwells connect the floors and roofs of taller buildings. Cities support up to 24 resident slots and smaller quarters start with 12 at default settings. Both draw from the regional civilian budget. Conquest changes the occupying faction and services through the usual site rules. Buildings retain the founding civilization's layout.

Edit `config/gvc-military/urban-sites.json` to tune urban candidate weights, climates, and services. Districts survey all loaded footprint columns once a candidate is ready, grade their street grid, and leave terrain-provider buildings in place when the survey finds a non-natural surface. They use GVCO and vanilla materials with no Lost Cities dependency.

Roadside and settled populations share the regional cap. Local density constrains encounters even when the regional reserve has capacity. Default natural vanilla monster spawning is suppressed in the Overworld. Wildlife, scripted spawns, dungeon spawners, and other dimensions follow their existing rules. Set world.cfg_noVanillaMob to false to restore natural vanilla hostiles.

No Man's Land has sparse vegetation, damaged soil, craters, and occupied earthworks. Each side builds on its own side of the border. Separate opposing patrols can encounter one another in the same contested strip. New occupied sites deploy their configured defenders during placement. The normal reinforcement system takes over as personnel are lost. Cinder Marches appear inside founding Cinder territory, with a blend toward hostile borders. The physical biomes check their configurable IDs against the active registry and use supported chunk biome storage. When available, UAB supplies blackstone, basalt, and magma. Ordinary terrain uses the full surface treatment. Third-party providers keep their terrain by default, with optional biome labeling where compatible. Changing faction ownership leaves physical terrain in place. New urban approaches can rise or descend with the terrain, and some founding factions can use a paved district when their city footprint is unsuitable.

With MCHeli Overdrive enabled, regional encounters can dispatch crewed ground patrols away from settlements. Ordinary and Cinder frequencies are controlled by `vehiclePatrolPercent` and `cinderVehiclePatrolPercent`. Natural patrols use regional manpower and a persisted deployment timer. Cinder has more manpower in its founding regions and can park a second combat vehicle at a citadel. Site vehicles can use exterior parking if their normal bay is blocked.

### NPC voices

`Military.NpcSound.volume` scales NPC voices. Set it to zero to mute them. `ambientIntervalTicks` sets the typical interval per NPC, with randomized spacing and a local crowd limit. Set it to zero to disable idle vocals while keeping hurt and death reactions. Voice selection follows the NPC's appearance and keeps a stable pitch for each individual. Use the Friendly Creatures sound slider to adjust the client mix.

The voice assets are trimmed mono recordings and performed reactions. [NPC voice credits](../../GVC/src/main/resources/assets/gvcmob/sounds/npc/CREDITS.md)

### Military operations

A gold exclamation mark signals an available contract and a green check signals a report or delivery. Speak to the issuer, choose an assignment, and accept it from the briefing. Return to that issuer when the contract is ready and choose the report option to settle payment. If the issuer moves, your marker follows its last known coordinates until it can be updated. When the contract is accepted, UQE can automatically track its first objective if you have no active primary quest.

Your first GVCO interaction opens the training introduction. Begin or skip training, or revisit the introduction from **Military Operations > Training**. Chapters advance when their gameplay requirements are met and can be skipped or replayed in the journal. The campaign recognizes an eligible capture of a regional hub through the normal siege rules.

Open **Military Operations** from the GVCO menu to review active and retained contracts. The tracking action stays at the top of the selected quest. Stopping tracking clears its HUD objectives and navigation markers while the contract remains in your journal. The **Achievements** tab shows completed and upcoming milestones from GVCO's campaign records in one dependency graph. Achievement notifications and sound are in **HUD Settings**.

Use `config/gvc-military/quests.json` to configure `enabled`, `notifications`, `maxActive`, `searchRadius`, `discoveryRadius`, `offerRefreshDays`, `providerRecoveryTicks`, `providerPercent`, and `roleProviderPercent`. After successful completion, `giverOfferCooldownTicks` temporarily pauses new offers from that giver for that player. The default is 24,000 world ticks and zero disables it. Each definition can specify `weight`, faction and role lists, reputation and allegiance gates, duration and cooldown in world ticks, item and quantity, reward values and `retention`. Supported retention values are `FULL`, `SUMMARY`, `TEMPORARY`, `STATISTICS` and `DISCARD`. Set `tutorials` to control training offers and `markers` to control default marker visibility. UQE's Tracker settings control automatic tracking, world badges, map markers and notification placement. Existing configuration files can omit the new fields and inherit their defaults.

### Civilians and conversation

Major towns can support 16 residents by default. Farms, lodges, markets and supply settlements have smaller groups. Forward bases and depots may have one adult worker. Civilian population, arrivals and replacement use the `civilianPopulationPercent`, `civilianRegionCap`, `civilianArrivalTicks` and `civilianReplacementTicks` settings under `military.regions`. These settings use settlement resident slots and leave military manpower available for patrols and reinforcement. Civilians travel between safe local destinations and look for shelter during danger or after dark. Their appearance reflects the town's culture and climate.

Faces, clothing and headgear vary by person, faction and assignment. Adult female civilians, military personnel and traders use a shaped torso with the same fabric and workwear as their outfit. Children keep their own shorter body model. Equipped chest armor takes precedence over a soldier's clothing profile.

NPC clothing textures use independent limb UVs and raised garment layers. Older 64×32 uniform textures and legacy civilian sheets still mirror a limb when its separate texture is missing. Skin tone, face, hair, eyes and compatible wardrobe details are selected from persistent NPC identity and synchronized to observers.

Civilian outfits vary with the founding culture, local biome, occupation and age. Coastal residents can wear harbor knits and raincoats, while desert residents have vented tunics and cold settlements use heavier layers and scarves. Farmers, mechanics and market workers have their own work clothes. General goods and resource merchants draw from the local civilian wardrobe. Adult female civilians use four layered Minecraft hairstyles, with compact cuts for women serving in military units.

Right-click to talk to a civilian or soldier. Sneak-right-click to talk without opening a trader's services or an eligible contract. Unpledged soldiers who can be mobilized retain their existing mobilization interaction. Conversations use player standing, faction, occupation, the location and available quests. Server owners can edit `gvc-military/dialogue.json` to choose the translation keys used by each pool. Keys can address a generic context, a role and context, or a faction with an optional role and context. Put the corresponding translations under `gvc.dialogue` in a resource pack. The `talkCooldownTicks` setting limits chat per visitor.

New trench networks survey both entrances and the floor of every connected corridor. They follow local contours with at most one block of rise per step, limit excavation and reinforce the bank along cut corridors. If the footprint crosses an abrupt cliff or lacks a walkable approach, generation can try a different entrance rotation or reject the site.

## Exploration spoils

Supply barrels hold household supplies, tools, trade materials, or industrial stock according to their location. Safes in offices and command rooms favor currency and valuables. Ammo crates in barracks, armories, and depots use the founding garrison's HMG weapon presets for magazines. Major military armories can also contain the registered reload supplies for weapons on the faction's MCHeli vehicles.

Small posts usually have a single cache. Towns, cities, and major military sites distribute supplies across their buildings. Check accessible upper floors in cities and command buildings. The main cache uses the full tier roll count. Additional containers use about half that count and weight their contents by room purpose. The rare vehicle setting rolls once per eligible major installation, using its main stockpile. A fortress can host civilians and still use military stockpiles.

All three blocks are craftable 27-slot inventories. Player-placed blocks start empty and drop their contents when broken. Exploring, capturing, unloading, and restarting a site preserve its existing inventory. Sites generated before the update retain their original loot chests.

Hostile NPCs can drop coins, a weapon they were carrying, compatible magazines, and faction or role supplies. Site replacements share a cooldown for salvage.

| `Military.Loot` setting | Default |
| --- | ---: |
| `civilianRolls` | 4, plus 3 in large settlements |
| `militaryRolls` | 5 |
| `strongholdRolls` | 8 |
| `coinWeight`, `supplyWeight`, `equipmentWeight` | 4, 7, 3 |
| `maximumSupplyQuantity` | 6, doubled for major military armories and their main stockpile |
| `majorSiteVehicleChancePerThousand` | 12 |

The existing `Military.Economy` settings `hostileCoinDrop`, `weaponLootPercent`, `ammunitionLootPercent`, `supplyLootPercent`, and `reinforcementLootCooldownTicks` control NPC salvage. Faction loot definitions and personnel presets supply the faction-specific entries.
