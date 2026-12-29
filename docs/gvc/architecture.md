# Settlement architecture and construction

The [landmark frame handoff](landmark-frames.md) defines coverage for thin supports, shutters, head plates and complex openings in district programs.

Use the [procedural architecture standard and staged implementation plan](architecture-adaptation.md) when adapting reference geometry, glazing, roof edges or district reservations.

GVC Overdrive 1.6.0 generates new regional settlements as districts connected by streets and paths. A district can contain attached street fronts, apartment courts, institutions and public space, industrial bays, farmyards, military accommodation, or a waterfront or aviation facility. Districts share one settlement identity and occupation record.

[Native parts, measured street sections and offline inspection](../../tools/architecture-preview/README.md)
cover the version 6 district generator. Version 6 plans use a shared architectural finish catalog, recessed glazing,
roof components and measured infill sections. Existing plan records keep their generation version.

## District generation 9

See the [site authoring and placement guide](architecture-sites.md) for current compiled parcels, the capability schedule, protected space and old saves. The procedural building descriptions below apply to retained programs and historical records. The catalog examples exercise the backend and are temporary content for new districts.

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
| Dunewatch | Compact courtyards, flat roofs, light masonry and denser market and housing frontages. |
| Crossroads | Commercial streets, galleries, warehouses and freight, with connected agricultural outskirts. |
| Insurgency | Regional homes and infill, farm and workshop reuse, with more compact military facilities. |
| Free Company | Concrete and framed structures, work yards, freight blocks and practical accommodation. |
| Cinder Raiders | Nether-brick and obsidian fortifications, deep openings, bastion wings, works and barracks. No normal Cinder civilian or trade program. |

Climate conditions affect terrain work, vegetation and selected roof treatments independently of the founding culture. Captured settlements keep their original plans and buildings.
See [architecture references](architecture-references.md) for the precedents that informed the original construction rules.

## Architecture creative tab

The tab contains seven construction entries and 28 furniture designs across domestic, household, civic, service, workshop and outdoor families. All items have survival recipes. Place furniture facing its intended side, then break it normally to retain the form. Furniture uses shaped collision and chunk meshes, with no ticking state or tile entity. Decorative sinks, cots, appliances and radios express room function. Existing beds, shops and service markers retain their normal gameplay.

- **Materials** use asphalt, plaster, ceramic floors, roof tile, roof stairs, tent canvas and sloped canvas. Roads, yards and runways use plain asphalt. The retired centerline metadata also displays plain asphalt in existing worlds. Dedicated crosswalk and helipad markings retain their textures.
- **Household** includes the chair, dining table, sofa, dresser, sink, range, refrigerator and toilet.
- **Civic and service** includes the reception desk, display shelves, blackboard, writing desk, field cot, treatment cot, medical cabinet and radio console.
- **Works and street** includes the tool bench, pallet, drum, freight rack, bench, planter, notice board and bollard. The shop compressor, roller table, exhaust hood and electrical cabinet draw on the readable machinery forms in Ragex’s Nuclear Tech. GVCO uses original, static models for these fixtures.

## Existing worlds and construction

New plans use a versioned record in `gvco_modular_settlements.dat`. It stores districts, roads, parcel programs, local levels, and terrain rules, plus terrain samples and completed chunk slices while needed. World generation and chunk reloads supply terrain without forcing neighboring chunks to load. Construction uses a server-tick budget and writes only in the loaded chunk slice. Construction can resume after restart or during later exploration as the remaining surveyed chunks become available.

Unfinished legacy plans use their recorded component library. Existing occupation and capture data, services, vehicles, footprints and homeland remain in the existing settlement and faction systems. New plans protect registered settlements, authored exclusions and previously populated chunks encountered during surveying. Old buildings are left in place.

The ordinary paved runway reserves 27 × 104 blocks. The fixed-wing hangar opening provides 22 clear blocks across and nine high in the standard design. Those dimensions reflect the installed MCHeli J-11B bounding boxes. Ground bay dimensions and service-road widths account for the Stryker and HEMTT hull references. Actual movement depends on the vehicle and local terrain. Berths fit small boats first, with deeper water required for naval and industrial programs. Site deployment uses native vehicle collision checks.

See the [generation settings and preview commands](military.md#generation-settings-and-diagnostics).

## Entrance bays and neighboring openings

Design the entrance with the room, threshold, upper axes, neighboring openings and public approach. Establish the role from the settlement's own references. A ceremonial approach can support a deep arch and a tall glazed head over paired leaves. A residential hall needs an address and a readable landing. Let a shop share its timber fascia with the display and keep the court entrance subordinate. Preserve deliberate irregularity.

A two-block Minecraft leaf fixes the moving part. Choose the visible head height and depth from the complete bay. Budget jambs, the intervening wall, glass, window hood, sign, string course and canopy as a group. Move or reduce neighboring lights before the room plan is sealed when trim cannot return cleanly. Use a flush stop, thin leaf or half course where another full block would crowd the path. Check both the straight and turning approach with street equipment in place. Compare matched player-height frontal and oblique views with the entire elevation at mid-building height. Reject a merged surround even when both openings pass clearance. Apply the Structure Kit entrance standard and GVC adaptation chapter to offline exemplars before approval.
