# Architecture v1 (archived pilot)

For production authoring use [schema 2](architecture-sites.md). The automatic family selection and preview descriptions here document the archived pilot. The current loader only resolves v1 by saved identity.

StructureKit authoring and RefKit inspection exchange an immutable gzip-compressed UTF-8 JSON document. GVCO uses the same file for Forge 1.7.10 material resolution, terrain fitting, and placement. Name each file `<id>@<revision>.gvca.json.gz`. An ID contains lowercase ASCII letters, numbers, periods, hyphens or underscores. Change the positive integer revision whenever you change a published document.

Coordinates are integer local XYZ in blocks. North faces toward decreasing Z. The origin is the front-left corner at the building datum. `size` is `[width, exclusive_upper_y, depth]` and `min_y` gives the first permitted local Y. Bounds in semantic volumes are half-open. Native buildings can currently span 5–64 blocks across each horizontal axis, with Y between −16 and 159 and at most 262,144 grid cells.

| Field | Representation |
| --- | --- |
| `schema`, `target`, `id`, `revision` | Format version 1, target `forge-1.7.10`, asset identity and immutable revision |
| `profile`, `provenance` | Native family, faction ID or wildcard, style, program, era, selection eligibility, attachment preference, housing count and authoring or reference records |
| `size`, `min_y`, `footprint`, `volumes` | Coordinate bounds, footprint runs and identified structural masses that can intersect or share a roof |
| `floors`, `rooms`, `circulation` | Floor datums, clear heights, room boundary masks, approach witnesses, graph edges and stair runs |
| `roofs`, `facades`, `assemblies` | Roof typology and joined volumes, façade type and openings, repeated structural or decorative details |
| `connections` | Identified entrance, road, courtyard or service connection, with local position and outward facing |
| `sockets` | Typed fixture, inhabitant, trader, loot or vehicle position. Roles and clearance envelopes can be recorded with the position. |
| `foundation` | Supported foundation mode and maximum cut/fill. Each work column can carry its own finished support height. |
| `substitutions`, `palette` | Explicit material substitution rules and authored states. Each entry records its resolved native registry name and four metadata values for clockwise turns. |
| `columns`, `observed_air` | Disjoint solid writes and required clearance indexed by column, plus the observed air used in reference and design review |

`columns` entries have the form `[x,z,foundation_y,[[start_y,length,palette_index],…]]`. Use `null` for a column without footing. A footing requires a solid authored block at its top. Palette index 0 is native air and explicitly clears every block in the run. Each range is half-open and ordered within the column. Observed air, footprint and room masks use `[y,z,start_x,length]`. Observed air and unlisted cells carry no placement instruction. The stepped foundation mode uses authored support heights. Cut-and-fill uses cobblestone subgrade and retained pads use masonry fill.

GVCO requires a centered front connection at `[width/2,1,0]` using integer division, with two clear cells above a supported threshold. An applicable NPC or trader socket supplies the native settlement station. Loot sockets use the site's stock roles and normal inventories. Forge resolves registry names and consumes the four authored rotations. Shape and block compatibility for a material substitution must be checked during authoring. Direct tile-entity payloads and automatic selection into vehicle parking families are deferred. Vehicle sockets, courtyard links and development compositions can be used for authoring and preview.

New district plans store the selected ID, revision and digest alongside the plot and its rotation. Keep every referenced revision installed while using the save. The server pauses a plan when a pinned revision is unavailable or altered and resumes it with the restored asset on restart. Existing district versions retain their saved path. Automatic selection uses the latest installed revision of each asset. The preview command can select an older revision explicitly.
