# NPC appearance

Residents keep their settlement's founding culture in their entity data. A saved `WardrobeContext` records climate, settlement type, a regional preference and individual variation. New residents and merchants sample their home. Military units sample their post or deployment location and wear their own faction's uniform. The appearance watcher sends a compact value to clients. The client selects the outfit and composes its texture locally.

Earlier saves acquire a wardrobe context when their home or deployment becomes available. A general or resource trader keeps the culture recorded at migration. A recruitment agent or quartermaster wears the current service faction's clothing. Actual equipment and assigned duties continue to come from the entity and its preset.

## Permanent appearance

At first assignment, residents use the settlement's founding civilization. Station traders use the same origin even when providing services for another controller. New military units take their initial preset's homeland. Units created without a national homeland use the shared pool. The UUID supplies the existing face and variation seed. A fixed home-region number and two additional seed bits travel with it. A small sun tint is recorded once for outdoor work.

The client selects from overlapping regional palette ranges. Shorter summers favour lighter swatches in the northern railway belt. Desert and island palettes include more mid and deeper shades. A second regional connection is drawn for 18 percent of human identities using the historical routes in PopulationLook.java. It affects weighting, with separate draws for complexion, colour, eye pigment and hair texture. Each home region also has separate weighted preferences for masculine and feminine styles. Both models can draw shared cuts. The furnace clans instead use the pig hide palette, mane patterns, ear and tusk variants, forge metals and markings.

The portrait watcher carries 23 bits. Bits 0 through 15 retain the earlier details, 16 through 19 identify the birth region, 20 and 21 extend the sample and 22 records exposure. Civilians store this field above bit 8 of Appearance. Military units and traders save BirthPortrait. Rank occupies bits 24 through 27 on the unit watcher. Region zero uses the legacy portrait. Old units and traders missing the new tag resolve the old UUID details. Founding IDs are fixed separately from roster order. Updating a post, uniform or controller does not draw a new face.

The renderer owns the current headwear. A garment-specific wrap, issued gear or face equipment can reserve the head slot. A real helmet suppresses the added rigid pieces. Rear lengths compact for packs, seats and chest equipment. The base cut and dye come from the same saved record. Animation uses the existing biped head transform. The atlas size and field outfit index format stay the same.

## Military profiles

Maritime uses short deck jackets, storm yokes and bridge officers' coats. Boreal issues rail jackets, winter greatcoats and mechanical coveralls. The Orkhon Crown uses fastened relay jackets, riding cuts, banner coats and tank crew coveralls. Northline uses wool and alpine shells. Dunewatch and Crossroads mix issued gear with warden, caravan, ferry and field-watch clothing. Insurgency patrols wear civilian clothing, surplus and captured pieces. Free Company chapters favor commercially tailored field clothing and professional equipment. Cinder Raiders use foundry, adapted surface and winter clothing cut for their own head profile.

In `GVCMob.cfg`, `Military.Appearance.<faction>` sets equipment doctrine and the relative chances of alternate garments, helmets, face coverings and protective kit. The saved climate, place and military assignment restrict which complete outfits are eligible. Rank and crew qualification affect the clothing cut. Infantry specialties within a faction draw from the same wardrobe. The server saves and synchronizes the outfit ID and optional equipment. Changing settings affects future selections. On upgrade, older military records select one outfit from their saved identity and deployment context and save it in the current format. Qualified crews keep their work uniform. Temporary operators return to their saved field outfit when their vehicle assignment ends.

Appearance rigs, vests, gloves and helmets are cosmetic. Actual armor items still render in their normal slots and take priority over overlapping appearance geometry. Presets can grant protection separately from equipped items, so neither a visible carrier nor its absence indicates an NPC's armor value.

## Spawn eggs

The GVC Mobs creative tab lists eggs for military presets, civilian ages and cultures, and trader roles. Each egg uses the preset or culture ID and rolls an individual appearance at the placement location. Placed civilians and traders persist as independent NPCs and can speak. Settlement commerce, recruitment and contracts use the settlement's own service stations and residents.

## Wardrobe definitions

The bundled resource `assets/gvcmob/appearance/wardrobe.json` defines the textures used by the client. The editable source and export command live in [npc-art/export.py](npc-art/export.py). Run `python docs/gvc/npc-art/export.py` from the project root with Pillow installed to regenerate the manifest and sprite atlas.

- A recipe combines ordered texture components and sets its hem, headwear and optional geometry. Use a complete recipe for coordinated garments such as dresses, suits and officer uniforms. For separate pieces, list the base garment before its jacket, footwear and accessories.
- Civilian pools can specify a culture, occupation or settlement function, adult or child profile, and climate. Pool entries are weighted by repetition. An eligible recreational shore and warm weather are required for adult beachwear.
- Field outfits are defined in [field_recipes.py](npc-art/field_recipes.py), exported to `appearance/field-outfits.json` and read on both sides. Each recipe defines compatible upper and lower garments, footwear and headwear for an assignment and climate. Keep existing outfit indices stable when adding new ones. Palette variation and optional cosmetic equipment are resolved separately. Service insignia use dedicated miniature glyphs. Combat patches use subdued cloth colors.
- Adult and child UVs occupy paired atlas cells. The first 64 columns of a cell use Minecraft's modern skin islands for classic arms. The renderer converts those islands for slim arms. Extra geometry uses the remaining UV space. The portrait atlas retains the approved tucked bob, layered fringe, long sweep and waves. The newer swept styles share a sculpted pixel hairline. Rear lengths follow the outside of a lowered hood, and girls with daypacks use a front plait when the normal rear geometry would intersect the pack.

A resource pack can override the wardrobe manifest and component atlas. Use the same data on clients that should show the same visual identity. Changing civilian pool order or weights can alter outfit selections for saved seeds. Client resource definitions must include complete fallback pools and matching atlas indices. Packs with the older component atlas use the earlier issued wardrobe until updated.

## Inspection

Use a disposable world and compare populations from different cultures at the same temperature before comparing one culture across several climates. Check the four approved hair profiles from the front, side and back. Try stairs and vehicles for garments with geometry, and exercise both cosmetic headgear and equipped armor. Check a former save before and after reconnecting to a dedicated server.

Review the eyes, iris, hairline and complexion together at gameplay distance. Keep the characteristic dark and light shapes readable under hair or headwear. Check straps across both front corners of the face, along the cheeks and at the rear. Wraps should join the collar visibly.

Compare men's and women's warm-weather recipes with the curated SkinKit references. Review shorts length, pocket and waistband placement, the shirt opening, the tank's shoulder and armholes, and the way longer fronts move with the legs. Match fabric and silhouette to each outfit's intended cut.


## Civilizations and offline review

The exporter in `npc-art/export.py` preserves serialized field IDs 0 through 114. New island and valley cuts occupy 115 through 127. The current 7-bit format is full. To add cuts, introduce a versioned successor and a migration before assigning more indices. The two new cultures use their own climate and job pools. Existing civilian climate fallbacks also support travel and occupations.

### Local garment selection

The national_cuts.py file defines the garment fronts, sleeves, hems, hats, belts, service details and district pools used by export.py. Civilian recipes carry names. Field overlays reuse the saved uniform selection. A unit that deploys abroad takes its own uniform with it. Issued headgear takes priority over the hat associated with a tunic. Dedicated civilian headpieces use head slot 11. Wide and gathered sleeves need the classic shoulder width. Seated models suppress flares and broad brims. Leg panels move with the limb. Equipped armour suppresses the corresponding clothing volumes.

For adults, district pools distinguish village and city residents, farmers, workers, mechanics, shopkeepers and professionals. The picker retains contemporary alternatives. An eligible resident, shopkeeper or professional has a 2% chance of drawing from the formal pool when one exists. Add eight percentage points for well-supplied districts and seven for professionals. New home contexts set bit 3 at 16 infrastructure points. Each modular housing unit contributes one point up to 16, each service role two up to 12 and logistics up to six. This estimates local capacity at assignment. Previously stored contexts have this bit clear. Their saved identity survives, although the new recipes can change the rendered outfit.

### Offline inspection

Set $kit to the existing SkinKit directory next to the reference guide. Use its Python dependencies, JDK 11 or newer with --release 11 support, the Forge development cache and compiled game classes. Use an empty folder outside the checkout for $work.

~~~powershell
python -B docs/gvc/npc-art/export.py
python -B docs/gvc/npc-art/population.py $work
New-Item -Type File -Path (Join-Path $work identities) -Force
python -B docs/gvc/npc-art/capture_nations.py $kit $work
python -B docs/gvc/npc-art/catalog.py $kit $work
~~~

For comparisons, capture the same plan against the earlier checkout first. Supply that work directory to catalog.py with --previous. Omitting population.py in an empty work directory selects the older field recipe inspection mode.

Open catalog/index.html. Search for construction to inspect the first selection per local civilian pattern, population for the saved controls, or trader for the classic-arm shop counter. A third row shows the earlier identity. The old officer controls used service dress, while current officers use their selected field outfit. Crew and seat views reuse each outfit as a fit test. Full iron equipment uses the native model boxes and both game texture passes. SkinKit poses exclude held-item drawing, live sleeve marks and vehicle interiors.

The distribution page compares production recipe results over valid homeland climates, both adult models, seven planning categories and two market tiers. See the TSV files for exact contexts. A recipe can share geometry with others. The gallery checks actual selected components, duplicate headwear, missing parts, empty skins, seat exclusions and armour suppression. Check live movement, held items and reloaded identities in game.


## People catalog

The empty identities marker enables Identities.java.inc in the existing temporary exporter. For a paired review, keep the original unmodified SkinKit capture in a separate work directory and pass its absolute path with --previous. The adapter compiles PopulationLook alongside the existing classes and calls the same production portrait, clothing, composition and model code. Check the previous resident table before comparing results. The population catalog requires the same resident table in both directories.

Open catalog/people.html. Each country links to uncovered hair, headpieces, ordinary controls, service comparisons and the detailed wardrobe. The first face views in a hat row show the fitted version. Click through to see stance and full armour. Population controls use production wardrobe selection. Hair and accessory rows select for coverage. The mixed port is a contact sheet assembled from the ordinary rows. Cinder contributes expedition members only. The frequency tables count selector decisions from deterministic UUIDs. An assigned style may be hidden by a hat or equipment.

The offline checks exercise the packing expressions and compare a second service look using the saved value. They do not run an entity lifecycle. For live acceptance, compare a named person before and after chunk unload, NBT reload, server restart, client reconnect, change of government, recruitment, promotion and deployment. Inspect real helmets, rifles, aiming, head turns and custom seats. Include an older campaign and a preexisting unit with a saved field selection.
