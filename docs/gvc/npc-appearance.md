# NPC appearance

Residents keep their settlement's founding culture in their entity data. A saved `WardrobeContext` records climate, settlement type, a regional preference and individual variation. New residents and merchants sample their home. Military units sample their post or deployment location and wear their own faction's uniform. The appearance watcher sends a compact value to clients. The client selects the outfit and composes its texture locally.

Earlier saves acquire a wardrobe context when their home or deployment becomes available. A general or resource trader keeps the culture recorded at migration. A recruitment agent or quartermaster wears the current service faction's clothing. Actual equipment and assigned duties continue to come from the entity and its preset.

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
