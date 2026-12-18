# Military acceptance tools

`MilitaryProbe.java` attaches to a disposable Forge 1.7.10 server from the same machine. It reads the live game at server tick boundaries and resumes the server after each snapshot. Use the same fixture, game rules, population, JVM and test interval when comparing builds.

Start the disposable server with a loopback JDWP listener, for example `-agentlib:jdwp=transport=dt_socket,server=y,suspend=n,address=127.0.0.1:37575`. Compile the probe with the Java 8 JDK. Put its class output in a temporary directory and include that directory and the JDK's `lib/tools.jar` on the classpath.

| Probe arguments | Output |
| --- | --- |
| `37575 timing` | Median, p95 and maximum tick processing time over the server's current 100-tick ring buffer. Run it after at least 100 steady ticks. |
| `37575 sample 0 64 48 40 24 8` | CSV for loaded military units, settlement pedestrians and vehicles within 40 blocks of X 64, Z 48 in dimension 0. Includes collision height and wet state. The server pauses briefly every eight ticks for each of 24 samples. |
| `37575 route 0 112` | Current path and pose, search count, expanded nodes, cumulative search time and jump counters from the GVCO navigator of entity ID 112 in dimension 0. |
| `37575 follow 0 FrontierScout 40 10` | Player and loaded owned military infantry positions, distance to the player, distance to the assigned formation slot, sprint metadata and cumulative route searches. |

The timing buffer records game tick processing. Take timing samples in a separate interval from repeated debugger snapshots. For personnel, use the server's `/militaryadmin persistence <player>` diagnostic alongside the roster and the reloaded world's entity data. For chassis, `/militaryadmin crew debug` reports navigation, traffic, crew and weapons for the vehicle in view.

For follow comparisons, give the same squad a Follow order and run the same walking, sprinting, and stationary segments from the same positions. Compare horizontal displacement between samples divided by the elapsed ticks and multiplied by 20 to report blocks per second at 20 TPS. Use slot lag to distinguish a soldier falling out of formation from the intentional spacing between their slot and the player. The probe samples server metadata. Use an observing client to check remote animation.

Run `python tools/military-acceptance/inspect_persistence.py <stopped-world-folder>` with `nbtlib` installed. This read-only check compares the military account data with native Anvil entity records across saved dimensions. It reports duplicate UUIDs, ownership or seat mismatches, missing active entries and outstanding dismissal reconciliation. Run it after the server has saved and closed the world.

Run the same inspector with `--economy` to compare settlement registries, donations, accounting cursors and transfer records without loading Anvil chunks. Add `--site <UUID>` for a settlement's rate, entitlement, tenure and siege reserves or `--player <UUID>` for a player's balance, unpaid accrual and recorded transfers. For conquest and restart comparisons, export the same selected settlement and player before the change, after the next deposit and after reopening and saving the test world.

Run `/militaryadmin region [block_x block_z]` in the test world to inspect the administrative hub, current authority, available population, stored manpower and the routine patrol candidate at a position. `LastSpawn` reports the last successful regional deployment attributed to the queried region in the current server session. `Stock` records command, local and irregular balances as of `StockAt`, the last time they were used or replenished. Record these checks on both sides of each ownership change and near a surviving enemy installation as well as in conquered territory.

With the world stopped, run `python tools/military-acceptance/inspect_persistence.py <stopped-world-folder> --sovereignty` to audit the saved hub references and manpower balances. Add `--region <grid_x> <grid_z>` for a specific region in the coordinates shown by the Atlas. This view reads the saved records independently of whether the hub or its surrounding chunks were loaded at shutdown.

### Campaign progression and adaptive resistance

Compile `CampaignReplay.java` with `CampaignAchievements.java`, `CampaignStrength.java` and `CampaignResponse.java` from `GVC/src/main/java/hmggvcmob/military` using Java 8 and `-encoding UTF-8 -d <temporary classes>`. These sources have no Minecraft dependencies. Run `java -Dfile.encoding=UTF-8 -cp <temporary classes> hmggvcmob.military.CampaignReplay <mode>`.

| Mode | Output |
| --- | --- |
| `simulate` | CSV from the actual capability weights, committed-threat calculation and response policy. Simulated infantry stock use assumes every permitted unit has a valid spawn position. Native stock, eligibility, roster and spawn diagnostics determine actual deployments. |
| `verify` | Replays evidence, prerequisites, duplicate identities, historical stages, and save restoration through the production achievement ledger. |
| `catalogue GVC/src/main/resources/assets/gvcmob/lang` | Markdown catalogue exported from the current registry and English terms, with a completeness check for all four locales. |

Use `inspect_persistence.py <world> --campaign [--player <UUID>] [--site <UUID>]` for a JSON export of persisted achievement evidence, recruitment tiers, personnel inputs, hulls, and siege contacts. Version zero indicates legacy evidence still pending recognition. An omitted operation tag means there is no active memory stored for that site. The audit does not calculate threat or instantiate saved entities.

On a disposable server, `/militaryadmin campaign player <player>` prints the account's cached summary and history. `campaign assets <player> [page]` breaks down individual inputs. `campaign operation <site UUID>` prints a site's current decision, stock partition, latest successful deployment, and participating identifiers. `campaign metrics` reports cumulative server counters. Following the first metrics command, run `MilitaryProbe <port> campaign` to collect those counters at a tick boundary. Measure `timing` separately from chat, sampling and screenshot calls. Match saved populations, active objectives, player position, runtime configuration and JVM when comparing builds, and record actual live populations along with the timing.

### Controlled conquest replay

1. Use a disposable copy of a world with a registered town or city and a separate fortress or military camp in the same region. Record their UUIDs with `/militaryadmin structure list`. Look up the hub, stock and routine patrol candidate at the city, at the camp and at a control position beyond either site's operating reach.
2. Pledge a test commander to an opposing NPC faction and capture the hub through the normal settlement assault. A shorter `Military.Siege.occupationTicks` in the disposable server configuration can reduce waiting time. Record the remaining owners and observe the patrol selector and live spawn attribution from the original positions. Capture the remaining installation and repeat. For a separate transfer check, use an eligible allied recipient and accept a hub offer from their account.
3. Check both treasuries and the donor's contribution with `/militaryadmin economy`. Move all players outside the hub's view distance for at least one deposit interval. Stop the server and run both offline audit modes. Reopen the same save, replay a completed offer token, and compare the audit before and after. Use the region command again after a recapture or liberation.
