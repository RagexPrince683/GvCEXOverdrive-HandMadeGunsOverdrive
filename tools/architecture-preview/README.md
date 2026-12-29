# Native construction and offline inspection

## District site compiler and offline tests

See the [schema 2 authoring guide](../../docs/gvc/architecture-sites.md). The source fixtures are in site_examples.py. Run offline_sites.py after compiling GVC to exercise the district class files, generate Catalog.md, and record placements.tsv. The test harness runs outside the game process and its bindings stay in a temporary directory.

## Settlement review

Keep unapproved packages in a dedicated directory outside the mod and the game configuration. Run `offline_sites.py KIT PACKAGE_DIRECTORY OUTPUT --reviews ID@REVISION ...` with the kit interpreter. Supply the exact identities without file extensions. This mode binds each requested design directly. The placement rows cover four turns, required air, reversed chunk order, plan reload, digest mismatch and facility application. District selection and grading require separate evidence.

Pass `--views all` to inspect_parcels.py to render the built-in and custom cameras for each parcel. A capture can specify `resolution` as [width,height], `cameras` as a mapping of names to [eyeXYZ,aimXYZ], `fov` as a mapping of names to degrees and `cuts` as a mapping of names to clipping heights. Use scene coordinates including the parcel origin's Y offset of -1. Place street cameras 1.62 above the walkable surface.

The withdrawn library and its package compiler are in the external comparison archive. Keep the review studies and reference volumes separate from the game resources. The offline catalog distinguishes schema 2 pins by address, revision and turn.

## Building by hand

The architecture creative tab contains GVCO stock blocks, shaped components and existing furniture. Placing a part faces its finished side toward you. Sneak on a side face to align static trim to that face. Right-click a door, roller, gate or trapdoor to open or close it. Stack the same closed door or roller vertically with matching metadata for a linked column. Breaking a part retains its finish.

Make four stock blocks from one clay ball, one piece of flint, one dye and one aggregate, in any order. The three stock banks use stone, cobblestone and sandstone respectively. Within a bank the dye damage is the stock slot, starting at zero. The packaged catalog lists each material in order. Stock recipes also recognize compatible ore-dictionary aggregates. Where the optional registry supplies basalt or blackstone, the corresponding block and flint provide another input.

Use one stock block in the upper left, paper beside it, and sticks as the shaping pattern in the two lower rows. Read bits 0 through 5 of the family's zero-based catalog index left-to-right, middle row first. An occupied bit takes a stick. The first three groups are stock banks. The generated workshop browser shows the patterns. Craft one shaped part alone to recover one stock block.

## State contract

Use the catalog in the GVC asset tree under architecture/catalog.json. All 65 registrations are stable names and are retained even with generation disabled. Four ordinary finishes fit one block by reserving bits 2-3 for the finish and 0-1 for the quarter turn. Operable shapes use the axis bit and bit 1 for the open state. Stock uses all four bits for its finish. The interaction state is stripped on recovery. Multipart geometry, the rotated shapes and NESW connection arms are in sixteenths. The last two fields select the trim texture and the collision flag. Mesh selection uses the component bounds. Picking and collision consult the individual parts. The render handler builds ordinary chunk geometry.

In Military.SettlementGeneration, nativeArchitecture controls the use of components for new district plans. excludedArchitectureFinishes accepts exact finish keys from the catalog. Stock falls back to the original construction material, and a shaped assembly can fall back to an available finish in the same group. Registering IDs independently of the finish selection protects old worlds. Version 6 stores its exclusion mask. Preserve existing stock order, recipe indices, pose conventions, catalog identifiers and section measurements when extending shipped revisions.

## Runtime and reference handoff

The district designer passes family, local extent, total turn, stored variant, attachment, homeland, grammar, climate and detail to BuildingProgram. The Fabric surface writes inside the district clip. Setting a render flag in a separate authoring tool cannot install a building in the planner. Versions 1-5 select legacy geometry. Only new plans use version 6.

Street sections are measured inputs to attached houses, shops, cafes and mixed-use buildings, plus selected Northline and Meridian lots. The generator uses the street-facing wall, threshold, sill, opening spans and floor pitch. The RefKit frontage range and eave projection are applied within the same lot. The source hashes let authors compare archived revisions. A copy of the geometry is unnecessary on the game server. The 254-entry source catalog, images and world saves remain authoring inputs. The in-game compiler consumes a small profile and section library.

## Settlement schedules under review

After compiling GVC, run `offline_sites.py KIT EMPTY_DIRECTORY OUTPUT --production --candidate RESOURCE_ROOT` with the kit interpreter. RESOURCE_ROOT contains the staged assets directory, including architecture/sites/programs.json, manifest.txt and the referenced packages under the mod domain. Use a separate empty directory for external packages. The temporary Java harness reads the staged resource tree ahead of bundled resources. This exercises district orders, field grading and rotated writes without installing a schedule. Omit --candidate for the bundled production catalog once it has active schedules. Use --reviews for individual unscheduled sites.

The individual review run also calls the production site cost calculation for schema 2 review sites with frontage as their only requirement, zero foundation datum and at least two blocks of cut and relief. Each district turn gets a clear street, a survey rising two blocks across the parcel, then one submerged cell immediately outside the entry. The rise must fit and the water must veto placement. The pinned write comparison uses a separate survey. This check exercises fitting after parcel selection, independent of settlement frequencies.

## Founding catalog

Run from the checkout with the StructureKit interpreter. The authoring input is the Founding streets Expansion directory. It holds Candidate/assets, Range/Selected, Basin/Review and Court/Review. The built mod uses bundled resources alone. Keep published revisions immutable. The publisher builds from exchange data, upgrades the four planted plots and retracts the service-bay lifts. Fieldwork coordinates and sections live in earthworks.py. Surveyed X,Z turns describe individual fire lines, support branches and separated screens. Keep a dry return and a walkable route to both posts.

~~~powershell
& $py -B tools/architecture-preview/founding.py $expansion
& $py -B tools/architecture-preview/offline_sites.py $kit $empty $out --production
& $py -B tools/architecture-preview/capture_sites.py $kit $captures all
& $py -B tools/architecture-preview/inspect_parcels.py $kit $captures --legacy $jar --views approach street profile rear section
~~~

Use the exact address before the @ sign in place of all for a single capture. The capture tool reads the installed manifest and expands the same Y runs and metadata into the Native Asset Inspector format. It supplies level ground and a frontage strip only where required. The test world uses synthetic saved height arrays. These checks cover site fitting, emitted coordinates, the two 4 by 4 vehicle corridors, route validation, facility locations and chunk replay. Biome frequencies, regional route surveys, NPC behavior and vehicle handling in play require separate evidence.

## Reproduction

Use a JDK, the project's local ForgeGradle 1.7.10 cache, Python and the existing StructureKit inspector environment. Set GVCO_GSON to a local Gson JAR when the Gradle cache is outside the default home. Start at the mod repository root. Set $kit to the directory containing _tools, $py to the kit environment Python, $jar to a 1.7.10 legacy client JAR, and $out to a new disposable folder. Use a separate folder per selection. No game or Forge launch is involved.

The tools depend on the shared kit checkout, including the matching changes in RefKit's architecture exchange and StructureKit's GVCO author. The existing Native Asset Inspector reads the captures. Do not put preview files or client archives into mod resources. The table refers to stable registry IDs. The ore dictionary can affect crafting inputs but never remaps stored poses.

Compile-time support for saved-world contexts comes from the existing Anvil importer. A reference to a standalone parcel selects local orientation zero. The component sheets include all rotated poses. Clearance.java uses the runtime baked part lists and mapped AxisAlignedBB intersections to test passages. These checks cover gate, door and roller occupancy for 0.58 by 1.78 civilians and 0.60 by 1.80 soldiers. The movement engine, path penalties and goal selection require a separate runtime session.

~~~powershell
$tool = 'tools/architecture-preview'
& $py "$tool/sections.py" $kit $berlin $koblenz
& $py "$tool/parcels.py" "$out/Before" --legacy-plan --variants 0
& $py "$tool/parcels.py" "$out/After" --variants 0 1 2
& $py "$tool/parcels.py" "$out/Street" --families TOWNHOUSE STORE MIXED_USE HOUSE --joined
& $py "$tool/inspect_parcels.py" $kit "$out/Before" --legacy $jar --views oblique
& $py "$tool/inspect_parcels.py" $kit "$out/After" --legacy $jar --views oblique
& $py "$tool/inspect_parcels.py" $kit "$out/Street" --legacy $jar --views oblique front cut
& $py "$tool/inspect_parcels.py" $kit "$out/After" --legacy $jar --components "$out/Parts"
& $py "$tool/geometry.py" "$out/After" --before "$out/Before"
& $py "$tool/geometry.py" "$out/Street" --before "$out/Before"
& $py "$tool/catalog_index.py" $out
~~~

The section compiler takes the Berlin collection root with manifest.csv and the finishing-pass Koblenz directory with placement-manifest.json. By default, the tool compares the measured records to the runtime resources. Use --write only after reviewing a new input revision. The catalog authoring script regenerates the shared tables, language keys and original pixel textures. Both the generated data and authoring definitions belong together.

Use --styles and --families for a subset, --variants for parcel variants and --size 0, 1 or 2 for native design sizes. A capture compiles the production parcel source and catalog with registry identities bound to local data. Attachments and dimensions are explicit. The offline harness reconstructs a flat foundation, records furniture geometry from the source and omits loot population. It does not simulate terrain surveying, population or registry startup. Geometry reports hash occupied volumes independent of texture. The frontage filter is a threshold review aid. A door can be opened in the planned slot. Complete route certification requires further inspection.

The inspector supports --match '*-townhouse-0' and --views oblique front side rear roof approach interior detail cut. Use --pack for Inspector-compatible overlays, highest priority last. Resource-pack handling is provided by the kit. No resource pack or client assets are redistributed. The bridge mounts 1.7.10 textures and GVCO sprites in the inspector asset system. The modern client resource archive supplies the inspector's model resolver. Review diagnostics.json and the component unsupported list. A successful model lookup alone does not verify lighting, every third-party model, a specific resource pack, or live rendering.

With a capture directory that supplies the registry and furniture forms, inspect saved terrain using --world $world --bounds X0 Y0 Z0 X1 Y1 Z1 --ground Y. Use the existing inspector for districts, ports and airfields on saved terrain. The parcel selector alone does not regenerate a complete district. Use recorded block identifiers for modded worlds and inspect all reported unsupported models.

## RefKit and StructureKit

Import ArchitecturalMaterials from _tools.refkit.architecture.materials_gvco and point it at the packaged catalog. Its state(style, role, shape, turns) returns a native legacy state suitable for a cell. For example, state("meridian", "frame", "window", 1) requests a quarter-turned framed window. resolve returns the four legacy orientations for a palette. Use the materials keyword in RefKit exchange.encode or the materials and assemblies keywords in StructureKit author. Assemblies receive the build, its plan and the shared materials object. They must reserve entry, circulation and foundation cells. Unavailable pairs fail conversion explicitly. Downstream exchange.writes retains the four metadata choices. The runtime consumes the shared tables and procedural programs. There is no universal schematic importer in version 6.
