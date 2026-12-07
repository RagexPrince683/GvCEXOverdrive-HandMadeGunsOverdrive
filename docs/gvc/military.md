
# Military management

GVCOverdrive requires the matching Handmade Guns Overdrive build on both client and server. The military systems run on Forge 1.7.10 with Java 8. Optional content packs and mods can contribute firearms, food, or rewards through existing item registries and the GVCO API.

For regional locations, trader commerce, and faction contracts, see [Factions and Survival](survival.md).

## Recruiting and commanding

Open your inventory and choose **Military** in the upper right, or run `/military`. **Overview** shows your army’s readiness, upkeep per Minecraft day, and estimated reserves. **Personnel** lets you scroll, filter by status, group identical units, and select a soldier for their assignments and equipment. **Factions** opens the Faction Field Atlas. Press **M** from the world to open the map directly. Change that key in Minecraft's Controls menu. Alignment shows signed scores, current standings, thresholds, trade and recruitment access. Factions shows each faction's doctrine, diplomacy and civilian policy. Regions, Settlements and Sites list nearby sites and local discoveries. The location HUD appears inside the bounds of a settlement.

Drag the map to pan, zoom with the wheel, or choose **Center** to return to your position. Terrain reflects sampled surface blocks from explored chunks, and dotted routes represent established road connections. Select a settlement to see its controller, coordinates and distance. **Fast travel** requires positive reputation with the current controller and an available arrival point. By default a trip has a 60-second cooldown, recent combat blocks travel for 12 seconds, and discovery is optional. Servers can change these settings in `Military.Travel`. Existing Atlas items continue to open the map.

JourneyMap 6 for Forge 1.7.10 can display GVCO territory boundaries and settlement markers and uses faction insignia for soldiers. JourneyMap 5 displays temporary settlement waypoints. The client configuration `config/gvc-journeymap.cfg` controls the overlays, opacity and radar icons. The Field Atlas is available with any minimap and with JourneyMap absent.

Open the **Field Manual** from Overview or run `/military manual`. You can also craft the manual with a book and paper. Its searchable chapters cover your first recruit, orders, formation management, standing, allegiance, and settlement capture. The command chapter displays your current activation keys.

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

- `/military roster [page]` shows personnel UUIDs, including deployed and unloaded members.
- `/military assign <unit UUID> <leader UUID>` keeps the legacy nearby squad assignment for ungrouped units.
- `/military order <order> [unit UUID|group UUID|all|-]` uses the same order handling. With no selection, it uses the closest eligible squad. Use `-` for Ungrouped.
- `/military relation` shows personal reputation with known factions.
- Operators can use `/militaryadmin balance <player|UUID> [signed delta]`, `/militaryadmin relation <player|UUID> <faction> <score>`, and `/militaryadmin occupy <faction> [owner]`. The occupation command targets a nearby eligible post.

The existing Squad Command Device remains registered for saves. Set `Military.Command.legacyDevice` to true to restore device use and crafting.

The command wheel follows the press-and-hold selection pattern used in Battlefield and Minecraft radial menus. The keyboard overlay uses group, category, and order stages. The personnel and faction panels use a selection list with context for the selected group or faction. [Battlefield field manual](https://eaassets-a.akamaihd.net/eahelp/manuals/battlefield-1-pc-uk.pdf) · [GTNH Radial Menu](https://github.com/Navatusein/GTNH-Radial-Menu) · [Mount & Blade: Warband manual](https://forumcontent.paradoxplaza.com/public/29550/Warband_Manual_English.pdf) · [Bannerlord order interface](https://www.taleworlds.com/en/News/413) · [Freeman squad customization](https://store.steampowered.com/news/posts/?appids=773951&enddate=1525116008) · [LOTR alignment](https://lotrminecraftmod.fandom.com/wiki/Alignment)

## Settlements and respawns

A flag anchors a permanent post record. The record keeps its faction, any saved player owner, boundary, trader stations, reinforcement schedule, and garrison and patrol squad IDs. Native camps and compatible structure packs use the same record. Raid supply beacons retain their raid and resupply behavior. A settlement works while its flag chunk is loaded. Reinforcement waves need a nearby player and use saved squad membership to enforce their caps.

Right-click a capturable beacon to open its listing in the Faction Field Atlas. Use **Settlements** or **Sites** to return to it. Select **Start capture** and hold within twelve blocks. Takeover has two phases. Lowering the defending colours and raising your own each take 30 seconds at one point of net pressure. Nearby friendly players and units add pressure, defenders subtract it, and the multiplier is capped at four. A tie or competing assault pauses progress. An empty position only needs the raising phase. Leaving for ten seconds or choosing **Cancel capture** resets the attempt. Hostile NPC formations can also capture a beacon.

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
| | reinforcementInterval, reinforcementDistance | legacy flag interval (2000 ticks for new configs), 96 blocks |
| | garrisonSize, patrolSize | legacy beacon strength divided by 2 and 4 respectively (8 and 4 for new configs) |
| | garrisonReplacementRate, patrolReplacementRate | 2 and 1 per wave |
| | territoryRadius, patrolRadius | 48 and 24 blocks |
| | captureStrength, territoryHoldTicks | 1000 display points, 600 ticks per phase |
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

Faction identity follows soldiers and stations. Player standing determines which trades, contracts and pledges are available. Insurgency standing starts neutral. Cinder standing stays permanently hostile. Faction-to-faction scores use symmetric `faction,faction=score` entries under `Military.Occupation.factionRelations`. War opponents can award reputation for defeating a soldier, while the defeated faction applies losses. Target tier, class and rank affect the amount. A soldier can retaliate against a recent attacker independently of long-term standing. A faction's `civilianPolicy` in `factions.json` governs its soldiers and its reaction to the player killing an enemy resident. `ENCOURAGED` gives alignment and makes enemy residents eligible targets. `ALLOWED` leaves alignment unchanged, and `DISALLOWED` applies a loss. Troops with either of the latter policies spare residents. The victim's own faction records a loss, and its policy is used when evaluating kills of its enemies. The existing attribution and reward limits still apply. Older faction overrides inherit their built-in policy. Custom factions default to `DISALLOWED`.

Players can earn standing before pledging by defeating troops in genuine military deployments. War opponents recognize the action inside their controlled territory, near their border or settlements, in a shared conflict, or when their soldiers witness it. Multiple reasons use the strongest applicable multiplier for each faction. Captures can change recognition as regional control changes. Killing members or allies of the player's pledged faction, player-controlled troops, and replacement garrisons is excluded from gains under the default settings. The reward limit and signed HUD notices also apply to weapon and recruited-soldier kills.

| Minimum reputation | Standing | Highest recruitment tier | Discount |
| ---: | --- | ---: | ---: |
| −1,000,000 | Hostile | 0 | 0% |
| −100 | Unfriendly | 0 | 0% |
| 0 | Friendly | 1 | 0% |
| 100 | Trusted | 2 | 5% |
| 300 | Respected | 3 | 10% |
| 600 | Honored | 4 | 15% |
| 1,000 | Distinguished | 10 | 20% |

Free Company’s basic Rifleman is tier 2. Its faction definition sets `entryTier` to 2 so Friendly players can hire it. Other bundled factions use tier 1.

A trader’s **Allegiance** panel shows eligibility. Pledge or switch there after reaching the faction threshold. Renounce from **Alignment**. The server allows one pledge at a time. Leaving costs reputation with the old faction and starts a cooldown. Existing hired personnel and previously captured faction territory stay with their respective owners. Membership can add discounts, access to exclusive presets, permission to claim settlements, and use of eligible military infrastructure. Recruitment always costs at least one coin.

| Military.Reputation option | Default |
| --- | --- |
| standings | Entries use `minimum,label,maxTier,discountPercent`, with the defaults above |
| lossPerKill, allegianceFriendlyFirePenalty | 4 and 6 before modifiers |
| classificationModifiers | heavy=1.25, marksman=1.25, anti_armor=1.5 |
| attributePlayerKills, attributeHiredKills, attributeSubordinateKills, attributeVehicleKills | true |
| attributeIndirectKills, shareParticipation | false |
| attributionWindowTicks, retaliationTicks | 200, 160 |
| rewardPlayerOwnedVictims, rewardReinforcements, rewardTraderKills | false |
| rewardedKillsPerWindow, rewardWindowTicks | 16 kills per 1200 ticks |
| allegianceCooldownTicks, allegianceLeavingPenalty | 1200 ticks and 25 standing |
| notifications, notificationInterval | true, 80 ticks |

Only recorded attackers can receive participation credit. When enabled, indirect attribution uses recent recorded damage for an environmental death. Shared participation gives other recent attackers partial credit. The gain budget persists across restarts. Gain restrictions and the budget still allow losses to apply.

### Travel, influence, and capture

The Field Atlas lists charted locations. Use the settlement and military site tabs to search, filter, sort, inspect services, and center the map. Approach a site's flag to read its capture forecast and declare a capture. Starting an operation applies aggression penalties immediately. A completed qualifying capture can earn an unpledged player standing with the defeated faction's recognized enemies. One player capture can pay out per natural site. Player-owned and administrative transfers cannot establish a repeatable reward.

Sites can declare `fastTravel` and `strategicClass` in their definitions. Existing sites use those definitions by ID, with layout and size defaults for older definition files. A trip requires strictly positive standing with the current controller and a safe arrival. The server checks saved arrival chunks when a charted destination is selected. `Military.Travel` sets `baseCooldownTicks`, `familiarityDecayPerVisit`, `minimumCooldownMultiplier`, the combat lock, and optional discovery. The 30-minute default decays toward 3 minutes. Each successful visit multiplies the gap above the minimum by 0.9. All sites use the same elapsed time since the last successful trip.

`Military.Reputation` sets the military influence extensions for borders, small sites, installations, and cities to 512, 256, 768, and 1,024 blocks. The Atlas influence toggle shows where factions can recognize actions. JourneyMap 6 can show the layer with `militaryInfluence` in `config/gvc-journeymap.cfg`. Eligible witnesses can recognize actions beyond the shaded areas. Friendly and allied factions can respond to aggression, and hostile factions can reward actions against their enemies. `Military.CaptureReputation` controls the value by site class.

Alignment titles describe standing. Allegiance and military authority have their own thresholds. The HUD shows the selected faction's title and signed score, with zero at the center of its scale. Recent reputation changes appear below the scale. By default, **Left** and **Right** cycle factions, **Up** selects your pledged faction, and **Down** toggles the HUD. Change these keys in Minecraft's Controls menu, or use the Atlas **Alignment** tab to compare factions. `config/gvc-alignment-hud.cfg` controls position, scale, and startup visibility.

### NPC ground crews

With the matching MCHeli Overdrive build, GVCO crew operators skip nuclear-classified weapons unless `Military.GroundVehicles.allowNpcNuclearWeapons` is enabled. Equipped weapons use their native magazines and reloads. After a station exhausts its magazine and reserve together, `npcReserveRefillTicks` adds a 240-tick wait before replenishing the configured reserve capacity and beginning a native reload. Set it to zero for finite reserves. Autonomous fixed and mobile artillery target groups of observed hostiles. Player-issued fire missions still use the chosen coordinates.

### Custom factions

Edit the server’s `config/gvc-military/factions.json` array and restart. Preserve IDs across saves. The `camp` property chooses an existing beacon appearance. A new faction keeps its own identity for standings, treaties, trader offers, and reinforcement presets. Add custom IDs to `factionRelations` to define alliances or opposition and assign the same ID to a unit preset. Set its preferred climates and create regional sites using the new ID.

Set `troopSkillWeights` in a faction definition to five weights in Recruit-to-Elite order. The weights apply around each unit's default skill tier. Set `skillTier` from 1 to 5 in a unit preset to fix the skill of its organized troops. Random encounters choose skill separately. `Military.TroopSkill` contains the reaction, aim error and extra dispersion multipliers. `Military.Regions` contains the encounter grace and range limits. `Military.Reputation` controls the influence distance, witness detection range, and reward multipliers.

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

| Setting | Default | Effect |
| --- | ---: | --- |
| `military.occupation.infantryDefenseRadius` | 14 | General defense radius in blocks. Assigned sentries keep to a small area on their platform. |
| `military.occupation.infantryPatrolRadius` | 34 | Infantry patrol radius in blocks. Natural patrols can use the site's larger authored radius within its territory. |
| `military.occupation.vehiclePatrolRadius` | 56 | Vehicle patrol radius in blocks. Site crews stay in their territory and regional patrols stay in their founding region. |
| `military.recruitment.soldierCargoRows` | 2 | Nine slots per row. Occupied rows remain accessible after a reduction. |
| `military.recruitment.vehicleCrewSigningCost` | 35 | Additional coins per newly hired crew member. |
| `military.recruitment.vehicleCrewCapabilityPricePercent` | 100 | Multiplier for the one-time vehicle capability surcharge. |
| `military.upkeep.vehicleCrewCapabilityUpkeepPercent` | 100 | Multiplier for the capability portion of a crew member's upkeep. Each crew member also receives two extra coins per interval. |
