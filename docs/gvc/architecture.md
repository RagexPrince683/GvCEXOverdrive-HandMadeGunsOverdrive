# Modular architecture and construction

GVC Overdrive 1.5.1 on Minecraft 1.7.10 uses the previously established settlement catalogue, terrain surveys and occupancy systems. Newly reserved settlements use the modular building library. A construction plan records its library when reserved. Older unfinished plans resume with their existing footprints and routes. Unbuilt plots assigned to the modular library use the latest exteriors. Existing buildings and player blocks are never rebuilt by the architecture version change.

## Building inventory

| Family | New construction | Selected library references |
| --- | --- | --- |
| Housing and lodging | Offset cottage wings, recessed townhouse frontage, rooms with bed space and recognizable domestic fixtures, stepped apartment floors and mixed-use upper housing. Dedicated stairs and circulation link floors. | #3386 cross-gable house, #3394 porch and garage variation, #3398 recessed balconies, #3432 apartment bay depth, #3391 domestic room. |
| Commercial and civic | Open market stalls, glazed retail frontage, cafe seating, library and community-room wings, reception desks, municipal frontage, school rows, security office and two-bay fire station. | #3410 café frontage, #3411 masonry shop, #3396 service bays, #3397 recessed civic entry, #3428 school court. |
| Clinics and hospitals | Recessed arrival court, canopy and medical marker, side treatment rooms, cots, privacy screens, waiting side and storage. Larger hospitals use paired wings and an upper floor. | #3384 linked hospital wings, #3385 roof and forecourt, #3415 compact treatment entrance, #3421 waiting corridor, #3430 emergency canopy. |
| Industry and agriculture | Ribbed wide-span warehouses, low sawtooth industrial roofs, loading and freight furniture, workshops, fuel canopies, agricultural storage, gabled barns, glass growing houses and irrigated plots. | #3 rail-side works, #3377 canopy repetition, #3426 handling quay, #3380 heavy bay, #2622 farm scale. |
| Headquarters and barracks | Command wings around recessed entries, consoles, records and a separate lodging or mess plot. Barracks use clear aisles between beds and lockers. Raised observation decks use narrow supporting cores. | #3379 tower and command wing, #3382 barracks street, #3423 institutional gallery, #3424 mess seating. |
| Field camps and defenses | Low ridge tents with poles and room-specific fixtures, dedicated treatment tents, separate field storage, sloped bunker masses, timbered changes of alignment in trench paths, covered dugouts and checkpoint canopies. | #8 recessed bunker, #3407 organized yard, #3424 institutional seating, #6 open shelters. |
| Vehicle and aviation | Open maneuvering yards, deep side-bay sheds and distinct roof profiles for hardened and ordinary hangars. Asphalt markings, helipads, a taxiway plot and widened five-part strips. | #5 vehicle service court, #3380 garage bay, #2 aircraft shelters, #3404 apron separation, #3405 support tanks and apron. |
| Waterfront and offshore | Distinct inland river and ocean tagging, shore-facing layout, working quays with bollards and slip openings, a timber boathouse and retained offshore rigs with revised work and service fixtures. | #632 coastal pile buildings, #3426 working quay, #3427 sheltered waterside access, #11 marina ramps and grade changes. |

Reference numbers resolve through the existing curated master index. The building silhouettes, entries, window patterns and room programs above were drawn from the selected reference images.

## Exterior construction

| Minecraft reference | Implementation technique |
| --- | --- |
| #2, #3404, #3405 aircraft aprons | Ordinary hangars use repeated barrel ribs and a recessed glazed head over the bay. Hardened shelters sit lower, with projecting blast-wall shoulders. The apron bands give each opening a clear approach. |
| #3379, #3380, #3382 military frontages | The control tower rises from a narrow shaft with an attached low operations wing and a cantilevered glazed cab. Vehicle sheds use thin canopies projecting ahead of deep door openings. Barracks use an elongated dormitory roof and a separate ground-floor vestibule. |
| #3386, #3394 house fronts | Pitched housing uses intersecting roof slopes, low annexes, slab eaves, planted margins and covered entries. Flat-roofed arid housing steps back behind its shaded side wing. |
| #3398, #3399, #3418, #3432 urban elevations | Taller housing and offices use a broad base, recessed upper bays, projecting slab and pier frames, upper setbacks and distinct service crowns. Mixed-use blocks put the shop hall beneath the overhang. |
| #3384, #3385, #3415, #3430 treatment and civic fronts | Hospital wings enclose a deeper arrival court. One hospital wing stops below the other and carries a medical roof marker. Inset glazing and a low drop-off canopy distinguish the public entrance. |
| #3410, #3412 retail fronts | The shop and café openings sit behind the canopy piers. The upper storey overhangs the entrance and the café retains a small seating area beside it. |
| #3, #8, #3377, #3426 industrial and defensive silhouettes | Works combine thin roof ribs, glazed sawtooth slots and separate chimney volumes. Bunkers frame the recessed portal with stepped shoulders, while the quay uses elevated gantries to identify the navigable edge. |

## Faction traditions

Maritime steps buildings back above regular frontage bays. The Insurgency uses uneven quarry-side wings. Company yards use concrete and corrugated frames with wider industrial doors. Crossroads buildings use galleries and separate covered waterside volumes. Dunewatch forms shaded front courts and terraces around recessed entries. Northline uses steep roofs and cross-wing forms. Boreal uses slab rhythm and parallel industrial buildings. Orkhon uses axial entrances and stepped roofs. Cinder combines bastion wall shoulders with Nether masonry, gantries and salvage yards. A personal charter continues to inherit the founding settlement's construction.

## Architecture creative tab

The tab contains seven construction entries and 28 furniture designs across domestic, household, civic, service, workshop and outdoor families. All items have survival recipes. Place furniture facing its intended side, then break it normally to retain the form. Furniture uses shaped collision and chunk meshes, with no ticking state or tile entity. Decorative sinks, cots, appliances and radios express room function. Existing beds, shops and service markers retain their normal gameplay.

- **Materials** use asphalt, plaster, ceramic floors, roof tile, roof stairs, tent canvas and sloped canvas. Roads, yards and runways use plain asphalt. The retired centerline metadata also displays plain asphalt in existing worlds. Dedicated crosswalk and helipad markings retain their textures.
- **Household** includes the chair, dining table, sofa, dresser, sink, range, refrigerator and toilet.
- **Civic and service** includes the reception desk, display shelves, blackboard, writing desk, field cot, treatment cot, medical cabinet and radio console.
- **Works and street** includes the tool bench, pallet, drum, freight rack, bench, planter, notice board and bollard. The shop compressor, roller table, exhaust hood and electrical cabinet draw on the readable machinery forms in Ragex’s Nuclear Tech. GVCO uses original, static models for these fixtures.

## Generation and compatibility

Buildable sites retain the existing grade solver and recorded chunk-local routes. Developed land uses different surfaces and layouts for gravel approaches, civic streets, field access and shore structures. Failed optional plots can use compact or climatologically suitable alternatives. A ruined installation retains its separate program. The discrete authored and external schematic paths remain available. Phase 5A.1 flag ownership, territorial influence and faction IDs stay in their existing systems.

New surveyed aviation strips are 15 blocks wide. Covered hangars are compact modules and their open aprons handle larger silhouettes. The installed MCHeli Stryker's widest hull segment is about 3.4 blocks, the HEMTT hull extends roughly nine blocks nose to tail, and the J-11B wing boxes extend beyond nine blocks from its center. The latter aircraft needs open terrain beyond a compact strip or shed to maneuver. The surveyed berth is sized for small craft such as the RHIB. Larger vessels such as the Project 1204 require clear adjacent water.

Use `/militaryadmin structure plan <x> <z>` to inspect a plan and `/militaryadmin structure modularpreview <site> <archetype> <x> <z> confirm` in a disposable showcase world to preview a settlement program.
