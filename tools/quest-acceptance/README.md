# GVCO quest acceptance

Run run.py on Windows with Python 3, nbtlib and a Java 8 JDK. It reuses the UQE acceptance runner and compiles its probe plus the GVCO cases in a temporary workspace. The actual Forge client and dedicated server run the remapped production JARs. The probe invokes native Minecraft methods on their owning threads and captures Minecraft screenshots. Test worlds and client configuration are disposable.

Supply these paths. Use --help for the complete argument syntax.

| Argument | Input |
| --- | --- |
| --uqe-fixture | The UQE tools/acceptance directory |
| --jar, --gvco | Remapped UQE and GVCO JARs |
| --java8, --launcher, --metadata, --natives | Java 8 JDK, ATLauncher root, Forge 1.7.10 instance.json and extracted Windows natives |
| --forge-server | A Forge 1614 server fixture containing forge.jar, minecraft_server.1.7.10.jar and libraries |
| --mod | Repeat for matching HMG, UniMixins and any mods required by the legacy save |
| --journeymap, --map-dependency | JourneyMap 6.0.7 and its additional client libraries, such as UniLib |
| --migrated-world | A stopped GVCO Overworld containing a staffed settlement with a quartermaster and two other registered sites |
| --output | Directory for runtime logs and screenshots |
| --scenario | both, fresh or migrated |

The fresh case creates a flat world and connects a player with no JourneyMap. It uses a controlled NPC, actual NPC interaction, the UQE accept packet, native inventory changes and a Field Atlas request. The migrated case seeds two legacy contract records into a copy of the existing world. It tests current and imported progress, station identity, navigation, save/restart, settlement visit, abandonment, history and another UQE provider. Native movement to a selected site uses the server teleport command to avoid dependence on traversal time.

