# GVCO faction design

Phase 5A.1. The names and IDs below describe the predefined roster. The building specifications guide the next architectural pass. Use reference IDs in `Military ref/_index/master_index.csv` or the [Phase 5A library guide](architecture-references.md). The proposed buildings use materials and shapes available to Minecraft 1.7.10.

[High-resolution heraldry comparison](faction-insignias.png) · [Icons at actual game size](faction-icons-game-size.png) · [Editable SVG artboards](faction-art/)

![Full faction heraldry comparison](faction-insignias.png)

## Shared history

Years are relative to the Broken Gate expedition.

| Year | Event | Consequence |
| --- | --- | --- |
| −142 | Grain ports, upland commons and ferry towns join the Tideward Union. They share shipyards, and freight bearing the stepped bridge mark can use any charter landing. | Maritime, the Insurgency and the Free Company inherit roads, workshops and variations of the same mark. |
| −113 | The inland Relay Empire’s elected war leader makes the relay command hereditary. A succession war splits the southern relay network. | The Orkhon Crown keeps the steppe road and the court towns. Its southern garrisons lose their supply routes. |
| −97 | Water trusts break with the Crown after requisitions drain reserve cisterns. Valley towns ratify the Pass Covenant after the Crown withdraws its toll garrisons. | Dunewatch controls the wells. Northline guarantees the high passes under its own laws. The Crown still claims the southern relay stations. |
| −79 | Following major floods, Crossroads grain stewards buy out ferrymen’s tolls and establish a mutual levee and granary charter. Island and wetland towns later join. | The cooperative can supply both Northline and Dunewatch and survives by keeping freight moving through rival jurisdictions. |
| −53 | The Enclosure Acts assign commons and quarries as collateral for Union port debt. Inland assemblies revolt. The Admiralty keeps the fleet, and the wartime depot guild becomes the Free Company. | Maritime claims the concessions. The Insurgency holds the commons. The Company supplies both the Admiralty and selected foreign clients and fights the assemblies over depot leases. |
| −40 | The Three Closed Winters bind the northern works councils together. Their agreement to export timber and buy salt from the ports keeps the railway open. | Boreal and Maritime maintain trade despite conflicts elsewhere. The Crown disputes the timber concessions and railway extensions. |
| −23 | The Railway Security Board takes power during a strike and turns emergency work permits into a permanent system. Northline closes its valleys to Board patrols. | In new campaigns, railway survey and policing disputes become open war with Northline. Crossroads still sells food to both sides. |
| 0 | Pigman prospectors open the Broken Gate. Nether bastions finance an expedition for timber, water and metal. | Cinder captains establish Overworld depots and fortify portal approaches. Their raids interrupt every surface power’s trade. |

Maritime and Free Company both protect trade, but the elected Admiralty governs ports and projects charter authority while a shareholder guild runs militarized freight property. The Insurgency draws its legitimacy from an anti-enclosure revolution, while the Crossroads Cooperative protects trade through elected market and waterway councils. Boreal coerces labour and seeks rail corridors. Northline defends the autonomy of mountain towns. Dunewatch shares relay ancestry with Orkhon and rejects its hereditary claim in favour of water trusts. Cinder remains the sole permanently hostile predefined power.

## New campaign diplomacy

Scores are symmetric. War begins at −40 and alliance at +60. Zero is the default. The remaining scores cover commercial ties, cooperation and disputes. Personal Holdings participate through the holder’s actions. Cinder is permanently hostile to every other power, including player factions and Personal Holdings.

| | MDC | INS | FC | CR | DW | NL | BD | OC |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| Maritime Defense Corps | — | −50 | +30 | +35 | +15 | +30 | +25 | −55 |
| Insurgency | −50 | — | −50 | +30 | +35 | 0 | +20 | 0 |
| Free Company | +30 | −50 | — | −25 | 0 | 0 | −20 | +15 |
| Crossroads Cooperative | +35 | +30 | −25 | — | +65 | +75 | +20 | 0 |
| Dunewatch | +15 | +35 | 0 | +65 | — | +20 | 0 | −50 |
| Northline Confederation | +30 | 0 | 0 | +75 | +20 | — | −45 | 0 |
| Boreal Directorate | +25 | +20 | −20 | +20 | 0 | −45 | — | −60 |
| Orkhon Crown | −55 | 0 | +15 | 0 | −50 | 0 | −60 | — |

Existing campaigns with military economy data retain their previous default matrix, including Boreal–Northline +25. Server-configured scores and saved diplomacy retain precedence. The four new-campaign changes describe Boreal–Northline border war, the Company’s dispute over Crossroads tolls, Boreal’s exclusion of corporate depot guards, and Maritime’s trade with Dunewatch. Civilian policies below use the game settings `DISALLOWED`, `ALLOWED` and `ENCOURAGED`. Permitting a player action and authorizing soldiers to target civilians are distinct rules in GVCO.

## Biomes and homeland scale

**P** is preferred. **S** is permitted secondary terrain. **—** is unsuitable for natural generation by that faction. **X** is explicitly excluded from all natural homelands. A region scores its center and surrounding samples, and a natural site must pass the local climate gate before its own site template and terrain checks. Authored faction overrides remain authoritative. A suitable alternate can use a local pocket when the founding choice cannot use that climate. The rules govern new generation. Conquest and occupation use the existing territorial authority.

| Faction | Plains | Forest | Taiga | Snow | Highlands | Desert | Savanna | Badlands | Jungle | Wetlands | Coast / islands | Open water / channels | Wilderness / Nether / End |
| --- | :-: | :-: | :-: | :-: | :-: | :-: | :-: | :-: | :-: | :-: | :-: | :-: | :-: |
| Maritime Defense Corps | P | S | — | — | S | — | — | — | — | — | P | X | X |
| Insurgency | S | S | — | — | P | — | S | — | — | P | — | X | X |
| Free Company | P | S | — | — | S | — | — | — | — | — | P | X | X |
| Crossroads Cooperative | S | P | — | — | — | — | S | — | P | P | S | X | X |
| Dunewatch | S | — | — | — | S | P | P | P | — | — | — | X | X |
| Northline Confederation | — | S | S | P | P | — | — | — | — | — | — | X | X |
| Boreal Directorate | — | S | P | P | S | — | — | — | — | — | — | X | X |
| Orkhon Crown | P | — | — | — | S | — | P | S | — | — | — | X | X |
| Cinder Raiders | S | S | S | S | P | P | S | P | S | S | S | X | X |
| Personal Holding | — | — | — | — | — | — | — | — | — | — | — | X | X |

Shoreline orientation and actual buildable waterfront plots are separate from the biome profile. Dry beaches and habitable islands can host ordinary settlements. A port commonwealth can place inland stores and towns. Free Company offshore rigs are a distinct installation path near land. Extreme grades, deep water, unavailable terrain and hostile No Man’s Land remain meaningful limits. Forge biome tags classify modded terrain before the temperature and rainfall fallback. The Nether origin of Cinder does not generate ordinary modular homelands in the Nether.

The default homeland is **36 chunks, or 576 blocks**, on each side before the existing boundary warp. Phase 5 used 48 chunks or 768 blocks. The new region occupies about **56% of the old area**. Phase 5’s dedicated natural survey registered 127 modular sites across three pregeneration areas and player exploration. With the 8-chunk installation grid, 4-chunk minor grid and 30-chunk town grid, a nominal 36-chunk homeland gets about 19 installation, 62 minor and 1 town candidate before spacing, biome, frontier and terrain rejection. Some regions have several viable settlements while less suitable ones can stay sparse. Candidate chances, minimum spacing, site influence radii and faction reach multipliers keep their existing values. New regions can meet or cut across the outer edge of saved homelands. Saved areas retain their original grid, defenses and recorded ownership.

## Architecture comparison

| Faction | Shape at a distance | Layout cue | Military landmark |
| --- | --- | --- | --- |
| Maritime | Stepped brick blocks over double-height bases | Freight grid opening onto the quay | Twin-wing yard headquarters |
| Insurgency | Half-storey terraces and reused quarry walls | Footpaths branching from a commons | Recessed trench and canopy yard |
| Free Company | Deep repeated shed bays behind blank walls | Fenced freight loop with a separate civilian frontage | Long inspection canopy |
| Crossroads | Raised galleries and narrow roof ridges | Levees and crossing bridges | Open utility and flood stores |
| Dunewatch | Flat courtyard blocks behind tapering gates | Streets bend around the public cistern | Sunken water court and raised watch gate |
| Northline | Clustered steep gables on stepped plinths | Switchbacks, staggered terraces and shared greens | Pass gate over a stone gallery |
| Boreal | Long slabs over a heavy railway and foundry base | Parallel rail, service and housing strips | Sawtooth heavy depot and tower |
| Orkhon | Tiered roofs and sequential walled courts | Axial relay gates and saddle terraces | Three-stage gate and taller command hall |
| Cinder | Tall black bastion buttresses and suspended galleries | Portal or furnace core behind layered walls | Crowned hog gate and gantry |
| Personal Holding | Inherited homeland silhouette | Existing lanes with local charter signage | Detachable standard beside the existing marker |

## Faction profiles

### Maritime Defense Corps · `maritime`

The elected Admiralty balances shipyard voters, merchant charters and inland concessions. Its objective is reliable freight and control of profitable approaches. Commonwealth and North American traditions inform naval logistics and professional combined arms. The Corps uses Western transports and support vehicles such as `growler` and `hemtt`. It buys Boreal timber, contracts Free Company escorts, works with Crossroads and Northline, and contests river rights with Orkhon and the Insurgency. Civilian policy is **prohibited**. Homeland weight is 13, operational reach is 120%.

- **Civilian.** Narrow brick row houses on long lots use alternating bay windows and ashlar shopfronts. Apartment blocks step back over two-storey bases. Clinics and council offices flank a public forecourt with side entries. Inside, use a shop or ticket counter on the street with a separate stair to flats or offices.
- **Military.** Facing barracks sit along a planted service street. A taller headquarters links two lower wings. Put rectangular motor bays and barrel-roof hangars behind a freight court. At real coastline sites, provide metal loading cranes, a timber quay and sheds broadside to it. Inland, use an equivalent rail or wagon court.
- **Planning and materials.** An arterial freight grid connects terraces, a marked civic square, brick warehouses and outlying grain fields. Let working docks project independently of the street grid. Use brick, stone brick, oak, iron bars and glass panes. Recess upper floors, mark warehouse bays with numbers, and hang a dock lantern and flag at the customs gate.
- **Heraldry and references.** A rope roundel and Guardian anchor share the old Union stair bridge with the port ensign. Use #3378 for stepped towers, #3394 for residential setbacks, #3379 for the command wing, #3382 for the barracks street and #3426 for the quay.

### Insurgency · `insurgency`

The revolutionary commons assemblies elect rotating delegates. Companies fight for access to seized land and commons, with local guides and supply concealment. Cold War surplus and civilian technicals such as `toyota_dshk` and `uaz_kpvt` suit their mobile organization. Dunewatch and Crossroads buy goods from the assemblies. Maritime and the Company claim incompatible deeds. Civilian policy is **prohibited**. Homeland weight is 10, operational reach is 65%.

- **Civilian.** Fit L-shaped stone homes to cut slopes. Alternate half-gables, repaired flat roofs and recessed shutters. Convert long quarry stores into upper-floor flats over small shops, with common stairs at the ends. Seat an assembly under an open canopy and keep the seed bins and repair stalls immediately behind it.
- **Military.** Reuse workshops as vehicle shelters with offset awnings. Put sleeping, aid and supply tents in separated ledges. Headquarters occupies the deep side of a reclaimed yard. Frontline positions connect shallow approach cuts with low block roofs. Use dispersed clearings for aircraft support and riverside boat landings where terrain allows.
- **Planning and materials.** Narrow branching paths follow contours and connect a commons, allotments and quarry gate. In wetlands use short timber causeways. Use cobble, earth, dark oak, gravel and wool over old brick. Leave staggered setbacks and repair scars. Place hand-painted waymarkers, low oil lights and removable flags above gates.
- **Heraldry and references.** The broken Minecraft stair bridge keeps the Union inheritance and pairs with the iron pick and open chain. Use #3386 for asymmetrical homes, #8 for low recessed defenses, #3407 for a shared yard and #1118 for the relationship between courts and a village edge.

### Free Company · `free_company`

Depot shareholders appoint chapter commanders. The guild sells repairs, recruits skilled crews and asserts road rights over the towns it leases. Corporate and European military logistics influence regular maintenance, mobile security and a paid reserve. Western freight and utility stock includes `g250-wolf` and `m1083a1p2_fmtv`. Maritime and Orkhon buy services. Crossroads contests toll rights, Boreal blocks private depot patrols, and the Company fights the assemblies. Civilian policy is **permitted**. Homeland weight is 10, operational reach is 100%.

- **Civilian.** Make low crew cottages, bolt-on mudrooms and narrow barrack-derived lease flats with repetitive windows. Put counters and canteens under one covered commercial walk. The chapter office fronts a vehicle inspection arch with accounts below and a meeting room above.
- **Military.** Put long parallel barracks near a hardened gatehouse and tall yard office. Deep repair bays, fuel cages and rectangular fenced lots face a single circulation loop. Hangars use repetitive steel frames. An offshore or coastal yard gets a compact service quay or lift platform.
- **Planning and materials.** Company settlements place housing outside the secured loop and food allotments on spare land. Straight freight streets, short setbacks, low skylights, deep rolling doors and high head clearance define the silhouette. Use gray stained clay, iron bars, stone slabs, spruce and numbered paint signs. Flag the inspection gate and loading apron. Use task lamps, bollards and cage fencing.
- **Heraldry and references.** The depot contract stamp retains a plated Union bridge under the iron helmet and crossed blades. Use #5 and #3380 for bay depth, #3404 for separated aircraft yards, #3396 for signed frontage and #3423 for lease-flat circulation.

### Crossroads Cooperative · `crossroads`

A market federation of grain towns, island pilots and wetland communes. Stewards maintain public ferries, levees and reserves, and watches protect cargo. Mixed floodplain, tropical timber and island market traditions inform building. Civilian and agricultural vehicles such as `toyota_unarmed` and `john_deere_8rx` suit its patrol and farm economy. Its main treaties are with Northline and Dunewatch. It trades with rival powers and resists exclusive Company tolls. Civilian policy is **prohibited**. Homeland weight is 9, operational reach is 55%.

- **Civilian.** Raised narrow houses open onto shaded verandas. Alternate tall ventilating windows, shutters and open ground floors. Mid-rise flats share a stair and a long exterior gallery. Retail occupies stalls along the raised walk. Rural meeting houses widen into a central granary or flood refuge.
- **Military.** Place watch barracks over open boat or wagon storage. The garrison office faces a market crossing. Small camps, raised utility garages, sandbagged levee approaches and stores sit by road junctions. Use an open-sided hangar or boat shelter at an actual strip or dock.
- **Planning and materials.** Extend lanes along high banks with bridges linking smaller courts. Raised gardens and floodable fields occupy the verge. Densify the dry central market while keeping separate piles, roofs and landing stages in wet ground. Use oak, jungle planks, fences, brick footings, panes and wool. Mark water levels, ferry stairs and levee gates with signs, hanging lights and the cooperative banner.
- **Heraldry and references.** An emerald in a wheat wreath represents pooled reserves and market trade. Use #632 for separate stilt volumes, #3416 for canal-facing blocks, #3410 for the market frontage, #3427 for a waterside shelter and #3391 for compact domestic interiors.

### Dunewatch · `dunewatch`

Cistern trusts hold their water in common and license commerce. Wardens grew out of the Relay Empire’s southern network, then reorganized around water rather than hereditary road command. Middle Eastern courtyard, caravan and shaded urban architecture inform the drylands. `m151` utility vehicles and `toyota_dshk` technicals suit escorted convoys. Crossroads buys well access and supplies grain. The Insurgency trades salvage, Maritime trades salt and the Crown contests the wells. Civilian policy is **prohibited**. Homeland weight is 15, operational reach is 70%.

- **Civilian.** Keep small high windows facing alleys and larger screens opening onto interior courtyards. Stack recessed residential floors or roof terraces over arcaded shops. Arrange council, clinic and store rooms around a shaded public well court. Put cooking, washing and sleeping on separate edges of a compact house.
- **Military.** Use thick perimeter walls, offset tower gates, lower barracks wings and a sunken headquarters court. Place garages and logistics bays under parapets along the outer road. Airfield sheds go beyond the cistern belt, with dust buffer and separately shaded crew rooms. Use a walled ferry stop only where the map supplies water.
- **Planning and materials.** Narrow shaded lanes feed into an open market. Deep foundations and setbacks follow dry washes. Orchards and irrigated strips track the wells rather than the military road. Use smooth sandstone, slabs, terracotta, acacia, iron grilles and water. Add depth with shaded loggias and projecting upper screens. Use water-volume marks, shade awnings and lanterns under the arches.
- **Heraldry and references.** The former relay step becomes a sandstone well mouth, with a heraldic droplet overhead. Rust red and sand. Use #531 and #532 for projecting screens, #2121 for an inward-facing court, #3404 for an apron and #3424 for a shaded institutional dining layout.

### Northline Confederation · `northline`

An alpine covenant of independent towns supplies a shared pass guard. Nordic and Central European building traditions pair with a professional defensive force using European vehicles such as `g250-wolf` and `iltis-kdow`. It guarantees Crossroads convoys and disputes Boreal’s high-valley railway surveys. Civilian policy is **prohibited**. Homeland weight is 10, operational reach is 55%.

- **Civilian.** Use deep steep gables, raised stone plinths and short cross-wings. Stair landings lead from sloping lanes into compact inns, timber shops and flats above masonry arcades. The covenant hall uses a tall stair tower over a low public entry. Interiors place storage and wet rooms downstairs and warmer sleeping rooms above.
- **Military.** Use separate gabled barracks on terraces, with the command building above the pass and a covered stone gallery connecting sentries. Put maintenance and stores in stepped bays opening across the contour. Sparse valley airfields use a low support wing and short open hangar. Lakeside sites can use tiny timber landing shelters.
- **Planning and materials.** Switchback lanes connect staggered rows, small greens and outward meadows. Keep trees and exposed rock between blocks. Use spruce, cobble, stone brick, glass panes and iron on snow rails. Add snow stakes, path lamps, retaining walls and separate town and guard banners.
- **Heraldry and references.** A silver wolf and spruce sit in front of two snow ridges. The flag carries the covenant cross. Use #348 for gable grouping, #2622 for farm scale, #3428 for an institutional hillside court, #3380 for garage openings and #8 for hillside defenses.

### Boreal Directorate · `boreal`

The Railway Security Board governs work permits, mine output and the winter rail. It holds former Crown logging concessions and wants access through Northline. Soviet-derived rail and workers’ districts coexist with northern timber craft. Mechanized rail security and artillery rely on Eastern vehicles such as `ural4320` and `brdm2`. The Maritime salt treaty survives the coup. Boreal trades with Crossroads and accesses assembly workshops while fighting Orkhon and, in new campaigns, Northline. Civilian policy is **encouraged**. Homeland weight is 16, operational reach is 75%.

- **Civilian.** Lay out short plank homes on stone bases and longer panel slabs with repeated recessed window bays. Put shops and a clinic in low volumes shared between apartment wings. The works hall has a deep entrance, paired stairwells and waiting galleries. Show ration queues and work postings near doors.
- **Military.** Set rectangular permanent barracks perpendicular to the railway. A tower and glazed office overlook sawtooth workshops, coal bunkers, garages and a loading loop. Use low bunkers along rail cuts. Cold-weather airfields line up low hangars behind snow-break walls. Major river shipping gets a simple bulk-freight pier.
- **Planning and materials.** Alternate parallel rail, factory and residential strips around wide planted courts. Add kitchen plots and timber piles outside the siding. Use stone brick, spruce, gray clay, iron bars, brick and lit industrial fixtures. Stagger slab ends, cut courtyards with low entrances and use red warning signs, gantries, smoke stacks and watch flags.
- **Heraldry and references.** A minecart and rail sit inside the Board’s foundry wheel between spruce branches. Use #3413 and #3414 for slab courts, #3 for industrial form, #3377 for rail circulation and #3421 for ration office and clinic interiors.

### Orkhon Crown · `orkhon`

A hereditary steppe monarchy holds court over the former relay system. It aims to restore the southern stations and control river and timber concessions. Steppe statecraft and East Asian court forms guide the civic profile. Elite mechanized guards coexist with provincial units using older Eastern stock. `kamaz` and `uaz_kpvt` supply the extended road network. The Crown trades with the Free Company and fights Maritime, Boreal and Dunewatch. Civilian policy is **encouraged**. Homeland weight is 18, operational reach is 140%.

- **Civilian.** Put low narrow houses in paired yards under tiered roofs. Dense streets gain two- or three-storey flats with deep eaves over arcades. Merchants use separate shop fronts and storage wings. Civic courts place the main hall at the end of an axial sequence, with side galleries and a raised speaking floor.
- **Military.** Three successive gates announce the headquarters, with barracks wings and separated garage courts. Relay camps use a low enclosed L plan. Forts climb saddle slopes and put a taller pavilion behind terraced walls. Airfields use broad sheds and a gate tower at the road head. Keep waterborne logistics small where navigable rivers exist.
- **Planning and materials.** Begin with a clear gate-to-hall line and grow ranked courts around it. Use fenced paddocks, fields and depots outside the gates. Layer dark oak, stone brick, pale clay, brick slabs and iron lighting. Change roof width at each rank. Add mast-shaped waymarks, courtyard trees, relay boards and ceremonial banners at tier breaks.
- **Heraldry and references.** A tiered crown and sun accompany the square-muzzled relay horse. Use #3390 for tiered court roofs, #1118 for court density, #3382 for paired barracks and #3405 for a support apron.

### Cinder Raiders · `cinder_raiders`

The Overworld name for chartered Nether pigman expeditionary companies. Pigman lineages share furnace time, record gold quotas on stamped clay and rent workshops inside bastions. Foundry captains want renewable timber, cold water, farmland and captured metal. Gate companies adapt seized surface rifles and vehicles, including mixed donor-stock `kamaz` and `m151`. They hold depots, raid at night and return goods to their inland furnaces. They have no treaty, allegiance or public trading channel with Overworld factions. Civilian policy is **encouraged**, and hostility is permanent. Their existing regional capture and reinforcement behavior continues. Homeland weight is 4 with occasional strongholds, operational reach is 125%.

- **Civilian analogues.** Represent occupied industrial support, including work dormitories, stacked foundry cubicles, ration stalls, store yards and a tally hall. Use tall narrow vents, few exposed windows and uneven furnace ducts. Overworld invasions use these functions at military sites. The pigman cities of the Nether are background.
- **Military.** Place tall buttressed Nether-brick gatehouses around a blast court. Stack short barracks wings under crenellated walkways and hang a command bridge with iron reinforcement. Camps use captured storage pallets, low revetments and dark canvas. Use deep garages framed by heavy gantries. Any adapted air or landing facility reads as occupied Overworld infrastructure with a removable Nether gate assembly.
- **Planning and materials.** Break up the outer camp into timber storage, scrap, fuel and ration lanes. The inner works use offset fortress bridges and protected ramps. Put portal-inspired obsidian in the gate, nether brick in framing, iron on repairs, glowstone inside, and soul sand or netherrack in controlled beds. Use enclosure stamps and stamped quota signs, gold and furnace light. Leave surviving Overworld walls visible.
- **Heraldry and references.** A square pigman snout, wide ears and gold tusks fill a Nether bastion gate stamp. Use #8 for recessed approaches, #3 for works and gantry scale, #3380 for masonry garage openings and #3420 for a split-volume command hall. Translate those spatial references using vanilla Nether fortress bridges and Nether brick.

### Personal Holding · `independent`

A player charter used when an unaffiliated commander secures a site. Its military equipment draws on the existing mixed charter roster, including `g250-wolf` and `ural4320`. Civilian policy is **prohibited** by default. It has no natural homeland weight. Acquired territory can subsequently join a founded faction. Personal ties come from the holder and the state of the campaign.

- **Civilian.** Retain the original faction’s roof forms, height, windows, apartment and commercial geometry. Allocate an existing room or civic wing to registry and trade. A removable noticeboard and cloth identify the charter.
- **Military.** Reuse original barracks, command rooms, garages, logistics buildings, airfields, ports and fortifications. Temporary stakes, road signs and posts distinguish a new field camp.
- **Planning and materials.** Preserve the existing streets, fields, parks, shoreline and ground profiles. Use the original primary blocks, with cloth, timber mounting brackets and iron hardware for the new identity. Keep permanent symbols where tied to the founding culture.
- **Heraldry and references.** A neutral slate charter seal carries a simple Minecraft-style cloth marker. Chartered and founded colors can appear on the same poles. Use #3397 for clear public entry signage, #3425 for a converted office and #3392 for existing approach and street signs.

## Heraldry and flag compositions

See [NPC appearance](npc-appearance.md) for how the faction's civilian clothing, service uniforms and miniature insignia are selected.

The full emblems, service badges and banners serve different purposes. The heraldic emblems are 128 × 128, service and subdued badges are 64 × 64, directory icons are 32 × 32 and radar icons are 16 × 16. Flags are 120 × 72 and banners are 60 × 100. Open any of the ten SVG source sheets and edit its individual artboards. Run `python docs/gvc/faction-art/export.py` with Pillow and resvg-py to regenerate the PNG assets and both review sheets.

| Faction | Minecraft charge and heraldic influence | Flag and inherited symbolism |
| --- | --- | --- |
| Maritime Defense Corps | A square-eyed prismarine Guardian sits below an anchor in a rope roundel. The naval crown declares the Admiralty's authority. Commonwealth naval badges and ensigns inform its form. | A navy ensign places the white Tideward bridge in a scarlet canton. The fly star marks navigation and the pale lower band marks coastal water. The canton shows the full historic bridge that the other Union successors changed. |
| Insurgency | A raised iron pick and two separated chain links commemorate quarry and agricultural assemblies. The open, irregular form takes its cue from revolutionary standards and the miners' banners associated with the Eureka Stockade. | A black and scarlet diagonal standard carries the broken chain. The banner and insignia cleave the Tideward bridge down the middle to symbolize free passage without port charters. |
| Free Company | A beveled iron helmet and crossed iron blades sit on a brass-edged formation patch. The badge takes its form from military shoulder patches and charter companies' trade devices. | A charcoal guidon uses a framed gold chevron at the hoist and the helmet in the fly. The old Union bridge appears as a small contractor's mark on service art and the vertical banner. |
| Crossroads Cooperative | An emerald with angular facets is minted inside a wheat wreath. Civic seals and cooperative agricultural emblems inform the paired trade and harvest imagery. | Green and blue bands frame a broad white market field and a single green wheat stalk. Green identifies common land, blue identifies river transport and white denotes a neutral market. |
| Dunewatch | A sandstone well, sky-blue drop and desert sun sit in a gate-shaped civic seal. The vertical devices and strong red, white and green fields draw on North African and Middle Eastern flag traditions. | A serrated white band fits between a red hoist and a green field under a gold sun. The well's stepped rim retains the profile of the relay emblem that the Crown wears as a tiered crown. |
| Northline Confederation | A block-muzzled silver wolf, spruce and snow peaks use the posture and framing of Alpine animal arms. Triangular service patches recall pass-sentry markers. | A white-edged green Nordic cross on sky blue identifies the towns' covenant and common routes. The flag leaves the cross uncharged. The vertical service banner carries the wolf. |
| Boreal Directorate | A Minecraft minecart and its rail sit in a gold foundry wheel between spruce branches. The state seal draws on Eastern European wreath-and-industry emblems. | A crimson and black bicolor with a narrow pale rail band represents state authority over coal and transit. A simplified foundry wheel at the join marks the Board. |
| Orkhon Crown | A square-muzzled Minecraft saddle horse, sun and tiered relay crown combine steppe animal metalwork with court standards. The full arms use a crowned shield and mantling to show hereditary rank. | A crimson hoist faces a royal-blue fly with a golden sun enclosing the relief of a horse. The crown keeps the old stepped relay form Dunewatch adapted into a well. |
| Cinder Raiders | Wide ears, a cuboid snout and gold tusks identify a Nether pigman. A gold-edged bastion gate and star-like forge stamp frame the full arms. The vertical banner uses a crenellated top and hem. | A minted pigman head marks the hoist on crimson. A gold band separates the dark foundry field. The device reads as the seal of an organized invasion force and its gold allotments. |
| Personal Holding | A plain Minecraft-style charter banner makes a neutral cartographic mark. | A slate vertical banner and a pale stripe on the flag keep the charter subordinate to national colours. Player colours and existing emblem choices use this rendering path when applicable. |

Visual references for composition and symbolism include the [Flag Institute’s design guide](https://flaginstitute.org/design/guiding-principles-of-flag-design/), the [Royal Navy Colours](https://www.royalnavy.mod.uk/news/2023/april/27/20230427-his-majesty-the-king-presents-the-royal-navy-with-new-colours-in-historic-ceremony), the [Nordic flag gallery](https://www.norden.org/en/information/nordic-flags), the [Eureka flag](https://digital-classroom.nma.gov.au/images/eureka-flag), the [U.S. Army guide to unit arms and insignia](https://history.army.mil/portals/143/Images/Publications/catalog/60-17-1.pdf#page=76), the [Rijksmuseum’s trade ensign engraving](https://www.rijksmuseum.nl/nl/collectie/object/Vignet-met-een-VOC-schip--e8800ab82c1af0e134b10ef6b90ce16b), the [Bernese arms](https://commons.wikimedia.org/wiki/File:Berne-coat_of_arms.svg), [historical Eastern European state emblems](https://commons.wikimedia.org/wiki/Coats_of_arms_of_the_Soviet_Republics), the [Metropolitan Museum’s horse plaques](https://resources.metmuseum.org/resources/metpublications/pdf/The_Year_One_Art_of_the_Ancient_World_East_and_West.pdf#page=170), a [North African and Gulf flag display](https://www.finances.gov.ma/Publication/adii/2025/ra-douane2024.pdf#page=55), and the [Minecraft piglin head](https://www.minecraft.net/ja-jp/article/trails---tales-update-now-available-bedrock). All faction artwork was drawn for GVCO.

## Equipment and implementation boundaries

The faction pool review covered the bundled unit presets, firearm pools and ground-vehicle categories. Distinctions here come from force composition, institutions and objectives. Most ordinary riflemen already draw from shared HMG firearm classes, while vehicles and specialist presets provide more regional character. The existing equipment, pricing and deployment tables remain the source of truth. Use the actual installed item and vehicle registries for future additions, including optional MCHeli add-ons.

The new flags use the existing faction standard block and tile. New eligible settlements can display a freestanding pole and a banner near their capture marker. Mounted flags, banners and emblems are available as placeable decorations. Their forms share faction imagery with the Atlas, Office, allegiance displays and map radar. A generated standard follows the settlement’s current controller, while buildings and original homeland records retain their founding identity.
