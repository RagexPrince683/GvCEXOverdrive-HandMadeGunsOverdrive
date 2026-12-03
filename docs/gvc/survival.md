# Factions and Survival

GVC Overdrive uses the same faction, military account, and site records in ordinary Overworlds and authored maps. Explore roads, ruins, and installations to find services, equipment, and contracts. You can build a treasury by selling mined resources, delivering supplies, or fighting hostile troops. Traders display the services available at their station. The **Quests** tab in the military interface shows your active work wherever you are.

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

Relations are symmetric. Scores of 65 or higher mean allied. Positive scores below 65 mean friendly. Zero means neutral. Scores from ?1 to ?39 mean rivalry. Scores of ?40 or lower mean hostility. The Cinder Raiders always have ?100 against other factions. Player standing is separate and starts at zero with the Insurgency. Cinder standing is permanently hostile.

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
