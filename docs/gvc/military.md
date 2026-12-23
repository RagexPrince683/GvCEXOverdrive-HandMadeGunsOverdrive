
# Military management

GVCOverdrive requires the matching Handmade Guns Overdrive build and Universal Quest Engine 1.0.1.1 on both client and server. The military systems run on Forge 1.7.10 with Java 8. Optional content packs and mods can contribute firearms, food, or rewards through existing item registries and the GVCO API.

For regional locations, trader commerce, and faction contracts, see [Factions and Survival](survival.md).

## Quest data and build dependency

Build the adjacent Universal Quest Engine checkout with its Forge 1.7.10 wrapper. GVCO compiles against the UQE development JAR and loads the separate remapped UQE archive in `mods`. Set `-PuqeDevJar=<path>` when the development archive is stored outside the adjacent checkout.

UQE stores assignments in `<world>/data/uqe`. On the first login after upgrade, GVCO imports saved contracts with their existing IDs and objective progress. It retires the old records after UQE durably records the import. Back up both the UQE files and the world data together for a consistent rollback.

GVCO settles contract payment through one retryable UQE reward. The server saves a player inventory checkpoint and its receipt together, then saves currency, standing, contract statistics and the payment receipt in the military account. After an interrupted settlement, UQE retries the same assignment ID. GVCO resumes from any recorded checkpoint. A missing prerequisite such as inventory capacity leaves the payment claim pending. The save filesystem must support atomic file replacement. For an integrated host, login reconciles a newer inventory receipt in `playerdata` if the host's copy in `level.dat` was saved earlier.

## Recruiting and commanding

Open your inventory and choose **Military** in the upper right, or run `/military`. **Overview** shows your army’s readiness, upkeep per Minecraft day, and estimated reserves. **Personnel** lets you scroll, filter by status, group identical units, and select a soldier for their assignments and equipment. **Factions** opens the Faction Field Atlas. Press **M** from the world to open the map directly. Change that key in Minecraft's Controls menu. Alignment shows signed scores, current standings, thresholds, trade and recruitment access. Factions shows each faction's doctrine, diplomacy and civilian policy. **Settlements** lists civilian and military positions near the player and within the charted map view. Your current position appears first, with **Here** on its row and the location HUD while inside its footprint.

Drag the map to pan, zoom toward the cursor with the wheel, or choose **Center** to return to your position. **Layers** toggles terrain and roads, political control, operational reach, contested ground, civilian and military positions, sieges, and travel. Established road links are shown as approximate routes. **Legend** explains the colors, borders and marker icons. Select a settlement to see its homeland, controller, relationship, occupation, siege and available services. The map offers travel and local siege actions directly from the selected marker. The Field Atlas also opens from existing Atlas items.

Atlas terrain is recorded incrementally from populated chunks that load normally in each dimension. Mapped samples remain visible after unload and sampled columns refresh after block changes; the Atlas never loads chunks for mapping.

JourneyMap 6 on Forge 1.7.10 shows persistent regional ownership as fixed world-space polygons on its fullscreen map, plus settlement markers and faction radar icons. Regional shapes are built from saved regional identifiers at a fixed 16-block geographic precision, merged without internal cell edges, and cached independently of viewport zoom and survey discovery. JourneyMap clips and transforms the same polygons at every zoom; the Field Atlas uses the same regional records and geometry. Hover over a region name for its authority, occupation, and administrative-hub details. JourneyMap 5 uses temporary waypoints for settlement information. Use the Field Atlas or settlement directory to travel.

Open the **Field Manual** from Overview or run `/military manual`. You can also craft the manual with a book and paper. Its searchable chapters cover your first recruit, orders, formation management, standing, allegiance, and settlement capture. The command chapter displays your current activation keys.

## Campaign and achievements

Open **Achievements** from the GVC menu. The campaign summary shows your historical stage, highest recruitment tier, current deployed-capable force, holdings, regional control, and daily revenue and wages. Use the six categories or the search box to find achievements and see their requirements. Hidden achievements enter the list and its totals when earned. The footer controls achievement notifications and sound on this client. Cosmetic achievement titles appear in **Titles** after completion and require an explicit selection.

Historical stage is the highest stage supported by a completed military milestone. The existing faction recruitment and alignment rules determine recruitment access. A survival hire also records the preset tier. Recruitment milestones map tiers 2 through 5 to campaign stages 1 through 4. Certain organized-force, victory and sovereignty achievements can also raise the stage. Exploration, ordinary transactions, treasury and title collections do not raise it.

Current strength is a separate snapshot of the account's valid military assets. Training, troop competence, actual weapons and armor, supply penalties, usable crews and organization contribute. Unloaded personnel count if their saved records remain valid. Destroyed hulls, dismissed soldiers, known missing troops, and administrative fixture personnel are excluded. A hull can contribute partial strength when understaffed or damaged. Older hulls get a category and readiness profile when their native entity next loads. Settlement revenue and wages are displayed as a sustainability estimate and do not directly buy a higher resistance tier.

### Assaults and reserves

Routine patrols continue to follow regional authority, local support and the Phase 3 limits. A survival assault uses troops, participating commanders and operated hulls present at the objective. Compatible allies must join the operation through an accepted declaration or qualifying local combat. A commander who keeps an army far away receives only a small contribution from total holdings, capped by the strength actually committed. Hostile operations at major cities and well-supported hubs can commit more waves. Defenders draw from their faction's existing roster and eligible parked vehicles. Their stats are unchanged.

The defense must have a legal deployment location, regional population room, the correct regional stock partition, and available siege waves. Local command and infrastructure still control which side can receive support. Regional counterattacks retain their source and destination cooldowns and finite formations. They still need supporting territory. The campaign system does not allocate any additional stock.

With defaults, an operation samples no more often than every 100 ticks. The lower-force threshold must persist for 2,400 engaged ticks before the assessed threat falls. Withdrawal or an unloaded objective interrupts that lower-force window. The last threat and committed waves survive in the site's siege record for up to 12,000 inactive ticks. Siege and regional reserve recovery continue on their own rules. Capturing an objective concludes the operation. Transfers preserve the stock already spent.

Capture credit follows an occupied-site survival victory and documented local siege participation. A nearby player with compatible allegiance gains major conquest credit only by contributing to the operation. Repeated capture of the same settlement UUID does not advance unique capture milestones. A personal city holding can grant an ownership achievement on migration. Legacy discovery, titles and verified military records can also be recognized without announcements. Combat, commercial and capture milestones require attributable evidence.

### Server settings and diagnostics

The `military.campaign` category in `GVCMob.cfg` contains `adaptiveResistance`, `historyPercent`, `holdingsPercent`, `committedForcePercent`, `maximumExtraPersonnel`, `assessmentIntervalTicks`, `lowerThreatTicks` and `operationMemoryTicks`. Default historical influence is 100% of the bounded stage modifier, holdings influence is 15%, and committed force is weighted at 100%. The default added personnel limit is six and the existing site and stock caps still apply. Disable adaptive resistance for the Phase 3 deployment policy with achievements and historical progression still enabled.

Operators can use `/militaryadmin campaign player <player>`, `campaign assets <player> [page]`, `campaign operation [nearest|site ID]` and `campaign metrics`. These show the saved progression evidence, asset breakdown, response decisions, actual deployments and telemetry. The tools under `tools/military-acceptance` replay the production policy and catalogue and inspect saved campaign records.

In **Treasury**, shift-click coins into the deposit slot or choose **Deposit all coins** to deposit coins from your inventory at once. Enter a withdrawal amount or choose a common amount, review the physical coin mix, then confirm. In **Supplies**, shift-click food into the deposit slot to preview its nutritional value and the time it will add to your reserves.

Right-click a Military Trader at a faction settlement or base. Select an offer to see its equipment, tier, discounted price, upkeep, and eligibility. Locked offers show their reputation or allegiance requirements. Confirm the hire from the selected offer. The unit arrives with its preset equipment and follows its owner. Coin items can come from hostile infantry, raid supply crates, modpack loot, quests, or server rewards.

### Battlefield controls

| Control | Action |
| --- | --- |
| Hold `[` | Open the command wheel. Point at a sector and left-click to select or issue an order. Right-click goes back. Release closes the wheel. Use the mouse wheel or **More groups** to page through groups. |
| Press `]` | Open quick command mode. Press `0` for Everyone, `1`–`8` for assigned quick slots, or `9` for Ungrouped. Tab enters the group browser. Page Up and Page Down switch pages there. |
| Quick category and order | After selecting personnel, press `1` for Movement, `2` for Engagement, or `3` for Formation. Press the number next to the order. Backspace goes back. Escape cancels. The overlay closes after an order or when it times out. |

Change both activation keys under **Options → Controls → GVCO Army Command**. The number shortcuts are active inside the quick overlay. Aim your crosshair before opening either interface. Move, Defend, and Patrol use the block in view. Attack uses a living target in view. The server checks authority and range, confirms the order, and briefly marks accepted destinations.

**Follow** tracks your current position. **Regroup** recalls the formation to the spot where you issued the order. **Hold** anchors the formation at its current leader’s position. **Wait** leaves personnel at their current positions when they are out of combat. **Defend** assigns an area to watch. Soldiers move within it, engage enemies nearby, and return after contact. **Patrol** centers the route on the marked position. Mounted crews use a wider radius than infantry. **Cease fire** and **Fire at will** control engagement independently of movement orders. **Return to garrison** uses an accessible local post. Choose Line, Column, Loose, or Double Column in the Formation category.

The command range applies in the current dimension. A nearby unit can relay an order to the rest of its eligible assigned platoon. Everyone targets the eligible groups and unassigned personnel in range. Personnel remain assigned when their chunks unload.

Aim at a block, open quick commands, and select **Fire Support** after selecting a formation or Everyone. Use **Fire one round** to order each available crew in that selection to fire once. Select a crew by its position to inspect its ammunition, issue a single order, or cancel its pending shot. The panel shows the cursor position and the crew's current or most recent order. A friendly spotter is unnecessary for this manual command.

Fire support requires a hired operator and compatible, loaded MCHeli indirect-fire equipment. Cease fire pauses the order. Active orders survive reload with the vehicle and crew assignment. After a shot, cancellation, or native firing error, the crew resumes its existing orders. Fired rounds continue on their native trajectories. Old support-request items retain their saved registry IDs and explain the new command when used.

### Military groups

Open **Personnel → Military groups**. Use **+** to create a group, then choose it in the group list. Ctrl-click personnel on the left to select across multiple rows and pages. Choose **Assign** to move the selection to the current group. Assigning to **Unassigned** returns personnel to the unassigned roster. **View group** filters the left roster and **View all** clears that filter.

Select an assigned officer and choose **Set leader**. Use **Clear leader** to remove the assignment. The group panel shows deployment, upkeep per Minecraft day, current orders, and a warning when leadership requirements are unmet. Hover the summary to see unit composition. Use the arrows to reorder a group and click **Slot** to cycle through the eight quick slots or clear the slot. Group names can be changed after creation. Deleting a group returns its personnel to the unassigned roster.

- `/military roster [page]` shows personnel UUIDs, status and last recorded dimension and coordinates. `/military crew assets [page]` lists owned MCHeli ground hulls, including unloaded hulls.
- `/military assign <unit UUID> <leader UUID>` keeps the legacy nearby squad assignment for ungrouped units.
- `/military order <order> [unit UUID|group UUID|all|-]` uses the same order handling. With no selection, it uses the closest eligible squad. Use `-` for Ungrouped.
- `/military relation` shows personal reputation with known factions.
- Operators can use `/militaryadmin balance <player|UUID> [signed delta]`, `/militaryadmin relation <player|UUID> <faction> <score>`, and `/militaryadmin occupy <faction> [owner]`. The occupation command targets a nearby eligible post.

The existing Squad Command Device remains registered for saves. Set `Military.Command.legacyDevice` to true to restore device use and crafting.

The command wheel follows the press-and-hold selection pattern used in Battlefield and Minecraft radial menus. The keyboard overlay uses group, category, and order stages. The personnel and faction panels use a selection list with context for the selected group or faction. [Battlefield field manual](https://eaassets-a.akamaihd.net/eahelp/manuals/battlefield-1-pc-uk.pdf) · [GTNH Radial Menu](https://github.com/Navatusein/GTNH-Radial-Menu) · [Mount & Blade: Warband manual](https://forumcontent.paradoxplaza.com/public/29550/Warband_Manual_English.pdf) · [Bannerlord order interface](https://www.taleworlds.com/en/News/413) · [Freeman squad customization](https://store.steampowered.com/news/posts/?appids=773951&enddate=1525116008) · [LOTR alignment](https://lotrminecraftmod.fandom.com/wiki/Alignment)

## Settlements and respawns

### Regional settlement generation

GVCO 1.4 generates new land settlements as connected building plots. The existing five settlement categories still control conquest, influence and travel. The settlement's subtype describes its physical layout. The Field Atlas shows built streets when its Infrastructure layer is enabled. JourneyMap uses the existing settlement markers.

The window of reserved plots comes from the world seed, generator settings, the founding region and the selected archetype. Districts survey their own terrain and can finish as their chunks populate or are visited again. Small buildings can use separate grades. Roads connect those grades with bounded cuts, foundations, retaining sides and short crossings. Optional facilities can be substituted or omitted when their foundation or access fails. The command core, its approach and the control point must be built before the settlement is registered.

Save a normal backup before updating any modpack. Existing populated chunks, structures, settlements, factions, reserve stocks, ownership and siege records retain their original data. The new generator handles newly populated land. Explicitly authored legacy templates and offshore rigs still use their existing routines. A work-in-progress district can need a later visit if a pregenerator saves and unloads its chunk before the preceding district finishes.

| Environment | Planning and building choices |
| --- | --- |
| Open coast | Fishing villages, waterfront districts and naval installations are eligible. Individual docks require a landward entrance and actual water under the deck. |
| Rivers | Small fishing and waterfront facilities are eligible. Streets cross only short stretches of shallow water. |
| Hills | Compact modules, retaining foundations and routes between local elevations. Elongated airfield programs favor easier terrain. |
| Agricultural land | Farm towns can include fields, farmhouses, barns, silos, greenhouses and market access. |
| Forest and jungle | Building and road clearances are local. Woods between plots remain part of the landscape. |
| Arid regions | Sandstone and compact flat-roofed architecture complement dry regions. |
| Frontier | Smaller strongpoints and connected trenches remain available along eligible regional borders. |

Founding cultures influence development weights, district selection, building forms, façade and roof design. The same culture adapts to different climates. Capture changes the flag, personnel and services through the existing occupation system. Buildings retain their founding design.

The planner surveys land boundaries and reserves shared routes before assigning parcels. Fortified positions concentrate along frontier land while major civilian programs favor the interior. Airfields reserve a level runway and connected apron. Waterfront programs require surveyed water and a usable approach. Specialized MCHeli stock requires the corresponding completed infrastructure. See [settlement architecture](architecture.md) for programs and vehicle envelopes.

#### Generation settings and diagnostics

`Military.Regions` still controls `proceduralSites`, dimension eligibility, grid sizes, candidate percentages and regional rules. The `Military.SettlementGeneration` category in `GVCMob.cfg` controls new modular plans.

| Setting | Effect |
| --- | --- |
| `minimumClearanceBlocks` | Adds clear space between planning areas. |
| `cityMinPlots`, `cityMaxPlots` | Set the scale of optional city district expansion before density and terrain checks. |
| `buildingDensityPercent` | Reduces optional buildings and city expansion. Required infrastructure and the core remain. |
| `localGradeLimitBlocks` | Sets the ordinary building grade tolerance. Main streets and defense works have additional tolerance. Aviation pavement requires a common surveyed grade. |
| `personnelPerFormation`, `groundDeploymentSlots` | Cap the site's original personnel allocation and vehicle deployment pads. Zero disables the corresponding allocation. Existing regional staffing rules still apply. |
| `specialInstallationPercent`, `waterfrontPercent` | Weight specialized military and waterfront layouts. Zero disables the corresponding selection. |
| `cityWeight`, `townWeight`, `military_installationWeight`, `large_fortified_positionWeight`, `small_fortified_positionWeight` | Set the relative template selection weight by category. Zero disables that category for new plans. |
| `architecturalVariation`, `streets`, `defensiveBarriers` | Control optional variants, surfaced streets and barriers. Turning off streets keeps narrow access paths. |
| `disabledOptionalFamilies` | List optional building IDs, such as `tower_block`, to omit. Disable specialized programs through faction archetype weights or the global specialty percentage. |

The `Military.Settlements.Development` section controls the geography and detail of new plans.

| Setting | Default | Effect |
| --- | --- | --- |
| `frontierDepthPercent`, `transitionDepthPercent`, `heartlandDepthPercent` | 12, 25, 38 | Border, transition and heartland thresholds as percentages of homeland width. |
| `unclaimedDevelopmentPercent`, `frontierRuinsPercent`, `interiorRuinsPercent` | 16, 3, 1 | Abandoned generation weights by geographical context, subject to the existing abandoned-sites switch. |
| `ordinaryScalePercent`, `maximumExtentBlocks`, `exceptionalBuildingPercent` | 100, 288, 8 | District scale, compact development and special facility limits, and the chance of a larger program where its parcel fits. |
| `maximumNetworkExtentBlocks` | 640 | Survey limit for a connected city network. Towns and hamlets use shorter networks. Completed extent depends on geography, road grades and available parcels. |
| `exteriorDetail`, `furnishingDetail`, `landscapeDetail` | 2 each | Choose detail levels from 0 to 2. Structural floors, walls and stairs are present at every setting. |
| `earthworkTransitionBlocks`, `earthworkCutFillBlocks` | 6, 12 | Set the maximum horizontal blend into surrounding terrain and the vertical cut or fill for engineered terraces and pavement. Setting the transition width to zero selects the previous grading behavior for new plans. |
| `constructionChunksPerTick` | 2 | Maximum architectural district slices built in one world tick. Each slice belongs to one loaded chunk. |
| `profileAliases` | Empty | Entries such as `custom_faction=orkhon` reuse an existing founding culture profile. |

Use the corresponding faction subsection to configure `scalePercent`, `urbanWeight`, `militaryWeight`, `coastalWeight` and `ruralWeight`. The `districts`, `archetypeWeights` and `buildingWeights` lists accept comma-separated names or `name=weight` entries. Zero excludes an optional choice. Essential settlement services have required core programs. Changes apply when a site is reserved.

Use `/militaryadmin structure locate <category|definition|archetype|building>` to find completed facilities and `/militaryadmin structure plan [x z]` to see the plan in a chunk, its founding faction, districts, chunk progress and the reason a district was omitted. `Military.Diagnostics.debugLogging` traces candidate selection and rejection, reservations, district surveys, lake protection and registration. The candidate trace includes a search margin around generated chunks.

New worlds default to a founding-region width of 64 chunks (1,024 blocks). This gives ordinary cities up to 640 blocks of development and leaves territory for secondary sites. For campaigns using a network extent near 1,024 blocks, start new worlds with `Military.Regions.homelandSizeChunks` at 96 or 128 to provide more heartland and frontier space. Existing worlds retain their saved grid. `minorSiteAdditionalClearanceBlocks` adds clearance between small installations. Town-tier development reserves its planned districts and approaches before overlapping lower-tier sites.

New civilian sites survey terrain before reserving neighborhoods. A city can share its identity across separated neighborhoods along surveyed streets and crossings. Reserved and built districts, road slices and parcels are saved, so construction can resume in surveyed chunks already saved by a pregenerator. Vanilla geography uses the native density survey. Custom providers use coarse biome estimates followed by populated chunk surveys. Small enclosed pools can be filled during parcel grading. Connected waterways can carry bridges, with limits on depth and span. A city needs completed civic, commercial and residential development to register as a city. Airfields and naval bases need their aviation or waterfront facilities. Checkpoints, towers, trenches, camps and other military developments complete using their own required facilities.

`Military.Regions.factionRoads` enables links between nearby compatible sites. `maximumRoadLength` defaults to 512 blocks for new configurations. Configured limits still apply to existing servers. Saved road records track their alignments and completed chunks. Regional road works use chunks populated under the new planner and skip protected edits. Completed roads remain part of the map if players remove their blocks. Settlement capture and political influence use the settlement's existing identity, including developed districts where applicable.

In a disposable development world, enable `gvcoShowcase` and run `/militaryadmin structure modularpreview <definition> <archetype> <x> <z> confirm`. The tool uses loaded and populated terrain and writes real blocks without activating a capture point or spawning a population. Explore or pre-generate the preview bounds to supply additional chunks. A district starts when its surveyed terrain supports its required access and buildings. Preview generation changes the blocks in that development world.

Install Architecture v1 building assets in the server's `config/gvco-architecture` directory before startup. New plans can select installed designs by family, founding faction and footprint fit. Plans without a matching asset use the existing parcel renderer. Keep old asset revisions with the world backup so pending construction can resume. Use `/militaryadmin structure architecturepreview <definition> <asset> <revision> <x> <z> <rotation> confirm` in a showcase world to build an exact revision, with rotation from 0 to 3. The coordinates are the building's front connection. [Architecture v1 format](architecture-format.md)

A generated site registers once per dimension in the existing settlement save. The record keeps the settlement ID, founding affiliation, current controller, geographic components, trader stations, military roster and recovery state. The Field Atlas uses this information even when the objective and its occupants are unloaded. The settlement registry also supplies the operational influence query. Raid supply beacons retain their existing gameplay rules.

## Assaults and occupation

Engage assigned defenders at a hostile position to start an assault through combat. By default, two attacks on separate ticks or a lethal melee attack register a deliberate attack. The commander and attacking unit must be in the settlement battle area. Recruited infantry and supported vehicle crews can initiate combat for their commander. Regional patrols without a settlement assignment do not qualify as defenders for initiation.

Right-click the control point or use **Start capture** in the Field Atlas to declare explicitly. At neutral and friendly positions, repeat the control point interaction within five seconds to confirm the act of aggression. The Atlas gives a confirmation and a standing forecast. The original position requirements apply, including explicit template exclusions, allegiance and Independent Charter eligibility. Abandoned positions with capture enabled only require a short occupation hold. The control point stays linked to the settlement ID even if the marker block is replaced. A smaller physical marker identifies capturable positions without beacon services.

The attacker must remain in the loaded settlement battle area and occupy the control area. Its default radius is 14 horizontal blocks with a restricted vertical band around the marker. The commander can secure it directly or send troops to hold it while remaining locally present. Standing defenders, reserve troops and rival claimants can interrupt the operation. The defense roster uses persistent unit IDs and last known chunks. A temporarily unloaded local defender blocks occupation. A displaced unit outside the battle area does not count. A missing unit in loaded terrain is cleared after five seconds. Civilians, unrelated mobs and ordinary regional patrols are outside the defense roster.

An assault progresses from **Under assault** or **Contested** to **Securing the objective**. At the default 1,200 ticks, a secured occupied site transfers control. An abandoned site takes 200 ticks. Losing the objective or being contested decays progress at its normal gain rate by default. The withdrawal grace is 600 ticks. Withdrawal retains the controller, surviving defenders, and depleted reserves. Dormant or unloaded battles never gain progress. The HUD shows the current phase and blocking condition. **Settlements** shows reserve and recovery details, alongside access and travel restrictions.

NPC factions use the same siege and ownership rules. Default eligibility requires a hostile relationship, two combat-engaged formations, eight effective strength and at least two armed ground infantry. Recent damage to assigned defenders and a sustained presence of 200 ticks are required to declare. Weapon readiness, skill, health, mounted roles and combat vehicles contribute to strength. Each combat hull contributes once. To secure an objective, NPCs need 3:1 effective superiority, two ground infantry in the objective area, exhaustion of deployable reserves, and 3,600 ticks of uncontested control at the default player duration. Existing formations can move to secure the marker. Vehicle and artillery combat can contribute while infantry hold the objective. Nearby allied formations contribute when they have engaged and allied support is enabled. Cinder Raiders are excluded by the default eligible-factions filter.

A settlement has one recognized lead and one ownership transfer. NPC leads are selected by local strength, then faction ID for ties. A rival NPC faction can block occupation at the objective or take over the assault when it establishes the configured superiority. Rival player claimants contest the objective while present. If the lead withdraws, a local declared challenger can take over. An NPC occupation has a default 24,000-tick consolidation interval before another NPC assault on that site. The default limit is one active autonomous siege per faction per dimension. Player participation and rewards require a deliberate declaration or contribution to securing the objective.

## Reinforcement and recovery

| Profile | Reserve waves | Recovery per wave | Infantry cap per wave |
| --- | ---: | ---: | ---: |
| Small fortified position | 1 | 30 minutes | 2 |
| Large fortified position | 2 | 45 minutes | 4 |
| Town | 3 | 60 minutes | 4 |
| Barracks and lighter military installation | 3 | 60 minutes | 5 |
| Major military base | 5 | 90 minutes | 7 |
| City | 6 | 120 minutes | 8 |

The server settings are in `military.siege` in the GVC mod configuration. Set `reservesEnabled=false` or a profile’s `ReserveWaves=0` to disable those waves. Override the profile by site ID or layout with `archetypeOverrides`, using an entry such as `maritime_forward_base=4,75,6` for waves, recovery minutes and infantry cap. Site ID takes precedence over layout. Individual infantry caps accept zero. Use `dispatchIntervalTicks`, `failedDeploymentAttempts` and `deploymentSeparationBlocks` to tune deployment. The default dispatch interval is 480 ticks, with a minimum separation of 14 blocks and a limit of three consecutive failed dispatches. `occupationTicks`, `abandonedOccupationTicks`, `withdrawalGraceTicks`, `progressDecayPercent`, `occupationRecoveryTicks` and `combatInitiation` govern the player flow. Existing reputation multipliers remain under `military.reputation`.

A position dispatches one wave at a time when its standing defense is weakened. Successful infantry must fit the standing platoons, regional population limits and faction preset pool. Small positions use lower-tier infantry. Eligible military sites can include personnel for one existing unowned MCHeli vehicle with vacant operating stations. Waves use available equipment and do not create new vehicles. A deployment must produce at least one soldier or crew member to spend a reserve. An unavailable approach, full regional budget or missing roster can stand down dispatch without consuming any allocation. A partially deployed wave spends one allocation. Failed attempts persist and cannot be cleared by repeatedly cancelling and declaring. After legitimate recovery, dispatch can be attempted again.

Routine settlement infantry and crew replacements and the local settlement patrol spawner are suppressed during an active siege and for the default 12,000-tick consolidation window after it ends. Independent encounters and Cinder raids use their existing systems. They do not join the defending roster. Recovery starts after uninterrupted consolidation. Reserve waves recover incrementally using saved dimension uptime, including uptime while the site is unloaded. Time offline and time under siege do not count. Withdrawal starts a new uninterrupted recovery period. Occupation starts with zero reserves and a deferred standing garrison. Existing civilians, player squads, and buildings remain. Traders and permissions resolve the new controller at the same saved station. Control changes post a single server-side `SettlementOwnershipChanged` event.

Phase 1 saves initialize each missing reserve ledger once from its profile. In-progress Phase 1 captures close with their former controller intact because progress used different units and NPC claims could start without combat. A saved Phase 1 claimant’s declaration is retained to avoid issuing its aggression penalty again. Phase 2 stores active siege progress, claimant, defender positions by chunk, reserve balance, dispatch attempts, recovery timing and competitors with the settlement. Restarting preserves that state. Loaded forces must satisfy the battlefield conditions again before gaining progress.

Operators can use `/militaryadmin siege inspect [settlement UUID]` to see progress, blocking reasons, roster counts, reserves, failed dispatches, recovery and replacement suppression. With military diagnostics enabled, `/militaryadmin siege dispatch [settlement UUID]` makes a pending wave eligible for an immediate attempt under the normal manpower, spawn-space and reserve rules.

The directory includes the player's containing positions and registered anchors within 192 blocks, independent of discovery and interaction permissions. It also includes the known entries from the current map view. Where footprints overlap, the smallest containing component takes priority, followed by nearest anchor elevation and a stable ID tie-break. Other overlapping positions remain selectable. Natural plots use their constructed dimensions. Trenches and fieldworks use component bounds from their placed geometry.

| Category | Existing layouts and roles | Inherent fast travel |
| --- | --- | --- |
| City | Urban districts and civic districts | Eligible |
| Town | Regional and supply towns, markets, farms, lodges, Crossroads Coastal Exchange and Orkhon Frontier Camp | Eligible |
| Military Installation | Barracks, headquarters, depots, contract yards, forward bases, rigs, warehouse ruins, village occupation offices, smaller Cinder breaches and legacy bases | Configured per template. Ordinary installations with no override need a plot at least 19 blocks wide |
| Large Fortified Position | Fortresses, Boreal Frontier Fort, trench networks, tunnel compounds, Cinder citadels and larger breaches | Ineligible unless explicitly enabled by the template |
| Small Fortified Position | Checkpoints, towers, light trenches, trench lines, relays, waystations, fighting pits, covered nests, bunkers, ridge posts, barriers and tunnel hideouts | Ineligible unless explicitly enabled by the template. No bundled small position enables travel |

The old `SETTLEMENT`, `INFLUENCE`, `HOSTILE` and `ABANDONED` tags still describe internal generation and staffing rules. The layout determines a template’s category, so an abandoned bunker and an occupied bunker share a category. Existing site configuration can specify a `category` enum value. Each category supports capture. A template can still explicitly disable capture, and player access depends on the existing capture and travel rules.

Save data upgrades in place to settlement schema 2. Existing IDs, faction and player control, original affiliation, services and squad associations are retained. Legacy records with a saved plot width get an approximate three-dimensional boundary. Older flag-only data is consolidated by anchor, and a surviving marker can recover a missing record when its chunk loads. A marker by itself can recover its site type and a founding profile where identifiable. Exact former ownership, squad IDs, trader locations and capture history require the original record. Preview builds and legacy structures with neither a record nor a surviving marker cannot be identified reliably. Recovery never places structures. Conflicting or unreadable rows remain in `UnresolvedSettlements` for inspection.

Use `/militaryadmin structure debug [settlement UUID] [component number]` to check registration, the containing position, saved bounds, controller, eligibility and the last Atlas snapshot sent to the player. Run it without arguments after walking through a plot or use a known ID to inspect a site from another chunk in the same dimension.

The phase timings follow the Forge 1.7.10 City Center implementation in XenoFactions. GVC applies unit pressure to an existing beacon through its own occupation system. [XenoFactions City Center source](https://github.com/mchelioverdrive/Xenofactions-Multiversion/blob/09066c4/versions/1.7.10/src/main/java/com/hfr/tileentity/clowder/TileEntityFlag.java)

Pledged commanders capture for their faction. Unpledged commanders establish their own territory. Local reinforcements begin after a consolidation delay. Standing army units keep their direct orders and upkeep. Regional forces patrol on their own and draw on the local budget. Sneak-right-click an eligible independent guard to pay and mobilize that soldier into your standing army. Crew members and mounted units cannot be mobilized this way.

Use `/military charter <primary RRGGBB> <secondary RRGGBB> <name>` to set your independent faction's name and colours. See the [regional settlement guide](survival.md) for building styles, the atlas and the diplomatic matrix.

| Mode | Respawn behavior |
| --- | --- |
| VANILLA | Beds and world spawn use vanilla behavior. |
| HYBRID | Sneak-right-click a friendly beacon to bind it. A valid bound beacon takes precedence, with vanilla respawn as fallback. |
| BEACON_ONLY | Sleeping remains available by default. Death uses a bound friendly beacon, then a nearby eligible loaded beacon in the death dimension, then overworld spawn. A bed cannot set the effective respawn. |

A bound beacon must remain friendly, secure, and have a safe standing position nearby. The settings apply to the logical server in singleplayer and multiplayer.

## Ground vehicles and crews

Install matching MCHeli Overdrive builds with the Ground Vehicle API, UniMixins, and the same vehicle content on the client and server. Autonomous operation requires the Ground Vehicle API with `groundMobility` and `driveGroundPose`. Older compatible builds still support placement and crew assignment. Each of the seven faction rosters includes one default vehicle in each of fourteen categories. Selected new land sites draw one vehicle from the starting faction's roster. A live Creative Structure Plan or `/militaryadmin structure live` uses the same placement path. Geometry previews show the site alone. A blocked bay is skipped. A parked vehicle belongs to the Minecraft world and persists with it.

| Faction | Example MCHeli ID | Example site |
| --- | --- | --- |
| Defense Corps | `strykericv` | Corps Regional Fortress |
| Insurgents | `toyota_dshk` | Irregular Supply Camp |
| Free Company | `humveewithm240` | Company Contract Yard |
| Cinder Raiders | `uaz_kpvt` | Cinder Scrapyard |
| Crossroads Cooperative | `toyota_unarmed` | Crossroads Market |
| Dunewatch | `m151a2` | Dunewatch Water Stop |
| Northline Rangers | `tigr` | Northline Lodge |

GVCO uses actual MCHeli category, driver, and weapon definitions to generate one squad for vacant operating stations. Passenger seats stay available. Civilian vehicles such as the Crossroads Hilux arrive empty. The crew categories are `apc`, `ifv`, `tank`, `light`, `transport`, `artillery`, `emplacement`, and `anti_air`. GVCO plans routes through loaded terrain using hull clearance, wheel support, elevation, and the chassis's turning and reversing capabilities. The driver follows the route with native throttle, steering, and brake input. A route limits long reverse runs and leaves room to back up during turning, parking, or recovery. Crews check for changing terrain and traffic and pause before retrying an inaccessible destination. Move orders survive temporary interruptions. Sharp drops, water crossings, and terrain the native chassis cannot climb can still stop a crew.

Operating personnel continue to scan while traveling and using their weapons. Infantry and crews can remember several contacts at once and report sightings with the observer, position and time. A station tracks its last observation during a temporary interruption. Direct fire requires local sight and a valid native firing solution. Crew sensors test the seat view, gun position, and exposed hull sections. Glass can reveal a target while blocking weapons that cannot break it. HMG rounds use HMG block checks, including leaf penetration. Vehicle shots use the configured MCHeli breakable blocks. Crews select native weapons, ammunition variants, and firing modes per station. Operators stow their infantry weapon while seated and regain it on dismount.

Infantry and vehicle crews have five persisted skill tiers from Recruit to Elite. Most ordinary riflemen are Regular. Skill affects how quickly a soldier recognizes a target, settles their aim, follows movement, compensates for recoil, and resumes fire after losing sight. Infantry turn their actual firing direction with their head and gun. HMG still applies the weapon and ammunition spread. Ground crews using the updated MCHeli integration have skill-dependent direct-fire aim error within the vehicle's native traverse limits.

Infantry glance around on patrol, in formation, on follow orders and at rest. Soldiers on the flanks tend to look outward. Combat aiming and direct interactions take priority. Body rotation follows movement, and a carried firearm follows the torso until the soldier raises it to aim. The existing contact, sight and weapon rules still apply.

Infantry and settlement pedestrians plan routes against block collision shapes and usable ground surfaces. They may wade or swim to a reachable bank when a land detour would be more costly. Civilians prefer dry routes more strongly than soldiers. The planner checks clearance and footing during movement and avoids exposed fire, lava, cacti, military wire and unsafe drops where relevant to the entity. A safe route can require a detour or waiting for the destination area to load. With Combatives installed, compatible NPCs lower their collision and eye height for deep swimming and low passages and stand again when there is room.

Random infantry have a short spawn grace period and shorter engagement ranges. Most carry light weapons and have Recruit or Regular skill. Dangerous regions can field larger groups and an occasional experienced gunner. Organized garrisons, supply raids, and vehicle formations draw from their military rosters. Cinder settlements can field Furnace Guards and Ash Captains even though ordinary nighttime raiding parties rarely have a support gunner.

Weapon crews scan when idle and use the ammunition, reloads, traverse rate, elevation, and depression limits of each native station. Under Attack orders, mobile crews can turn or reposition when terrain or weapon limits prevent engagement. Move and Hold keep their assigned destinations. Under Defend, vehicles use their mounted weapons against hostile vehicles within native engagement limits. The infantry perimeter still applies to ground crews engaging infantry. They can operate compatible guns and unguided rockets, use clear ballistic arcs on supported artillery, and acquire native AA and AT seeker locks. Camera-steered, wire-guided, and laser- or point-designated weapons remain player-operated. MCHeli retains responsibility for projectile flight and damage. Player occupants retain their seats. Civilian vehicles and crewless vehicles receive no autonomous controls.

Crews favor rapid direct-fire guns against exposed infantry and lightly protected vehicles. Against armored ground targets, they consider anti-tank seekers and any native gun that can deliver meaningful damage under the target definition's hull protection. A crew without a suitable shot holds a designated attack order until it has an eligible target.

Mobile vehicles on Defend use a short route around the assigned position. A blocked defender searches for a clear firing lane across that area and resumes local defense when the search runs out or combat ends. Area patrols use the wider configured radius. Attack and Patrol crews can attempt a new firing position within their orders. Move, Follow, and Regroup retain their destinations. Hold keeps the vehicle in place.

Faction equipment comes from `config/gvc-military/ground-vehicles.json`. Categories accept arrays of entries with an exact MCHeli `id`, `tier`, and relative `weight` from 1 to 1000. An existing category-to-ID string remains valid and retains its previous availability and pricing. Existing config files are read as written. Move an earlier generated copy aside to extract the new bundled roster on the next launch.

Ordinary regional patrols draw from Common, Standard, and Reserve vehicles in their combat categories. Command sites can deploy Advanced and Exceptional equipment. Merchants rotate up to two variants per category at ordinary posts and three at command posts. Crewed offers use the same rotation and identify the selected vehicle. Advanced listings require at least 1,200 reputation. Exceptional listings require 2,800 and a pledge to the issuing faction. Common and Reserve vehicles cost 85% and 70% of their normal listing price. Advanced and Exceptional vehicles cost 140% and 190%. Crew signing and upkeep still use native vehicle capability.

Agricultural and industrial categories use civilian MCHeli definitions. Applicable farms, markets, cities, and works yards can park these vehicles. A major military site that succeeds on its one vehicle salvage roll draws an eligible military category, then a weighted variant from that faction. Exceptional salvage uses half its configured weight, with a minimum of one.


Infantry and vehicle crews under fire look for an accessible position with blocks between them and the attacker. After reaching cover, they look for nearby allies they can reach under cover. Infantry on Defend keep their own position and elevation. Defenders posted indoors look for nearby cover within the roofed area. Troops with critical health and squads that lose most of their members in combat can temporarily flee. Immobile vehicle crews can leave their stations if they rout. Troops retain their original orders and squad membership.

- Look at a ground vehicle within eight blocks and run `/military crew` to see its category, staffing, squad UUID, and owner. Near a faction recruitment trader, use `/military crew <category>` to hire the needed personnel and fill their stations in one transaction. The trader's normal standing and recruitment rules, personnel limit, and per-member price and upkeep apply. Traders that carry Equipment can sell their faction's configured vehicles as standard MCHeli deployment items. Higher-price vehicles require higher standing.
- The Recruit tab at a surface recruitment post lists crewed vehicles from the trader's faction roster. Each offer includes the vehicle and personnel for all native operating stations. The price includes the vehicle, personnel fees, and a surcharge based on hull protection and the onboard weapons. Staffing a vehicle you already own uses the same crew fees and capability surcharge. The same capability contributes to crew wages. Existing hired crews pick up the capability wage when their vehicle is next resolved in a loaded world. View the quoted total and crew upkeep before hiring. A successful hire parks the vehicle nearby, assigns it to the player, and adds the mounted crew to their roster. When the post cannot provide clear, level parking, the hire leaves the player's coins and roster alone.
- Use `/military crew dismount` to release your crew from their stations. Move a qualified crew near another vehicle you own and use `/military crew assign <squad UUID>` to reassign it. Capture an intact unassigned vehicle with `/military crew capture`. Use `/military crew release` to relinquish ownership of an empty vehicle.
- Bring an owned military group next to your transport and use `/military crew board <group UUID>`. Available passenger seats fill first and additional personnel stay outside. Issue Move or Regroup to the crew to carry boarded troops to the destination. They dismount on arrival, and `/military crew unload` deploys them manually. Stationed faction transports can carry nearby patrol troops from their own site toward the patrol waypoint. Passengers keep their infantry squad throughout the trip.
- Operators can look at a placed vehicle and run `/militaryadmin crew faction <faction>` to staff it from an enabled faction's loaded personnel presets. For example, `/militaryadmin crew faction cinder_raiders` assigns Cinder Raiders. Use `/militaryadmin crew spawn <faction> <category>` while looking at a clear, level surface within eight blocks to deploy and staff a vehicle from that faction's configured roster.
- New admin crews use the same faction relations, native vehicle controller, and initial supplies as site crews. Mobile crews start on Patrol around their station and static crews start on Hold. `/militaryadmin crew station` orders an existing mobile crew to Defend their current area and restores starting supplies to the vehicle. The `hostile`, `friendly`, and `hired [player|UUID]` shortcuts use Insurgents, Defense Corps, and Free Company respectively. The hired option defaults to the operator and uses the selected player's personnel capacity and upkeep.
- Use `/militaryadmin crew dismount` to remove assigned GVCO personnel from their stations. Aim at an occupied vehicle and run `/militaryadmin crew debug` to inspect its order, crew stations, navigation intent, route, requested and actual heading, last replanning reason, contact source and age, and per-station weapon status. Selecting any member of a vehicle crew for a GVCO order sends the order to its crew squad.

Ground crews brake for friendly and neutral personnel, anticipate nearby traffic and check clearance along a turn before committing to it. The driver can wait for a gap or seek another route while retaining the current order. Nearby infantry can step aside when they find safe footing and rejoin their route afterward. Crew debug reports traffic braking and rerouting counts. The matching MCHeli build provides the native collision footprint, brake estimate and contact attribution. A physical impact can still cause damage. A friendly or neutral impact from a GVCO-operated hull does not count as a deliberate attack.
- `Military.GroundVehicles` enables integration, `siteCrews` for automatic staffing, `crewControls` for native NPC operation, `capture`, and `infantryTransport`. These default to `true`, as do `seatReplacement`, `directFire`, `indirectFire`, and `guidedFire`. Candidate discovery runs about every 24 ticks by default (`decisionInterval`). Each station checks up to six new candidates every four ticks (`sightChecks`, `sightInterval`). Base optical awareness (`targetRange`) defaults to 192 blocks, with a 512-block maximum. Mounted weapon reach extends awareness of vehicle contacts up to `vehicleAwarenessLimit` (640 blocks by default, configurable to 1024). Optical discovery uses loaded chunks, and individual mounts still enforce their own ranges. Local routing defaults to a minimum 28 ticks between searches per vehicle (`routeInterval`), up to 192 chassis poses expanded per search (`routeNodes`), and at most two search updates per dimension per tick (`routesPerTick`). When the compatible MCHeli build is present, `config/gvc-military/ground-vehicles.json` defines one bare MCHeli content ID per faction and category. Leave a category empty to skip it. A site defines weights in `categories` and site-local parking `x`, `z`, and `turn`. Turn 0 faces the front gate and 1–3 rotate clockwise in quarter turns. Invalid or mismatched IDs are logged and excluded.
- `Military.Perception` sets `memoryTicks` to 240 ticks and `infantryAwareness` to a 72-block minimum by default. `infantryEngagementScale` defaults to 1.5 for non-close-range weapons. Contact memory is rebuilt on server reload. The server must have the target and sight path loaded. Client render distance and MCHeli's LOD settings govern presentation. Native weapon definitions govern shot and lock range, and squad orders and garrison boundaries still govern permission to fire.

In crew debug, each sweep counter shows the in-progress and last completed sweep. Priority checks cover the current target, designated contact, and recent threat. The diagnostic also retains the ID of the last candidate rejected by the station's optical check.

Mod and map integrations can query `MilitaryVehicles.vehicleId(String faction, String category)` and `MilitaryVehicles.crewType(Entity)`. Call `MilitaryVehicles.staff(Entity, String faction, UUID owner)` on the logical server thread with a loaded MCHeli vehicle and a known GVCO faction. It returns the number of soldiers mounted. Pass a null owner for faction personnel or a player UUID for hired personnel that enter the military roster.

Insurgent Regional Redoubts and Free Company Regional Bastions have reserved open-air artillery pads. When a site's weighted selection picks artillery, it uses the pad at the configured turn. Native validation checks the rotated footprint, support, overhead clearance and an eligible weapon station. Artillery requires a template with a pad and the matching MCHeli emplacement API. The ordinary parking coordinates continue to apply to other vehicle categories.

Autonomous indirect fire can use a fresh first-hand or relayed position for a valid hostile contact. Set `squadSightRange` and `crewRelayRange` under `Military.Perception` to adjust the existing 48-block squad and 30-block nearby-infantry report limits. A zero value disables that form of sharing.

### Ground crew regression checklist

- In a normal world, give owned tracked and wheeled vehicles Move orders across level ground, up and down steps, and around a building. Record the requested route, hull heading, positions, and arrival. Change a crossing during the drive and check for braking, reversing, replanning, and resumption of the same order.
- Place a hostile after startup and have another hostile enter sight while a station is already tracking. Check that closer threats can take priority, that stone masks a contact, and that glass and foliage follow the configured weapon collision behavior.
- Observe a driver and gunner from a connected client while the hull moves. Check turret yaw and elevation, actual firing and ammo use, empty hands while seated, and restored infantry equipment after dismount. Check a fixed mount and a mobile vehicle with a traverse limit.
- Check direct guns, unguided rockets, artillery, and AA and AT seekers with their native ammunition and allowed arcs. Confirm Cease Fire and player-occupied station behavior.
- Verify that infantry in the same squad can discover contacts separately, receive recent sightings, lose dead or stale contacts, and keep their movement orders. Save and restart with an active crew order to exercise seat and squad restoration.
- Profile several active vehicles alongside infantry after chunks have warmed. Record active vehicle counts, tick timing percentiles, and route search stacks. Check dedicated server startup with MCHeli and GVCO startup with MCHeli absent.

## Currency and food

Currency is stored per player UUID as an integer, with a maximum balance of 9 quadrillion. The four coin items have stable registry names GVCMob:MilitaryCoin0 through GVCMob:MilitaryCoin3. Their default values are 1, 10, 100 and 1,000. Server deposits and withdrawals validate the amount, the balance and inventory space before committing. Withdrawals use the fewest possible coins for the configured denominations. The default mixes are six 100-value coins for 600 and 1, 6, 3, and 7 coins of the descending denominations for 1,637. A withdrawal that cannot fit in the inventory leaves the balance intact.

Food is converted to integer supply points:

    round(hunger × hungerMultiplier + (2 × hunger × saturationModifier) × saturationMultiplier)

The default multipliers are 2 and 1. These values measure potential restoration before Minecraft's per-player hunger and saturation caps. Values are read for the actual ItemStack so metadata-sensitive foods work. Generic Forge container items and vanilla soups return their empty containers. If the return will not fit, the deposit is rejected. Explicit overrides can assign a fixed value to an item or item variant. Blacklists take precedence. Farmer's Delight Legacy's Forge 1.7.10 ItemFood entries use this same path.

Every hired unit has separate wage and food costs. The server charges from the owner's account on elapsed world ticks and warns when payment or supply fails. Units can be charged while unloaded, and charging while the owner is offline is configurable. After the grace period, shortages can affect movement, reaction, accuracy and reload speed. Desertion is optional. HMG NPCs have unlimited reserve ammunition and still go through normal magazine, firing and reload mechanics.

## Server configuration

The following categories are written into the ordinary GVCMob Forge config. Preset and weapon definitions appear in config/gvc-military/ after initial startup.

| Category | Option | Default |
| --- | --- | --- |
| Military.Recruitment | enabled | true |
| | legacyRecipes, legacyHiring | false, inherits legacyRecipes when first generated |
| | invulnerableTraders, traderReplacementTicks, traderReplacementMarkers | false, 12000 (0 disables replacement), true |
| | playerPersonnelLimit | 64 |
| | reputationPerHostileKill | 1 |
| Military.Command | legacyDevice, radialMenu, quickCommands | false, true, true |
| | groupLimit, groupSize | 24 groups, 32 personnel per group |
| | requireOfficerForGroupOrders, enforceLeaderCapacity | false, false |
| | commandRange, targetRange | 96 and 80 blocks |
| | orderCooldownTicks, quickTimeoutTicks, markerTicks | 4, 160, 100 |
| Military.Occupation | enabled, reinforceWhileContested | true, false |
| | reinforcementInterval, reinforcementDistance | legacy peacetime interval, 96 blocks |
| | garrisonSize, patrolSize | legacy beacon strength divided by 2 and 4 respectively (8 and 4 for new configs) |
| | garrisonReplacementRate, patrolReplacementRate | 2 and 1 per wave |
| | territoryRadius, patrolRadius | 48 and 24 blocks |
| | captureStrength, territoryHoldTicks | 1000 display points, legacy 600-tick value used to seed the siege setting |
| | factionCapture, updateInterval | true, 20 ticks |
| | factionRelations | Built-in matrix unless overridden. |
| | playerRespawnMode, respawnSearchRadius, blockBeaconOnlyBedSleep | VANILLA, 192 blocks, false |
| Military.Economy | denominations, maxWithdrawal | [1, 10, 100, 1000], 100000 |
| | hostileCoinDrop | up to 4 base-denomination coins |
| | hungerMultiplier, saturationMultiplier | 2, 1 |
| | foodOverrides, foodBlacklist | empty; rotten flesh and poisonous potatoes are blacklisted |
| Military.Upkeep | interval, processingInterval | 24000, 100 ticks |
| | currencyMultiplier, foodMultiplier | 1, 1 |
| | chargeUnloaded, chargeOffline | true, false |
| | graceIntervals, desertionIntervals | 2, 7 after grace |
| | penalizeUnpaid, penalizeHungry, desertion | true, true, false |
| Military.Diagnostics | debugLogging | false |

The config accepts food entries in mod:item or mod:item@metadata form, with =points appended for overrides. Upkeep uses whole supply points and coins.

## Reputation and allegiance

Faction identity follows soldiers and stations. Player standing controls access to trades, contracts, and pledges. Insurgency standing starts neutral and Cinder standing stays permanently hostile. Faction-to-faction scores use symmetric `faction,faction=score` entries under `Military.Occupation.factionRelations`. War opponents can award alignment for recognized combat against hostile personnel. Target tier, class, and rank affect the amount. A soldier can retaliate against a recent attacker independently of long-term standing.

Each faction's `civilianPolicy` in `factions.json` governs its troops and how it reacts to reports of atrocities. `ENCOURAGED` lets troops target enemy civilians. `ALLOWED` and `DISALLOWED` tell troops to spare civilians. Factions using `DISALLOWED` condemn credible reports of deliberate civilian or trader killings and massacres, including offenses against unrelated factions. Factions using the other policies still punish attacks on their own population and can react to attacks on a formal ally. Older faction overrides inherit their built-in policy. Custom factions default to `DISALLOWED`.

Players can earn standing before pledging by defeating troops in genuine military deployments. War opponents recognize the action inside their controlled territory, near their border or settlements, in a shared conflict, or when their soldiers witness it. Multiple reasons use the strongest applicable multiplier for each faction. Captures can change recognition as regional control changes. Killing members or allies of the player's pledged faction, player-controlled troops, and replacement garrisons is excluded from gains under the default settings. The reward limit and signed HUD notices also apply to weapon and recruited-soldier kills.

| Minimum reputation | Standing | Highest recruitment tier | Discount |
| ---: | --- | ---: | ---: |
| −1,000,000 | Hostile | 0 | 0% |
| −100 | Unfriendly | 0 | 0% |
| 0 | Friendly | 1 | 0% |
| 100 | Trusted | 1 | 5% |
| 200 | Trusted | 2 | 5% |
| 400 | Respected | 3 | 10% |
| 800 | Honored | 4 | 15% |
| 1,200 | Distinguished | 5 | 20% |
| 2,000 | Distinguished | 10 | 20% |

The previous stock standing table upgrades to these defaults. Customized tables retain their values. Recruitment uses personal alignment and honors a preset's higher individual minimum. Officers require at least tier 4 and senior officers require at least tier 5.

The Faction Office **Service** tab and a recruiter's **Allegiance** panel show commissioning eligibility. Both open a confirmation before accepting a commission. The Faction Office also handles renunciation. See [Military commissions and vassalage](#military-commissions-and-vassalage) for ownership, personnel limits, and leaving penalties. Recruitment always costs at least one coin.

| Military.Reputation option | Default |
| --- | --- |
| standings | Entries use `minimum,label,maxTier,discountPercent`, with the defaults above |
| lossPerKill, allegianceFriendlyFirePenalty | 4 and 6 before modifiers |
| firstStrikePenalty, selfDefenseWindowTicks | 2 and 200 ticks |
| massacreKillThreshold, massacreWindowTicks | More than 10 qualifying kills in 600 ticks |
| alliedAggressionMultiplier, atrocityCondemnationMultiplier | 0.5 and 1 |
| classificationModifiers | heavy=1.25, marksman=1.25, anti_armor=1.5 |
| attributePlayerKills, attributeHiredKills, attributeSubordinateKills, attributeVehicleKills | true |
| attributeIndirectKills, shareParticipation | false |
| attributionWindowTicks, retaliationTicks | 200, 160 |
| rewardPlayerOwnedVictims, rewardReinforcements | false |
| rewardedKillsPerWindow, rewardWindowTicks | 16 kills per 1200 ticks |
| allegianceCooldownTicks, allegianceLeavingPenalty | 1200 ticks and 25 standing |
| notifications, notificationInterval | true, 80 ticks |

Only recorded attackers can receive participation credit. When enabled, indirect attribution uses recent recorded damage for an environmental death. Shared participation gives other recent attackers partial credit. The gain budget persists across restarts. The massacre window tracks recent combat in memory. The resulting alignment is saved normally. The former `friendlyAggressionMultiplier` and `rewardTraderKills` settings are retired.

### Travel, influence, and capture

The Field Atlas lists nearby positions and charted locations. Use **Settlements** to search, filter by controller or category, inspect services and capture restrictions, and center the map. Approach a site's flag to read its capture forecast and declare a capture. Starting an operation applies aggression penalties immediately. A completed qualifying capture can earn the player standing with the defeated faction's wartime opponents who learn of the action. A patron can credit an operation completed on its behalf. One player capture can pay out per natural site. Player-owned and administrative transfers cannot establish a repeatable reward.

Cities, towns and eligible military installations offer travel. Installation definitions can override `fastTravel`, and forts remain field positions. Founders and approved members can use eligible destinations controlled by their faction. An unaffiliated commander can travel to an eligible personal holding. Ordinary destinations require strictly positive standing and a non-hostile diplomatic relationship. A siege, nearby combat, optional settlement discovery, cooldown, or an unsafe arrival can block the trip. The server rechecks arrival terrain and occupancy on departure and can read existing destination chunks for that check. Opening or panning the chart never loads a destination. The default cooldown is 30 minutes, calculated against the last successful trip. Each visit multiplies the gap above the configured minimum by 0.9. Positive diplomatic standing uses the existing rank discount on that same gap. The default floor is 3 minutes. See `Military.Travel` for the cooldown, familiarity, combat lock, and discovery settings.

Homeland records the original civilization and terrain profile. Settlement control follows conquest while the homeland stays fixed. Controlled sites project operational reach using their current faction. `Military.Territory` sets base radii measured from the settlement marker. Small and large forts use 128 and 256 blocks, towns 384, military installations 384, 512 or 640 by subtype, and cities 768. The controller's `frontierReachPercent` faction profile scales reach outside its homeland. Custom profiles default to 100, and existing built-in overrides inherit their profile's value. For example, the Orkhon Crown uses 140 and Northline uses 55. These values apply to operational reach. Homeland generation, structure placement and faction relations use their existing profiles. Move custom radius settings from the former Military.Reputation border and site extension keys to Military.Territory when updating a server.

Influence declines with distance from a position and grows with strategic importance and overlapping friendly sites. A site retains direct control of its occupied ground. Its inner half-radius can form a controlled zone where there is a clear controller. The map marks hostile overlap as contested even where a settlement still retains direct control. Physical No Man's Land is a terrain biome and has a separate map symbol. Untouched homeland provides cultural context. Combat reports require operational reach or a legitimate witness. Formal allies of a victim can react to reported aggression. Subordinate witnesses report through their sovereign. `Military.Reputation` controls witness range and reward multipliers. `Military.CaptureReputation` controls the value by site class.

Terrain records come from already loaded, populated chunks around players. Older sampled terrain remains readable, and terrain surveyed again gains the No Man's Land annotation. The campaign map retains its terrain sampling and navigation, while regional fills, boundaries, names, and administrative hubs come from persistent, cached world-space geometry rather than zoom-dependent territorial snapshots. The optional JourneyMap integration requests bounded pages of saved regional records and retains their native overlays while panning; it never force-loads terrain chunks.

Alignment titles describe standing. Allegiance and military authority have their own thresholds. The HUD shows the selected faction's title and signed score, with zero at the center of its scale. Recent reputation changes appear below the scale. By default, **Left** and **Right** cycle factions, **Up** selects your pledged faction, and **Down** toggles the HUD. Change these keys in Minecraft's Controls menu, or use the Atlas **Alignment** tab to compare factions. `config/gvc-alignment-hud.cfg` controls position, scale, and startup visibility.


### Territorial restitution

Capturing an established settlement from a third-party occupier can prompt its historical faction to request the land back. The personal holder or the controlling independent player faction's founder receives a message. Open **Faction Office → Restitution**, select the settlement, and return the land, decline, or decide later. Returning the land keeps the settlement's ID, homeland, buildings, and registry data and uses the regular ownership transfer. Any current siege must end before agreement. The settlement's dimension must be loaded to return it. A change of controller, including dissolution, cancels outstanding requests.

The default personal alignment changes with the requesting faction are +25 for a return, −10 for a refusal, and −5 if the request expires. A site can award the positive alignment only once. The decision window is 24,000 server ticks by default, about 20 minutes at 20 TPS. It persists across saves and keeps running while the server is active. **Decide later** leaves the original deadline in place. Configure the values and deadline in `Military.Restitution` (`returnAlignment`, `refusalPenalty`, `expirationPenalty`, and `expirationTicks`).

### Player-founded factions

Open the Field Atlas and select **Faction Office**. An unaffiliated player can choose a faction name, two hexadecimal colors, an existing emblem and uniform, an equipment doctrine, and a civilian policy. The creation preview shows registered equipment. Confirm founding to establish the faction and convert eligible personal holdings. The founding price defaults to zero and is configurable through `Military.PlayerFactions`. The faction keeps its ID through renames, and each new founding gets a fresh ID.

The doctrine determines new troops, specialist kits, garrison replenishment, reinforcement waves, and the military equipment available from occupied sites. Doctrine options use registered HMG weapons, configured MCHeli ground rosters, and compatible registered helicopters, fixed-wing aircraft and small craft. Where available, aircraft and boats are sold by command-level quartermasters and deploy through their native items. Missing entries fall back to compatible infantry equipment or leave an unavailable vehicle class unlisted. Individual vehicles depend on the installed packs and server configuration. The current MCHeli personnel bridge handles ground vehicles and fixed artillery.

Ordinary factions start at neutral standing by default and become hostile at −10. Cinder Raiders remain permanently hostile. A sovereign founder can declare hostility or war. Personal alignment and faction-to-faction diplomacy are separate. At founding, positive personal alignment contributes one tenth of its value up to 59 diplomatic points, and negative alignment contributes down to −100. A sovereign founder at 500 personal alignment with an eligible NPC faction qualifies for a formal alliance at 60 diplomatic points. The alliance benefits the membership and persists through minor changes in alignment. Explicit diplomatic settings and permanent restrictions take precedence. Set `diplomacyDefaults` to `2` on a faction entry to retain explicit custom initial standing and hostility thresholds.

The office displays civilian policy as **Prohibited**, **Permitted**, or **Encouraged**. Their command values are `disallowed`, `allowed`, and `encouraged`. It controls the faction's own response to civilian attacks and its NPC conduct under the existing rules. Other factions still assess the attack according to their own relationships and policy. The founder can manage the policy and rename the faction through the office.

Local influence and witnesses determine which factions learn of combat. Credible first strikes and aggression against non-hostile troops affect the victim and formal allies who know of the incident. An unrelated faction with a Prohibited civilian policy can condemn witnessed deliberate civilian kills or a massacre. Defending yourself and fighting hostile military personnel remain legitimate combat. The default massacre threshold is the eleventh qualifying kill of the same non-hostile faction in 600 server ticks. Directly attributed losses caused by personal troops or crews count toward that threshold. The resulting hostility applies even at high alignment. The combat window, penalties, and 500-alignment automatic alliance threshold are configurable in military reputation and diplomacy settings.

An unaffiliated player can select a founded faction and confirm an application. The receiving founder can approve it while the applicant is offline. Own-faction membership provides standing for access while the member remains in good standing. Hiring, military stock, and commission limits use the underlying personal alignment and tier. **Leave Faction** ends membership and preserves personal soldiers, crews, groups, equipment, and funds.

The founder can use `/military relation <player> <score>` to set a nonmember's reputation with the founder's faction. The command accepts previously seen players by name or UUID, including offline players, and scores from -1,000,000 to 1,000,000. Faction-to-faction diplomacy remains separate from personal reputation.

For a crew contract, aim at a compatible vehicle while within reach of an authorized recruitment station and refresh **Crew Hire**. Select an eligible source and confirm. The server verifies the vehicle, its native crew stations, the player's permissions, available contracts, personnel limits and price. The console equivalent for players is `/military crew hire <type> <faction>`.

#### Military commissions and vassalage

Open the **Service** tab in the Faction Office to see your personal alignment, commissioning requirements, recruiting tier, and the next threshold. Eligible NPC factions offer a commission at **100 alignment** by default. Confirming the commission transfers your personal settlements, in any dimension, to the faction. Conquests made in its service also belong to that faction. The settlement directory records the commander who led a successful conquest. Your recruited personnel and military groups remain under your command.

| Personal alignment | Default recruitment access | Commissioned personnel limit |
| --- | --- | --- |
| 0 | Tier 1 basic infantry and security, where independently offered | — |
| 100 | Tier 1 and eligibility for a junior commission | 8 |
| 200 | Tier 2 specialists and support | 12 |
| 400 | Tier 3 experienced troops and improved stock | 24 |
| 800 | Tier 4 elite units, officers, and equipment | 40 |
| 1,200 | Tier 5 and advanced vehicle or military stock where offered | 64 |

Individual contracts and vehicles can require a different minimum. The default high-capability vehicle requirements extend to 2,800. The general personnel cap still applies. Configure standings and `allegianceMinimumAlignment` in `Military.Reputation`, `commissionPersonnelLimits` in `Military.Recruitment`, and a faction's override in its `factions.json` entry as `pledgeAlignment`.

A new player starting at zero can earn the commission through deliveries, recoveries, and hostile patrol contracts before pledging. The bundled early contracts generally award 6–12 alignment, so 100 takes roughly 9–17 turn-ins when contracts are the sole source. The actual pace depends on local offers, completed objectives, and credited combat. Routine purchases don't grant alignment.

Founders can submit their faction. Review the affected settlements, members, and military assets before confirming. A player-faction recipient must approve the application. The subordinate keeps its founder, membership, identity, and internal organization. The suzerain gains its holdings and future conquests, and controls external diplomacy. Internal membership and personal command remain separate from sovereignty and alignment-based recruitment.

Select **Renounce Allegiance** to end a commission. The default alignment cost is 25 and the default cooldown is 1,200 ticks. A subordinate founder can **Declare Independence** to restore diplomatic authority. Settlements transferred or conquered for the former sovereign keep their current controller. Existing campaigns retain their previous ownership until a confirmed transition or conquest.

#### Dissolving a faction

A founder can select **Dissolve Faction** and review the confirmation screen with the member, settlement, military group, and conflict counts. Dissolution returns settlements to the founder as Personal Holdings, or to Independent control when the founder cannot be resolved. Holdings returned this way stay personal if the founder starts a new faction. Settlement IDs, homeland, buildings, footprints, and available reserves remain. Existing garrisons and crews tied to settlements follow the successor. Personally recruited soldiers and crews keep their individual owners and equipment. Membership, applications, and the dissolved faction's alliances and restitution requests end. Members receive a notice in game or at their next login.

Operators can enter `/militaryadmin faction delete <faction>` for a preview. Add `confirm` to dissolve it, or use `/militaryadmin faction delete <faction> transfer <target_faction> confirm` to transfer land to a valid sovereign. Commands accept an ID or an unambiguous name. Quote names containing spaces or command words. Built-in factions cannot be deleted. The command supports offline players and rewrites registered holdings in unloaded dimensions. On startup the server resumes interrupted transitions and repairs recognizable references to missing player factions without requiring a new world.

#### Existing saves

Independent Charter holdings remain usable as personal holdings. When the owner founds a faction, eligible attributable holdings transfer through the existing settlement registry. Their settlement IDs, homeland, infrastructure, reserves and compatible active siege state are retained. Old player-controlled units and crews retain ownership, equipment and squad connections. Personal balances and standing carry forward. Older pending membership requests need to be confirmed again before approval if they predate the territorial consequences screen. Structurally invalid records that the registry already quarantines remain available for inspection.

#### Military administration

`/militaryadmin help [group]` is available to operators. Use stable faction IDs from `faction list` and settlement IDs from `structure list`. `nearest` selects a settlement in the sender's current dimension. The listed ownership, diplomacy and siege operations that require `confirm` update the same saved services used in gameplay.

| Group | Commands |
| --- | --- |
| `faction` | `list`, `info <id>`, `create <founder> <name_with_underscores> [doctrine]`, `rename <id> <name>`, `delete <faction> [transfer <target_faction>] [confirm]`, `relation <id> <id> <-100..100> confirm`, `policy <id> <disallowed|allowed|encouraged>`, `member <add|remove> <id> <player>` |
| `player` | `info <player>`, `alignment <player> <faction> <score>`, `pledge <player> <faction>`, `unpledge <player>` |
| `structure` | `list [filter] [page]`, `locate <id|category|faction>`, `info <id|nearest>`, `debug [id|nearest]`, `owner <id|nearest> <faction> confirm`, `teleport <id|nearest>` |
| `siege` | `info [id|nearest] [player <online player>|npc <faction>]`, `start <id|nearest> <player <online player>|npc <faction>> confirm`, `cancel <id|nearest> confirm`, `reserves <id|nearest> <amount> confirm`, `recover <id|nearest> confirm` |
| `personnel` | `list [faction|player] [page]`, `spawn <faction> <role> [amount confirm]` |
| `squad` | `list [faction|player] [page]`, `info <id>` |
| `crew` | `faction <faction>` to staff the targeted vehicle, `spawn <faction> <vehicle category>`, `station`, `dismount`, `debug`, `hired [player]` |

Player-led conquest follows the commander's sovereign service faction or personal claim and requires participation at the settlement. A new faction can claim its first position and expand beyond its current reach. All five categories support capture independently of fast travel. The Field Atlas confirms the target and intended owner. Use the flag twice when declaring against a neutral, friendly, or allied controller. Older default Road Watch and Local Works records are upgraded on load. To keep an intentional `"capture": false` override for one of these templates, give the corresponding entry in `regional-development.json` a `"captureVersion": 1` field.

Siege inspection reports the target rule and the selected attacker's eligibility. Use `start <id> player <online player> confirm` for a player-led test or `start <id> npc <faction> confirm` for an autonomous test. The prior `start <id> <faction> confirm` syntax is an alias for the NPC mode. NPC test starts require an existing war, recent local combat and enough engaged forces. An operator can start after those checks without waiting out the normal autonomous muster timer. Test starts use normal siege progression without awarding operation reputation or conquest quest credit.

Crew deployment uses native compatible stations. Structure debug and teleport require an in-game operator. Significant administrative ownership and diplomacy changes appear in the server log. Existing crew, structure preview and inspection aliases still work. `/militaryadmin occupy independent <owner>` is the compatibility route for explicitly assigning a legacy personal holding.

### NPC ground crews

With the matching MCHeli Overdrive build, GVCO crew operators skip nuclear-classified weapons unless `Military.GroundVehicles.allowNpcNuclearWeapons` is enabled. Equipped weapons use their native magazines and reloads. After a station exhausts its magazine and reserve together, `npcReserveRefillTicks` adds a 240-tick wait before replenishing the configured reserve capacity and beginning a native reload. Set it to zero for finite reserves. Autonomous fixed and mobile artillery target groups of observed hostiles. Player-issued fire missions still use the chosen coordinates.

### Custom factions

Edit the server’s `config/gvc-military/factions.json` array and restart. Preserve IDs across saves. The `camp` property chooses an existing beacon appearance. A new faction keeps its own identity for standings, treaties, trader offers, and reinforcement presets. Add custom IDs to `factionRelations` to define alliances or opposition and assign the same ID to a unit preset. Set its preferred climates in `biomes` and permitted secondary climates in `secondaryBiomes`, and create regional sites using the new ID. These lists govern natural generation and do not constrain occupation or conquest. Existing homeland assignments and discovered Atlas sectors keep their saved grid. See the [faction design and geography guide](factions.md) for the default matrix, climates and heraldry.

Set `troopSkillWeights` in a faction definition to five weights in Recruit-to-Elite order. The weights apply around each unit's default skill tier. Set `skillTier` from 1 to 5 in a unit preset to fix the skill of its organized troops. Random encounters choose skill separately. `Military.TroopSkill` contains the reaction, aim error and extra dispersion multipliers. `Military.Regions` contains the encounter grace and range limits. `Military.Territory` sets the influence radii. `Military.Reputation` controls witness detection range and reward multipliers.

    {
      "id": "frontier",
      "name": "Frontier Guard",
      "description": "Militia defending remote villages.",
      "camp": "regular",
      "color": 7788672,
      "initialReputation": 0,
      "hostileBelow": -100,
      "tradeRequired": -100,
      "recruitRequired": 0,
      "entryTier": 1,
      "gainMultiplier": 1.5,
      "lossMultiplier": 1.25,
      "pledging": true,
      "allegianceRequired": 600,
      "allegianceDiscount": 8,
      "settlementCapture": true,
      "memberInfrastructure": true
    }

For this example, `frontier,maritime=40` makes the factions friendly and `frontier,insurgency=-75` makes them enemies. Define recruitable and reinforcement presets for Frontier Guard to supply its traders and garrisons.

## Custom presets and weapon overrides

Edit config/gvc-military/unit-presets.json on the server and restart. It uses a JSON array. The IDs are stable lowercase keys and should stay the same after units using them have been hired. A preset may reference a namespaced weapon ID, ordered classification pools, or both. GVCO tries the exact weapon first and then the first usable pool. A preset can have a secondary weapon and armor equipment. The armor rating applies independently of worn armor. The resistance fraction is a separate reduction.

Example array entry:

    {
      "id": "frontier_guard",
      "name": "Frontier Guard",
      "description": "Maritime infantry for frontier garrisons.",
      "faction": "maritime",
      "classification": "heavy",
      "tier": 3,
      "primary": "HandmadeGuns:M16A4",
      "primaryPools": ["ASSAULT_RIFLE"],
      "secondaryPools": ["HANDGUN"],
      "ammunition": "HandmadeGuns:5.56mm magazine",
      "equipment": ["minecraft:iron_helmet"],
      "health": 26,
      "armor": 5,
      "resistance": 0.12,
      "speed": 0.29,
      "accuracy": 0.8,
      "dispersion": 0.85,
      "recoil": 0.9,
      "reactionTicks": 12,
      "range": 38,
      "reload": 0.9,
      "behavior": "support",
      "recruitmentCost": 44,
      "currencyUpkeep": 3,
      "foodConsumption": 5,
      "rank": 0,
      "capacity": 0,
      "requiredRelation": 350,
      "allegianceRequired": true,
      "recruitable": true,
      "reinforcementWeight": 3
    }

Behavior values are rifle, close, support, marksman, and anti_armor. Lower accuracy, dispersion, recoil, reaction and reload values improve the respective handling properties. Movement is a Minecraft movement attribute, engagement range is measured in blocks, and reload is a multiplier on the HMG duration. Optional equipment accepts wearable armor items. A positive reinforcement weight adds a preset to its faction’s reinforcement pool. Set `recruitable` to false to keep a preset out of trader offers. `requiredRelation` adds a preset-specific minimum to the standing and faction gates. To replace the standing tier gate for a particular preset, add `minimumReputation`. Faction and preset minimums still apply. Set `allegianceRequired` to true for membership-exclusive infantry or officers.

Use weapon-overrides.json to set a firearm's classification, opt into a compliant weapon disallowed by its pack, or disable it explicitly:

    {
      "HandmadeGuns:M16A4": {
        "classification": "ASSAULT_RIFLE",
        "enabled": true,
        "reason": "The standard Defense Corps rifle in this pack."
      }
    }

weapon-compatibility.json is rewritten at startup. It lists every registered HMG firearm, including content packs, with modes, magazine IDs, projectile type, compatibility status and reasons. A supported classification indicates that the registered weapon fits the handheld NPC integration. An unsupported or unclassified row explains missing data or compatibility restrictions. Physical tests are separately recorded for the weapons exercised.

## Mod integration

Use matching current artifacts on the client and server. The civilization overhaul uses its own canonical faction IDs and a fresh-world save format. Start with a fresh configuration directory when moving from a development build with the previous factions.

External mods can use `MilitaryEconomy.balance(UUID)` and `MilitaryEconomy.adjustBalance(UUID, long)` on the server thread. `MilitaryRelations` exposes faction identities, inter-faction scores, per-player reputation, and allegiance. `MilitarySupplies.coinItem(int)` exposes the four physical items for loot and quests, and `registerFoodAdapter` accepts stack-aware conversion and container handling for unusual food implementations.

## Settlement revenue

Open **Settlements** from the GVCO menu to see direct and donated revenue and compare both with military wages and ration consumption. The daily figures describe current conditions over 24,000 world ticks. The treasury shows deposited currency. Rations remain a separate upkeep requirement.

| Site significance | Base coins per Minecraft day |
| --- | ---: |
| Outpost, checkpoint or watchtower | 0 |
| Fortified position | 2 |
| Forward operating base | 4 |
| Military base | 6 |
| Village | 12 |
| Town | 28 |
| City | 64 |
| Port | 72 |
| Industry | 36, or 12 for a military installation |

Established capturable regional settlements use the existing significance and facilities. Civilian facilities add up to 16 coins for housing, 12 for service diversity and 6 for logistics. Harbor and trade plans add 18, market plans add 12, and industrial works and rail plans add 10. The settlement income multiplier applies to the total. Unoccupied and besieged sites accrue zero. Placed flags and temporary raid sites earn no revenue.

Personal holdings pay their registered owner. A player-founded faction pays its founder's treasury, which serves as the faction's sole disbursement account. Other members can receive support through allied transfers. NPC factions retain their remainder in a separate capped accounting balance. Their population, supplies and military reserve rules still govern deployments.

The server advances revenue on the Overworld's total tick clock, including time with no connected players if the dedicated server is ticking. Pausing a singleplayer world or stopping the server stops this clock. Settlement chunks can be unloaded. A known unloaded dimension retains its last saved settlement accounting state. The interval pass deposits whole coins and carries fractional earnings forward. Ownership and siege changes close the preceding period at the time they occur. A per-treasury unpaid cap limits withheld income, including income that cannot fit in a full treasury. Adjust `depositIntervalTicks`, `incomePercent`, `donationSharePercent` and `unpaidCoinLimit` under `Military.SettlementRevenue`.

Completing a legitimate conquest for an NPC patron grants a revenue share to the contributing player or their custom faction, paid through its founder. A voluntary commission or faction submission can also donate a settlement if Phase 3 records show that the player or submitting faction genuinely captured it. An entitlement earns income while the same patron owns the settlement and the beneficiary still serves that patron without hostile standing. It can resume when those conditions return. Faction dissolution ends eligibility for that faction's share. Each settlement has one agreement. Another conquest for the same patron preserves that agreement. A qualifying donation to a different patron can replace it. The payment is carved out of the settlement's existing revenue.

Existing worlds begin accounting when Phase 3 first observes a settlement registry. Earlier captures and transfers retain their ownership. Historical capture records lack sufficient provenance for a new donation contract, so existing donations are eligible only after a new qualifying contribution.

## Regional authority and allied transfers

Open **Field Atlas → Regions** to see the historical homeland, current authority, visible administrative hub and charted opposing installations. **Settlements** lists current control, significance, revenue and siege status. The Finance tab gives projected income and military costs per Minecraft day alongside the existing treasury balance and most recent deposit. The Field Atlas and JourneyMap 6 render territory from the same saved regional records and fixed world-space geometry; JourneyMap keeps each settlement's own colors and insignia. JourneyMap 5 presents the settlement markers it supports.

The administrative hub is stored by settlement UUID. The registry scores established candidates using development class, military and logistical significance, and distance from the regional center. A developed candidate can establish authority promptly. Sparse regions allow time for other sites to register before promoting a fallback. Later discoveries leave the saved designation in place. A lost hub stays the regional seat until capture or succession resolves its status. Permanently removed hubs are replaced from the remaining registered candidates. Structures, historical civilization, local ownership and siege records retain their identities through regional changes.

The authority receives routine command patrols where it can support them. Displaced powers need a surviving military position within its local operating radius. Organized counterattacks draw from supporting infrastructure, require hostilities and use the existing siege path. Regional reserves share a finite population budget and distinguish command, local military and irregular operations. Existing site-level siege reserves and deployed-unit persistence continue to govern their own state.

| Allied command | Confirmation |
| --- | --- |
| `/military transfer coins <player> <amount>` | The sender confirms the listed coin offer. |
| `/military transfer rations <player> <amount>` | The sender confirms the listed ration offer. |
| `/military transfer settlement <player> <nearest\|site ID>` | The recipient accepts after reviewing the holding. |
| `/military transfer` | List pending outgoing and incoming offers with clickable actions. |

Offers expire after 12,000 elapsed Overworld ticks. Players must serve the same available sovereign power and remain eligible when they confirm or accept. Resources can reach an offline account. Personal holdings may be transferred by their owner. Founders may grant a faction-held settlement as a personal holding to a current fellow member. Active assaults and expired offers block territorial acceptance. The settlement, territorial footprint, native stations, merchant counters, defenders and reserves stay attached to the original record. The recipient becomes the sole economic beneficiary of future personal revenue, and a transferred hub changes regional authority. Personal soldiers, groups, vehicles and crews remain with their owners.

Use `/militaryadmin region [x z]` for the saved hub, current authority, infrastructure, reserve balance and recent encounter attribution. Use `/militaryadmin economy <player> [nearest|site ID]` for the account projections and a settlement's contribution. The stopped-world tools under `tools/military-acceptance` audit the authoritative save records.

## Data ownership

- The overworld military account stores currency, food, personnel UUIDs, custom groups, standing, allegiance, and the reputation reward budget. Group assignment lives with the personnel record and is reapplied when a unit loads.
- The wheel, quick overlay, slash commands, and optional device send orders through one server command path. It resolves owned personnel and destinations on the server thread. The existing per-dimension platoon data stores active formation orders and layout.
- Faction definitions supply starting values and lookup tables. A player's saved account supplies their current standing. AI uses those values on existing target checks. Combat attribution records damage participants only when needed and aggregates notification updates.
- The beacon registry owns the settlement's faction and state. The tile renders and synchronizes its status. Traders, spawned garrisons, and patrol replacements use the same settlement record. The separate region index derives control from live occupation records. The atlas stores discoveries with the player's account.
- Management screens receive revision-based pages and summaries. Command overlays request compact group summaries on opening. The client draws accepted order markers and uses the interpolated living-render coordinates for status labels.

## Player interface development standard

Before designing a GVCO screen, review comparable Minecraft interfaces and relevant game screens in use. Inspect screenshots and implementation details, identify the decisions players need to make, then place supporting details behind tabs, selection, or tooltips. Preserve Minecraft’s normal inventory controls and GUI scaling. Use localized gameplay labels, readable numbers and time units, clear eligibility feedback, and server-authoritative confirmation for transactions.

Check new screens using the production mod and Minecraft’s native framebuffer. Cover small and large layouts, relevant GUI scales, empty and populated states, and installed inventory overlays. Revise the screen based on actual readability and interaction. The military screens use MineColonies’ distinct management views and Bannerlord’s selected-recruit preview as references. The selected entity preview uses vanilla’s inventory renderer, informed by NEI Resources and MobsInfo. [MineColonies town hall](https://minecolonies.com/wiki/buildings/townhall/) · [Bannerlord recruitment screenshot](https://store.epicgames.com/news/mount-blade-ii-bannerlord-10-tips-to-help-you-conquer-the-world?lang=en-US)

### Area orders and cargo

Initial garrisons can include sentries at guard positions, on watchtower decks, or on accessible urban roofs. Other defenders roam the grounds. Ground movement uses stairs, entrances, and corridors. Soldiers can take a connected ladder run when a floor change requires it.

Sneak-right-click a hired soldier with an empty hand to open **Soldier Cargo**. Items stay with that soldier across orders, group changes, and world saves. Cargo drops at the soldier's location on death. If the world disables drops or the soldier deserts while unloaded, the account returns the items to your inventory as space becomes available.

In **Personnel**, select a casualty in Unit Details and choose **Remove casualty** to clear the selected record. **Clear deceased** removes all casualty records. **Auto-clear deceased** also clears records after death processing. Death ends upkeep and resolves cargo before cleanup.

Personnel distinguishes active, unloaded, confirmed dead, missing and invalid records. Unloaded recruits keep their place in the roster and their group. Missing means the server revisited a recorded location and found no matching recruit. A soldier can reconnect to the roster if the original entity is found later. Each soldier and hull retains its own identity, equipment and position through native chunk saves. Crew seats bind to saved hull and personnel identities as each becomes available.

To release soldiers whose chunks are unloaded, open **Personnel → Dismiss personnel**. Select one soldier or Ctrl-click multiple rows, then choose **Dismiss selected** and confirm. **Dismiss all out of area** applies to all your out-of-area recruits, including those in other dimensions. Dismissal immediately removes their roster entries and group assignments. When the saved soldier next loads, GVCO clears the old ownership, orders and seat assignment on that entity. Cargo held through Military Management returns through the usual inventory recovery.

Operators can run `/militaryadmin persistence <player>` for roster status counts, owned hull totals and reconciliation statistics. For controlled tests with performance and movement sampling, see the [military acceptance probe](../../tools/military-acceptance/README.md).

| Setting | Default | Effect |
| --- | ---: | --- |
| `military.occupation.infantryDefenseRadius` | 14 | General defense radius in blocks. Assigned sentries keep to a small area on their platform. |
| `military.occupation.infantryPatrolRadius` | 34 | Infantry patrol radius in blocks. Natural patrols can use the site's larger authored radius within its territory. |
| `military.occupation.vehiclePatrolRadius` | 56 | Vehicle patrol radius in blocks. Site crews stay in their territory and regional patrols stay in their founding region. |
| `military.recruitment.soldierCargoRows` | 2 | Nine slots per row. Occupied rows remain accessible after a reduction. |
| `military.recruitment.vehicleCrewSigningCost` | 35 | Additional coins per newly hired crew member. |
| `military.recruitment.vehicleCrewCapabilityPricePercent` | 100 | Multiplier for the one-time vehicle capability surcharge. |
| `military.upkeep.vehicleCrewCapabilityUpkeepPercent` | 100 | Multiplier for the capability portion of a crew member's upkeep. Each crew member also receives two extra coins per interval. |

The [architecture guide](architecture.md) lists the construction and furnishing items, facility designs, and how unfinished legacy plans resume.
