# WeaponKit

**Universal art gate (2026-12-30):** Read [cross-domain art direction](../../LOCAL_NOTES/ArtDirection.md) and global AGENTS.md section 7. Do not treat a reference merely as a title or preferred TaCZ comparison as authored HMG art. Establish the actual visual result from genuine external appearance/material photographs, original editable artwork and matched target-render review before expansion. Photo records, mesh statistics, import/packaging and native playback are not aesthetic approval. Never return a rejected authoring route under a new name. The existing photo evidence gate still applies.

Offline HMG pack inventory, original project authoring and pose inspection. Review projects are outside the shipped packs. The Java adapter reads compiled HMG classes. It does not need Forge, a world, the desktop or a GPU.

## Optional Forge 1.7.10 preview JAR

The New-HMG Assets JAR replaces the usual HMG JAR for a test session. Keep exactly one copy of the mod installed and use a disposable world. In Creative select New-HMG Assets. The AK-47, Kar98k and P226 entries end in [Preview]. The preview guns use the corresponding original magazines. Bind Inspect HMG animation under Controls to play the inspection. Restore the original HMG JAR after closing Minecraft.

To build the preview with the editable projects in a review directory, run this from the checkout in PowerShell with JAVA_HOME pointing at the existing Java 8 JDK:

~~~powershell
$stage = python -B tools/weaponkit/preview.py "$review"
if ($LASTEXITCODE) {throw 'Preview staging failed'}
& ./gradlew.bat --offline --no-daemon -I tools/weaponkit/preview.gradle "-PweaponKitStage=$stage" :HMG:jar :HMG:reobf
if (!$LASTEXITCODE) { Get-ChildItem "$stage/build/libs/*preview.jar" }
~~~

The script copies the Java sources to a separate temporary directory and adds a presentation category and isolated bundled cache to that copy. The ordinary build uses the production sources. The preview stages the authored geometry, finishes, camera and rig as saved. HMG inverts those frames before rendering. First-person locators account for the vanilla shoulder-to-palm offset. The P226 has a two-handed grip and the rifle support hands rest under the fore-end. It generates three stand-alone registrations using the original gameplay directives and inventory icons. It omits the legacy part tree and recipes. The pack includes each embedded project without comparison meshes or reference sheets. After changing a view or grip, check hip position and unobstructed iron sights in Minecraft. Verify reload playback with both a partially depleted and an empty stack from the Creative tab. A brand-new stack is auto-filled on first equip. Check the count before the reload request and after the clip finishes.

## Open the catalogue

From the checkout in PowerShell, with Python 3.10+, NumPy, SciPy, Pillow, existing Java 8 Gradle caches and HMG main classes available:

~~~powershell
$review = Join-Path ([Environment]::GetFolderPath('MyDocuments')) 'Codex/WeaponKit - HMG Review'
python -B tools/weaponkit/build.py "$review"
& ./tools/weaponkit/sample.ps1 -Review "$review"
python -m http.server 8174 --bind 127.0.0.1 --directory "$review"
~~~

Open http://127.0.0.1:8174/ locally. Stop with Ctrl+C. Use a dedicated directory. The first two steps are already complete in the supplied review folder. Building again replaces generated projects and candidate definitions. Save independent edits under a different name and change the corresponding catalogue project path before sampling. Prefer editing the authored definitions in rigs.py for reproducibility. The sampler takes every project identified by catalog.json and samples its tracks with HMG. It requires Java 8, the HMG compiled main classes, LWJGL 2 and Gson in the local Gradle cache. Use the repository wrapper's :HMG:classes if the main classes are missing.

Drag to orbit and scroll to zoom. Choose Compare for the base part selection over the new profile. Original includes optional source groups, including alternate magazines and optics. Texture displays the first atlas. Select a clip, change playback rate, step frames or scrub. The time bar indexes samples spaced at most 1/60 s apart. Enable pivots for named bones and a mount probe for an optic-size contact volume. Opaque faces use depth sorting and projective views use an affine texture approximation. The hands are translucent locator proxies. First and third person are camera studies, without player body, pose mixer, skin, shader or attachment renderer. Existing projects may have visibility switches, multiple textures, constraints or runtime layers that change the result. Reference selection compares numerical measurements and channel windows only.

## Geometry and finish comparison

For a local comparison with the sibling TaCZ checkout, resolve its display assets and run the same Java geometry importer on both sides. Keep the reference cache and comparison renders private and outside the mod. Only the authored projects and their embedded finishes belong in candidate packs.

~~~powershell
python -B tools/weaponkit/compare.py "$review"
& ./tools/weaponkit/sample.ps1 -Review "$review" -References
~~~

Select the side-by-side link in the inspector or open /compare.html on the same local server. Both columns use the same flat lighting, depth buffer and two views. Each silhouette is fitted to its own panel. Expand the sheets to inspect UV coverage and materials. This is a static geometry study with alternate attachment groups hidden by name. Native visibility scripts, player presentation and animated pose mixing are outside this view.

Use an editable project for each benchmark. Inventory refresh preserves the project and its embedded finish. The retired AK process is prohibited. See the photo requirement below.

## Data and reconstruction

- catalog.json records the registration line and ID for each configuration, class, source, texture, legacy keys or clip names, attachment directives, part names, geometry counts, action candidates, shared geometry and outstanding work. Registration refers to a directive in the pack, not a live Forge registry lookup. A configuration can include several definitions. Inspect shared fields and conditional parts before publishing. Semantic action labels and named part matches are triage hints.
- examples.json records the separate local example tree. Never sum these with shipped counts. OBJ and MQO are reference meshes with face groups and source UV data. The wireframe includes hidden variants. Review material selection and mirror flags separately. The geometry cache is keyed by source bytes.
- references.json and projects.json record measurements from the adjacent TaCZ checkout and local projects. Run build.py with the review directory followed by --references to refresh only these. Missing resources retain their issue field. Script, shared-default and third-person references describe dependencies. The corpus contains metadata and timing windows, with no reference textures, vertex arrays or keyframe values.
- rigs.py defines three editable studies. Inspect the old group bounds, wear surfaces, loading path and part variants first. Add a separate author function in furniture.py for new silhouettes. Reuse pivots, UV packing and channel authoring as appropriate. Model independent controls under the assembly they travel with. The animation helper samples smoothstep for long spans and holds contact points. Fractional times multiply clip length. Export uses stable UUIDs and an embedded PNG.
- Export.java reads BlockbenchProject or BedrockGeometryLoader and samples HMG AnimationTrack. Legacy wireframes remain an import reference. The project importer accepts native mesh triangles and quads with per-corner UVs. Pose output is cached for shipped files by timestamps. Use a new review directory after changing dependency order or source mappings.
- Candidate .bbmodel.txt files demonstrate the model directive replacement. Keep these outside the packs. Legacy part selectors, attachment mounts, camera offsets, visibility rules and animated hands require review before registration. Candidate identifiers duplicate existing items. A release must replace the matching presentation in place and keep all gameplay directives and registry IDs.

## Production standard

Work in project pixels. Record the scale and local forward direction. Use legacy dimensions including the receiver, butt and the active muzzle. Exclude stowed and mutually exclusive variants from framing. Compare the line of sights, magazine angle, grip, guard clearance and stock drop. Build recessed ports, separate controls, legible iron sights and functional attachment interfaces. Choose finish color, sheen, grain and contrast from the actual photographed variant and material. Wear and brighter accents belong only where supported by appearance evidence; do not add procedural noise, grime or arbitrary details to simulate realism. Check UV seams on all sides at game scale.

Place the root near the main grip, local rotational pivots on the actual hinge and linear tracks on their travel axis. Parent sights to slides where appropriate. Keep hand and attachment locators separate from visible geometry. Check foreground clearance throughout the clip, including the frame after a switch. Reconstruct the operating sequence from the HMG action type, magazine and actual timings. Keep additive shot recovery short enough to overlap safely. Synchronize hand contact and moving parts through release, withdrawal, return and seating. Keep the tactical chamber state distinct from an empty action. Separate single-round entry, repeat, interruption and exit wherever authoritative state supports those stages. An authored clip name alone does not connect an event.

## Reference findings

The local TaCZ animation controller blends tracks and its Lua state machines select sequences. The pump example selects different intro states and handles repeating insertions. HMG's reload bridge also selects staged or whole reloads from the available clips. Its project loader aliases shoot and reload clips. This allows the offline work to reuse the existing loader. Preserve gameplay authority over round count, cancellation, timing and restart.

The reference corpus includes the following pairings. Counts are authoring detail, never an acceptance threshold.

| Family | Examples | Presentation to review |
| --- | --- | --- |
| Rifle | AK47, AUG | Carrier travel, rearward magazine access, furniture and sight sockets |
| Pistol | B93R, CZ75 | Slide states, tight hand spacing, compact sight radius |
| SMG | MP5, P90 | Front versus top feed, support grip relative to charging controls |
| Sniper | AWP, Kar98 | Bolt handoff, return to cheek weld and staged loading |
| Shotgun | AA12, SPAS-12 | Detachable versus repeat loading, interruption boundary |
| Machine gun | FN Evolys, M249 | Lid, feed and box timing, long support-hand holds |
| Launcher | M320, RPG7 | Breech versus muzzle handling, projectile visibility |

Original geometry and motion are authored in this checkout. The measured presentations use a mix of linear mechanical segments and curved hand travel. For example the inspected AK carrier track occupies only a short late window of the empty reload. The P90 and pump examples use different support-hand responsibilities. The M249 has a separate extended magazine handling window. Use these relationships to decide which hands are occupied. Do not copy key values, artwork or scripts.

## Release criteria

Expose a candidate to the native renderer only after its registration, model, known bones, clipping, textures, pivots and attachments agree. The review projects have passed the offline loader only. A single disposable client scenario should exercise the old item, an NPC, attachment alignment, sprint to ADS, firing, empty and partial reload, interruption and switching with the same inventory. Check the authoritative count against the visible feed state, inspect actual first and third person frames, and record representative frame cost. Class loading, turntable playback and pose sampling cannot establish those outcomes.

## WeaponKit benchmark gate

Keep production at the three New-HMG Assets entries until a live review accepts all three. Inspect the actual variant in original photographs first. Then compare local HMG and multiple TaCZ examples per relevant family. Inspect the atlas, orthographic profile, first-person projection, animation tracks and state changes together. Record which conventions informed each design. Author original geometry, textures and motion. Keep external reference assets out of exports.

Use plausible thickness, turned profiles, bevels, tapered furniture and independent mechanical pivots. Inspect the silhouette under grazing light. Identify blued and stamped steel, machined surfaces, aluminum, moulded polymer, rubber, coating, solid wood and laminate by finish and construction. Check grain direction, recessed shading, localized wear, UV continuity and scale. Avoid stepped approximations where the importer supports rotation, random speckle and bright accent patches.

For an authored rig, keep idle_view, iron_view and thirdperson_hand outside hmg_viewmodel. Frame the firing grip and sight line using the shared vertical 70 degree lens. Animate each wrist around its contact point. Keep both sleeves in frame through the complete motion. Blockbench owns pose, locomotion, kick and recovery. Drive ADS once through the two view frames and respect server reload decisions, item switches and interruptions. Preserve firearm definitions, NPC use and old saves.

Before accepting a candidate, record real Minecraft video alongside the original Blockbench AKM at matched aspect and FOV. Inspect idle, sight alignment, shot recovery, both reload paths, walk, sprint, return, switching, interruption, and another player's held pose. Check sight clearance, wrist contact, magazine seating and observed ammunition against the clip timeline. Log defects and untested cases. A successful build, an offline sample or a still image cannot approve motion.

## Real-photo requirement

**Before any modeling or painting**, open real photographs of the exact variant. Inspect both profiles, an oblique view that reveals depth, the rear first-person angle and close material views in diffuse and raking light. Supplement museum and manufacturer views with other real photographs when a surface or transition is obscured. Record the actual source, variant, view and the specific design decision each photograph supports. Label variant differences. Stop if the evidence is insufficient. A filename, dimensions, rough outline, prior HMG rig, render or TaCZ example cannot substitute for inspecting the real item.

Author each silhouette and surface transition in an editable project. Preserve the actual flats, folds, recesses and changes of curvature. Compare the untextured mesh against the photographs at matched angles before proceeding. Reject swollen or pinched furniture, a rectangular receiver with applied strips, generic section sweeps, stepped curves, and silhouette errors hidden with texture. Use continuous geometry, shared vertices, controlled creases and sufficient subdivisions under moving light. Verify limb and component contacts against the existing rig. A clean polygon audit does not approve the shape.

Base all color, grain, shine, texture scale and wear on photographs of the specific finish. Check the broad reflections on stamped steel, restrained highlights on machined edges, and coherent laminate layers under a clear finish. Preserve quiet areas. Reject dirt, debris, procedural speckle, arbitrary detail, fake scratches and repeated grain. Inspect at native first-person scale and side by side with the source. Only original artwork goes into the pack.

Use a local <item>.photos.json next to the editable project. Set item to its registration, variant to the photographed variant, and photos to a list of records containing the local image file, source credit or URL, view and observation. Use coverage tags profile, oblique, first_person and finish. After actually opening the images and reviewing the edited asset, record the project SHA-256 in reviewed_sha256. This documents review of the exact revision. Visual approval remains the user's decision. Never create an entry just to satisfy the build. Preview packaging must stop if evidence is absent or the project has changed. Retain earlier recordings as historical comparisons only.

The approved camera and wrists are independent of geometry. Compare both sides, perspective, hip, ADS, contact details and topology under identical projection. Use reference-only renders locally. Cite real images separately from game assets. Do not expand beyond the AK-47, Kar98k and P226 until the user explicitly approves all three.

### Local preview and projection evidence

The full catalogue inspector uses surface_view.js for GPU skinning of rigid parts, depth, interpolated shading and per-corner UVs. Select a specific action, adjust the clock or advance by one sample. Hold the camera locators fixed in Hip and ADS. Use Orbit for clearance. The comparison viewer uses local assets only. The native game remains the authority for state-driven hand contact.

Keep the loader exports, sample timeline and review files together. Run surface_study.py on the local review directory to index assets independently of display aliases. inspect_surfaces.py uses the local studio renderer (NumPy, SciPy, Pillow and ModernGL). Supply the original catalogue, the TaCZ sample exports from sample.ps1, and extra local comparison samples. To refresh the offline player after editing an approved project, export the project with sample.ps1 and run review_pack.py with the review directory and the isolated capture directory as positional arguments. Keep native clips labelled by revision. The compiled samples and atlas are embedded locally in models.js so review.html works in a WebGL 2 browser with no game, Forge, server or network. Side-by-side mode is an authored track and a separate native recording. The event markers seek each state. The runtime can select different layers on interruptions.

Record clip, optical zoom, FOV, lighting, pose frame, wrist visibility and texture seams for the preview check. capture_score.py compares matched client framebuffer dumps and browser canvas samples. Keep the independent recording score separate from projection accuracy. Check at least 80 percent foreground agreement in each requested pose before calling the offline view matched. Mark unsatisfactory clips, incorrect linkages and unresolved gaps for review even when the score passes. Require explicit user approval of the visual result.
