# Animation and Imported-Model Authoring

HMG-Overdrive supports two animation-authoring workflows on Minecraft Forge 1.7.10 and Java 8. Both use the same client-side clip/controller runtime and leave gun gameplay under the existing HMG TXT and server logic.

## Choose a Workflow

| Workflow | Use it when | Gun directive |
| --- | --- | --- |
| Native Blockbench project | The `.bbmodel` contains the gun geometry, bones, embedded texture, positioning nodes, and animations | `BlockbenchModel,name.bbmodel` |
| Exported Bedrock geometry | An unchanged TaCZ `geo_models/*.json` and PNG provide the cube rig and external animation files provide actions/movement | `BedrockModel,name_geo.json` plus `ModelTexture` and `Animations` |
| Imported model plus Bedrock animation fallback | A model/local animation provides the rig/actions and an unchanged shared TaCZ file provides missing movement clips | An imported model plus ordered `Animations` sources |
| Named animation JSON | An existing OBJ/MQO gun already has HMG parts and needs additional rigid-part clips | `Animations,name.json` |

Native Blockbench importing creates HMG parts and clips directly from the project. No OBJ/MQO export or `AddParts` declarations are required. When both directives are present, embedded project clips win by name and the external definition supplies only missing clips. Files ending in `.animation.json` use the Bedrock animation reader; other external files use HMG's named JSON format. External animation files never create geometry or hierarchy.

## Native Exported Bedrock Geometry

HMG can feed an unchanged exported TaCZ geometry file into the same hierarchy, part renderer, positioning, hand, and animation runtime as a `.bbmodel`. A normal HMG gun definition supplies gameplay and names its geometry, texture, weapon-local animation, then shared movement fallback:

```text
BedrockModel,ak47_geo.json
ModelTexture,ak47.png
Animations,ak47.animation.json,rifle_default.animation.json
```

References use the normal typed `models/`, `textures/models/`, and `animations/` pack folders; their directory prefixes may be included or omitted. `ModelTexture` is required because exported geometry does not embed its PNG. `Animations` is ordered from highest to lowest precedence. A weapon-local action therefore wins, and later rifle/pistol defaults fill only missing clip names. A `.bbmodel` project's embedded clips remain higher priority than every listed external source.

The reader accepts the audited TaCZ Bedrock geometry versions 1.12.0 and 1.21.0 with exactly one `minecraft:geometry` entry. It supports nested cube-based bones, pivots/rest rotations, bone/cube mirror, negative or positive cube dimensions, cube inflate, box UVs, per-face UV/UV-size rectangles, and the authored texture dimensions. Marker-only and explicitly unnamed bones remain in the hierarchy. Per-face mirror follows TaCZ's own renderer behavior: the flag is retained as a diagnostic but does not reverse those faces. Box UV dimensions use TaCZ's integer truncation behavior.

`idle_view`/`camera`, `iron_view`, `thirdperson_hand`, `lefthand_pos`, and `righthand_pos` receive the same generic treatment described below. Magazine, slide, bolt, trigger, and hand branches are ordinary animated parts. Native Bedrock ammunition visibility follows HMG's current round count for TaCZ's standard `bullet_in_barrel`, `bullet_in_mag`, and `bullet_chain` bones. A nonstandard ammunition bone is also recognized when every authored scale key for it in `static_bolt_caught` is zero; this covers rigs such as the RPG-7's `rocket` without a weapon-name exception. During a reload action, that action's authored scale keys retain control of the recognized bone. The loader does not infer attachment selection, shell/muzzle gameplay, or any other TaCZ state machine.

## Native Blockbench Projects

Native free-format mesh elements use local coordinates relative to their pivot, triangle or quad rings and vertex-keyed face UVs. Shared keys receive corner-angle weighted normals with a 50 degree crease by default. Split topology for intentional hard borders. An optional element hmg_crease in degrees sets the smoothing cutoff from 0 inclusive to 180 exclusive. Both VBO and display-list paths use the authored UVs without the legacy inset. Existing cube and Bedrock handling stays separate. Follow WeaponKit's real-photo requirement for all HMG geometry and material authoring.

For a unified gun, place the native project inside the pack and add this before `Unified_guns,...`:

```text
BlockbenchModel,models/ak.bbmodel
```

The path is relative to the pack root, not `assets/handmadeguns/textures/model`. Both supported pack root layouts work. The directive enables model rendering; it takes precedence over `ObjModel`/`ObjTexture`. A later `CanObj,false` can disable rendering. Embedded animations take precedence by clip name when `Animations` is also present. If the external fallback is missing or invalid, the embedded project animations remain available. Existing OBJ/MQO guns without this directive retain their behavior.

No `AddParts` declarations or exported meshes are required. Outliner groups become `HMGGunParts`; `partsname` is the authored name, and `animationId`/embedded tracks use the persistent bone UUID. Duplicate names do not merge embedded tracks. Root cubes get a synthetic part using their element UUID. HMG's normal action detection, per-instance playback isolation, cancellation, inspect key, presentation events and direct animation API are reused.

Supported input is `.bbmodel` format 4.x/5.x with `bedrock`, `bedrock_old`, or `free` model format: nested cube geometry, origins/rest rotations, inflated cubes, visibility/export flags, per-face UV rectangles including flipped/rotated UVs, and box UVs including mirroring. Version 5's separate `groups` array and older inline outliner groups are accepted. Null-textured faces are omitted. Embedded PNG data is preferred over stale author-machine texture paths; otherwise textures resolve relative to the project and must remain inside the pack. These formats use the project UV resolution. Texture layers use the saved composite image.

`BlockbenchTransform` owns the conversion: Blockbench pixels to the legacy HMG firearm baseline at 3/16 HMG unit per pixel, a 180-degree Z rotation (positions `[-x,-y,z]`, rotations `[-rx,-ry,rz]`), absolute origins converted to parent-local offsets, and ZYX Euler rotation. The threefold normalization accounts for HMG's legacy MQO `/100` model units; it is applied equally to geometry, bone pivots and animated translations. Rest and animated angles are added before rotation; geometry is local to its bone pivot. Translation, rotation and scale have separate clocks and sparse channels preserve the underlying layer. Scale blends around one and multiplies on the additive layer. Rotation angles are not wrapped. Linear, step, uniform Catmull–Rom and numeric Bezier handles are supported, including split incoming/outgoing values. Catmull–Rom follows the reference editor's neighbor selection and split-key parameterization. Bezier time is solved numerically rather than using the editor's 200-sample approximation. Non-numeric Molang is rejected; empty/whitespace channel expressions evaluate to zero.

Project parsing and PNG decoding occur during HMG pack loading, but embedded textures are uploaded lazily on the first item render. Forge 1.7.10 invokes mod pre-initialization before Minecraft constructs its texture manager, so model construction must remain free of texture-manager and OpenGL work.

Declared animation lengths remain authoritative: keys after the end remain available as interpolation control points, without extending action duration. `once`, `loop` and `hold` map to the shared animation runtime; a zero-duration loop becomes a constant hold pose. Sound/particle/timeline keys become `blockbench_sound`, `blockbench_particle`, or `blockbench_timeline` presentation events with their data-point JSON as payload. Effect keys beyond the declared duration are not dispatched. The importer does not execute scripts or open author-machine sound paths.

For imported rigs, `Gunparts_offsetScale` scales geometry, bone offsets and animated translations together, without multiplying the scale again at each hierarchy level. `ModelScala` remains the outer model scale. Legacy OBJ/MQO scaling is unchanged.

HMG's presentation frame is separate from imported model space. A single outer X half-turn maps the TaCZ model frame into the legacy HMG display basis at root traversal. Equipped first/third person, dropped items, inventory/GUI and nested gun traversal use that same boundary; child bones never apply it again. The exported-Bedrock boundary also applies TaCZ's 24-pixel root Y origin, Y-down cube coordinates, box/per-face UV order, mirror winding, and separate rest-plus-animation rotations. Native `.bbmodel` projects keep their existing transform conversion. The `3/16` import units are unaffected. Equipped Blockbench models additionally use TaCZ positioning nodes when present: first person aligns `idle_view` and blends its rigid inverse transform toward `iron_view` for ADS. Player-held native Bedrock rendering reverses the 1.7 `RenderPlayer` BLOCK_3D, Forge EQUIPPED_BLOCK and HMG half-scale transforms before aligning `thirdperson_hand` with the palm at `[-1,10,0]/16` relative to the right shoulder. Arm pose remains upstream; the native muzzle (-Z) points down the arm (+Y). `.bbmodel` retains its existing HMG hand-origin bridge. These paths bypass legacy `ModelEquipped`, `ModelHigh`, `SimpleADSOffset*`, `SprintingPoint`, `SprintingRotation` and configured third-person model placement; those settings remain active for OBJ/MQO guns. If `iron_view` is absent, ADS holds the idle view. `camera` is the idle fallback when `idle_view` is absent.

The third-person locator is a full inverse of its parent-local translation and ZYX rotation chain, not a world-space offset. Its translation uses the same units as geometry: TaCZ's `0.6` display factor scales both locator and mesh in TaCZ, whereas HMG's existing `ModelScala`/`InworldScale` scale both here. Applying `0.6` to the locator alone or flipping only its depth leaves a residual grip displacement. Native Bedrock GUI/creative previews keep the standard HMG inventory angle, authored fixed-origin translation and confirmed 1.2 context scale, with an additional eight GUI pixels to the right before model rotation/scaling. Other render contexts do not receive that offset.

TaCZ hand functional renderers use the player-model frame, not a wrist-centered `ModelRenderer`. Vanilla 1.7.10 shoulders are at `[-5,2,0]` (right) and `[5,2,0]` (left); the arm boxes reach wrist centers `[-6,12,0]` and `[6,12,0]`. The local Z half-turn maps these into the authored locator frame, retaining the shoulder/pivot compensation. The shared presentation correction then rotates both the gun and those arms together. Do not add a second wrist translation or copy locator Euler angles into the arm: the hierarchy already supplies that orientation.

Authored animation names are retained for `AnimationClient.request`. Missing HMG names receive these aliases (an authored HMG name always wins):

| HMG action | Imported source | Playback |
| --- | --- | --- |
| `idle` | `static_idle` | Authored loop/hold; an omitted loop is treated as hold; zero-length pose holds |
| `fire` | `shoot` | Once per detected shot |
| `reload_empty` | `reload_dry` | Once |
| `reload` | `reload_tactical`, otherwise `reload_empty` | Once |

Names already matching `draw`, `reload_tactical`, `reload_empty`, `bolt`, `cock`, `inspect` and `inspect_empty` use the existing action hooks. No bolt/cock animation is invented when the project has none. Direct `shoot` playback keeps its authored loop; only the `fire` alias overrides it, matching TaCZ's shot-triggered `PLAY_ONCE_STOP` convention. HMG's existing additive fire layer remains in use. Authoritative reload timing still comes from the gun TXT/server; an accepted manual reload sends a presentation-only start event to its owning client, and the visual ACTION then runs to the imported clip's natural completion independently of gameplay completion.

### Generic locomotion clips

Equipped imported guns use a dedicated `MOVEMENT` layer between static `BASE` pose and overriding `ACTION` clips. Ordinary fire remains the final additive layer. While any ACTION is active, movement playback is stopped and contributes no channels, including bones omitted by a sparse action clip. Starting, stopping, or completing movement therefore cannot replace an action transition snapshot. Locomotion selection itself changes presentation only; movement speed, sprint permission, stamina, and aiming authority remain HMG/Vanilla-owned.

The following names are selected without a pack script:

| State | Preferred TaCZ names | Accepted generic aliases |
| --- | --- | --- |
| Standing | external `idle`, exposed internally as `movement_idle` | `locomotion_idle` |
| Forward walk | `walk_forward` | `walking_forward`, `walk`, `walking` |
| Backward walk | `walk_backward` | `walking_backward` |
| Sideways walk | `walk_sideway` | `walk_sideways`, `walking_sideway`, `walking_sideways` |
| ADS walk | `walk_aiming` | `walking_aiming`, `walk_ads`, `walking_ads` |
| Sprint entrance | `run_start` | `sprint_start`, `sprinting_start` |
| Sprint loop | `run` | `sprint`, `sprinting` |
| Airborne sprint hold | `run_hold` | `sprint_hold`, `sprinting_hold`; falls back to the sprint loop |
| Sprint exit | `run_end` | `sprint_end`, `sprinting_end` |

`run_start` and `run_end` play once; moving/walking/holding clips loop. A transition clip is allowed to finish before the next movement state starts, so it is not restarted by every render pass. Imported movement clips use a short 0.12-second transition on entry, replacement, completion, and exit. That transition captures only the additive MOVEMENT contribution, so stopping a walk/run cannot replay or contaminate an ACTION pose. ADS selects the aiming walk and suppresses sprint presentation. Reload, cocking, and a held trigger also suppress sprint selection, while their existing action/fire layers retain precedence. Missing direction-specific clips fall back to forward walk; missing locomotion stops only the movement layer.

For held native Bedrock guns, pressing fire from the lowered sprint state reuses HMG's existing `set_up`/trigger state to leave the sprint pose immediately. The owning gun tick, on both logical sides, holds firing for four recovery ticks and retains a tapped trigger until the gun is ready. Reloading cancels that retained tap. This gate is scoped to `BedrockModel` presentation guns and does not change legacy OBJ/MQO, native `.bbmodel`, turret, or non-held-stack behavior; the server remains authoritative for the actual shot.

Declared durations, key times, translation/rotation/scale channels, split keys, linear/step/Catmull–Rom interpolation, and sound/particle markers are retained when numeric. HMG advances the cycle using its tick-stable animation clock. TaCZ's Lua option to phase-lock cycles to accumulated walk distance is deliberately not imported, so footfall phase may differ even though the authored clip speed and curve are unchanged.

A Bedrock animation fallback may be referenced unchanged, for example:

```text
BlockbenchModel,models/ak.bbmodel
Animations,animations/rifle_default.animation.json
```

For exported geometry, list local then shared animation sources as shown in the Bedrock example above. HMG accepts the Bedrock top-level `animations` object and numeric position, rotation, scale, keyed `pre`/`post`, loop, duration, sound, and particle data. It rejects Molang expressions rather than guessing their runtime values. Tracks for optional bones absent from the selected geometry are ignored with a diagnostic, matching TaCZ's reusable animation-file behavior; every remaining track must resolve. An external authored `idle` is exposed as `movement_idle` only when that same file contains locomotion, preventing a shared default idle from replacing the weapon's `static_idle`/`idle` base action.

With `ModelArm,true`, TaCZ `lefthand_pos`/`righthand_pos` placeholders drive Minecraft 1.7 player arms in first person under the complete imported bone transform. The locator frame follows TaCZ's local 180-degree Z arm rotation, and the arm mesh receives the same Blockbench-to-HMG size normalization as the gun. Authored locators take precedence over `ModelArmOffset*`/`ModelArmRotation*`; if either locator is absent or hidden, that hand falls back to the existing legacy arm settings. `ModelArm,false` suppresses imported locator arms. Legacy OBJ/MQO arm behavior is unchanged. The 1.7 arm mesh/skin layout differs from modern slim arms. Other TaCZ marker groups retain their names, UUIDs and transforms but do not automatically configure HMG attachments, camera recoil, shell/muzzle effects or extended-magazine selection. Ammunition visibility is limited to the generic HMG-count convention described above. `static_auto`, `static_semi`, `switch_auto`, `switch_semi` and extended-inspect names are callable, but TaCZ Lua state machines are not imported. Camera/constraint animation never changes authoritative aiming or movement.

First-person ADS honors the numeric TaCZ `constraint` node as retained-motion
coefficients. The renderer compares its rest and animated ancestor frames, then
corrects displacement and rotation about the animated pivot according to ADS blend.
Coefficient translations undo the import unit conversion rather than becoming model
movement. Blended constraint coefficients take per-axis maxima in authored coordinates,
matching TaCZ listeners, rather than accumulating as ordinary motion. Hip fire keeps
the authored motion; internal bolt/slide/action tracks remain
active. Reload presentation releases the ADS constraint. This is model presentation;
animated camera transforms and TaCZ Lua are not applied to player aiming.

TaCZ's separate first-person procedural firing presentation is also applied to the
root before ADS constraints: random X sway in [-0.2, 0.2] pixels over 400 ms,
+0.1 pixel model-Y lift, and random post-multiplied Y rotation in [-0.0136, 0.0136]
radians over 100 ms. Each shot resets a 300 ms cubic envelope. Translation scales
by `(1 - ADS)`; yaw continues under the authored ADS constraints. These constants
come from TaCZ `FirstPersonRenderGunEvent` and `PerlinNoise`, not gun recoil JSON.
The paused HMG partial-tick render clock and per-instance shot time replace the
upstream wall clock so switching, world unload and paused frames stay isolated.
The effect never drives camera/mouse recoil, spread or aiming, and inventory icon
capture remains a canonical static pose.

Explicit HMG model/settings reload rereads the project and replaces its parts, animation definition and GPU resources. Replacement releases the old imported model's textures and mesh buffers on the existing client reload path. F3+T retains the existing HMG external-model reload semantics; use the HMG reload command after editing the project. Parsing/importing is client-only; dedicated servers do not need the project file.

### Reference AK audit

The actual fixture is `HMG/Reference files/cod4_ak.bbmodel`: project name `cod4_ak`, identifier `ak47`, format 5.0 / Bedrock, per-face UV mode. The importer audit parsed 99 bones, 857 cubes and one camera element. There are no meshes. Its embedded `ak74.png` is 256×256 with a 128×128 project UV grid; fractional UV coordinates and omitted faces occur. Cubes and some groups have rest rotations; pivots are absolute project coordinates. The root pivot is `[0,8.2,6.5]`, the magazine branch `[0,6.9,1.5]`, and the bolt `[0.48863,17.54799,-0.0625]`.

The four root groups are `camera`, `root`, `views` and `positioning`. Under `root`, `lefthand_and_mag` contains the magazine/bullet variants and left hand, while `bone2` contains the spare magazine, `AKM` assembly and right hand. `AKM` contains stock, bolt, body, barrel, sight, trigger/safety and attachment-marker branches. Extended magazines and attachment adapters are hidden in the saved project. `views` contains idle/iron/refit markers; `positioning` contains fixed/ground/third-person markers. All 99 names, UUIDs, origins, rotations, visibility and face counts can be printed by the production audit entry point `handmadeguns.client.modelLoader.blockbench.BlockbenchProject <file.bbmodel>` on the development runtime classpath (no OpenGL context required).

| Embedded name | Declared seconds | Authored loop |
| --- | ---: | --- |
| `static_idle` | 0 | loop |
| `reload_dry` | 3.4 | once |
| `reload_tactical` | 2.6 | once |
| `static_auto`, `static_semi` | 0.0417 | loop |
| `draw` | 0.85 | once |
| `put_away` | 0.5667 | hold |
| `switch_auto`, `switch_semi` | 0.65 | once |
| `inspect` | 7.7 | once |
| `inspect_xmag` | 7.8 | once |
| `inspect_empty` | 8.15 | once |
| `inspect_empty_xmag` | 8.3 | once |
| `shoot` | 0.7667 | loop |

The AK uses position/rotation/scale channels, linear/Catmull–Rom interpolation, 79 split keys, and sound markers. Seventeen individual components are newline-only zero expressions. Some cubic control keys extend past the declared duration. There are no Bezier/easing, global-rotation or quaternion-interpolation channels in this fixture. TaCZ's reference `default_state_machine.lua`, `ak47_state_machine.lua`, `BedrockAnimatedModel`, `BedrockGunModel` and hand functional renderers establish the action and marker conventions; the AK's `reload_dry` additionally needs the alias above.

### Imported-Model Limits

Bedrock `poly_mesh`, texture meshes, locator objects, bone bindings, multiple geometry entries, and geometry versions outside the audited 1.12.0/1.21.0 pair are rejected. glTF, armature/billboard geometry, `.bbmodel` cube rescale/stretch, bone bindings/reset, multi-file rigs, global/quaternion interpolation, plugin easing, and non-numeric Molang/timing expressions remain unsupported. Animation controllers/Lua, particle playback, unregistered or unnamespaced external sounds, animated textures/PBR and TaCZ animated-camera/attachment/ammunition logic are not implemented. Static `idle_view`, `iron_view`, `camera` and `thirdperson_hand` positioning paths are supported. The animation `override` flag follows HMG's layer precedence rather than resetting a Blockbench preview animation stack. Unsupported geometry/transform input fails the import instead of silently producing a partial weapon.

Compilation and CPU audits do not prove visual acceptance. First-person fire/reload/inspect comparisons, UV orientation, player arms, hidden magazine variants, inventory/third-person views, resource reload, VBO/display-list/Angelica rendering and dedicated-server startup still require runtime validation.

The original reference-AK implementation audit passed Java 8 compilation and its then-current 74 animation checks. An in-memory numerical comparison of 31,260 component samples across 154 channels against the reference keyframe sampler agreed within 1.14e-13; all 14 declared durations were preserved. Independent ZYX matrix calculations checked all 99 parent links and 8,048 vertices/UVs across 2,012 imported textured faces, with maximum position error 2.97e-8 HMG units. Later playback and reload work expanded the same suite; see the [changelog](../CHANGELOG.md) for the historical check counts.

## Named Animation JSON for OBJ/MQO Guns

Put a UTF-8 JSON file inside your content pack:

```text
handmadeguns_Packs/MyPack/
  guns/mygun.txt
  animations/mygun.json
```

Before the gun's final `Unified_guns,...` registration line in its existing TXT file, add:

```text
Animations,animations/mygun.json
```

The directive is case-sensitive and uses the existing comma syntax (not `=`). Paths are relative to the pack root, also for the legacy `mods/handmadeguns/addgun/<Pack>` layout. Paths cannot escape the pack. Keep animation files outside `guns/` so the TXT scanner does not treat them as gun definitions. Animation parsing is client-only; servers need no animation resources.

No directive means the original animation path, unchanged. Missing files, invalid JSON, unsupported versions, or unknown parts disable the new definition for that gun and log a diagnostic; other guns continue loading. Remove the directive and reload to return to legacy playback.

### Minimal Moving-Bolt Example

The gun must already declare an HMG part named `bolt` using its existing part definitions. JSON does not create mesh groups or part hierarchy. Use the part's `partsname`, not the gun/item name. See the existing `AddParts`/`AddChildParts` definitions in your pack. Names are case-sensitive; multiple HMG instances with the same part name receive the same local track. The part's existing state visibility, attachment conditions, magazine conditions, pivot and parent remain in effect.

For a development model that actually contains separate groups named `bolt` and `magazine`, these existing TXT directives establish two ordinary parts visible in the normal HMG states:

```text
AddParts,bolt
SetAsNormalParts
AddParts,magazine
SetAsNormalParts
Animations,animations/mygun.json
```

Place them before gun registration. Do not duplicate parts that your gun already declares. Translation-only bolt/magazine motion needs no pivot adjustment; rotating around a hinge uses the part's existing HMG rotation-center definition.

```json
{
  "formatVersion": 1,
  "clips": {
    "fire": {
      "duration": 0.15,
      "transition": {"in": 0.02, "out": 0.05},
      "parts": {
        "bolt": [
          {"time": 0, "position": [0, 0, 0]},
          {"time": 0.04, "position": [0, 0, -0.4]},
          {"time": 0.15, "position": [0, 0, 0]}
        ]
      },
      "events": [{"time": 0.04, "event": "shell_eject"}]
    }
  }
}
```

`fire` is an additive layer: these values add to the underlying pose after BASE/ACTION transitions. Imported TaCZ/Bedrock models suppress HMG's separate whole-gun kick even when the firing clip has no root track; other imported projects with a firing clip suppress it too. Internal bolt/slide tracks remain active; OBJ/MQO guns retain the legacy kick. Imported `fire`/`shoot` clips have no synthetic firing fade. TaCZ models (native Bedrock or bbmodel projects retaining the root/camera/constraint/view groups) allocate an independent additive one-shot per shot, matching the default TaCZ gun-kick track rather than restarting and discarding older tails. Completed kicks are released and reload clears the kick tracks. Generic HMG animation requests retain their single-layer restart semantics. If the same part has legacy part recoil motion, that motion still contributes; author one source or use a BASE `idle` track to establish the pose.

The [complete example](examples/animations/foundation.json) includes `idle`, `fire`, `reload`, and `inspect`, bolt and magazine tracks, fades, and presentation markers. It is an opt-in development example, not installed on any production gun. Copy it into a test pack with matching part names (or rename its tracks). Its displacement scale and 2.4-second reload are illustrative; choose values and durations appropriate to your gun.

### Format Version 1

| Field | Meaning / default |
| --- | --- |
| `formatVersion` | Required integer `1`. |
| `clips` | Required object keyed by arbitrary, nonempty clip names. |
| clip `duration` | Required finite, non-negative seconds. |
| clip `loop` | `false` (default): finish and fade out; `true`: repeat; `"hold"`: stay on the final pose. Zero duration is valid for once/hold, invalid for repeat. |
| clip `parts` | Optional object: HMG part name to a nonempty keyframe array. |
| keyframe `time` | Required seconds within duration, strictly increasing in each track. |
| keyframe `position` | Three finite float values `[x,y,z]`; omitted means zero. |
| keyframe `rotation` | Three finite float values `[x,y,z]`; omitted means zero. |
| clip `events` | Optional array of `{ "time": seconds, "event": "name", "data": "optional text" }`. |
| clip `transition` | Optional `{ "in": seconds, "out": seconds }`; each defaults to `0.1`. Zero explicitly disables that fade. |
| clip `priority` | Integer, default `0`; higher/equal can replace an interruptible clip on the same layer. |
| clip `interruptible` | Boolean, default `true`; blocks ordinary replacement requests when false. Owner cancellation still works. |

Unknown fields are ignored, allowing author metadata and future optional extensions. Required fields and known optional fields must have valid types. JSON comments, trailing commas, duplicate object keys, NaN, infinity, and numeric strings are not accepted. Keyframe/event indices in diagnostics are zero-based. Simultaneous event times are valid and preserve array order.

### Coordinates and Interpolation

- **Time:** seconds of client simulation time, derived from completed client ticks plus Minecraft render partial ticks at 20 ticks/second. No 60-FPS assumption. Pausing an integrated game pauses the animation clock. Server/world simulation stalls are not replaced with wall-clock animation time.
- **Position:** existing HMG part-local model units, multiplied by the existing `gunPartsScale`. There is no automatic pixels-to-blocks or Blockbench conversion. `+X/+Y/+Z` are the same mesh-local axes used by legacy HMG motion, transformed by the parent and the existing model/world/first-person matrices. Mirrored model setup can change their apparent screen direction.
- **Rotation:** degrees, linear Euler components, without shortest-arc wrapping. For example 350 to 10 passes through 180. Author 350 to 370 for a positive 20-degree turn.
- **Transform order:** existing default-offset transform first; then animated translation; then translation to the existing rotation center; Y, X, Z rotation calls; then inverse center translation. In OpenGL notation the animated matrix is `T(position * scale) T(pivot * scale) Ry Rx Rz T(-pivot * scale)`. Matrix multiplication applies the rightmost operation to vertices first. Attachment-presence translations and existing selector/elevation transforms remain in their original locations.
- **Vector-axis parts:** legacy `rotateTypeIsVector` remains supported: `rotation[0]` is the angle about the existing configured axis; components 1 and 2 are unused. JSON does not redefine pivots or axes.
- **Sampling:** deterministic componentwise linear interpolation; hold the first key before its timestamp and the last key afterward. No spline overshoot, easing, quaternion, scale, or visibility channels in version 1.
- **Hierarchy:** child animation remains local to its existing parent; parent movement also moves children and anchored attachments. JSON cannot reveal a part hidden by legacy state/attachment conditions.

Legacy TXT time scales, recoil frames, cock/reload tick units, angle wrapping choices, render flags and motion interval boundaries are not reinterpreted. `LegacyMotionAdapter` calls the existing evaluators, copies their shared scratch output immediately, and contributes transforms to the same pose mixer. Guns without JSON bypass that adapter entirely.

## Runtime Behavior and Extension API

### Playback and Transitions

Each instance has BASE, MOVEMENT, ACTION and ADDITIVE layers. BASE and ACTION replace the channels of named tracks; MOVEMENT and ADDITIVE add transform components. ACTION suppresses the complete MOVEMENT layer for its lifetime, so absent action tracks inherit BASE or the current legacy transform. These are rigid-part offsets, not skeletal animation masks.

BASE and ACTION requests use the final-pose crossfade envelope. A new request captures the current composite pose, including any unfinished fade. It blends toward the incoming layers over `transition.in`; normal completion or explicit stop fades toward the remaining layers/legacy pose over `transition.out`. MOVEMENT and ADDITIVE each use a separate envelope for their own layer, preventing locomotion changes or repeated fire from capturing and replaying an ACTION or the other additive layer. The incoming clip clock runs during its fade. Successive requests in one frame capture the same last evaluated pose. This preserves an interrupted inspect pose rather than jumping through idle. Changing only the legacy baseline with no active transition retains legacy timing; the framework does not globally smooth old TXT states.

The controller supports named play, restart, stop, looping/hold, reverse playback, activity/progress queries and same-layer priorities. Arbitrary names are supported. A rejected replacement leaves the current clip and its event cursor intact. Reverse progress measures elapsed traversal (0 to 1), while sampling runs from duration toward zero.

Presentation triggers use the following request paths:

| Trigger | Request |
| --- | --- |
| First observation of an instance/context | BASE `idle`; first-person ACTION `draw` if present. Equip/draw is forced to one shot because TaCZ normally relies on its state machine to stop source clips authored as loop/hold. |
| Observed recoil start/reset or ammunition decrease after initialization | ADDITIVE `fire`; cancels ACTION `inspect`/`inspect_empty`. |
| Server accepts a manual reload | Send the owning client one slot/item/event-identified presentation event. Ordinary guns select ACTION `reload_empty` from the accepted-start ammo snapshot when empty, or `reload_tactical` when nonempty, with `reload` as the existing fallback. A staged per-shell definition instead selects `reload_intro_empty`/`reload_intro`, then `reload_loop`. Cancels the previous action. |
| HMG commits one per-shell round | Keep the committed round authoritative, open the existing interrupt boundary, then request one new `reload_loop` only if HMG resumes reloading. The imported insert is forced to one cycle plus hold even when the source clip declares a loop. |
| Per-shell reload completes or is interrupted | Request `reload_end`; if absent, stop the held insert. The finish action is presentation-only and cannot block a legal HMG shot. |
| Imported reload ACTION completes | Release imported pose ownership naturally. `IsReloading=false` does not stop an accepted clip because it cannot distinguish gameplay completion from an abort. |
| Existing `CockingTime` becomes positive outside reload | ACTION `cock`, otherwise `bolt`; cancels the previous action. |
| Inspect key | ACTION `inspect_empty` when empty and defined, otherwise `inspect`. Blocked during existing reload/cocking and an observed shot. |

The inspect key is **unbound by default**, configurable under HandmadeGuns in Controls. It affects the local first-person presentation only. Automatic gun-state cancellation deliberately outranks authored interruption locks: a cosmetic clip cannot hold up legal firing or force an obsolete reload pose. Clip priority applies to ordinary requests on the same layer; ADDITIVE can coexist with ACTION. Missing automatic clip names simply issue no playback request. Any remaining BASE tracks still apply; omit those tracks if you want the corresponding legacy action transform to remain visible.

`reload_empty` and `reload_tactical` select visuals once from the server ammunition state at reload acceptance, before magazine removal can change it. The event does not introduce a chamber or new reload semantics. Match clip duration to existing gun timing; the controller does not stretch reload gameplay to fit an asset. A once clip can finish visually before gameplay ends. If no imported reload clip or fallback exists, the renderer retains the legacy reload state motion.

Staged per-shell presentation is explicitly opt-in. HMG still decides whether a
round can be inserted, consumes exactly one reserve item, updates the magazine,
and exposes its existing firing-interrupt window. The intro timer is a configured
presentation gate before the first ordinary HMG insertion timer. Already inserted
rounds survive cancellation and no future round is granted by an animation event.

`holster`, `bolt`, `cock`, `inspect_empty`, and arbitrary custom clips can also be requested through the client API. Automatic holster-before-unequip scheduling is not added: vanilla can stop rendering the stack immediately on a switch.

### Presentation Events

`HMGAnimationEvent` is posted on the **client Forge event bus**, with stack, owner (when an entity exists), render context, source, clip, marker name/data, generation and loop cycle. Consumers must filter context: a preview/other-player instance is distinct from first person. The built-in TaCZ bridge consumes `bedrock_sound` only for an opted-in local first-person HMG gun, resolves its namespaced `effect` through the pack's sound registry, and plays it as reload/mechanical audio. Markers on `shoot`/`fire` clips are rejected so imported firing audio cannot duplicate or replace HMG's gun sound. Other events still have no default casing, particle, muzzle-flash, visibility, or gameplay behavior.

Events do not load ammunition, fire the weapon, change inventory, or mutate authoritative world state. Names such as `mag_in`, `sound`, `muzzle`, or `custom` are labels, not built-in gameplay commands.

Forward playback delivers markers in `(previousTime, currentTime]`, including every marker skipped over by a slow frame. The initial endpoint is emitted once when playback first advances (including a zero-second advance). Repeat delivers the end marker followed by the next cycle's zero marker; these are distinct author markers. Reverse playback uses descending timestamps and stable order for simultaneous markers. Restart creates a new generation. Stopping/interruption discards future markers from the old cursor; a fading snapshot never emits old events. Multiple render passes at the same clock value do not re-emit markers. Ordering between independent layers is BASE, MOVEMENT, ACTION, ADDITIVE, not a global timestamp merge.

Client extensions can queue a named clip with:

```java
AnimationClient.request(stack, owner, IItemRenderer.ItemRenderType.EQUIPPED_FIRST_PERSON,
        "inspect", AnimationController.Layer.ACTION);
```

This returns whether a request was queued, not whether its later priority check succeeds. It is consumed on the next eligible root render, and rechecked against current gun reload/cock/shot state. Use the common `AnimationController` API for direct playback operations in a separately owned presentation context. Both APIs must be called on their owning thread; the HMG client integration runs on the client thread.

Ordinary requests for the already-active clip are idempotent. The overload with a final `boolean restart` explicitly retriggers a discrete action; automatic shots retain that behavior. A transition captures the evaluated immutable pose before changing layers, including back-to-back requests without a render in between. ADS is a presentation transition rather than an automatically requested named clip. Imported models use that progress to blend `idle_view` to `iron_view`; both Blockbench render passes consume the same value.

### Ownership, Reload, and Limitations

Definitions and keyframes are shared immutable data. Playback is a weak stack-keyed client registry, further distinguished by owner, render context and under-gun slot path. No elapsed time, event cursor or controller is stored in a model or item definition. GUI preview copies use the real stack plus GUI identity; nested under-guns use the parent stack/path because their stacks are reconstructed from NBT. Mounted render calls supply their owner identity. Scopes restore their predecessor in `finally`, so nested rendering does not replace the outer animation scope.

Gun rendering has one `GunRenderState` boundary per public gun invocation, including a separately invoked under-gun. It preserves caller server attributes (texture/enables, blend/alpha/depth/stencil/culling, color/material and lighting), projection/model-view matrices, matrix mode and Minecraft lightmap coordinates. The boundary restores its one attribute entry directly: Angelica 2.1.29 emulates that stack, while its native `GL_ATTRIB_STACK_DEPTH` query does not report the managed depth. Internal unified-render calls reuse the boundary. Blockbench meshes restore only their texture binding and normal-normalization enable; hand locators restore only their skin texture binding. Neither consumes an attribute entry, and recursive child traversal starts after mesh restoration. Skin, stencil and separate attachment passes retain their narrower local ownership because their state must be restored before subsequent gun parts. Emissive attachment passes toggle lighting without replacing inherited scene lights. Cached inventory icons stay outside the gun boundary; icon capture retains its own framebuffer/state boundary and invokes the normal gun pipeline. Local matrix, attribute and lightmap cleanup runs in `finally` on skips and failures.

The clock advances once at render-tick START; root evaluation is idempotent at that clock value. Parts, transparent passes, skin passes and repeated GUI drawing only reuse the sampled pose. First-person playback survives synchronized stack-object replacement for the same item in the same selected hotbar slot, so an NBT update does not restart draw. Vanilla renders a cached `itemToRender`; reload, cock, bolt and ammunition state are read from the live selected stack when that cached object represents the same gun. The accepted reload event starts and owns the imported ACTION clip; that same presentation snapshot controls the renderer's reload branch until the controller reports natural ACTION completion. `IsReloading` neither starts, restarts nor cancels that imported action; it remains the legacy reload source when no imported action owns the pose. Slot/item switches, unequipping, world change, resource reload and expired unseen entries reset playback. Replacing a gun with an identical item in the same slot without an observed empty slot is treated as the same equipped session. A newly observed/culled gun starts from its currently observed state; this is not a persistent or globally synchronized animation timeline.

JSON is cached by canonical path, including cached failures. Existing explicit model/pack reload workflows invalidate animation resources. A general resource reload also refreshes these CPU-only assets without deleting any GL objects. Edited/missing assets are retried on reload, not once per frame. Replaced definitions cause fresh instance state; this intentionally cancels old events/transitions. Logs identify file, clip, part, keyframe/event and field where available. A bad referenced part disables the file for that gun rather than partially applying an uncertain animation.

Legacy reload tracing (2026-09-15): the accepted server request sets `IsReloading` and zeroes `RloadTime`; its owning-client event is scheduled onto the client thread and initializes legacy presentation. Selected-stack `gunProcess` calls `proceedreload`, which advances `RloadTime` while reload/ammunition eligibility holds. Completion remains server-owned; per-shell interruption, unequip and cancellation retain their existing resets. Holding the reload key no longer zeroes the client clock on every repeated request. `RenderTickSmoothing` supplies the partial tick, and first-person rendering selects the live matching stack's `IsReloading` and `RloadTime` together even without an imported animation definition. The original `RloadTime + smoothing` calculation and final-frame snap feed `GunState.Reload`, `PartsRender_Gun.checkState2`, `getReloadmotion`, motion-key selection/interpolation and the legacy part transform. The pre-Bedrock interpolation and part traversal are retained. Without an imported definition, `AnimationClient.prepare`/`pose` cannot replace that legacy transform; the first-person base pose also retains the legacy reload branch. Static tests exercise the consumed NBT, advancing ticks, interpolation, key selection and resulting motion, but do not prove live packet timing, client eligibility or visible playback. Manual reload acceptance remains pending.

The runtime representation (`AnimationDefinition`, `AnimationClip`, `AnimationTrack`, `AnimationKeyframe`, `AnimationEvent`, `AnimationPose`) is independent of JSON. Both model importers produce the same HMG parts and animation objects. **This is not a full Blockbench/Bedrock/glTF or TaCZ runtime.** No third-person full-body system, model replacement, gameplay recoil, magazine/chamber redesign, ballistics, optics or networking redesign is included.

Automatic fire and cock requests still rely on already observable render/NBT state. Several shots between observations cannot be reconstructed reliably. Reload is the exception: accepted manual reload commands carry a presentation event identifier and captured variant to the owning client. Event exactly-once semantics apply to each started playback, not to a network guarantee of one clip per server shot.

## Validation

Run `gradlew :HMG:animationTest` (also included by `:HMG:test`) using the repository's Java 8 setup. The suite exercises strict parsing, bad numbers/parts/clips, evaluation boundaries, interrupted fades, priority, marker order, loop/restart/stop, zero duration, two-instance isolation and 30/60/120/240-FPS multi-pass clocks. It parses the example asset and the reference TaCZ AK, and covers accepted tactical/empty reload events, duplicate suppression, rejection, weapon mismatch, NBT-independent natural completion, explicit invalidation, renderer ownership and legacy fallback. Focused tests also cover the legacy renderer's NBT/progress/motion inputs, uniquely addressed UV corners on every cube face, box/per-face mirror differences, negative dimensions/extents, outgoing mesh winding, declared texture normalization, corresponding AK stock faces and nested third-person locator cancellation against the inspected Forge hand transforms. These are CPU checks using the existing development classpath; they do not launch Minecraft.

The non-GL suite can also be compiled with Java 8 using only `handmadeguns/animation/*.java`, `AnimationTests.java`, and Minecraft's existing Gson 2.2.4 jar; supply the example file as its argument. This separates runtime math/parser verification from a Forge dependency-resolution failure.

When the reference model argument is supplied by `:HMG:animationTest`, focused source guards also check the gun boundary's direct attribute push/pop, absence of native attribute-depth ownership queries and Blockbench attribute pushes, absence of a duplicate unified-render scope, the cached-icon fast path and balanced part/attachment matrix and attribute call sites. These guards do not exercise a live OpenGL context.

Implementation validation on 2026-09-09: Java 8 `:HMG:compileJava` and `:HMG:animationTest` passed; the suite reported 74 checks. The first offline build could not resolve three existing dependencies; the unchanged online build fetched them and succeeded. The standalone Java 8/Gson run also passed. No dependency or toolchain versions were changed. The common animation classes compile and execute without Minecraft client or OpenGL classes on the classpath; this checks their dependency boundary, not dedicated-server startup.

In-game verification is still required: old guns without JSON; first/third person; NPC; inventory and attachment preview; nested under-guns; mounted/placed guns; ADS/fire/reload/cock; rapid switches; inspect interrupted by fire/reload; 30/240 FPS and stalls; F3+T/model reload; dedicated-server startup. Source inspection or compilation alone does not establish those results.

## HMG authored viewmodels

Apply the [WeaponKit benchmark gate](../tools/weaponkit/README.md#weaponkit-benchmark-gate) before extending the three preview entries. Start from reference inspection, author realistic shaped geometry and material-specific surfaces, and put grip-relative camera placement and motion under Blockbench control. Require matched first- and third-person live Minecraft recordings before acceptance.
