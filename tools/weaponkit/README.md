# WeaponKit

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

The script copies the Java sources to a separate temporary directory and adds a presentation category and isolated bundled cache to that copy. The ordinary build uses the production sources. The preview wraps the editable rig in a facing transform and adds hip, iron-sight and third-person view locators. It generates three stand-alone registrations using the original gameplay directives and inventory icons. It omits the legacy part tree and recipes. The pack includes each embedded project without comparison meshes or reference sheets. Model fit and clip playback in Minecraft still require native review.

## Open the catalogue

From the checkout in PowerShell, with Python 3.10+, Pillow, existing Java 8 Gradle caches and HMG main classes available:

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

The rig code in furniture.py defines independent contours and moving assemblies. profiles.py handles tapered sections and trim. finishes.py paints the project surfaces with panel shading, localized wear, polymer patterns and continuous grain, then packs their UVs by height. Preserve broad quiet surfaces between the fine details. Compare the stock transitions, receiver edges and small controls from the same camera position before changing saturation.

## Data and reconstruction

- catalog.json records the registration line and ID for each configuration, class, source, texture, legacy keys or clip names, attachment directives, part names, geometry counts, action candidates, shared geometry and outstanding work. Registration refers to a directive in the pack, not a live Forge registry lookup. A configuration can include several definitions. Inspect shared fields and conditional parts before publishing. Semantic action labels and named part matches are triage hints.
- examples.json records the separate local example tree. Never sum these with shipped counts. OBJ and MQO are reference meshes with face groups and source UV data. The wireframe includes hidden variants. Review material selection and mirror flags separately. The geometry cache is keyed by source bytes.
- references.json and projects.json record measurements from the adjacent TaCZ checkout and local projects. Run build.py with the review directory followed by --references to refresh only these. Missing resources retain their issue field. Script, shared-default and third-person references describe dependencies. The corpus contains metadata and timing windows, with no reference textures, vertex arrays or keyframe values.
- rigs.py defines three editable studies. Inspect the old group bounds, wear surfaces, loading path and part variants first. Add a separate author function in furniture.py for new silhouettes. Reuse pivots, UV packing and channel authoring as appropriate. Model independent controls under the assembly they travel with. The animation helper samples smoothstep for long spans and holds contact points. Fractional times multiply clip length. Export uses stable UUIDs and an embedded PNG.
- Export.java reads BlockbenchProject or BedrockGeometryLoader and samples HMG AnimationTrack. Legacy wireframes remain an import reference. The runtime rejects arbitrary mesh elements. Pose output is cached for shipped files by timestamps. Use a new review directory after changing dependency order or source mappings.
- Candidate .bbmodel.txt files demonstrate the model directive replacement. Keep these outside the packs. Legacy part selectors, attachment mounts, camera offsets, visibility rules and animated hands require review before registration. Candidate identifiers duplicate existing items. A release must replace the matching presentation in place and keep all gameplay directives and registry IDs.

## Production standard

Work in project pixels. Record the scale and local forward direction. Use legacy dimensions including the receiver, butt and the active muzzle. Exclude stowed and mutually exclusive variants from framing. Compare the line of sights, magazine angle, grip, guard clearance and stock drop. Build recessed ports, separate controls, legible iron sights and functional attachment interfaces. Prefer blue-black steel, oxide, charcoal rubber, worn parkerized edges and low-saturation wood grain. Limit brighter pixels to material wear, sight markings and exposed brass. Check UV seams on all sides at game scale.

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
