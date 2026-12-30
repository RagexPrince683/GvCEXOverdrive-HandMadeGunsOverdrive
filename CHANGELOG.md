# Changelog

2026-12-30 - WeaponKit editable meshes and real-photo production requirement

- Load textured Blockbench mesh triangles and quads with crease-aware normals in the HMG client and offline sampler.
- Retire the procedural AK-47 authoring path, preserve editable assets during inventory refresh and require photographic evidence for production review.
- Add matched material comparisons, topology views and local playback of exported animation channels.

2026-12-29 - WeaponKit benchmark rigs and view control

- Add wrist pivots, editable camera nodes, continuous Bezier tracks, shaped metalwork and material-specific surface detail to the three opt-in projects.
- Use the authored viewmodel marker to isolate walking, aim transitions and part animation from legacy presentation.

2026-12-29 - WeaponKit preview facing and first-person placement

- Corrected the hip, sight and hand frames for all three preview items. Anchored the player arms at the grips and fore-ends using the vanilla wrist offsets.

2026-12-29 - Temporary HMG creative preview

- Added an isolated WeaponKit build for the New-HMG Assets tab. It bundles the three review projects with separate item IDs, embedded animations and first-person view locators.

2026-12-29 - Civilization districts and independent field positions

- Activated 77 authored addresses and 11 open defensive works across the founding homelands. Added terminal parcels on surveyed access links, sparse trench cuts and detached firing screens.
- Replaced imitation planting with persistent leaves and timber, opened two service lanes and retained the saved fixture addresses.
- Extended the offline parcel inspector and placement harness for occupied open ground, rotations, saved facilities and vehicle envelopes.

2026-12-29 - HMG WeaponKit offline asset workshop

- Added pack and reference inventories, three editable military-finish review rigs and an offline inspector using HMG's loaders and animation channels.

2026-12-29 - Large parcel rotation checks

- Centered the offline placement fixture on both axes so deep compounds stay within the surveyed district during chunk comparisons.

2026-12-29 - Review grading checks

- Checked reviewed sites against a two-block cross slope and a flooded entrance with the production grading code.

2026-12-29 - District schedules and offline architectural review

- Added society-specific street widths, district sequences, hub frontage requirements and independently graded planting beds. Kept the revised library in external review.
- Added offline schedule checks against staged resources and per-site inspector cameras, sections and fields of view.

2026-12-29 - Entrance design guidance

- Recorded entrance hierarchy, neighboring window returns, pedestrian clearance and joined street views for offline exemplars.

2026-12-28 - Offline architecture review

- Added per-capture cameras, section cuts and external revision checks. The site compiler rejects duplicate furniture or loot positions and invalid fixture approaches before export.

2026-12-27 - Withdrawn settlement draft

- Archived the experimental catalog, founding schedules and test JAR outside the workspace for comparison. The bundled production programs are empty pending architectural review.

2026-12-26 - District architecture contracts

- Added generation 9 survey fitting, family-independent site requests, immutable package selection, clipped placement and facility sockets. Kept saved procedural slices and added a replay reader for pinned pilot assets.
- Added the schema 2 compiler, eleven backend fixtures and an offline district catalog harness. New procedural residential and barracks plans reserve rooms before construction.

2026-12-26 21:09 — Population, hair and headwear

- Added synchronized founding-region portraits, civilian and service hair, occupational headgear and Cinder clan marks. Existing saves with original portraits retain the earlier selection.
- Expanded native SkinKit review with population, headgear, deployment and prior-wardrobe controls, occupation tables and regional frequency reports.

2026-12-26 19:36 — Regional clothing and occupational selection

- Added district clothing pools, articulated panels, formal sleeves, hats and wraps, plus service details that respect saved equipment. New home contexts remember local infrastructure.
- Extended the offline SkinKit catalog with job distributions, paired controls, garment details, poses and armour. Updated the faction architecture briefs and border guidance.

2026-12-26 18:47 — Civilizations, homeland climates and campaigns

- Recast the founding roster around two blocs, independent contracts and the Nether expedition. Added the island republic and valley front with their own sites, troops and merchants. Saved campaigns retain their founding diplomacy and player reputation.
- Restricted procedural homelands, made enlistment affect enemy standing and differentiated military reserves, prices, training, uniforms, names, dialogue and heraldry. Added the SkinKit catalog adapter and founding matrix.

2026-12-26 17:26 — Native architectural parts and compact street buildings

- Register 65 architectural block IDs with shared finish slots, rotated models, chunk rendering, operative leaves and material recovery.
- Generate district plan version 6 with role palettes, measured Berlin and Koblenz sections, commercial display recesses and row-house stair landings. Preserve earlier plan dispatch.
- Add offline parcel capture, native component sheets, clearance checks and reference-section compilation. Add runway-side apron space and quay frontage paving within the existing site planner.

2026-12-22 22:06 — Replace zoom-dependent territorial map sampling

- Build cached, fixed world-space regional boundaries from persistent regional records, merging adjacent cells and removing internal grid edges.
- Share regional ownership, names, faction colors, and hub details between the Field Atlas and JourneyMap. Retain JourneyMap overlays across panning and update them from paged region data.
- Remove only tracked GVCO JourneyMap overlays during world changes, avoiding broad removal of other plugins' map overlays.
- Report fullscreen viewport/API failures and the first territory page to aid JourneyMap compatibility diagnosis.
- Remove surveyed-cell ownership sampling from territorial rendering; keep Atlas terrain and secondary map layers separate from political geometry.
- Add offline geometry regression checks for stable coordinates, merged boundaries, and negative and large world coordinates.

2026-12-22 18:59 — Expand Atlas terrain and restore NPC interactions

- Track populated Atlas chunks incrementally, persist mapped terrain across unloads, refresh changed samples, and remove the former radius and cache limits without force-loading chunks.
- Keep JourneyMap territorial overlays and regional labels visible across fullscreen zoom levels by scaling snapshots to the map viewport and preserving distant-scale borders.
- Restore the trader hiring route when no quest is available, prioritize recruitment services in mixed quest dialogue, and configure previews with each preset's faction, appearance, weapon, and armor.
- Add shared NPC attention for active quest dialogue, including movement pauses, player-facing orientation, invalidation cleanup, and combat priority.
- Add offline Atlas terrain and JourneyMap regression coverage for negative coordinates, large retained maps, queued updates, and fullscreen zoom transitions.

2026-12-20 20:00 — Add Architecture v1 pilot imports

- Select installed StructureKit revisions by building family, faction and plot fit for new district plans. Use GVCO surveying, foundation work and resident-chunk placement for the imported block states and required clearance.
- Record asset identity, revision and content digest in the plan. Keep saved district versions on their original renderers and separate the medical and maintenance frontages in new encampments.
- Add authored, preview and saved-world parity tools for the five pilot building functions.

2026-12-20 19:25 — Add controlled architecture replays

- Capture fixed-envelope design variants and replay completed saved parcels through the originating renderer for Anvil comparisons.

2026-12-20 01:20 — Refine regional architectural generation

- Generate new district parcels with distinct founding profiles, varied building volumes and roofs, oriented furnishings, accessible stairs and coordinated service entrances. Keep earlier district plans on their recorded renderer.
- Build Free Company headquarters, workshops, freight yards and staff quarters. Refine aviation access, berth selection, fortifications, terrain clearance and abandoned-site details.
- Add a standalone architectural preview harness and a bounded natural-world acceptance runner.

2026-12-19 19:16 — Streamline GVCO training and operations

- Prompt the training introduction on a player's first GVCO interaction and resume the original screen or NPC interaction after the choice.
- Combine campaign milestones and achievements in one connected graph. Move achievement notification settings to HUD Settings.
- Pause new assignments from the same quest giver after completion for one configurable Minecraft day by default.

2026-11-25 15:21 — Restore GVC infantry builds and gameplay

- Build and reobfuscate HMG, GVC and the optional Dungeon Generator Base separately on Java 8. Package HMG's vecmath fallback with Gradle's native JAR task and scope build numbering to HMG releases.
- Preserve the GVC mod IDs, equipment and infantry registries. Restore HMG loadout fallbacks and soldier targeting, and bound camp reinforcements, raid searches and infantry path retries.
- Scope flag updates to chunk watchers and apply retained client packets on the client thread. Persist camp, platoon and spawner state. Remove the permanent beacon worker and defer vehicle actions and the incomplete factory and trench generators.

2026-11-25 20:20 — Improve GVC infantry, squads and firearm presentation

- Route infantry combat, squad movement and wandering through bounded, staggered navigation. Keep usable paths, use the native walking helper for doors and terrain, and recover from blocked routes without loading terrain for an AI search.
- Give platoons persistent membership, leadership, formation positions, and move, follow, patrol, defend and attack orders. Preserve destinations from older saves and regroup when targets or leaders are lost.
- Use server-owned target acquisition, reaction and aim variation, firing-lane checks, role-specific engagement, and HMG's weapon states. Attach legacy and imported firearms to the posed infantry hand.
- Hide 25 registered firearm placeholders and provide conversions to their bundled HMG equivalents. Use HMG guns for loadouts and loot. Add English names and localize squad orders, faction labels, beacon and raid messages.
- Organize the repository guides around HMG, GVC and optional Dungeon Generator Base. Document supported build targets, dependencies, packs, legacy firearm IDs and deferred vehicle and structure work.

2026-11-25 20:57 — Release GVCOverdrive with independent build numbering

- Keep Patrol and Defend in GVCOverdrive so the command device loads with earlier HMG releases. Preserve squad save and packet IDs and expose the legacy HMG movement modes through compatibility adapters.
- Use the shared NPC hand attachment when HMG provides it and the installed HMG equipment renderer otherwise.
- Rename the display and archive to GVCOverdrive. Give it its own `version.properties`, publish that version to both FML entries, and keep `GVCMob` and `GVCGuns` registry IDs. Document the new artifact name and module-specific version commands.

2026-11-25 21:22 — Use explicit release versions for HMG and GVCOverdrive

- Use each module’s mod_version as the complete version in its production JAR and metadata. Remove automatic build counters and the flags that suspended them.

2026-11-25 21:40 — Recover stalled infantry engagements and restore shotgun reloads

- Check acquired targets for line of sight independently of the initial detection cone. Give infantry time to complete a flank and make stalled engagements fall back to reacquisition or squad orders. Retain the stationary defend perimeter.
- Limit vertical aim changes from the infantry's current pitch. This lets infantry sight targets up and down steep ground even though Minecraft resets the look helper's pitch each tick.
- Start combat pauses from confirmed shots on handheld and placed guns. Preserve weapon cycling, firing lane checks, and HMG fire modes. Add optional server diagnostics for combat and weapon state.
- Run NPC shotgun reloads through HMG’s staged reload and shell insertion. Inventory-less NPCs draw from their implicit reserve. Player and inventory-backed reloads continue to use their configured reserves. Drive imported NPC reload animations and the infantry reload pose from synchronized weapon state.

2026-11-25 22:55 — Fix an infantry crash when targeting a flag

- Run flag targeting for living infantry on the server and issue camp orders only after a platoon has been assigned.

2026-11-26 22:26 — Add military recruitment, economy, and settlement occupation

- Hire equipped infantry and officers from faction traders. Organize squads around ranked leaders and manage currency, rations, and personnel from the inventory.
- Give military camps and fortified village outposts persistent owners, traders, garrisons, and patrols. Capture transfers control of the existing site. Hostile village occupation restricts local trade.
- Keep vanilla player respawns by default and add optional Hybrid and Beacon Only modes. Legacy soldier crafting is available through configuration.
- Discover HMG firearms for NPC loadouts and publish compatibility diagnostics. GVCO troops have unlimited reserve ammunition and retain normal HMG magazine and reload behavior.
- Add separate Overview, Personnel, Treasury, and Supplies tabs. Military traders open a recruitment screen with 3D previews, eligibility, pricing, and recurring costs.

2026-11-27 02:57 — Add army command and faction progression

- Command your army with a hold-to-open wheel or contextual keyboard orders. The wheel uses distinct order symbols and shows the highlighted action and personnel count in its center. Assign troops to named groups, appoint officers, choose formations, and set quick-command slots. The legacy Squad Command Device remains available through configuration.
- Add persistent faction reputation and allegiance. Earn standing through military actions, unlock higher recruitment tiers and member-only offers, and receive standing and allegiance discounts.
- Give Defense Corps, Insurgents, and Free Company their own insignia and infantry armbands. Existing faction IDs remain compatible with saves and pack definitions.
- Neutralize defeated settlements or explicitly claim them for your pledged faction. Beacon state, trader affiliation, and reinforcements follow the saved settlement record. Player respawning uses vanilla rules by default.
- Anchor soldier status labels to Minecraft’s interpolated render positions and show a temporary marker when the server accepts a positional order.
- Add the in-game GVCO Field Manual and rebuild HMG’s Field Manual as a standalone item and reader. Open the manuals with `/military manual` and `/hmgmanual`. Both include searchable chapters and display relevant bindings from Controls.

2026-11-27 08:07 — Expand faction worldbuilding and Survival progression

- Discover faction-controlled checkpoints, military compounds, commercial settlements, coastal facilities, offshore platforms, and unclaimed ruins in normal Overworlds. Meet the Cinder Raiders, Crossroads Cooperative, Dunewatch, and Northline Rangers.
- Buy firearms, ammunition, attachments, and supplies from specialized traders. Sell captured equipment and valuable vanilla resources into the military treasury. Check prices, stock, discounts, and quantity before confirming a transaction.
- Accept faction contracts from soldiers, officers, and traders. Track deliveries, patrol combat, reconnaissance, and occupation objectives in the military quest journal.
- Mortal traders leave a rotating coin at their station while a replacement is pending. Multiple stations can be saved at one site, and replacements serve the current owner.
- Customize faction profiles, regional influence, structures, commerce, and contracts through server definitions. Authored maps can assign regions and fixed sites while using the same military accounts and ownership records.
- Correct the depth rendering of soldier previews so the face, uniform, and held equipment are visible together.

2026-11-27 16:26 — Generate faction fieldworks, underground sites, and roads

- Generate fighting pits, irregular covered nests, reinforced checkpoints, bunkers, and trenches using faction-specific materials. Insurgent tunnel sites add lit rooms, supplies, and a secondary exit in larger compounds.
- Place paired frontline positions where hostile regions meet, with small craters, debris, and obstacles in the buffer between their separate occupation sites.
- Link nearby same-faction gates with gravel roads, concrete roads, or rough tracks on suitable terrain. Add patrol waypoints, roadside markers, and short crossings where the route passes through shallow water.
- Add craftable Sandbag Walls, Field Concrete, and Corrugated Steel. Configure the new sites, border frequency, and road limits independently.

2026-11-27 22:10 — Expand supply regions and add structure previews

- Add command compounds up to 81 blocks across, multi-building supply settlements, and larger offshore logistics facilities. Rebuild village occupation offices with a reception room, access gate, and service station.
- Connect settlements to other settlements and command compounds. Supply settlements can link from both ends of the main street.
- Add Creative Structure Plans and operator commands for geometry previews and occupied placements. Correct terrain height sampling and rebuild unsupported offshore fixtures.
- Add craftable barbed wire, steel plates, blast wall panels, camouflage canvas, timber revetment, military treadway, and battlefield rubble.
- Show faction reputation during ordinary play with arrow-key controls. Identify traders by faction and station type, restrict order labels to commanded or pledged-faction soldiers, and turn beacon text toward the camera.

2026-11-28 00:00 — Rebuild GVCO's existing structures

- Give military, civilian, and industrial buildings distinct roofs, entrances, interior layouts, and furnishings. Enlarge selected barracks, farms, depots, lodges, and platforms.
- Add braced observation towers, sheltered field positions, furnished tunnel rooms, and offshore work areas. Distinguish abandoned sites with breached roofs, damaged walls, and debris.
- Clear tree canopies inside new sites and check the grade across both gates of existing supply layouts. Village occupation offices use an updated plan on new village pieces.

2026-11-28 00:18 — Refine GVCO buildings and replace the barbed wire model

- Generate joined flat, gabled, hipped, shed, barrel, and clerestory roofs. Add building variants with different proportions, entrances, bay layouts, and occupied floor counts.
- Furnish barracks, aid rooms, service kitchens, administrative offices, and workshops. Correct elevated access in observation towers and stair facing in command buildings.
- Use a low occupation marker at sites without a reinforcement beacon. Give barbed wire a three-dimensional coil that follows adjacent blocks while keeping existing placed wire and recipes.

2026-11-28 05:54 — Add faction ground vehicles and crew placement

- Give each faction a configurable roster with one MCHeli Overdrive vehicle per ground category. Selected sites park a vehicle from their roster, and equipment traders can sell native deployment items.
- Generate vehicle crew squads from native operating stations. Hire, reassign, and dismount crews, board infantry as passengers, and claim intact unassigned vehicles. Operators can staff Creative vehicles with generic hostile, friendly, or hired personnel.

2026-11-28 14:13 — Show reputation changes in the HUD and correct HK gun names

- Display signed faction reputation changes below the existing HUD meter. Recruitment and pledge unlocks still appear in chat.
- Use HK in affected gun names and point the HK169 crafting recipe at the registered launcher.

2026-11-28 22:23 — Coordinate MCHeli Overdrive ground vehicle crews

- Register the military server thread before spawn terrain generation, so generated vehicle crews can initialize during world creation.
- Run one crew controller per occupied vehicle. Use faction contacts, GVCO orders, bounded vehicle routing, and native MCHeli steering and weapons. Keep operating positions, crew groups, and infantry passengers separate.
- Let site transports carry nearby patrol squads. Add crew controls for artillery and seeker weapons, routing and reassignment limits, and an operator-only crew diagnostic command.

2026-11-29 01:57 — Recover ground crews and transports during active orders

- Keep route searches bounded as contacts move. Check the terrain behind a vehicle before recovery and close in on corners before steering to the next waypoint.
- Recheck vacant stations promptly after a casualty and allow saved personnel to remount before switching stations. Deploy stranded passengers when a vehicle loses its crew, and clear transport destinations when the passengers leave.
- Add a separate control for native direct fire and stagger initial contact searches.
- Hold an explicit attack order when the crew has no effective weapon for its designated target.

2026-11-29 02:52 — Add battlefield withdrawal and station patrols

- Infantry and vehicle crews seek block cover when attacked and regroup with nearby sheltered allies. Critical health and heavy recent squad losses can trigger a temporary rout.
- Keep infantry near their assigned defensive positions and prevent non-attack orders from chasing contacts. Mobile vehicles patrol near their defensive station. Static weapons and player Hold orders remain stationary.

2026-11-29 03:25 — Deploy faction vehicle crews through admin commands

- Staff an existing MCHeli Overdrive vehicle with a chosen faction or place a fully crewed vehicle from its roster. Use the same native deployment supplies, squad orders, and vehicle controller as generated crews.
- Give existing crews a new station without replacing their personnel. Mobile crews patrol from the new station and static crews hold position.
- Offer complete vehicles and their crews on the Recruit tab according to the trader's faction roster. The hire parks the vehicle on clear ground, staffs its native stations, and charges for both together.
- Apply the native brakes on approach to a destination so a rolling vehicle can stop within the arrival area.

2026-11-29 04:35 — Refine MCHeli Overdrive ground crew operation

- Give ground crews vehicle-dependent awareness, clear sight past vegetation and glass, and native turret tracking and idle scans. Operators keep their infantry equipment stowed while mounted.
- Let Attack orders reposition vehicles when terrain or weapon angles block an engagement. Respect Move and Hold orders and keep emplacements stationary.
- Sample native wheel support and hull clearance when routing over uneven ground. Account for elevation at waypoints and retry from a different approach after a stall.

2026-12-02 02:10 — Rebuild ground crew navigation and perception

- Plan routes using chassis heading, turning limits, and reverse maneuvers. Use native driver controls, monitor waypoint progress, and retry obstructed routes without replacing squad orders.
- Give operating stations independently scheduled sight and weapon updates. Share recent observations within squads and let infantry and crew members reassess contacts during combat.
- Extend the operator crew diagnostic with route, heading, movement intent, contact source, and weapon station state. Autonomous movement requires the updated MCHeli Overdrive Ground Vehicle API. Earlier compatible builds can still place and staff vehicles.

2026-12-02 03:18 — Retain combat contacts and refine ground driving

- Give vehicle stations and infantry bounded multi-contact memory, quicker sight checks, and separate awareness and firing limits. Preserve contact tracking through temporary obstruction, cooldown, and cease fire.
- Prefer turning and traveling forward when the chassis has room. Increase allowed cruising speed on clear straight runs while retaining slower turns, parking, and recovery maneuvers.
- Report station contact counts, completed sweep coverage, optical rejections, contact expiry, weapon state, and requested and actual speed in crew diagnostics.


2026-12-02 10:32 — Add crew fire support to quick commands

- Let players direct a single native indirect-fire round from each selected hired artillery crew. Show the aim point, ammunition, and order status, and persist pending or cancelled orders with the vehicle.
- Use reserved open-air artillery pads when the Insurgent Regional Redoubt or Free Company Regional Bastion draws an artillery vehicle. Validate the native footprint, operating station, and overhead clearance.
- Retire the old support request recipes, supply drops, and projectile-spawning marker while preserving their save identifiers.
- Keep autonomous crews on fresh shared observations and make the existing squad and nearby infantry communication ranges configurable.

2026-12-02 22:32 — Establish civilizations, regional territory and beacon capture

- Give civilizations their own canonical IDs, lore, diplomacy, uniforms, standards and functional settlements. Preserve the Insurgency's ordinary standing and make the Nether-born Cinder Raiders permanently hostile.
- Assign original civilizations from the world seed and local climate. Derive regional control from site ownership and infrastructure. Add No Man's Land, day and night patrols, regional manpower and a craftable atlas.
- Use a dedicated Field Atlas for territory, faction dossiers and outpost actions. Capture runs through separate lowering and raising phases with a bounded troop advantage. Give independent charters autonomous territorial forces and paid mobilization while keeping the standing army under direct command.
- Remove vanilla village occupation generation and legacy faction migration. Use fresh worlds and configs with the new roster.

2026-12-02 23:38 — Stabilize civilization initialization and frontier generation

- Give No Man's Land its own copies of the vanilla Plains spawn tables. Default new configurations to biome ID 88, validate the selected slot against the active registry, and use compatible chunk biome storage without replacing another biome.
- Keep physical frontiers independent of conquest and custom-provider terrain changes. Use a stable generation buffer and recognize climate tags and fallback values on modded biomes.
- Settle conflicting procedural site footprints by grid order and wait for adjacent decoration to finish. Skip completed site surveys, count regional personnel when their chunks load, and return manpower for failed deployments. Clear pending respawns when the integrated server stops.

2026-12-03 02:59 — Restore long-range ground vehicle combat

- Discover and retain loaded MCHeli hulls as vehicle contacts. Resolve allegiance from the operating crew or vehicle owner, and let vehicle weapons defend their station beyond the infantry perimeter.
- Extend ground-vehicle awareness according to configured mounted weapon reach. Keep sight checks bounded, continue tracking temporarily obscured contacts, and hold a usable firing position under Attack orders.

2026-12-03 03:30 — Expand civilization generation and individual quest providers

- Plan minor sites, functional installations, and major towns on separate grids. Add settlement infrastructure, forward bases, connected trenches, and Cinder citadels. Clear and grade approaches after nearby terrain decoration finishes.
- Increase regional activity and supply recovery, give natural Overworld hostile spawning to the civilization sandbox, and simplify functional diplomacy to friendly, neutral, and hostile. Weather new frontier terrain and establish a registry-safe Cinder Marches biome.
- Bind quests to individual soldiers or trader stations. Synchronize available and completed quest icons per viewer, and let eligible traders recover completed contracts after the provider recovery interval.
- Replace tinted personnel textures with original 64-pixel faction uniforms, distinct roles, and individual faces.

2026-12-03 09:30 — Add civilian residents, contextual dialogue, and hillside trench grades

- Populate towns and civilian workplaces from separate, persistent resident budgets. Add distinct adult and child models and clothing, local activity and shelter destinations, and noncombatant behavior.
- Add localized NPC conversation and role-based personal quest availability. Keep military and commercial services connected to the original interactions.
- Survey trench entrances and bound the depth and grade of connected cuts. Follow hillside contours and reinforce exposed banks where the route fits the terrain.

2026-12-03 10:04 — Refine regional NPC faces and uniforms

- Redraw faction uniforms with distinct field gear, caps, coats, gloves and boots. Give civilians two tailored wardrobes per appearance category and add clothing details for farmers, workers and shopkeepers.
- Vary adult and child faces with natural skin and individual features. Add distinctive swept cuts, bobs, plaits and tied-back hairstyles, including visible side and rear details. Render a clothed adult female torso profile using the current garment and native biped animation.

2026-12-03 16:29 — Refine NPC appearance and add modern faction districts

- Compose independently selected facial features, natural skin and eye colors, and hairstyles on the client. Add head-mounted hair, independent limb textures and garment layers while retaining native poses, equipment and child proportions.
- Expand civilian wardrobes by occupation and climate, and refine faction and role distinctions with raised pockets, straps and asymmetric sleeves.
- Add faction-led cities and smaller paved districts with homes, markets, offices, industrial buildings and headquarters. Connect their inhabitants, trade, occupation and roads to the existing regional systems.

2026-12-03 17:09 — Refine female NPC faces and hairstyle silhouettes

- Redraw female face masks with low two-row eyes, restrained highlights and clean cheek and chin pixels. Give short cuts distinct fringes, tucked sides and tapered napes.
- Place adult female hair on the head, shirt and jacket skin layers. Carry matching locks over the shoulders and down the back while preserving the existing wardrobe, torso and crew clearance.

2026-12-03 22:56 — Add local civilian wardrobes and retain four female hairstyles

- Keep the approved tucked bob, layered fringe, grey long sweep and long waves. Resolve older adult female appearance IDs to those styles while retaining each NPC's saved identity and colors.
- Add distinct farm, factory, mechanic, market, formal and children's outfits. Local fabrics and garment cuts vary by culture and biome, including maritime knits, Boreal fleece, Orkhon steppe coats, Dunewatch tunics and Northline wool vests.
- Dress general goods and resource merchants in local civilian clothes. Other trading posts continue to use their existing service clothing. Older civilian resource-pack sheets remain supported.

2026-12-04 00:36 ? Stabilize regional encounters and consolidate faction screens

- Deploy initial garrisons at site completion. Grade urban entrances, try smaller modern districts, and staff both sides of No Man's Land.
- Add rare ground patrols, exterior vehicle parking and stronger Cinder vehicle presence. Let infantry reroute around damaging blocks and use mounted weapon range when crews engage infantry.
- Open Alignment, Factions, Regions, Settlements, Sites and Map from the Faction Field Atlas. Limit the nearby-location HUD to settlements.
- Apply configurable civilian protection to alignment and NPC target selection. Restore child leg pivots after vanilla pose updates.

2026-12-04 00:36 ? Add NPC voices

- Add distinct adult male, adult female and child idle, hurt and death pools. Use stable pitch, randomized ambient intervals and hurt cooldowns.
- Add NPC voice volume and idle-frequency settings. Use positional Minecraft sounds and terrain footsteps for human infantry.

2026-12-04 04:07 — Expand patrols, exploration rewards and personnel management

- Give infantry area defense and patrol orders, post initial guards on towers and accessible rooftops, and add ladder connections to infantry movement.
- Widen vehicle patrols, bound engagement repositioning, and use HMG projectile obstruction for infantry fire checks. Crew costs and upkeep account for the underlying vehicle.
- Stock civilian and military exploration caches, add rare faction vehicles, and expand role-based hostile infantry salvage.
- Add persistent soldier cargo, death recovery, individual casualty removal, and automatic cleanup.

2026-12-04 14:26 — Distribute settlement loot and improve vehicle defense

Stock buildings and accessible floors with supply barrels, safes, and compatible ammunition crates. Keep vehicle salvage to one roll per eligible military site. Add craftable inventories and let defending vehicles search inside their assigned area for unobstructed firing positions.

2026-12-04 14:47 — Expand faction rosters and imperial settlements

Use weighted vehicle tiers in patrols, parking, commerce, crew recruitment, and salvage. Add British equipment to Maritime, expand Orkhon and Boreal, stock civilian machinery in suitable settlements, and retain legacy roster files. Show the available categories in the Field Atlas.

2026-12-06 23:03 — Balance infantry encounters and restore wartime reputation

Give random infantry time before they engage, use lighter regional encounter groups, and retain heavier weapons and veteran troops in organized forces. Add five persistent troop skill tiers, continuous infantry aim, and skill-based ground crew acquisition and aim error. Award unpledged players standing for eligible enemy patrol kills, with extra recognition at contested frontiers and attribution for HMG, MCHeli, and hired soldiers.

2026-12-06 23:25 — Add territorial recognition and settlement navigation

Use current territorial influence and witnesses for positive combat reputation. Open the regional map without an atlas, display explored terrain and political overlays, and allow settlement travel based on current standing. Add optional JourneyMap 6 overlays and faction radar icons. Expand personnel rosters and trader catalogs for larger displays and add direct trade page navigation.

2026-12-07 01:30 — Expand settlement travel, influence, and alignment

Major sites use server-validated travel with a shared cooldown and familiarity per destination. The Field Atlas identifies travel restrictions, shows military influence, and provides searchable settlement and capture views. Combat and capture use direct diplomacy, territorial recognition, and witnesses. Capture declarations carry immediate penalties, and qualifying captures award reputation once. English settlement names and faction alignment titles appear across the Atlas, trade, recruitment, and the redesigned HUD.

GVCO-controlled vehicle crews skip nuclear ammunition by default, wait to refill exhausted reserves, and use shared contacts to aim artillery at groups. The matching MCHeli Overdrive integration retains each vehicle's native firing and reload behavior.

2026-12-07 09:07 — Streamline the faction reputation HUD

Use smooth textures for the compact faction panel, continuous reputation scale, position marker, and recent-change notices. Keep the faction insignia, alignment title, and signed score together and label the scale from Hostile through Neutral to Allied.

2026-12-10 03:48 — Rewrite settlement registration, location and management

Record generated plots and fieldwork components in the existing settlement save. Recover legacy markers and preserve founding affiliation separately from current control. Show occupied, contested and abandoned positions in one Field Atlas directory with five categories, server-resolved location and action restrictions. Apply category-based travel eligibility while retaining configured destinations and the existing capture rules.

2026-12-10 05:16 — Add settlement sieges and finite defensive reserves

Declare an assault at a control point, through the Field Atlas, or by engaging assigned defenders. Player and NPC assaults share the settlement save, objective, reserve and occupation rules. Add persistent defensive waves, uninterrupted reserve recovery, withdrawal and consolidation, local siege feedback, and administrator diagnostics. Keep settlement identity and infrastructure when control changes.

2026-12-10 09:54 — Add the territorial campaign map and consistent settlement travel

Project operational influence from the current controller of each settlement, with configurable category radii and faction reach beyond the homeland. Show contested ground, physical No Man's Land and political control separately, and use the same reach for combat recognition. Preserve settlement homelands and update Atlas and JourneyMap markers during the session after conquest.

Add shaded survey terrain, selectable campaign layers, zoom and scale controls, original settlement icons, and direct settlement actions. Unify travel permissions and restrictions across both map views, the directory and server execution. Honor player-owned Charter destinations, positive diplomatic standing, destination familiarity, and safe arrivals.

2026-12-10 17:57 — Found and administer player factions

Found a faction from the Field Atlas with an existing uniform and insignia, a custom palette, and a doctrine built from registered equipment. Personal alignment informs founding diplomacy. Unaffiliated players can apply to join and founders manage requests and civilian policy through the Faction Office.

Use founded factions throughout conquest, map updates, recruitment and settlement travel. Choose the source of compatible vehicle crews. Transfer attributable Charter holdings into the original owner's founded faction, retaining site identity and infrastructure. Add administrator commands for factions, players, settlements, sieges, and personnel.

2026-12-10 18:34 — Restore siege eligibility for regional positions

Repair legacy Road Watch and Local Works capture flags in new and existing worlds. Let unaffiliated, pledged, and founded-faction commanders declare assaults without prior territorial reach. Keep local participation and siege defenses in effect. Track actual squad and crew command authority when deciding whether an assault is player-led. Report separate player and autonomous NPC conditions in military administration and restore the campaign map's assault control for the existing confirmation flow.

2026-12-10 20:50 — Preserve gun controls near NPCs and blocks

Reserve right-click for the held HMG gun so NPC interactions, crafting tables, and other block controls cannot interrupt firing or aiming. Switch to a non-gun slot to interact. Use the pickup key to collect dropped guns while armed.

2026-12-10 20:54 — Fix player faction standing and Field Atlas labels

Give founders and members maximum standing with their own faction while preserving each player's score from before membership. Let founders set nonmember reputation with their faction through `/military relation <player> <score>`. Add missing vehicle and diplomacy labels to the Field Atlas faction dossier.

2026-12-10 21:53 ? Plan and build modular settlements on natural terrain

Generate regional land settlements as connected districts. Grade each building and approach independently, persist surveyed plots and construction progress, and resume unfinished districts as chunks become available. Use resident Forge chunks during population, including pregenerator-managed chunks. Preserve existing settlement records and their buildings.

Add military, civilian, agricultural and waterfront building programs, rebuilt fieldworks, local streets, airside and vehicle facilities, and placeable furnishings. Update settlement bounds, services, population, Atlas roads and military administration as districts complete. Existing factions, capture, occupation and reinforcements continue to use the settlement registry.

2026-12-11 07:19 — Give factions distinct histories, homelands and standards

Connect faction origins and military traditions, including the Cinder pigman expedition, and introduce campaign diplomacy for new worlds. Set preferred and secondary climates, preserve established regions and adopt smaller homelands in newly assigned territory.

Add original faction arms, formation and subdued badges, Atlas and radar icons, ensigns, flags and banners. Include editable SVG artboards and comparison sheets. Generated standards follow the settlement controller through the existing occupation record. Document faction architecture, heraldry, territorial defaults and curated reference assignments.

2026-12-11 08:12 — Rebuild modular settlement architecture and interiors

Build new plots with room-specific footprints, faction roof and façade traditions, public courts, working bays, field and medical shelters, and a reusable furnishing library. Add the Architecture inventory tab and survival recipes.

Group new districts around civic streets and shoreline approaches. Add street markings, sidewalks, selected verge clearance and wider airstrip sections. Preserve saved routes, unfinished legacy building plans, settlement identities and capture authority.

2026-12-11 15:42 — Reshape modular building exteriors and remove asphalt centerlines

Use the curated Minecraft builds to shape street-facing volumes, roof profiles, overhangs and recessed entrances. Add barrel hangars, low hardened shelters, a cantilevered control cab with an attached operations wing, layered commercial frontages, stepped tower crowns and protected hospital arrivals. Retain the recorded plot dimensions and circulation paths.

Remove automatic centerlines from roads, yards and runways. Existing centerline blocks use the plain asphalt texture. Crosswalks and helipad markings remain available on their dedicated variants.

2026-12-12 03:53 — Rebuild NPC wardrobes and Cinder Raider appearance

Compose civilian clothing from independent garment, footwear and accessory art. Add climate and cultural wardrobes, civilian workwear, tailored outfits, warm layers, dresses, skirts and occasional adult beachwear. Keep the approved adult female hair profiles and add cropped, gathered and braided styles. Give civilians classic or slim arms.

Give each military faction distinct field, crew, service and cold-weather clothing with miniature heraldry. Show existing rank and specialist differences on the uniform. Cinder Raiders use living pigman faces, snouts and ears that move with the head, and foundry-inspired uniforms. Legacy human infantry use the same wardrobe system.

Save regional wardrobe context and synchronize it to observers. Existing residents retain their culture under occupation. Save migration preserves entity identity and gameplay equipment.

2026-12-12 18:56 ? Diversify faction field clothing and add NPC spawn eggs

Lower the swept civilian hairline and extend temple coverage. Fit girls' longer rear hair over lowered hoods and use a front plait with daypacks. Continue adult hair markings over lowered hood fabric.

Select and save faction-specific field outfits, independent garment cuts, protective equipment and accessories. Give the Insurgency a broader civilian and surplus wardrobe and the Free Company personalized commercial gear. Adjust selection by assignment, rank, experience and climate. Preserve Cinder Raider anatomy, equipment behavior and the civilian wardrobe.

Add creative spawn eggs for military presets, civilians and traders. Egg-placed civilians and traders persist independently of settlement population and service records.

2026-12-13 00:57 — Give GVCO cultures distinct civilian wardrobes and military uniforms

Add regional civilian outfits for farms, rail yards, markets, ports and towns, with separate child clothing. Tailor military outfits as complete combinations of garments and footwear. Standing armies retain recognizable issued uniforms, while regional forces, the Insurgency and the Free Company use clothing suited to their supply and institutions. Officers and vehicle crews use distinct cuts where their duties warrant it. Preserve Cinder faces, snouts, ears and tusks.

Fit cloth masks, gaiters, balaclavas and respirators to the portrait's eye height. Refine headwear, sleeve and footwear shapes, split coat panels and hair layers. Keep the previous portrait and wardrobe context when converting saved military appearances to the new outfit format. Record and synchronize the selected outfit and cosmetic equipment independently of gameplay armor.


2026-12-13 05:07 — Plan regional development and rebuild new GVCO settlements

Use founding-region depth to favor frontier strongpoints, interior towns and cities, and coastal development where surveyed water supports it. Give founding cultures separate development weights, districts, materials and building forms. Reduce abandoned development in inhabited regions.

Plan connected streets and service lanes, then place attached frontages, housing courts, institutions, works, farms and installation compounds. Generate building rooms, stairs, façades and roofs from the parcel program. Construct new districts in saved chunk slices. Require usable pavement and shore access for specialized sites and fall back when the terrain cannot support them.

Blend developed ground into existing slopes with graded banks and retaining edges. Let airfields choose a separate pavement grade with a connected taxi approach. Carve shallow shore lips and berth beds where an existing navigable channel can support the waterfront.

Keep existing buildings, occupancy records and legacy construction plans. Continue to use the settlement registry for capture, homeland, footprints, faction services, discovery and maps.

2026-12-13 13:10 — Repair settlement generation and adapt district access to surveyed terrain

Accept shallow buildable ground and resolve district terrain after population. Recognize compatible modded vegetation, preserve bedrock and existing edits in development areas, and protect surveyed or built footprints from neighboring vanilla lake population. Retry construction from bounded batches of surveyed Anvil chunks when a pregenerator unloads them.

Apply structure spacing to real reservations and existing structures. Use larger founding regions by default in new worlds, with separate clearance for minor sites. Keep saved region grids and prior construction plans. Require a city's commercial and residential districts before city registration, and require the corresponding built facilities before registering an aviation or waterfront archetype.

Fit streets and parcels to surveyed grades, detour around localized obstacles where possible, and connect regional roads at completed exterior approaches. Record candidate decisions, district progress and registration in generation diagnostics.

2026-12-13 14:55 — Expand regional settlements and separate military site planning

Survey native terrain at coarse scale before reserving neighborhoods, then resolve foundations against populated chunks. Connect detached districts with graded streets and bridges and reclaim bounded shallow pools where parcels need them. Save the individual districts, routes and completed slices. Project capture and influence through completed development while retaining the settlement's original objective and founding record.

Build regional roads between compatible sites and link secondary approaches to completed corridors where grades permit. Give checkpoint, observation, field camp, trench, base and specialist installations their own required facilities and terrain rules. Existing region grids and completed site records remain valid.

2026-12-14 20:28 — Add faction succession, military commissions, and diplomatic conduct

Let founders dissolve their factions from the Faction Office. Add operator previews and explicit territorial transfers, saved member notices, and recovery for interrupted transitions and orphaned faction records. Transfer settlements across unloaded dimensions while preserving their registration, infrastructure, and reserves.

Offer military commissions from 100 alignment with enlistment and equipment access earned through personal standing. Confirm the transfer of personal holdings and recognize commanders for conquests in service. Let founders submit as vassals with retained identity and membership, or declare independence while surrendered settlements retain their controller.

Add historical restitution with a persistent deadline and one return reward per settlement. Base diplomatic reactions on credible reports, formal alliances, wartime status, and faction civilian policy. Make mass aggression immediately hostile and allow qualified sovereign founders to form lasting NPC alliances.

2026-12-14 20:52 — Keep recruited soldiers and crews persistent

Use native entity persistence for recruits. Release live roster and platoon references when chunks unload, and reconnect the saved soldier UUID to its existing assignment when the chunk returns. Restore compatible MCHeli vehicle and seat links as the saved entities become available.

Add dismissal for one, selected, or all out-of-area soldiers in Personnel. Dismissal clears the recruits from their roster and group assignments without loading their chunks.

2026-12-16 23:03 — Persist military assets and improve infantry and crew movement

Reconcile recruited soldiers and owned ground vehicles by their saved identities. Keep last known positions for unloaded assets and distinguish unload, casualty and missing records. Apply dismissal to the original soldier on return and restore crew seats from native vehicle and personnel saves.

Route infantry and civilians over actual collision surfaces, across reachable water and around environmental hazards. Use synchronized low collision and eye height for deep swimming and crawlspaces with Combatives. Add staggered head movements during patrol, formation travel and guard duty while keeping firing direction under combat control.

Brake and route around nearby personnel and vehicles, and check the swept hull before turning. Let infantry clear a safe path when there is room. Attribute physical impacts from GVCO-operated MCHeli hulls separately from deliberate friendly attacks. Expose roster, route and traffic diagnostics.

2026-12-17 17:32 — Add regional sovereignty and military finances

Designate persistent regional administrative hubs. A hub's controller holds regional authority while other settlements retain their own ownership and founding identity. Regional infrastructure supplies patrols and bounded counterattacks, with saved manpower pools and local operations for displaced powers.

Accrue settlement income during active world time, pause it during assaults, and share revenue from eligible donations made in NPC service. Show financial estimates, deposits, hub status and sovereignty through Settlements, the Field Atlas, faction screens and JourneyMap.

Allow verified allies to transfer coins, rations and eligible holdings. Territorial offers require recipient acceptance and preserve the settlement's services, siege reserves and native defenders.

Let squads match a sprinting leader and recover lost formation distance on traversable ground. Show current readable holding and faction names on existing settlement traders.

2026-12-17 20:40 — Add campaign progression, achievements, and adaptive resistance

Record a commander's recruitment unlocks and campaign achievements across losses, allegiance changes, and restarts. Open Achievements from the GVC menu to see campaign history, current force, and progress in six categories. Select earned cosmetic titles from the existing Titles screen.

Assess committed troops, vehicles, and participants during an assault. Use the defending faction's existing roster, infrastructure, regional stock, and siege reserves to determine which responses it can deploy. Keep routine patrols on their existing local rules.

Add campaign administration diagnostics and extend the military acceptance tools with decision replay, catalogue export, and saved campaign inspection.

2026-12-18 06:05 — Keep JourneyMap territory visible across zoom levels

Align wide political samples with the discovery grid so partly explored areas keep their surveyed territory. Let region names display at close zoom and put authority and occupation details on a single region tooltip instead of on overlapping polygons.


2026-12-18 07:32 — Move military operations to Universal Quest Engine

- Migrate active contracts and progress to the UQE journal while preserving military accounts, discovery, cooldowns, givers, and promised rewards.
- Add staged operation objectives, report and delivery navigation, faction journal presentation, and optional gameplay tutorials.
- Settle delivery, currency, reputation, item rewards and completion statistics through retryable transactions with persistent receipts.

2026-12-19 18:15 — Separate military operations, dialogue and field training

- Open quest briefings, acceptance, reminders and turn-ins in NPC dialogue. Keep contract validation, issuer assignment and payment in GVCO's existing server paths.
- Register Operations, Training, Progression and Achievements subtabs with UQE. Military graph entries read GVCO's campaign ledger.
- Offer field training from the GVCO menu and carry it through authenticated territorial capture. Reserve reputation, siege, resource and weapon HUD space for navigation and notices.
