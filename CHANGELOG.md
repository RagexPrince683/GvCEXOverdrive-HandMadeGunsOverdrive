# Changelog

2026-09-09 22:12 — Add opt-in named gun animation foundation

- Added immutable animation definitions, strict versioned JSON loading, local rigid-part keyframes, named clips, BASE/ACTION/ADDITIVE playback, priorities, interruption, current-pose crossfades, reverse/loop/hold playback and presentation-only event markers. Definitions contain no Minecraft client or OpenGL dependencies; no gameplay action is driven by an animation event.
- Added `Animations,animations/name.json` relative to the content-pack root, contextual diagnostics with legacy fallback, cached resources and reload invalidation. The new evaluator feeds the existing HMG part transforms without replacing OBJ/MQO meshes, VBO/display-list caching, pivots, visibility rules or legacy timing.
- Isolated playback by weak stack/owner/render-context identity, including stable attachment-preview copies and nested under-gun paths. Added optional local inspect input (unbound by default) and a client event/API hook. Existing gun state requests visual fire/reload/cock clips; no ammunition, projectile, vehicle gameplay or networking logic was replaced.
- Added author documentation, an opt-in bolt/magazine example and a dependency-free non-GL regression suite. Java 8 `:HMG:compileJava` and `:HMG:animationTest` passed with 74 checks; standalone Java 8/Gson tests also passed. Initial offline dependency resolution failed; fetching the existing declared dependencies allowed the unchanged build to succeed.
- In-game first/third-person, NPC, GUI, nested/mounted/placed, reload/inspect/switch, resource reload and dedicated-server startup checks remain outstanding. Automatic visual requests observe existing NBT/render state and cannot reconstruct every action missed between observations; no synchronized shot timeline or automatic holster scheduling is claimed.

2026-09-10 02:26 — Add player infinite ammo and repair impact/armor pose validation

- Added a server-only Creative/admin ammunition predicate and `/hmg infiniteammo <player> <true|false>` (permission 2), persisted with Forge player data across respawn/relog. Unified gun reloads and per-shell commits supply ammunition without consuming reserves; custom-magazine filling and the legacy gun-sword reload share the policy. Loaded rounds, chamber/bolt logic, restrictions and disposable weapon consumption remain unchanged. Mark supplied magazines to prevent collectible ejection duplicates after disabling/transferring the gun.
- Replaced the generic hurt-event ray and miss-means-headshot fallback with per-impact HMG damage classification against the actual victim bounds/eye region. Retained the 1.75 multiplier and sound, removed victim-wide per-tick suppression, and sorted traced entity candidates by distance. The existing optional common-side Combatives bridge provides authoritative pose eye height; no client headshot flag or client-only class dependency was added.
- Included transient `set_up` in the existing render-scoped bow-use bridge. Flan's now receives the same aiming input before its final biped-to-TurboModel copy; Combatives crawl, lean, cleanup and rotation-order code is untouched.
- Java 8 (Corretto 1.8.0_502) offline `:HMG:compileJava :HMG:animationTest` succeeded; the existing animation suite passed 74 checks. Source inspection covered reload ownership, direct impact call sites, Forge respawn persistence and Flan's reference renderer. No new test infrastructure, packaging, server launch or in-game validation was performed. Survival/Creative/admin toggling, non-op rejection, death/relog, unusual reloads, head/shoulder/prone hits and combined Flan's/Combatives poses require in-game checks. Head regions remain an approximation for unusual anatomy.
2026-09-10 02:31 — Make infinite ammo a global admin toggle

- Replaced the per-player command with `/hmg infiniteammo` to toggle all players, or `/hmg infiniteammo <true|false>` to set it explicitly. Permission level 2 remains required. The shared policy reads the overworld `hmgInfiniteAmmo` gamerule across dimensions, including future logins; it defaults to false and persists through the normal world-save lifecycle. Old per-player flags are ignored so global disabling applies to every non-Creative player. Creative and existing reload/consumption behavior remain unchanged.
- Updated command help, completion and documentation. Java 8 offline `:HMG:compileJava` passed; source/diff checks passed. Multiplayer toggling, late joins, dimension travel and save/restart persistence still require in-game validation.

2026-09-10 03:02 — Reject weighted jumps before vanilla movement

- Replaced conflicting post-jump handlers with a common weight policy and pre-jump rejection. Removed velocity clamps, fall/airborne resets and downward correction teleports; active flight/riding bypass weight rejection. Heavy mobility <= 0.70 now rejects directly, light >= 0.95 permits vanilla jumps, and medium 3/6-tick landing delays remain without vertical clamps.
- Added optional reflection registration into Combatives' jump resolver and a standalone Forge ASM fallback with MCP/SRG targets, manifest and development loading configuration. Removed the obsolete HMGJumpHandlerClient. Crawl/geometry, horizontal mobility and ordinary movement packets are unchanged.
- Added server-to-client mobility snapshots on login/reload, connection-scoped immutable reception and separate logical-side timer state with lifecycle cleanup. Client prediction never reads local gun mobility; vanilla C03 trust and in-flight prediction differences remain, without corrective movement writes.
- Retained opt-in `-Dhmg.jumpTrace=true` reproduction diagnostics and documented ownership, thresholds, protocol compatibility and remaining tests. Proceeded from source evidence at user direction; no before/after runtime trace was captured.
- Java 8 offline `:HMG:compileJava` and Combatives `compileJava`/Mixin processing passed; cached Forge MCP/SRG transformed classes passed ASM structure/dataflow checks. No packaging, reobfuscation or runtime launch. Full creative-flight, landing, switching, crawl, dedicated/integrated and policy-sync regression matrix remains in-game work.

2026-09-10 03:21 — Use physical block properties for HMG blast cover

- Updated `HMGExplosion.hmgBlocksExplosionDamage` to ignore non-movement-blocking materials, location-sensitive replaceable blocks, webs explicitly, and blocks without collision boxes. Preserved the existing leaves exclusion and removed the vanilla plant blacklist and opacity/render-type filter; stone and physically substantial transparent blocks such as glass, fences, doors and slabs qualify as cover.
- The checked-in implementation already skipped vanilla vegetation and webs, so source inspection did not establish the cause of the reported vegetation attenuation. The confirmed defect was using visual opacity to exclude physical cover. Changes remain local to HMG entity exposure; server ownership, damage/falloff formulas, block destruction and the existing quarter-block ray sampling are unchanged. Partial blocks still use the existing occupied-cell approximation rather than exact ray/shape intersection.
- Inspected cached Forge 1.7.10 block/material sources and the server-only projectile explosion call path. Java 8 offline `:HMG:compileJava` passed after using the existing Gradle cache with the required filesystem access. Source checks show grass/ferns/flowers/crops/saplings and webs are skipped at every sampled cell, including repeated layers, while stone/glass retain cover eligibility. No packaging, runtime launch or in-game damage measurements were performed; vegetation layers, stone/glass walls, partial blocks and dedicated-server behavior still need in-game validation.

2026-09-10 03:24 — Separate configured blast damage falloff from height

- Updated `HMGExplosion.doExplosionA` and `getExplosionDamage`: configured damage now requires vertical separation from entity position of at most the original radius `R` and uses horizontal `sqrt(dx*dx + dz*dz)` instead of full 3D distance. Preserved full damage through `R`, linear falloff to zero at `2R`, and terrain exposure multiplication. Removed the spherical/eye-direction damage gate for this path so valid cylinder targets and targets at the explosion's eye-based direction origin can receive damage.
- Preserved 3D knockback eligibility, direction, strength and player packet values, the GVC-used legacy unconfigured damage formula, server ownership, block destruction and the previous occlusion fix. Documented the cylindrical volume, abrupt vertical cutoff and differing damage/knockback reach in `docs/compatibility.md`.
- Java 8 offline `:HMG:compileJava` passed. Seventeen mathematical checks covered equal horizontal distance at heights 0/1/3/near the limit, directly above, below, outside vertical reach, horizontal boundaries, the cylinder beyond the old sphere and exposure multiplication. Source/diff inspection confirmed unchanged stone-cover checks and knockback formulas. No runtime launch, packaging or in-game damage measurements; actual height/terrain/stone-wall comparisons and dedicated-server validation remain outstanding.

2026-09-10 16:49 — Import native Blockbench gun models and animations

- Added opt-in BlockbenchModel,models/name.bbmodel for unified guns. Imports v4/v5 outliner bones with UUID identity and authored HMG part names, cube geometry/pivots/rest rotations, per-face/box UVs, embedded or pack-local PNG textures, and embedded clips without OBJ export, AddParts declarations or separate animation JSON.
- Reused Phase A playback, instance isolation, action triggers and presentation events. Added independent numeric channels, scale composition, split keys, step/Catmull-Rom/Bezier sampling and sparse-channel layering. Centralized Blockbench-to-HMG transforms; preserved authored durations and trailing interpolation control keys. Added TaCZ idle/fire/dry-reload aliases and first-person hand anchors. OBJ/MQO and Phase A JSON behavior remain supported; gameplay/network authority is unchanged.
- Integrated imported meshes with existing VBO/display-list rendering, skin overlays and explicit HMG model reload resource replacement. Documented pack syntax, the full AK audit, conventions and unsupported features in the existing authoring/content-pack guides.
- Reference AK parsed: 99 bones, 857 cubes, one camera helper, embedded 256x256 PNG with 128x128 UV resolution, 14 original clips plus four aliases. Java 8 compilation and all 74 existing Phase A checks passed. In-memory reference comparisons passed for 31,260 animation component samples (maximum error 1.14e-13) and 8,048 vertices/UVs across 2,012 faces (maximum position error 2.97e-8), including all 99 parent links. No new test artifacts, packaging, remapping or runtime launch.
- Visual fire/reload/inspect acceptance, arms, render passes, reload lifecycle and dedicated-server startup remain unverified in-game. Mesh/armature/billboard geometry, cube stretch/rescale, global/quaternion channels, plugin easing, nonnumeric Molang, multi-file rigs and bone bindings/reset are unsupported. TaCZ Lua/camera/constraint/view/attachment/ammunition logic and effect playback are not imported; effect keys are presentation markers only.

2026-09-10 17:00 — Add Blockbench AK example pack entry

- Added `AKM_Blockbench.txt`, cloning the existing AKM stats and attachments while using `models/cod4_ak.bbmodel` and its embedded animations. Its 52-tick reload timer matches the embedded 2.6-second tactical reload clip.
- Copied the reference AK Blockbench project into the GVCguns pack so content authors can load the example directly without an OBJ export or manual `AddParts` declarations. The empty-magazine 3.4-second clip remains selected by ammo state and may require a longer timer if a pack wants to match that branch exactly.

2026-09-10 17:12 — Enforce HMG pack ownership before gun importing

- Added ownership checks for immediate packs under the existing normal and legacy HMG roots, used by startup resource/definition/script/recipe enumeration and settings reload. Direct gun loading rejects external or redirected gun paths before parsing; Blockbench and animation JSON resolve their root through that same check. Flan directories cannot enter the gun importer via these entry points. Existing pack formats and OBJ/MQO resource lookup remain unchanged.
- Source and production-instance inspection found no recursive Blockbench discovery or Flan fallback. TaP-Escalation is registered from `Flan/TaP-Escalation` by Flan's Mod; the only production `BlockbenchModel` directive is the HMG `GVCguns/guns/AKM_Blockbench.txt`. The ownership gap was trust in caller-supplied pack/gun locations.
- Java 8 offline `:HMG:compileJava :HMG:animationTest` passed, including all 74 existing animation checks. Reviewed ownership/path and reload call sites; no new test infrastructure or runtime launch. Co-installed Flan/TaP-Escalation and HMG in-game loading still requires runtime validation.

2026-09-10 17:35 — Defer Blockbench texture upload until rendering

- Fixed the production startup crash in `BlockbenchModel.texture`: Forge 1.7.10 calls mod pre-initialization before `Minecraft.renderEngine`/`TextureManager` is constructed, while HMG was creating `DynamicTexture` during gun TXT parsing. Model parsing and embedded PNG decoding remain CPU-only; the first actual item render now registers the texture and updates the renderer's primary texture reference.
- Production evidence confirms the crashing model is the HMG `GVCguns` AK fixture (identical SHA-256 to the repository copy), not TaP-Escalation. The crash report lists TaP because Flan loaded it as its own content pack. Texture disposal tolerates the same early lifecycle as a secondary safeguard.
- Java 8 offline `:HMG:compileJava :HMG:animationTest` passed, including all 74 existing animation checks. Source inspection confirmed Forge's texture manager is constructed after mod pre-initialization. The production client was inspected read-only and was not relaunched.

2026-09-10 17:56 — Correct Blockbench model-space transforms

- Replaced the incorrect Y-axis half-turn with the TaCZ-compatible Z-axis half-turn for imported geometry, pivots and animation channels. Blockbench absolute origins remain parent-relative at runtime, rest and animated rotations compose in ZYX order, and the entire correction stays inside `BlockbenchTransform` before HMG presentation transforms.
- Normalized Blockbench pixels at `3/16` HMG unit so the reference AK matches the legacy MQO firearm baseline with its inherited `ModelScala,0.5`; `ModelScala`, `InworldScale` and `Gunparts_offsetScale` remain content controls and OBJ/MQO units are unchanged.
- `ModelArm,true` now enables imported TaCZ hand locators, whose arm frame and mesh scale follow the corrected model coordinates. A missing or hidden locator falls back per hand to the existing `ModelArmOffset*`/`ModelArmRotation*` path; authored locators take precedence.
- Source comparison covered Blockbench parent-space evaluation and TaCZ geometry, animation and hand-render conversion. Java 8 offline `:HMG:compileJava :HMG:animationTest` passed, including all 74 existing animation checks. No runtime launch or packaging was performed; in-game fire/reload/inspect and arm alignment remain to be checked.

2026-09-10 22:08 — Separate Blockbench display basis and stabilize playback ownership

- Added one root-traversal X half-turn between TaCZ model space and HMG presentation, covering equipped, dropped, GUI and nested gun renders. Preserved the `3/16` units and all bone/keyframe conversions. The correction rotates locator arms with the gun; verified the local Z hand frame and both vanilla shoulder/wrist offsets against TaCZ and the AK placeholders instead of adding weapon-specific arm rotations. Legacy arm fallback remains outside the imported frame.
- Custom animation requests are idempotent unless the new explicit restart overload is used; automatic shots still retrigger. Transition snapshots now evaluate the current composed pose before layer mutation, including consecutive requests without an intervening sample. First-person ownership survives vanilla synchronized ItemStack replacement in the same item/slot session instead of restarting draw. Imported opaque/transparent passes share ADS progress.
- Extended the existing animation suite with repeated-state, back-to-back request and rapid-reversal checks. Java 8 offline `:HMG:compileJava :HMG:animationTest` passed with 82 checks, and `git diff --check` passed. No runtime launch or packaging was performed; dropped/equipped orientation, animated hand alignment and ADS transitions still require in-game verification.

2026-09-10 22:45 — Use TaCZ positioning nodes for equipped Blockbench guns

- First-person imported models now align the authored `idle_view` node and blend its inverse rigid transform to `iron_view` during ADS. This bypasses legacy HMG equipped, ADS and sprint placement for Blockbench models while preserving it for OBJ/MQO guns; reload returns to the authored idle view and continues through the shared Phase A action layer.
- Third-person player-held imports align `thirdperson_hand` at the existing 1.7 hand-context basis instead of applying legacy configured model rotation/translation. Dropped, GUI and nested presentation, the global display correction, model units and bone transforms are unchanged.
- The animation suite now parses the reference TaCZ AK and proves its tactical/dry reload mapping, 2.6-second duration, advancing playback and nonzero root pose. Java 8 compilation and all 89 checks passed. User runtime evidence confirms the imported reload pose is rendered in inventory; first-person/third-person placement, ADS, reload visibility and hands still require visual verification.

2026-09-10 23:14 — Consume live first-person gun state and retain the hand origin

- First-person animation playback now reads reload, cock, bolt and ammunition state from the live selected hotbar stack when Vanilla renders an equivalent cached `itemToRender`. Playback identity and the rendered stack remain unchanged, so synchronization cannot hide a reload pose or restart the equipped animation session.
- Blockbench third-person placement retains HMG's fixed 1.7 player-hand origin translation before model scaling and then applies the authored `thirdperson_hand` inverse. Configured legacy model offsets remain bypassed, and OBJ/MQO rendering is unchanged.
- Source inspection covered Vanilla 1.7 `ItemRenderer`, `RenderPlayer`, Forge's equipped-item helper and TaCZ's inverse positioning-node transform. Java 8 offline `:HMG:compileJava :HMG:animationTest` passed with all 89 checks. Runtime verification of first-person reload and third-person grip alignment remains pending.

2026-09-10 23:29 — Give imported reload clips first-person pose ownership

- Blockbench first-person ACTION playback now follows the same tick-stable reload state that already controls the renderer's ADS and sprint transitions. Imported guns traverse from the neutral HMG baseline during reload so legacy `GunState.Reload` transforms cannot take ownership from the Blockbench clip; OBJ/MQO reload presentation is unchanged.
- Source tracing confirmed the resulting ownership path. Java 8 offline `:HMG:compileJava :HMG:animationTest` passed with all 89 checks; first-person reload, hands and sprint placement still require in-game verification.

2026-09-11 04:31 — Add pack-scoped clean asset layout

- Added one deterministic content-pack resolver for definitions, models, textures, Blockbench projects, animations, sounds, and attachment-related resources. Recommended `models/`, `textures/`, `animations/`, `sounds/`, and plural `attachments/` paths resolve before known legacy locations, while absolute paths, parent traversal, canonical escapes, and cross-pack searching are rejected.
- Added concise gun directives such as `Model,akm.mqo`, `Texture,akm.png`, `BlockbenchModel,cod4_ak.bbmodel`, and `Animations,akm.json`. Existing `CanObj`/`ObjModel`/`ObjTexture`, singular `attachment/`, convenience resource folders, and Minecraft-style asset trees remain supported as compatibility fallbacks.
- Blockbench first-person guns no longer consume legacy `SprintingPoint` or `SprintingRotation`; OBJ/MQO sprint presentation is unchanged. Updated the checked-in Blockbench AK example and content-pack documentation to show the clean logical directories.
- Java 8 offline compilation passed. All 89 existing animation checks and 20 focused resolver checks passed, covering clean and legacy resolution, clean-name precedence, definition merging, staging, path escape rejection, and neighboring-pack isolation. In-game validation remains required for both clean and legacy packs.

2026-09-11 12:00 — Migrate repository HMG content packs to clean asset folders

- Moved authored models (`.mqo`, `.mqoz`, `.obj`, `.bbmodel`) to each pack's `models/`, model/source textures to `textures/`, item icons to `textures/items/`, sight overlays to `textures/misc/`, OGG files to `sounds/`, and legacy `attachment/` definitions to `attachments/`. Pack boundaries were preserved; `HMG/src/main/resources/assets/` was not changed.
- Updated migrated TXT references to clean `items/` and `misc/` paths and corrected on-disk case. Verified cross-pack dependencies were copied only into packs that already referenced them, because clean resolution is intentionally pack-local. The existing `assets/handmadeguns/sounds.json` files in Addfixing/aww2pack remain as Minecraft resource-domain metadata; their OGG sources are now clean `sounds/` files.
- Added `repositoryPackAssetTest`, which rejects authored files left under legacy pack asset directories, deprecated path references, path escapes, case mismatches, and missing migrated references. It records a small allowlist of pre-existing missing logical icon/scope references rather than inventing replacement assets.
- Java 8 offline `:HMG:compileJava` passed; the 89-check animation suite, 26-check resolver suite, and 2,566-check repository-pack validation passed. `git diff --check` passed. No packaging or in-game validation is claimed here; the validator reports only the documented pre-existing missing logical icon/scope references.

2026-09-11 05:35 — Separate HMG model, item, and misc textures

- Reclassified repository pack textures into `textures/models/`, `textures/items/`, and `textures/misc/`; no content-pack texture remains at `textures/` root. `HMG/src/main/resources/assets/` remains untouched.
- Replaced the generic resolver texture type with explicit model, item, and misc categories. `ObjTexture`, `ModelTexture`, `SkinTexture`, and `3dmodeltex` now resolve only model textures; `Texture` resolves only item icons; `ScopeTexture` resolves only misc textures. Startup staging mirrors each category to its corresponding Minecraft resource location without cross-category copies.
- Added STG44 regression coverage proving `aww2pack` resolves `stg44.png` independently from `textures/models/` and `textures/items/`, while `itemTextureName()` still rejects a model-texture path. Legacy resource-folder lookup remains supported for third-party packs.
- Java 8 offline `:HMG:compileJava` passed; the animation suite passed 89 checks, the resolver suite passed 32 checks, and repository-pack validation passed 2,584 checks (with only its existing 36 allowlisted unresolved references). `git diff --check` passed. No packaging or in-game validation is claimed here.

2026-09-11 05:46 — Bridge accepted reloads to imported ACTION clips

- Added a server-authorized reload presentation event for the owning client. Accepted manual reloads capture empty versus tactical from the pre-mutation ammunition state, identify the selected slot/item and event, and queue exactly one imported ACTION request with the existing `reload` fallback. Rejected requests send nothing; mismatched client weapons ignore delayed events.
- Removed imported reload startup from `IsReloading` edge inference. The event-owned presentation snapshot now drives both imported animation ownership and renderer reload branching; live `IsReloading` validates/cancels it after a short synchronization grace. Guns without an imported reload clip continue through legacy reload motion.
- Moved the reload request handler's player, inventory, gun NBT and reload mutations onto a server-tick queue because Forge 1.7.10 SimpleImpl invokes handlers on its network thread. Gameplay reload timing, ammunition and magazine authority remain server-owned; the new client packet mutates presentation state only.
- Java 8 offline `:HMG:compileJava :HMG:animationTest` passed; the suite reported 107 checks including the reload bridge cases. `git diff --check` passed. No packaging, runtime launch or in-game validation was performed. First-person empty/tactical playback, aborts, rapid switching and dedicated-server behavior remain to be tested in game.

2026-09-11 06:02 — Let accepted imported reload actions finish naturally

- Removed `IsReloading`-loss and synchronization-timeout cancellation from accepted reload presentation. Gameplay completion cannot be distinguished from an abort by that boolean, so it no longer stops or releases the imported ACTION clip.
- Imported reload pose ownership now follows the accepted pending/playing ACTION until the controller reaches the clip's natural end. Completion is settled on the next animation-clock snapshot so opaque/transparent render passes cannot disagree at the ending frame. Selected-slot/item mismatch still invalidates the action immediately; existing entry removal continues to cover unequip, weapon switch and world change.
- Reworked reload bridge coverage for tactical/empty exactly-once startup, true/false NBT transitions without restart or cancellation, natural duration and ownership release, explicit invalidation, slot/item mismatch and legacy fallback. Java 8 offline `:HMG:compileJava :HMG:animationTest` passed with 109 checks; `git diff --check` passed. No packaging or runtime launch was performed. The corrected full-length animation still requires in-game confirmation; gameplay/visual magazine-event alignment remains a separate concern.

2026-09-11 06:18 — Bundle vecmath for dedicated-server runtime

- Added a Java 8/Forge 1.7.10-compatible Shadow packaging step that carries `javax.vecmath:vecmath:1.5.2` inside HMG at `META-INF/libraries/vecmath-1.5.2.jar`. The existing coremod bootstrap checks for an already available `javax.vecmath.Vector3d` and extracts/adds the bundled fallback only when needed, so companion GVC/WW2/Linker APIs remain binary-compatible and an existing provider is not replaced.
- Disabled the thin jar as the release artifact and registered the embedded archive with ForgeGradle reobfuscation; the existing coremod manifest markers are preserved. Development compilation still uses the normal Maven dependency.
- Java 8 `:HMG:compileJava`, `:HMG:shadowJar --offline`, and `:HMG:reobf --offline` passed. The inspected reobfuscated jar contained the embedded vecmath jar and no top-level duplicate `javax/vecmath` classes. No fresh dedicated-server launch was performed; server startup with the produced jar remains the final runtime check.

2026-09-11 13:20 — Bundle official HMG content and initialize Creative guns

- Added the maintained HMG packs to the mod resources and materialized their read-only JAR source into a private runtime cache solely for the existing file-based parser/resource pipeline. Bundled packs load before `handmadeguns_Packs` and the legacy root; external definitions and resources consequently remain the final override layer, while their existing reload workflow stays filesystem-only.
- Compatible external magazine and attachment definitions now update the already registered bundled item instead of failing a duplicate registration. Incompatible identifier collisions are reported and leave the existing item intact.
- Creative-tab unified guns now begin with normal full loaded-magazine NBT. Infinite-ammo reloads continue to use virtual supplied magazines, which are never returned or spawned during removal; fired rounds still decrement normally and reload state/animation timing is unchanged. Survival acquisition and reserve consumption are unchanged.
- Java 8 offline compilation, `shadowJar`, and reobfuscation passed; the remapped release archive contains all six pack trees (1,687 `hmg_packs/` entries). Existing resolver and repository-pack checks passed (32 and 2,584 checks respectively; 36 documented pre-existing unresolved logical references). Standalone runtime installation, resource precedence/live reload, Creative reload inventory behavior, and survival consumption still require in-game validation.

2026-09-11 14:05 — Fix packaged bundled-pack discovery

- Stopped converting opaque Forge `jar:` code-source URIs to `File`. Bundled-pack discovery now handles `file:` class/resource directories directly and opens both ordinary JAR code sources and Forge/LaunchWrapper `jar:` URLs through `JarURLConnection`, without parsing archive URL strings.
- Added regression coverage for a development directory, a `file:` JAR location, and the opaque `jar:file:...!/` form that crashed during packaged pre-initialization. Pack materialization, external precedence, registration, and reload ordering are unchanged.
- Java 8 offline compilation and all 38 resolver/materialization checks passed. The final shadow/reobfuscated `4.0.0.3` archive contains the corrected `JarURLConnection` path and all 1,687 bundled-pack entries. Actual Forge client pre-initialization was left for user runtime testing.

2026-09-11 23:06 — Avoid poisoning LaunchWrapper's vecmath class cache

- Replaced the speculative `Vector3d` class load with a resource availability check. LaunchWrapper 1.12 records failed loads in `invalidClasses` and does not clear them when a URL is added, which prevented the dedicated-server fallback from loading after extraction.
- Attach the existing bundled jar through the defining `LaunchClassLoader`'s public `addURL`, then verify class visibility through that same loader. Existing providers and repeated initialization reuse the available runtime; extraction checks the nested jar and reports missing, corrupt or inaccessible runtime failures. No context/system loader, child loader, client classes or packaging changes are introduced.
- Java 8 offline `:HMG:compileJava` and `git diff --check` passed. Both `:HMG:runClient` and `:HMG:runServer` were attempted but failed before HMG injection because CodeChicken could not select its mappings directory. Packaged dedicated-server startup without external vecmath and normal client startup remain unverified; the development server classpath includes external vecmath and cannot establish bundled-only behavior.

2026-09-13 19:46 — Add generic TaCZ locomotion compatibility

- Added an additive movement layer between imported static pose and action/fire playback. Equipped Blockbench guns now select shared idle, directional walk, ADS-walk, run entrance/loop/airborne-hold/exit clips from player movement without importing TaCZ Lua, gameplay, attachment, or weapon-specific state machines.
- Added unchanged numeric Bedrock `.animation.json` fallback loading. Embedded `.bbmodel` actions win by name while a shared rifle/pistol default can supply missing locomotion; duration, transform channels, split keys, linear/step/Catmull–Rom interpolation, and sound/particle markers are retained. Invalid external fallback no longer discards valid embedded clips.
- Audited official TaCZ and the installed SX, ClassicRCCRP, Warzone, Continental, and WaT packs. The common cube/marker/action/default-animation contract is documented with per-pack source completeness and exceptions. Installed content exposes exported Bedrock/glTF geometry rather than native `.bbmodel`, and Warzone hides its payload in `taczpack.dat`; neither model format boundary was bypassed or misreported as working.
- Added parser, layer-order, locomotion-transition, alias, duration, event, and Molang-rejection checks. Java 8 offline `:HMG:compileJava :HMG:animationTest` passed with all 130 checks, and `git diff --check` passed. No runtime launch or packaging was performed; first/third-person movement, action transitions, hands, UVs, and installed-content authoring still require in-game validation.

2026-09-14 00:40 — Import native TaCZ Bedrock geometry

- Added `BedrockModel` as a second source format for the existing HMG imported-model runtime. Unchanged TaCZ geometry 1.12.0/1.21.0 now supplies nested cube bones, pivots/rest rotations, per-face and box UVs, mirror, inflate, positive or negative dimensions, texture dimensions, marker bones, and the same authored hand/view positioning used by `.bbmodel`; audited advanced Bedrock mesh/locator/binding features remain rejected.
- Made `Animations` an ordered local-to-shared source list. Embedded `.bbmodel` clips and weapon-local Bedrock actions retain precedence, shared rifle/pistol files fill only missing names, and optional tracks absent from a selected exported model are ignored with a diagnostic while remaining tracks stay strict.
- Added byte-identical official AK-47 and Glock 17 presentation assets plus ordinary HMG gun definitions as the initial validation set. CPU audits resolved 94 bones/761 cubes with 19 local plus 22 shared AK clips, and 57 bones/264 cubes with 14 local plus 16 shared Glock clips; all ten copied model/animation/texture/icon assets match their source SHA-256.
- Explicitly rejected packs containing root or `recursion/taczpack.dat` before resource, tab, coefficient, or definition loading. Warzone is excluded from compatibility counts and planning; HMG does not decode or inspect its packed/obfuscated payload.
- The production loader parsed all 813 exported geometry files across official TaCZ, SX, ClassicRCCRP, Continental, and WaT with zero failures. Java 8 offline compilation, all 144 animation/import checks, all 41 resolver checks, and 2,584 repository-pack checks passed (36 documented pre-existing unresolved references). No client runtime validation or packaging was performed; visual first/third-person, ADS, movement, hands, UV, and renderer acceptance remains required.

2026-09-14 18:27 — Restore legacy reload startup and Bedrock base presentation

- Fixed the accepted-reload client handoff for original HMG guns. The server-authorized packet previously returned when a renderer had no imported animation definition, so native Bedrock actions started while legacy OBJ/MQO renderers could miss the client `IsReloading`/`RloadTime` state their authored reload motions consume. Matching legacy held stacks now reconcile only that presentation timer; server gameplay and ammunition authority remain unchanged.
- Imported TaCZ Bedrock geometry now starts in TaCZ's ordinary attachment-free visibility state. Conditional mount/sight, alternate-magazine, tactical-handguard, attachment-position and adapter-child geometry is hidden generically; the AK mount owns its rail subtree and the Glock shows only `mag_standard`. No complete TaCZ attachment controller or gun-specific asset workaround was added.
- Native Bedrock 3D inventory previews now use the authored `fixed` origin. Third-person `thirdperson_hand` translations use TaCZ's default gun-context factor while HMG `ModelScala`/`InworldScale` continue to control rendered size. First-person positioning, locomotion/action selection, skins, native `.bbmodel`, legacy model/texture rendering, and packed TaCZ rejection paths are unchanged.
- Java 8 offline compilation passed. The animation/import suite passed 295 checks, the pack resolver passed 48 checks, and repository asset validation passed 2,584 checks with its 36 documented pre-existing unresolved references. No Minecraft launch or in-game acceptance was performed; legacy reload playback, Bedrock GUI centering, conditional geometry, AK surface presentation, and third-person grip alignment require manual validation.

2026-09-14 21:43 — Correct Bedrock item contexts and UV binding

- Corrected Bedrock cube UV ownership after coordinate conversion. Vertex Y-order compensation already produced TaCZ's physical corner order, but UVs were indexed from the reversed ring and then the shared mesh builder reversed both arrays again. Box UV, per-face UV, mirrored boxes, negative dimensions and declared texture resolution now retain TaCZ's UV-to-vertex association without changing geometry or source assets.
- Bedrock GUI previews retain the authored `fixed` translation for the confirmed slot centering while leaving orientation to HMG's existing inventory transform. TaCZ `fixed` is a modern item-frame convention, and applying its rotation after HMG's GUI angle caused the imported preview mismatch. The authored generic fixed-context scale of 1.2 is now also applied at the aligned anchor; first-person, third-person, dropped-item and `.bbmodel` scales are unchanged.
- Bedrock third-person positioning keeps TaCZ's uniform 0.6 locator factor and the corrected vertical placement, while converting locator depth to Forge 1.7's equipped-hand convention so the weapon moves toward the held side instead of behind the arm. The existing `.bbmodel` positioning path is unchanged.
- Java 8 offline compilation passed. The animation/import suite passed 308 checks, including focused mirrored, per-face, negative-dimension and negative-extent UV mappings; the pack resolver passed 48 checks, and repository asset validation passed 2,584 checks with its 36 documented pre-existing unresolved references. No Minecraft launch was performed; GUI angle/scale, AK surface presentation and third-person depth require manual in-game acceptance.

2026-09-15 04:40 — Correct reload clock consumption and rebuild Bedrock face and hand mapping

- User runtime results supersede prior unvalidated UV, third-person depth and legacy reload claims. Holding reload was rewinding the client `RloadTime` on every request, including repeats rejected by the server; those resets are removed. First-person legacy rendering now reads the live matching held stack's reload flag and timer together. Original tick interpolation, final-frame snap, part-motion traversal and server reload/ammunition authority remain intact. Cached/live stack divergence is a source-supported failure path, not a claim that it explains every reported missing animation.
- Native Bedrock GUI/creative rendering moves eight GUI pixels right before rotation/scaling, preserving the confirmed scale and standard HMG inventory angle. The offset does not affect first/third person or dropped items.
- Corrected the missing TaCZ per-face east/west and up/down lookup and restored paired vertex/UV corner ordering. All six face orientations, box/per-face mirror semantics, negative sizes/extents and declared UV normalization have static coverage; 32 corresponding stock corners agree with the known-good `.bbmodel` AK. Source textures/models, `.bbmodel` import, attachment visibility, skins, texture isolation and Warzone rejection are unchanged.
- Replaced the native Bedrock third-person depth-sign patch and legacy mesh-origin offsets with the inverse of the inspected RenderPlayer/Forge/HMG item transforms, an arm-relative palm anchor and the full authored locator inverse. Locator and geometry share units and outer HMG scale; TaCZ's translation-only 0.6 factor is removed. Existing `.bbmodel` hand placement and first-person TaCZ placement/action/movement paths are retained.
- Java 8 offline compilation passed. Animation/import tests passed 613 checks, resolver tests 48 and repository asset tests 2,584 (36 pre-existing unresolved references). Tests include actual legacy NBT/progress/motion consumers, cube face/winding checks and nested rotated locator cancellation, with the existing AKS74U +Z barrel basis as an HMG comparison. No Minecraft launch or packaging was performed. Manual testing remains required for legacy reload playback (tap/hold, empty/tactical, completion/interruption/switch), GUI position at unchanged scale, all AK surfaces, third-person grip/depth/down-arm placement under player poses, and the preserved first-person/skin/attachment behavior.
2026-09-15 12:00 — Begin production HMG-to-TaCZ weapon migration

- Added 20 separately registered official-TaCZ Bedrock variants for exact conventional HMG matches: AA-12, AK-47, Desert Eagle, Glock 17, G3, G36K, M16A1, M16A4, M1911, M249, M4A1, MP5, P90, QBZ-95, RPG-7, RPK, SCAR-H, SCAR-L, UMP45, and Uzi. Existing HMG gameplay, magazines, relevant attachments, and fire sounds remain authoritative; legacy model presentation is replaced by unchanged official geometry, textures, local actions, shared movement animations, placement markers, and hand locators.
- Reload timers follow each selected TaCZ tactical (or RPG-7 empty) clip rounded to the nearest 1.7.10 tick. Per-shell M870/M1014/Kar98k, M320, minigun, questionable variant substitutions, addon-specific behavior, and packed Warzone content remain excluded. TaCZ reload/mechanical sound-marker playback is not yet wired, so the original HMG reload sound remains as a documented temporary fallback.
- Added generic `HMG Bedrock / TaCZ` and `HMG Blockbench` comparison tabs, a mapping/timing/skip audit, official contributor attribution, and retained upstream README/GPL text. Updated `mcmod.info` with concise TaCZ ecosystem attribution and a no-endorsement statement.
- Static asset and definition validation remains required. Minecraft was not launched; first/third-person placement, ADS, hands, visibility, reload timing, and audio synchronization require manual in-game testing.

2026-09-16 07:34 — Stabilize migrated TaCZ weapon presentation

- Kept imported `static_idle` aliases alive when an upstream export omitted its loop flag, restoring the authored post-draw hand pose. Added an isolated 0.12-second locomotion crossfade so walk/run changes cannot capture or replay an action pose.
- Native Bedrock guns now leave HMG's lowered sprint presentation on a fire request and use a four-tick, owning-gun-tick recovery gate on both logical sides; a tapped trigger is retained once through recovery and cancelled by reload. Legacy OBJ/MQO, `.bbmodel`, turret and non-held behavior is unchanged.
- Bound TaCZ's standard ammunition bones, plus bones authored fully hidden by `static_bolt_caught`, to HMG ammunition state. This covers the RPG-7 rocket and preserves its authored reload scale timing without a weapon-specific exception. Corrected only the RPG-7 imported inventory scale; equipped and world scales are unchanged. M1911 received no hand-specific workaround.
- Made the standalone migrated pack self-contained with the 21 referenced legacy HMG item/scope images, including both G36 overlays, and corrected the pre-existing TaCZCompatibility Glock icon spelling exposed by validating both development and distributed pack roots.
- Final Java 8 offline compilation and validation passed: 794 animation checks, 48 resolver checks, and 5,447 asset checks with 72 duplicated pre-existing unresolved references across the two checked pack roots. Minecraft was not launched; visual hand pose, sprint-to-fire timing, RPG reload visibility, movement blending, GUI scale, scopes, and M1911 regression still require in-game acceptance.

2026-09-19 20:23 — Complete TaCZ mechanical audio and per-shell migration

- Added an opt-in client bridge for namespaced Bedrock sound markers. Authored magazine, bolt, slide, pump, shell and other mechanical cues now follow animation time for the owning first-person gun, while fire-clip markers are rejected and HMG firing sounds/gameplay remain authoritative. Marker-less clips can declare a reusable clip-start fallback; M320 is the sole migrated override using it.
- Forced the automatic imported equip/draw request to one shot. Some TaCZ assets declare draw as loop/hold and rely on their Lua state machine to stop it; HMG now returns generically to base idle without importing that state machine.
- Layered staged imported presentation over HMG's existing per-shell gameplay: server-accepted intro, one held insertion clip per HMG-authorized round cycle, the existing firing-interrupt boundary, and a presentation-only finish/cancel clip. M870, M1014 and Kar98k now preserve committed rounds and never grant ammunition from animation events; legacy per-shell guns remain on their unchanged path unless explicitly opted in.
- Added official TaCZ variants for M870, M1014, Kar98k and standalone M320, plus directly compatible HK416D and Mk 14 presentations. Added exact ClassicRCCRP variants for AK-74, AK-74M, AKS-74U, HK416, M110 and MG36 in a separately attributed CC BY 4.0 pack. Assets are dependency-selected; one absent official M1014 marker and one absent ClassicRCCRP extended-magazine inspect marker remain intentionally silent.
- Kar98k's migrated variant uses HMG's existing single-round 7.92 mm item across five magazine slots so the legacy per-round commit lifecycle is real rather than a cosmetic full-clip reload. SX and WaT remain excluded by their published no-derivatives licenses; Continental has no direct gameplay match, and Warzone remains excluded by its packed format.
- Java 8 offline compilation passed. The animation/import suite passed 4,642 checks, the pack resolver passed 48 checks, and repository asset validation passed 5,619 checks with its 72 documented pre-existing unresolved references. Minecraft was not launched; empty/tactical audio timing, staged reload continuation/interruption, final-pose exit, Kar98 reserve consumption, M320 fallback audio, and all newly migrated presentation assets require manual in-game testing.

2026-09-19 21:04 — Finish migrated-gun packaging cleanup

- Added deferred `CopyRecipe` mappings so all 32 TaCZ/ClassicRCCRP variants and the Blockbench AKM inherit the exact Gun Smithing Table ingredients and category of their HMG gameplay counterpart without duplicated recipe grids.
- Increased the imported RPG-7 inventory-only scale from 0.5 to 0.75 and normalized M870/M1014 from the inherited legacy 3.0 scale to 0.75. Equipped, world, first-person, third-person, ADS, and gameplay values are unchanged.
- Cleaned player-facing tab and item names, gave ClassicRCCRP its own tab, and moved the pre-existing Blockbench AKM definition/model into a self-contained `HMGBlockbench` pack while retaining shared legacy assets in GVCguns.
- Removed the obsolete `TaCZCompatibility` development pack after confirming its AK-47/Glock 17 geometry, animation, and model-texture files were byte-identical to production `TaCZOfficial` assets. Production registrations remain the only variants.
- Java 8 offline compilation passed. The animation/import suite passed 4,642 checks, the pack resolver passed 48 checks, repository asset validation passed 5,599 checks with its 72 documented pre-existing unresolved references, and all 33 recipe-copy mappings resolved statically to registered targets and legacy recipe outputs. Minecraft was not launched; inventory sizing, tab placement/labels, item names, and all inherited Gun Smithing Table recipes require manual in-game confirmation.

2026-09-19 21:20 — Hold zero-duration imported locomotion poses

- Fixed the ClassicRCCRP AKS-74U crash when equipped. Its authored `static_idle` is a zero-duration held pose, but the generic locomotion request overrode that with a repeating loop and `AnimationPlayback` correctly rejected an impossible zero-length loop. The controller now preserves the imported hold semantics for that exact loop override while leaving timed locomotion and action playback unchanged.
- Added regression coverage for requesting and advancing a generic locomotion loop over a zero-duration Bedrock idle alias. Minecraft was not launched; equipping the AKS-74U remains the manual runtime check.

2026-09-20 09:24 — Add independent HMG technology progression

- Added optional `TechYear` and half-step `TechTier` gun metadata with one configurable year resolver, compatibility-safe unrestricted behavior for unclassified packs, tooltips, and held-item inspection.
- Added per-world persistent HMG progression, permission-level-2 commands, immediate client synchronization, configurable operator/creative bypass, and independent enable/disable state.
- Enforced the server-owned tier decision in firing, trigger packets, Gun Smithing Table transactions, and ordinary crafting completion without deleting existing restricted items. Classified the maintained TaCZ migration sets and Blockbench AKM by represented variant year.
- Java 8 offline compilation passed. No Minecraft launch or in-game validation was performed; persistence, live command sync, each bypass mode, blocked crafting/use, and tooltips still require multiplayer runtime testing.

2026-09-20 10:08 — Complete bundled HMG technology-year metadata

- Audited all 242 bundled `guns/` configuration files against the actual gun-construction directives:
  228 loadable firearms, launchers, grenades, and vehicle weapons participate in progression, while
  14 melee, recipe, kit, attachment, and template-only files are intentionally outside it.
- Added explicit `TechYear` metadata to the 195 previously unclassified definitions, covering the
  legacy, WWII, GVC, HMG, newer GVC, vehicle-weapon, Blockbench, Bedrock/TaCZ, and ClassicRCCRP
  content paths. All 228 loadable definitions now contain exactly one year/tier declaration.
- Used represented-variant dates for duplicated families and later configurations. Generic sample
  definitions and vaguely named conversions use documented approximate years rather than remaining
  unrestricted. Static completeness validation passed; in-game tier display and gating remain to be tested.

2026-09-20 10:31 — Harden bundled-pack materialization on Windows

- Stopped the initialization phase from materializing the bundled pack cache a second time after the cache had already been registered with Minecraft's resource system. Materialization failures now have their own initialization boundary instead of being mislabeled as recipe-loading failures.
- Reuse byte-equivalent generated files instead of replacing them: archive entries use their stored size and CRC, while development-directory sources use a size/content comparison. Changed files are written to closed sibling temporary files and then moved into place, with atomic replacement where supported and a bounded Windows sharing/access-failure retry on only the final move.
- Added pack, source-entry, destination, and operation context to materialization failures while preserving the filesystem exception as the cause. The generated-cache path remains confined to `handmadeguns_builtin/`; external and user-authored pack roots are unchanged.
- Audited bundled-pack readers. No HMG code was found reading the generated `sounds.json`, so the reported lock owner remains unproven; PrismLauncher, Minecraft resource loading, and external Windows software cannot be distinguished from the exception alone. Fixed deterministic closure for the actual leaked/exception-prone HMG magazine, definition, settings, sound-writer, resource, and script streams found during the audit.
- Java 8 offline compilation passed. The pack-resolver suite covers unchanged directory/JAR reuse, changed-file replacement, and the absence of a leftover temporary file after successful replacement; Minecraft was not launched, and a real transient external Windows lock still requires runtime validation.

2026-09-20 14:58 — Add persistent model-derived HMG inventory icons

- Preserved model-derived icons as the default for model-backed guns. `IconTexture`/legacy `Texture`
  and `UseModelIcon,false` remain explicit authored-sprite overrides rather than becoming the global
  default. Inventory, hotbar, creative, GUI, and NEI share one generated icon; equipped, dropped,
  placed, skin, and attachment rendering remains live and unchanged.
- Added an independent schema-versioned cache under `cache/hmg/icons/`: shipped prebakes resolve first,
  disk PNGs second, and a deduplicated capture queue third. Content hashes cover the definition,
  model, texture, external imported textures, animation sources, transforms, content ID, renderer,
  canonical appearance, and schema rather than relying on size/mtime metadata.
- Capture uses an attachment-free, unskinned stack and deterministic time-zero idle/static-idle pose,
  skips arbitrary render scripts, supports the renderer's opaque/transparent passes, reuses one
  framebuffer/read buffer, uploads immediately, and submits atomic PNG saves to a bounded writer.
  Pending and failed states use the authored sprite without an expensive live-render fallback.
- Added resource-reload cleanup, changed-source targeted model refresh, aggregate diagnostics, and a
  same-generator developer export mode. Offline `:HMG:compileJava` passed, and user runtime testing
  confirmed the expected generated-icon behavior; broader resource-reload/prebake coverage remains.

2026-09-20 22:21 — Default new guns to automatic fire

- New gun stacks now select the first valid automatic fire mode when the weapon defines one; guns
  without automatic fire continue to use their first authored mode.
- Existing gun stacks retain their saved selector setting. Compilation was checked offline; the new
  default selector still requires in-game validation.

2026-09-21 01:22 — Finalize persistent gun icon writes

Player-facing

- Model-derived gun icons retain their existing canonical capture, authored-sprite pending/failure
  fallback, and texture-only ready rendering. Unchanged restart hits now resolve the compact PNG name
  under `cache/hmg/icons/` and upload it without another capture.

Developer/backend

- PNG jobs now run on a non-daemon worker that exits after an idle timeout and receives a bounded
  shutdown drain. Resource reload continues to preserve already-submitted immutable write jobs.
- Each save creates the cache parent, encodes and verifies a sibling `.tmp`, attempts atomic replace
  with a normal replace fallback, verifies the final PNG, and retains the in-memory READY icon if disk
  persistence fails. `DebugGunIconCache` exposes opt-in cache and write diagnostics.

2026-09-21 23:25 — Normalize generated gun icon framing

- Replaced raw-canvas-relative icon placement with projected alpha-silhouette normalization. Generated
  guns are centered with their longest rendered axis at 80% of the 128×128 cached icon, leaving about
  10% transparent padding on that axis regardless of model length, origin, or authored raw scale.
- Increased the reusable capture target to 512×512 with a wider orthographic field. Captures that still
  approach an edge are retried with progressively more overscan; a silhouette that cannot be captured
  safely falls back to the authored sprite instead of caching visibly clipped geometry.
- Preserved the canonical pose, lighting, queue, persistent cache, and fallback lifecycle. Downsampling
  now uses premultiplied-alpha bicubic filtering, and the cache schema was bumped so older framing is
  regenerated. Java 8 offline `:HMG:compileJava` passed; inventory, hotbar, and NEI framing still
  require in-game visual validation across pistols, rifles, launchers, and unusually offset pack models.

2026-09-28 14:55 — Correct held lighting, class tabs and TaCZ model presentation

- Held gun renderers preserve caller lighting, matrices and lightmap state, use entity
  world brightness and normalize scaled normals. MQO materials no longer replace
  scene lights; VBOs isolate base UV/normal/position arrays from inherited color and
  lightmap arrays. Authored emissive parts, reticles and icon capture remain supported.
- Centralized unified firearms into 12 weapon-class tabs with explicit metadata for
  all 228 bundled guns and 196 development counterparts. Legacy/imported variants
  share classes; external definitions receive a diagnosed registration-code fallback.
  Non-firearm custom tabs remain compatible and are instantiated only when used.
- Restored 88 original TaCZ/ClassicRCCRP action OGG files and events with 91 clip
  declarations. Bare source markers no longer suppress declared whole-action audio;
  draw, inspect, bolt and reload share the fallback path. Two missing original marker
  assets remain unresolved without substitution. HMG firing sounds remain authoritative.
- Imported root fire no longer stacks with the legacy whole-gun kick. Fire restarts
  and returns through a separate additive fade, shots also follow ammunition changes,
  and reload clears that layer. Numeric TaCZ ADS constraints limit model motion about
  the authored pivot while retaining internal bolt/slide animation. Camera and gameplay
  recoil, aiming, spread, movement and server authority are unchanged.

2026-09-28 18:34 — Balance gun render state with Angelica

- Fixed the held-gun scope leaking Angelica-managed attribute entries by issuing
  one pop for its one push, independent of the native attribute-depth query.
  Removed the redundant unified-model scope and Blockbench mesh/hand attribute
  pushes; meshes preserve only texture binding and normal normalization.
- Guarded recursive part, attachment, skin and reticle cleanup with `finally`,
  including the under-gun skip path and nested view flags. Attachment emissive
  passes preserve inherited scene lights instead of replacing them with GUI lights.
  World light, authored materials, ADS/recoil and cached inventory icons retain
  their existing ownership. Added focused source guards to the existing suite.

2026-09-28 19:07 — Separate legacy MQO opacity from lighting strength

- Fixed MQO diffuse buffers using the lighting coefficient as alpha, which made
  opaque materials with `dif(0.8)` translucent after the lighting cleanup. Opacity
  now comes from `col` alpha and defaults to 1 for missing or RGB-only definitions;
  diffuse, ambient, specular and emission strengths retain their RGB behavior.
- Apply material opacity to unlit legacy parts as well as lit geometry, disable
  color-material tracking before material application, and restore caller color
  and materials through the existing narrow batch scope. Authored texture/material
  transparency, emissive parts and the existing blend passes remain supported.
  No extra attribute entries, scene-light overrides or Blockbench changes are added.

2026-09-28 19:41 — Preserve TaCZ firing fidelity and simplify weapon tabs

- Removed synthetic imported firing fades, retained independent TaCZ additive shot
  tails, and composed firing after draw/ADS/action transitions. Numeric constraint
  coefficients combine by authored-axis maxima. Empty/nested weapon roots and
  internal bolt/slide tracks remain animated; all TaCZ model paths suppress legacy
  HMG whole-gun kick, including clips with no root track.
- Reproduced TaCZ's separate first-person root sway/lift/yaw using its exact constants,
  cubic shot envelope and quaternion multiplication. Native Bedrock and named TaCZ
  bbmodel imports share this presentation under the existing instance/render clock;
  gameplay/camera recoil, aiming, sound, materials and inventory icons retain their owners.
- Removed standalone Carbine, Battle Rifle and Marksman tabs. Reclassified 8 carbines
  and 13 battle rifles into Assault Rifles; 7 marksman entries split into 2 Assault
  Rifles and 5 Sniper Rifles. Kept 9 bolt-action service-rifle entries separate.
- Isolated 13 sample/demo guns and the sample sword in Sample Weapons. Added Vehicle
  Weapons for 20 vehicle-only items: bombs, missiles, rocket/gun pods and a vehicle-only
  KORD variant. Functional placed guns and handheld launchers retain their classes;
  12 vehicle magazine definitions use the existing ammunition tab. Bundled definitions
  and development mirrors have explicit matching classifications; old external class
  names parse into canonical broad categories without recreating the removed tabs.

2026-10-04 22:50 — Align projectile launch orientation and rocket rendering

- Initialize projectile yaw/pitch and previous angles from the completed launch
  velocity using the existing flight convention, including spread and inherited
  shooter motion. Remove handheld and turret angle replacements, preserve launch
  angles during placed-gun positioning, and initialize GVC MGAX55 vertical missiles
  from their unchanged velocity. Spawn readers now initialize previous angles too.
- Retain yaw/pitch as the rocket thrust and guidance/stability axis, with an
  equivalent scalar thrust calculation that avoids the temporary direction vector.
  Launch speed, spread, gravity, drag, steering and collision rules remain intact.
- Share rocket fallback geometry and world transforms, apply its +X-to-+Z axis
  correction in both fallback cases, and interpolate pitch and wrapped yaw. Preserve
  the existing +Z-forward custom-model contract and document direction ownership
  and existing synchronization/collision boundaries.

2026-10-18 13:59 — Isolate HMG synthetic materials from industrial commodities

- Remove HMG furniture polymer's global plastic alias, fallback steel's industrial
  steel alias, and GVC's plastic alias for HMG `Prastic`. Preserve registered items,
  metadata and private weapon/armor production for existing saves and standalone play.
- Replace all HMG component steel inputs and ordinary pack steel/polymer inputs
  with private recipe groups. Accept RTM/HBM ordinary steel and explicit full
  polyethylene, Bakelite and polycarbonate ingots locally, without exporting HMG
  synthetics or merging steel grades, plates, rubber or industrial feedstocks.
  Preserve ingredient quantities, component yields and explicit exact requirements.
- Remove bidirectional ingot conversions. Disable HMG fallback steel production
  and direct aluminum-ore smelting when HBM/RealSim owns industrial processing;
  retain legitimate copper/aluminum commodity entries and nine-ingot storage recipes.
- Finalize provider/fallback decisions after post-initialization, retain live recipe
  input lists for late registrations, and exclude HMG's own ores from external-provider
  detection. Add standalone and cross-provider material regression checks and update
  the material compatibility and pack-authoring documentation.

2026-11-25 15:21 — Restore GVC infantry builds and gameplay

- Build and reobfuscate HMG, GVC and the optional Dungeon Generator Base separately on Java 8. Package HMG's vecmath fallback with Gradle's native JAR task and scope build numbering to HMG releases.
- Preserve the GVC mod IDs, equipment and infantry registries. Restore HMG loadout fallbacks and soldier targeting, and bound camp reinforcements, raid searches and infantry path retries.
- Scope flag updates to chunk watchers and apply retained client packets on the client thread. Persist camp, platoon and spawner state. Remove the permanent beacon worker and defer vehicle actions and the incomplete factory and trench generators.

2026-11-25 20:20 — Improve GVC infantry, squads and firearm presentation

- Route infantry combat, squad movement and wandering through bounded, staggered navigation. Keep usable paths, use the native walking helper for doors and terrain, and recover from blocked routes without loading terrain for an AI search.
- Give platoons persistent membership, leadership, formation positions, and move, follow, patrol, defend and attack orders. Preserve destinations from older saves and regroup when targets or leaders are lost.
- Use server-owned target acquisition, reaction and aim variation, firing-lane checks, role-specific engagement, and HMG's weapon states. Attach legacy and imported firearms to the posed infantry hand.
- Hide 25 registered firearm placeholders and provide conversions to their bundled HMG equivalents. Use HMG guns for loadouts and loot. Add English names and localize squad orders, faction labels, beacon and raid messages.
- Organize the repository guides around HMG, GVC and optional Dungeon Generator Base. Document supported build targets, dependencies, packs, legacy firearm IDs and deferred vehicle and structure work.

2026-11-25 20:57 — Release GVCOverdrive with independent build numbering

- Keep Patrol and Defend in GVCOverdrive so the command device loads with earlier HMG releases. Preserve squad save and packet IDs and expose the legacy HMG movement modes through compatibility adapters.
- Use the shared NPC hand attachment when HMG provides it and the installed HMG equipment renderer otherwise.
- Rename the display and archive to GVCOverdrive. Give it its own `version.properties`, publish that version to both FML entries, and keep `GVCMob` and `GVCGuns` registry IDs. Document the new artifact name and module-specific version commands.

2026-11-25 21:22 — Use explicit release versions for HMG and GVCOverdrive

- Use each module’s mod_version as the complete version in its production JAR and metadata. Remove automatic build counters and the flags that suspended them.

2026-11-25 21:40 — Recover stalled infantry engagements and restore shotgun reloads

- Check acquired targets for line of sight independently of the initial detection cone. Give infantry time to complete a flank and make stalled engagements fall back to reacquisition or squad orders. Retain the stationary defend perimeter.
- Limit vertical aim changes from the infantry's current pitch. This lets infantry sight targets up and down steep ground even though Minecraft resets the look helper's pitch each tick.
- Start combat pauses from confirmed shots on handheld and placed guns. Preserve weapon cycling, firing lane checks, and HMG fire modes. Add optional server diagnostics for combat and weapon state.
- Run NPC shotgun reloads through HMG’s staged reload and shell insertion. Inventory-less NPCs draw from their implicit reserve. Player and inventory-backed reloads continue to use their configured reserves. Drive imported NPC reload animations and the infantry reload pose from synchronized weapon state.

2026-11-25 22:55 — Fix an infantry crash when targeting a flag

- Run flag targeting for living infantry on the server and issue camp orders only after a platoon has been assigned.

2026-11-26 22:26 — Add military recruitment, economy, and settlement occupation

- Hire equipped infantry and officers from faction traders. Organize squads around ranked leaders and manage currency, rations, and personnel from the inventory.
- Give military camps and fortified village outposts persistent owners, traders, garrisons, and patrols. Capture transfers control of the existing site. Hostile village occupation restricts local trade.
- Keep vanilla player respawns by default and add optional Hybrid and Beacon Only modes. Legacy soldier crafting is available through configuration.
- Discover HMG firearms for NPC loadouts and publish compatibility diagnostics. GVCO troops have unlimited reserve ammunition and retain normal HMG magazine and reload behavior.
- Add separate Overview, Personnel, Treasury, and Supplies tabs. Military traders open a recruitment screen with 3D previews, eligibility, pricing, and recurring costs.

2026-11-27 02:57 — Add army command and faction progression

- Command your army with a hold-to-open wheel or contextual keyboard orders. The wheel uses distinct order symbols and shows the highlighted action and personnel count in its center. Assign troops to named groups, appoint officers, choose formations, and set quick-command slots. The legacy Squad Command Device remains available through configuration.
- Add persistent faction reputation and allegiance. Earn standing through military actions, unlock higher recruitment tiers and member-only offers, and receive standing and allegiance discounts.
- Give Defense Corps, Insurgents, and Free Company their own insignia and infantry armbands. Existing faction IDs remain compatible with saves and pack definitions.
- Neutralize defeated settlements or explicitly claim them for your pledged faction. Beacon state, trader affiliation, and reinforcements follow the saved settlement record. Player respawning uses vanilla rules by default.
- Anchor soldier status labels to Minecraft’s interpolated render positions and show a temporary marker when the server accepts a positional order.
- Add the in-game GVCO Field Manual and rebuild HMG’s Field Manual as a standalone item and reader. Open the manuals with `/military manual` and `/hmgmanual`. Both include searchable chapters and display relevant bindings from Controls.

2026-11-27 08:07 — Expand faction worldbuilding and Survival progression

- Discover faction-controlled checkpoints, military compounds, commercial settlements, coastal facilities, offshore platforms, and unclaimed ruins in normal Overworlds. Meet the Cinder Raiders, Crossroads Cooperative, Dunewatch, and Northline Rangers.
- Buy firearms, ammunition, attachments, and supplies from specialized traders. Sell captured equipment and valuable vanilla resources into the military treasury. Check prices, stock, discounts, and quantity before confirming a transaction.
- Accept faction contracts from soldiers, officers, and traders. Track deliveries, patrol combat, reconnaissance, and occupation objectives in the military quest journal.
- Mortal traders leave a rotating coin at their station while a replacement is pending. Multiple stations can be saved at one site, and replacements serve the current owner.
- Customize faction profiles, regional influence, structures, commerce, and contracts through server definitions. Authored maps can assign regions and fixed sites while using the same military accounts and ownership records.
- Correct the depth rendering of soldier previews so the face, uniform, and held equipment are visible together.

2026-11-27 16:26 — Generate faction fieldworks, underground sites, and roads

- Generate fighting pits, irregular covered nests, reinforced checkpoints, bunkers, and trenches using faction-specific materials. Insurgent tunnel sites add lit rooms, supplies, and a secondary exit in larger compounds.
- Place paired frontline positions where hostile regions meet, with small craters, debris, and obstacles in the buffer between their separate occupation sites.
- Link nearby same-faction gates with gravel roads, concrete roads, or rough tracks on suitable terrain. Add patrol waypoints, roadside markers, and short crossings where the route passes through shallow water.
- Add craftable Sandbag Walls, Field Concrete, and Corrugated Steel. Configure the new sites, border frequency, and road limits independently.

2026-11-27 22:10 — Expand supply regions and add structure previews

- Add command compounds up to 81 blocks across, multi-building supply settlements, and larger offshore logistics facilities. Rebuild village occupation offices with a reception room, access gate, and service station.
- Connect settlements to other settlements and command compounds. Supply settlements can link from both ends of the main street.
- Add Creative Structure Plans and operator commands for geometry previews and occupied placements. Correct terrain height sampling and rebuild unsupported offshore fixtures.
- Add craftable barbed wire, steel plates, blast wall panels, camouflage canvas, timber revetment, military treadway, and battlefield rubble.
- Show faction reputation during ordinary play with arrow-key controls. Identify traders by faction and station type, restrict order labels to commanded or pledged-faction soldiers, and turn beacon text toward the camera.

2026-11-28 00:00 — Rebuild GVCO's existing structures

- Give military, civilian, and industrial buildings distinct roofs, entrances, interior layouts, and furnishings. Enlarge selected barracks, farms, depots, lodges, and platforms.
- Add braced observation towers, sheltered field positions, furnished tunnel rooms, and offshore work areas. Distinguish abandoned sites with breached roofs, damaged walls, and debris.
- Clear tree canopies inside new sites and check the grade across both gates of existing supply layouts. Village occupation offices use an updated plan on new village pieces.

2026-11-28 00:18 — Refine GVCO buildings and replace the barbed wire model

- Generate joined flat, gabled, hipped, shed, barrel, and clerestory roofs. Add building variants with different proportions, entrances, bay layouts, and occupied floor counts.
- Furnish barracks, aid rooms, service kitchens, administrative offices, and workshops. Correct elevated access in observation towers and stair facing in command buildings.
- Use a low occupation marker at sites without a reinforcement beacon. Give barbed wire a three-dimensional coil that follows adjacent blocks while keeping existing placed wire and recipes.

2026-11-28 05:54 — Add faction ground vehicles and crew placement

- Give each faction a configurable roster with one MCHeli Overdrive vehicle per ground category. Selected sites park a vehicle from their roster, and equipment traders can sell native deployment items.
- Generate vehicle crew squads from native operating stations. Hire, reassign, and dismount crews, board infantry as passengers, and claim intact unassigned vehicles. Operators can staff Creative vehicles with generic hostile, friendly, or hired personnel.

2026-11-28 14:13 — Show reputation changes in the HUD and correct HK gun names

- Display signed faction reputation changes below the existing HUD meter. Recruitment and pledge unlocks still appear in chat.
- Use HK in affected gun names and point the HK169 crafting recipe at the registered launcher.

2026-11-28 22:23 — Coordinate MCHeli Overdrive ground vehicle crews

- Register the military server thread before spawn terrain generation, so generated vehicle crews can initialize during world creation.
- Run one crew controller per occupied vehicle. Use faction contacts, GVCO orders, bounded vehicle routing, and native MCHeli steering and weapons. Keep operating positions, crew groups, and infantry passengers separate.
- Let site transports carry nearby patrol squads. Add crew controls for artillery and seeker weapons, routing and reassignment limits, and an operator-only crew diagnostic command.

2026-11-29 01:57 — Recover ground crews and transports during active orders

- Keep route searches bounded as contacts move. Check the terrain behind a vehicle before recovery and close in on corners before steering to the next waypoint.
- Recheck vacant stations promptly after a casualty and allow saved personnel to remount before switching stations. Deploy stranded passengers when a vehicle loses its crew, and clear transport destinations when the passengers leave.
- Add a separate control for native direct fire and stagger initial contact searches.
- Hold an explicit attack order when the crew has no effective weapon for its designated target.

2026-11-29 02:52 — Add battlefield withdrawal and station patrols

- Infantry and vehicle crews seek block cover when attacked and regroup with nearby sheltered allies. Critical health and heavy recent squad losses can trigger a temporary rout.
- Keep infantry near their assigned defensive positions and prevent non-attack orders from chasing contacts. Mobile vehicles patrol near their defensive station. Static weapons and player Hold orders remain stationary.

2026-11-29 03:25 — Deploy faction vehicle crews through admin commands

- Staff an existing MCHeli Overdrive vehicle with a chosen faction or place a fully crewed vehicle from its roster. Use the same native deployment supplies, squad orders, and vehicle controller as generated crews.
- Give existing crews a new station without replacing their personnel. Mobile crews patrol from the new station and static crews hold position.
- Offer complete vehicles and their crews on the Recruit tab according to the trader's faction roster. The hire parks the vehicle on clear ground, staffs its native stations, and charges for both together.
- Apply the native brakes on approach to a destination so a rolling vehicle can stop within the arrival area.

2026-11-29 04:35 — Refine MCHeli Overdrive ground crew operation

- Give ground crews vehicle-dependent awareness, clear sight past vegetation and glass, and native turret tracking and idle scans. Operators keep their infantry equipment stowed while mounted.
- Let Attack orders reposition vehicles when terrain or weapon angles block an engagement. Respect Move and Hold orders and keep emplacements stationary.
- Sample native wheel support and hull clearance when routing over uneven ground. Account for elevation at waypoints and retry from a different approach after a stall.

2026-12-02 02:10 — Rebuild ground crew navigation and perception

- Plan routes using chassis heading, turning limits, and reverse maneuvers. Use native driver controls, monitor waypoint progress, and retry obstructed routes without replacing squad orders.
- Give operating stations independently scheduled sight and weapon updates. Share recent observations within squads and let infantry and crew members reassess contacts during combat.
- Extend the operator crew diagnostic with route, heading, movement intent, contact source, and weapon station state. Autonomous movement requires the updated MCHeli Overdrive Ground Vehicle API. Earlier compatible builds can still place and staff vehicles.

2026-12-02 03:18 — Retain combat contacts and refine ground driving

- Give vehicle stations and infantry bounded multi-contact memory, quicker sight checks, and separate awareness and firing limits. Preserve contact tracking through temporary obstruction, cooldown, and cease fire.
- Prefer turning and traveling forward when the chassis has room. Increase allowed cruising speed on clear straight runs while retaining slower turns, parking, and recovery maneuvers.
- Report station contact counts, completed sweep coverage, optical rejections, contact expiry, weapon state, and requested and actual speed in crew diagnostics.


2026-12-02 10:32 — Add crew fire support to quick commands

- Let players direct a single native indirect-fire round from each selected hired artillery crew. Show the aim point, ammunition, and order status, and persist pending or cancelled orders with the vehicle.
- Use reserved open-air artillery pads when the Insurgent Regional Redoubt or Free Company Regional Bastion draws an artillery vehicle. Validate the native footprint, operating station, and overhead clearance.
- Retire the old support request recipes, supply drops, and projectile-spawning marker while preserving their save identifiers.
- Keep autonomous crews on fresh shared observations and make the existing squad and nearby infantry communication ranges configurable.

2026-12-02 22:32 — Establish civilizations, regional territory and beacon capture

- Give civilizations their own canonical IDs, lore, diplomacy, uniforms, standards and functional settlements. Preserve the Insurgency's ordinary standing and make the Nether-born Cinder Raiders permanently hostile.
- Assign original civilizations from the world seed and local climate. Derive regional control from site ownership and infrastructure. Add No Man's Land, day and night patrols, regional manpower and a craftable atlas.
- Use a dedicated Field Atlas for territory, faction dossiers and outpost actions. Capture runs through separate lowering and raising phases with a bounded troop advantage. Give independent charters autonomous territorial forces and paid mobilization while keeping the standing army under direct command.
- Remove vanilla village occupation generation and legacy faction migration. Use fresh worlds and configs with the new roster.

2026-12-02 23:38 — Stabilize civilization initialization and frontier generation

- Give No Man's Land its own copies of the vanilla Plains spawn tables. Default new configurations to biome ID 88, validate the selected slot against the active registry, and use compatible chunk biome storage without replacing another biome.
- Keep physical frontiers independent of conquest and custom-provider terrain changes. Use a stable generation buffer and recognize climate tags and fallback values on modded biomes.
- Settle conflicting procedural site footprints by grid order and wait for adjacent decoration to finish. Skip completed site surveys, count regional personnel when their chunks load, and return manpower for failed deployments. Clear pending respawns when the integrated server stops.

2026-12-03 02:59 — Restore long-range ground vehicle combat

- Discover and retain loaded MCHeli hulls as vehicle contacts. Resolve allegiance from the operating crew or vehicle owner, and let vehicle weapons defend their station beyond the infantry perimeter.
- Extend ground-vehicle awareness according to configured mounted weapon reach. Keep sight checks bounded, continue tracking temporarily obscured contacts, and hold a usable firing position under Attack orders.

2026-12-03 03:30 — Expand civilization generation and individual quest providers

- Plan minor sites, functional installations, and major towns on separate grids. Add settlement infrastructure, forward bases, connected trenches, and Cinder citadels. Clear and grade approaches after nearby terrain decoration finishes.
- Increase regional activity and supply recovery, give natural Overworld hostile spawning to the civilization sandbox, and simplify functional diplomacy to friendly, neutral, and hostile. Weather new frontier terrain and establish a registry-safe Cinder Marches biome.
- Bind quests to individual soldiers or trader stations. Synchronize available and completed quest icons per viewer, and let eligible traders recover completed contracts after the provider recovery interval.
- Replace tinted personnel textures with original 64-pixel faction uniforms, distinct roles, and individual faces.

2026-12-03 09:30 — Add civilian residents, contextual dialogue, and hillside trench grades

- Populate towns and civilian workplaces from separate, persistent resident budgets. Add distinct adult and child models and clothing, local activity and shelter destinations, and noncombatant behavior.
- Add localized NPC conversation and role-based personal quest availability. Keep military and commercial services connected to the original interactions.
- Survey trench entrances and bound the depth and grade of connected cuts. Follow hillside contours and reinforce exposed banks where the route fits the terrain.

2026-12-03 10:04 — Refine regional NPC faces and uniforms

- Redraw faction uniforms with distinct field gear, caps, coats, gloves and boots. Give civilians two tailored wardrobes per appearance category and add clothing details for farmers, workers and shopkeepers.
- Vary adult and child faces with natural skin and individual features. Add distinctive swept cuts, bobs, plaits and tied-back hairstyles, including visible side and rear details. Render a clothed adult female torso profile using the current garment and native biped animation.

2026-12-03 16:29 — Refine NPC appearance and add modern faction districts

- Compose independently selected facial features, natural skin and eye colors, and hairstyles on the client. Add head-mounted hair, independent limb textures and garment layers while retaining native poses, equipment and child proportions.
- Expand civilian wardrobes by occupation and climate, and refine faction and role distinctions with raised pockets, straps and asymmetric sleeves.
- Add faction-led cities and smaller paved districts with homes, markets, offices, industrial buildings and headquarters. Connect their inhabitants, trade, occupation and roads to the existing regional systems.

2026-12-03 17:09 — Refine female NPC faces and hairstyle silhouettes

- Redraw female face masks with low two-row eyes, restrained highlights and clean cheek and chin pixels. Give short cuts distinct fringes, tucked sides and tapered napes.
- Place adult female hair on the head, shirt and jacket skin layers. Carry matching locks over the shoulders and down the back while preserving the existing wardrobe, torso and crew clearance.

2026-12-03 22:56 — Add local civilian wardrobes and retain four female hairstyles

- Keep the approved tucked bob, layered fringe, grey long sweep and long waves. Resolve older adult female appearance IDs to those styles while retaining each NPC's saved identity and colors.
- Add distinct farm, factory, mechanic, market, formal and children's outfits. Local fabrics and garment cuts vary by culture and biome, including maritime knits, Boreal fleece, Orkhon steppe coats, Dunewatch tunics and Northline wool vests.
- Dress general goods and resource merchants in local civilian clothes. Other trading posts continue to use their existing service clothing. Older civilian resource-pack sheets remain supported.

2026-12-04 00:36 ? Stabilize regional encounters and consolidate faction screens

- Deploy initial garrisons at site completion. Grade urban entrances, try smaller modern districts, and staff both sides of No Man's Land.
- Add rare ground patrols, exterior vehicle parking and stronger Cinder vehicle presence. Let infantry reroute around damaging blocks and use mounted weapon range when crews engage infantry.
- Open Alignment, Factions, Regions, Settlements, Sites and Map from the Faction Field Atlas. Limit the nearby-location HUD to settlements.
- Apply configurable civilian protection to alignment and NPC target selection. Restore child leg pivots after vanilla pose updates.

2026-12-04 00:36 ? Add NPC voices

- Add distinct adult male, adult female and child idle, hurt and death pools. Use stable pitch, randomized ambient intervals and hurt cooldowns.
- Add NPC voice volume and idle-frequency settings. Use positional Minecraft sounds and terrain footsteps for human infantry.

2026-12-04 04:07 — Expand patrols, exploration rewards and personnel management

- Give infantry area defense and patrol orders, post initial guards on towers and accessible rooftops, and add ladder connections to infantry movement.
- Widen vehicle patrols, bound engagement repositioning, and use HMG projectile obstruction for infantry fire checks. Crew costs and upkeep account for the underlying vehicle.
- Stock civilian and military exploration caches, add rare faction vehicles, and expand role-based hostile infantry salvage.
- Add persistent soldier cargo, death recovery, individual casualty removal, and automatic cleanup.

2026-12-04 14:26 — Distribute settlement loot and improve vehicle defense

Stock buildings and accessible floors with supply barrels, safes, and compatible ammunition crates. Keep vehicle salvage to one roll per eligible military site. Add craftable inventories and let defending vehicles search inside their assigned area for unobstructed firing positions.

2026-12-04 14:47 — Expand faction rosters and imperial settlements

Use weighted vehicle tiers in patrols, parking, commerce, crew recruitment, and salvage. Add British equipment to Maritime, expand Orkhon and Boreal, stock civilian machinery in suitable settlements, and retain legacy roster files. Show the available categories in the Field Atlas.
