# District sites | plan 9, exchange 2

A parcel asks for a set of capabilities. One provider must satisfy the whole request. A district may request the same capability at several addresses. Typology is an author-defined key. A reused place of worship and a levy office can both recruit. Each advertises the capability, includes a reachable service socket and uses the existing recruitment trader. The same package can also contribute housing, defense or another service. Changing the displayed name alone cannot provide an NPC.

## Add a site

1. Start with a program in tools/architecture-preview/site_examples.py. Use the StructureKit build API to compose geometry, or pass a list of recipes through site_compiler.py. Supply the parent directory of _tools as KIT. Use a fresh output directory for experiments. The only exchange writer is RefKit's exchange.encode, with the GVC native materials catalog. StructureKit owns the final integer geometry. Keep survey provenance and make explicit compatibility choices for unsupported states.
2. Author sockets, routes, supports, required clearance and room spans in the same local frame as the cells. Publish with an unused ID or increase the revision. Keep the earlier package for saved pins. The compiler prints filename and SHA-256 of the expanded UTF-8 JSON. Bundle only reviewed contracts and list their filenames and hashes in manifest.txt.
3. For local deployment place packages directly in config/gvco-architecture, or set -Dgvco.architecture.path to an absolute directory. The server reads it once on catalog initialization. Restart to pick up changes. Broken external assets are logged and excluded. A bad bundled manifest stops catalog startup. Up to 512 identities including historical revisions, 4 MiB expanded per document, 250,000 writes per design.
4. Add districts.json in the same directory if a new lot schedule is needed. It contains the layouts array itself. Installed schedules precede bundled schedules. No enum entry for the physical design is required.

~~~text
python -B site_examples.py KIT OUT
python -B site_compiler.py KIT recipes.json OUT
~~~

Recipes carry the same design fields as the Python examples plus parts. Each part is [state, lowXYZ, highXYZ] with both corners included. A normal state writes a solid, void requires clearing, observed is surveyed air without an instruction, pad declares a foundation datum in an occupied column. Omit unknown space entirely. An explicit substitution map can resolve reference states. Unsupported rotations and unresolved materials must be fixed before publication. Source recipe boxes become disjoint runs, so overlapping incompatible operations are errors.

## Allocation

The founding programs live beside manifest.txt in programs.json. Here is a standalone districts.json fragment. Set the homeland to a real founding ID and supply a matching provider.

~~~json
[
  {
    "homeland": "example",
    "district": "CIVIC",
    "lots": [
      {"quadrant":"nw","face":2,"needs":["administration"],"required":true},
      {"box":[5,5,9,12],"face":0,"needs":["recruitment", "worship"],"required":false}
    ]
  }
]
~~~

Use a quadrant to consume the actual available frontage, or a box [west,north,width,depth] relative to the district center. Faces 0,1,2,3 aim toward north,east,south,west before the settlement turn. Optional contexts restrict the requested settlement archetype. A joined lot requires two declared party sides. Match the reserved width for joined providers. The selector verifies frontage, attachment tags and reserved envelopes. It does not synthesize a party wall or splice neighboring interiors.

The first compatible layout wins. Out-of-bounds and conflicting required reservations advance to the next layout. Incompatible optional lots may be skipped. Uncovered districts use the built-in road and parcel schedules. The demands table translates migrated historical orders into capability sets. Existing profiles still affect those orders. Unmapped specialty parcels, roads, airside and waterfront civil works keep their procedural providers. A failed compiled request can never enter the procedural writer. Failed required fit omits the district with a reason, and optional failure omits the lot.

Capabilities can be used by custom programs and settlement queries immediately. Existing gameplay handlers consume recognized socket kinds. Services map to existing trader roles through programs.json. A new gameplay mechanic still needs an owning gameplay handler. DistrictConstruction.applyFacilities uses completed parcels, preserves the existing trader limits and hostility checks, and passes housing, shelter, activity, defensive posts and parking to occupation. The registry retains control of ownership, staffing, capture and economy. Loot uses the existing stock roles. Keep clearance in front of all functional furniture.

## Founding programs and service locations

The bundled manifest activates 88 founding sites across eleven homelands. Each owns six local addresses, one large independent parcel and one field position. The 11 proof packages remain available only by saved identity. Preserve the filename, revision and SHA-256 of the expanded exchange for every released pin. Previously placed parcels replay their stored blocks and new orders use the installed schedules.

Ordinary distributed cities and towns read their street sequences from programs.json. OUTLYING consumes a single surveyed address with its own radius. Its access side orients the apron and entrance. A road cannot continue through the compound to a second annex. A failed annex survey leaves the other scheduled districts eligible. Harbor, aviation and existing specialized plans retain their separate engineering requirements.

A FORT order scoped to TRENCH_POSITION instead occupies the independent military reservation. The exposed stair lands at grade, with two steps to a plank floor two blocks below grade. Open earthworks use explicit entry, npc and guard positions and allow an empty room list. Only marked columns participate in cut and fill. A detached breastwork can cross a chunk boundary without leveling the ground in the intervening gap. Existing checkpoints keep a through lane. Patrol shelters have a wider reservation for occupied sleeping quarters.

Use persistent legacy leaves (4 through 7 for leaves, 4 or 5 for leaves2) and the matching log family. The decay-check bit must be clear. Textile shading and tents retain wool. Typed sockets bind service and defensive posts independently of the exterior form.

- administration -> quartermaster
- commerce -> general
- recruitment -> recruitment
- weapons -> weapons

## Geometry and physical program

Schema 2 extends the [column format](architecture-format.md). Coordinates are local XYZ with +Z going into the lot. The entry is at Y=1 and Z=0. Width and depth can each reach 384, vertical extent is bounded by the 1.7.10 world. The planner measures actual height against the world ceiling. The masses, floors, facade assemblies, roof joints and room semantics travel with the resolved states. Compose finished sections offline. The runtime emits those states without reconstructing a shell from descriptive metadata.

Each room has a unique ID, purpose, floor, span mask and reachable approach. Give usable programs disjoint spans. Name circulation edges between front and room IDs. Reserve supported headroom in mandatory air. Paired landing endpoints and ascending stair coordinates form explicit flights. The compiler checks reachability on the actual occupied/air masks. The runtime verifies the decoded program independently, including stair metadata, approaches and fixture occupancy. Empty, disconnected or unusable rooms invalidate the revision. A connected program graph alone cannot override blocked geometry. The compatibility builder can reduce redundant halls and simplify a mass before emitting a new occupied program.

Columns contain positive writes and palette-zero mandatory air. Surveyed air is a separate read-only mask. Unknown cells receive no envelope clearing. Datum columns authorize grading between surveyed ground and the support. Group per-column pads at distinct elevations for terraces, nonrectangular courts and separated wings. Preview the cut and fill volume as part of the contract. Protected world tiles, lava and bedrock take precedence over writes.

## Runtime and diagnostics

DistrictPlanner allocates roads before requests. DistrictTerrain evaluates bounded grade offsets. SiteCatalog.fit checks the parcel's frontage/depth ranges, founding region, climate, district, settlement context, join mode, requirements, material filters, height, support costs, relief and water. Frontage can bridge up to four steps to a road, yard or square. The deterministic search tests center and edge alignments with a 24-fit budget per invocation. Priority and homeland preference affect ordering, earthwork cost, resource preferences, slack and deterministic variation affect the winning score. It searches discrete alternatives, without stretching the geometry.

DistrictPlan records pending demands, the reservation and, at resolution, the actual box, rotation, elevation, ID, revision and SHA-256. New selection uses the latest eligible schema 2 revision per ID outside the proof namespace. The local writer composes district turn with parcel face and consumes the matching palette rotation. DistrictBlocks clips the writes and stock requests to its own chunk. DistrictEarthworks excludes authored sites. The task does not replace chunk scheduling or occupation persistence.

Version 1-6 district pieces with no package use the historical provider. Versions 7-8 are accepted by the reader. Schema 1 pilot packages are replay-only. Supply the original pinned file when continuing a pilot installation. Missing or altered pins pause construction and registration, with a diagnostic including the expected digest. Restore identical bytes and restart. Never reuse an existing revision for edits. A waiting capability order has no design until grade selection, so changing the installed inventory can affect unsurveyed lots. Incomplete identities and invalid generation versions reject the record.

## Offline reproduction

Use the project's JDK 8, cached development dependencies and the authoring Python environment. Run from the repository root. PILOT is the archived ten-package directory. OUT is an external evidence folder.

~~~text
gradlew.bat --offline :GVC:jar
python -B tools/architecture-preview/offline_sites.py KIT PILOT OUT
~~~

SiteAcceptance.java loads compiled planner, terrain, plan codec, catalog, building program, facility application and chunk writer classes. The harness binds a synthetic terrain survey, fake chunks, block IDs, NBT containers, settings, relations and occupation data. It uses cached type signatures without game startup. Catalog.md lists plans and sockets. placements.tsv has per-turn hashes. Capture stdout for parcel selections and room counts. Compare raw digests only with the same inputs and origin.

The small proof corpus is for backend acceptance. Treat the remaining procedural specialties as a migration list. Before moving an order, check mandatory parcel coverage, unsupported terrain, circulation, service equivalence and ready-slice replay. Retain old revisions and old procedural save behavior when retiring content.