# Architectural previews and acceptance

Run `:GVC:architecturePreview` with the repository's Java 8 Gradle wrapper. Set `-ParchitectureOutput` to a directory outside the repository for voxel captures. Run `render.py CAPTURES OUTPUT --refkit REF_KIT_ROOT` using RefKit's Python environment.

The task runs each parcel through the production district renderer. It includes each founding grammar and the configured Azhar, Qadir, Liansheng and Maharlika profiles. It samples primary building programs, two design seeds, small towers, aircraft shelters, fieldworks, and other specialized buildings. Checks compare full and sliced builds, rotate directional metadata in all four directions, check bed pairs and stairs, and inspect the fixed-wing bay. The PNGs use RefKit's shape renderer and record the generated parcel geometry independently of terrain.

For natural integration, run `natural.py` with a stopped Forge 1614 fixture containing HMG, UniMixins, Chunk Pregenerator, and its dependencies. Supply the production GVCO and UQE JARs, a Java 8 executable, and an empty output path. Pass `--sweep LABEL CX CZ RADIUS` for each bounded chunk-coordinate survey. The runner creates a disposable world, times pregeneration, records registered sites and completed parcels, then restarts once to compare settlement UUIDs. It uses a loopback listener and shuts the server down after each run.

Run `native_views.py SURVEY OUTPUT --refkit REF_KIT_ROOT` after the server stops. The program reads native Anvil blocks, renders representative completed parcels and reports entry observations. Read the saved omission reasons alongside the completed parcels when interpreting missing aviation or waterfront development. Runtime texture presentation, gameplay navigation and MCHeli taxi behavior require separate in-game observation.

For an equal-envelope variety study, set GVCO_ARCHITECTURE_FIXED=yes and run the preview task. This holds size class 2 while varying six seeds per grammar and family. The capture records timing for the design call separately from slice, rotation and file checks.

To replay the design of a completed parcel from an existing save, set GVCO_ARCHITECTURE_REPLAY_WORLD to a stopped world's directory and run the same preview task with a separate output directory. The replay reads the saved plan and reconstructs the clipped renderer's design in local coordinates. World origin and rotation are exported for direct comparison against Anvil chunks. The original save stays read-only. Clear the environment variable to return to normal captures.

## Architecture v1 pilot

Generate the pilot from the RefKit workspace with `python -m _tools.structurekit.gvco_architecture OUTPUT --render`. The `pack` subdirectory contains the assets. Set `GVCO_ARCHITECTURE_PACK` to that directory for `:GVC:architecturePreview` to capture all four rotations and verify serialized replay in reverse slice order. The preview measurements include compressed bytes, packed payload estimates, decode timing and equal-envelope placement against an in-memory block sink.

Pass `--architecture PACK` to `natural.py` to install the pilot into its disposable survey. The results include complete natural airports and harbors separately from site registration. The same runner accepts `--preview SITE ID REV X Z TURN` multiple times with `--preview-spawn X Z` against a stopped survey it created. The showcase step changes its game rule and spawn, records assets before a restart, and then loads the selected parcels. Use a separate stage for each survey and keep personal worlds outside the runner.

Run `architecture_parity.py --refkit REFKIT --pack PACK --preview CAPTURES --world SAVE --output OUTPUT --render` with the RefKit Python environment. The tool matches occupied blocks, required air, metadata and revision digests. It reports route and support checks against saved blocks and emits side-by-side renders for exact showcase placements. [Architecture v1 format](../../docs/gvc/architecture-format.md)
