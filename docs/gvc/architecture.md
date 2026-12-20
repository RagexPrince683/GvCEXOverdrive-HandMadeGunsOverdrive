# Settlement architecture and construction

GVC Overdrive generates new regional settlements as districts connected by streets and paths. A district can contain attached street fronts, housing, institutions and public space, industrial bays, farmyards, military accommodation, or a waterfront or aviation facility. Districts share one settlement identity and occupation record.

## Geography and settlement programs

The planner samples distance to the edges of the original faction regions, including warped boundaries and adjacent land. Land boundaries between founding cultures and unclaimed land favor fortified positions and smaller settlements. Interior development favors towns, cities and institutions. Open-water edges can support waterfront programs. A waterfront must connect a dry approach to usable water. Airfields must fit a level strip and a connected hangar and apron. Failed coastal and aviation surveys select an inland or permanent-base program. Unclaimed land and remote locations retain some abandoned development.

Roads and district blocks reserve land before buildings receive their parcels. Large blocks can have a loop around their service side, attached frontages with rear walks, or homes grouped around shared green space. Institutions and industrial facilities place larger programs around accessible front courts and loading aprons. Farm settlements reserve fields with drainage and access beside their work buildings.

Surveyed cuts and fills extend into the immediate surroundings of developed parcels. The generator blends these banks back into the original slope and adds masonry where a steep edge needs retaining. Airport plans can select a runway grade above or below the settlement's street datum and connect it with a graded taxi approach. Their immediate flight surfaces and shoulders clear conflicting vegetation. Waterfronts can cut a short low bank or deepen shallow beds where the surveyed berth opens into naturally navigable water.

## Building programs

| Program | Rooms and exterior |
| --- | --- |
| Housing and lodging | Detached houses and farmhouses, narrow attached addresses, mixed-use buildings, inns, apartment houses and towers. Central and side circulation separate dwelling units from entrances and stairs. |
| Commercial | Street-facing shops and food service, lodge arrivals, market halls, ground-floor mixed-use suites, offices and working waterfront trade. |
| Civic | School rooms and side corridors, clinic and hospital reception and care, libraries and offices, town halls and civic courts. The room program determines the wing layout and entrance. |
| Industry and farming | Wide bays, raised and repeated roof profiles, open service aprons, workshops, barns, glass growing houses and workable plots. |
| Installations and fieldworks | Barracks and service quarters, command buildings, tents and dugouts, road posts, armories, vehicle yards, hangars and hardstands. |
| Air and waterfront | Common-grade pavement and unobstructed openings for aviation. Piers, quay walks and supporting programs use the surveyed shoreline and depth. |

## Founding cultures

| Culture | Development and form |
| --- | --- |
| Maritime | Brick street fronts, attached mixed-use addresses, service alleys and higher waterfront and warehouse weights. |
| Boreal Directorate | Apartment courts and housing slabs, shared green space and stronger industrial and institutional development. |
| Northline | Smaller town programs, pitched timber housing, planted parcels and lower tower weights. |
| Orkhon Crown | Axial civic approaches, formal forecourts and tiered hall roofs alongside courtyard housing, steppe farms and contemporary buildings. |
| Dunewatch | Low veranda houses, offset workshops and raised entries, with compact terraces and markets on tighter parcels. |
| Crossroads | Commercial streets, galleries, warehouses and freight, with connected agricultural outskirts. |
| Insurgency | Regional homes and infill, farm and workshop reuse, with more compact military facilities. |
| Free Company | Offices and concessions linked to freight yards, framed works and staff quarters. Corporate city-tier development requires completed work facilities and quarters. |
| Cinder Raiders | Nether-brick and obsidian fortifications, deep openings, bastion wings, works and barracks. No normal Cinder civilian or trade program. |

Climate conditions affect terrain work and vegetation independently of the founding culture. Captured settlements keep their original plans and buildings.

The development profiles `azhar`, `qadir`, `liansheng`, and `maharlika` are available for configured factions through `Military.Settlements.Development.profileAliases`. They add architecture profiles without registering new political factions. Azhar uses inward courts and terraces. Qadir uses narrower approaches, setbacks and terraced halls. Liansheng includes tiled halls and institutional masonry blocks. Maharlika uses raised lightweight houses and masonry street fronts. The distinction between Azhar and Qadir is an authored design drawn from shared local precedents.
See [architecture references](architecture-references.md) for the precedents that informed the original construction rules.

## Architecture creative tab

The tab contains seven construction entries and 28 furniture designs across domestic, household, civic, service, workshop and outdoor families. All items have survival recipes. Place furniture facing its intended side, then break it normally to retain the form. Furniture uses shaped collision and chunk meshes, with no ticking state or tile entity. Decorative sinks, cots, appliances and radios express room function. Existing beds, shops and service markers retain their normal gameplay.

- **Materials** use asphalt, plaster, ceramic floors, roof tile, roof stairs, tent canvas and sloped canvas. Roads, yards and runways use plain asphalt. The retired centerline metadata also displays plain asphalt in existing worlds. Dedicated crosswalk and helipad markings retain their textures.
- **Household** includes the chair, dining table, sofa, dresser, sink, range, refrigerator and toilet.
- **Civic and service** includes the reception desk, display shelves, blackboard, writing desk, field cot, treatment cot, medical cabinet and radio console.
- **Works and street** includes the tool bench, pallet, drum, freight rack, bench, planter, notice board and bollard. The shop compressor, roller table, exhaust hood and electrical cabinet draw on the readable machinery forms in Ragex’s Nuclear Tech. GVCO uses original, static models for these fixtures.

## Existing worlds and construction

New plans use a versioned record in `gvco_modular_settlements.dat`. It stores districts, roads, parcel programs, local levels, and terrain rules, plus terrain samples and completed chunk slices while needed. World generation and chunk reloads supply terrain without forcing neighboring chunks to load. Construction uses a server-tick budget and writes only in the loaded chunk slice. Construction can resume after restart or during later exploration as the remaining surveyed chunks become available.

District plan version 6 uses the refined parcel renderer. Earlier unfinished district plans use the renderer that built their existing slices. New plans protect registered settlements, authored exclusions and previously populated chunks encountered during surveying. The founding profile and the availability of optional UAB concrete are recorded when a new plan starts. The renderer uses Forge registry lookup for UAB and uses GVCO materials on installations without it.

The ordinary paved runway reserves 27 × 104 blocks. The fixed-wing hangar opening provides 22 clear blocks across and nine high in the standard design. Those dimensions reflect the installed MCHeli J-11B bounding boxes. Ground bay dimensions and service-road widths account for the Stryker and HEMTT hull references. Actual movement depends on the vehicle and local terrain. Berths fit small boats first, with deeper water required for naval and industrial programs. Site deployment uses native vehicle collision checks.

See the [generation settings and preview commands](military.md#generation-settings-and-diagnostics).
Run the [standalone architectural preview harness](../../tools/architecture-preview/README.md) to compare exterior, roof and interior views without starting Minecraft.
