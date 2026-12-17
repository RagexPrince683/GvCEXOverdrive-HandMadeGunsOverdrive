# Military acceptance tools

`MilitaryProbe.java` attaches to a disposable Forge 1.7.10 server from the same machine. It reads the live game at server tick boundaries and resumes the server after each snapshot. Use the same fixture, game rules, population, JVM and test interval when comparing builds.

Start the disposable server with a loopback JDWP listener, for example `-agentlib:jdwp=transport=dt_socket,server=y,suspend=n,address=127.0.0.1:37575`. Compile the probe with the Java 8 JDK. Put its class output in a temporary directory and include that directory and the JDK's `lib/tools.jar` on the classpath.

| Probe arguments | Output |
| --- | --- |
| `37575 timing` | Median, p95 and maximum tick processing time over the server's current 100-tick ring buffer. Run it after at least 100 steady ticks. |
| `37575 sample 0 64 48 40 24 8` | CSV for loaded military units, settlement pedestrians and vehicles within 40 blocks of X 64, Z 48 in dimension 0. The server pauses briefly every eight ticks for each of 24 samples. |
| `37575 route 0 112` | Current path and pose, search count, expanded nodes, cumulative search time and jump counters from the GVCO navigator of entity ID 112 in dimension 0. |

The timing buffer records game tick processing. Take timing samples in a separate interval from repeated debugger snapshots. For personnel, use the server's `/militaryadmin persistence <player>` diagnostic alongside the roster and the reloaded world's entity data. For chassis, `/militaryadmin crew debug` reports navigation, traffic, crew and weapons for the vehicle in view.

Run `python tools/military-acceptance/inspect_persistence.py <stopped-world-folder>` with `nbtlib` installed. This read-only check compares the military account data with native Anvil entity records across saved dimensions. It reports duplicate UUIDs, ownership or seat mismatches, missing active entries and outstanding dismissal reconciliation. Run it after the server has saved and closed the world.
