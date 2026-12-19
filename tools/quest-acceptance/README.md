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
| --journeymap, --map-dependency | JourneyMap 6 for Forge 1.7.10 and its additional client libraries, such as UniLib |
| --migrated-world | A stopped GVCO Overworld, required only by the legacy migrated scenario |
| --output | Directory for runtime logs and screenshots |
| --scenario | presentation (default), both, fresh or migrated |

The presentation scenario runs one new disposable server and client at GUI scales 2 and 3. It opens the introduction, accepts and turns in a fixture delivery through NPC dialogue, checks primary tracking, opens both read-only progression tabs and the modern reference provider, and captures visible world and offscreen navigation. The server uses a scripted supply offer and constructed terrain so placement and eligibility are reproducible. The fresh option is an alias for this scenario.

The migrated scenario seeds two legacy contracts into a copy of the specified save. It exercises import, station identity, navigation and retained progress through a save and restart.
