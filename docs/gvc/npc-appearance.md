# NPC appearance

Residents keep their settlement's founding culture in their entity data. A saved `WardrobeContext` records climate, settlement type, a regional preference and individual variation. New residents and merchants sample their home. Military units sample their post or deployment location and wear their own faction's uniform. The appearance watcher sends a compact value to clients. The client selects the outfit and composes its texture locally.

Earlier saves acquire a wardrobe context when their home or deployment becomes available. A general or resource trader keeps the culture recorded at migration. A recruitment agent or quartermaster wears the current service faction's clothing. Actual equipment and assigned duties continue to come from the entity and its preset.

## Wardrobe definitions

The bundled resource `assets/gvcmob/appearance/wardrobe.json` defines the textures used by the client. The editable source and export command live in [npc-art/export.py](npc-art/export.py). Run `python docs/gvc/npc-art/export.py` from the project root with Pillow installed to regenerate the manifest and sprite atlas.

- A recipe combines ordered texture components and sets its hem, headwear and optional geometry. Use a complete recipe for coordinated garments such as dresses, suits and officer uniforms. For separate pieces, list the base garment before its jacket, footwear and accessories.
- Pool entries are weighted by repetition. Culture profiles choose palettes and set the relative prevalence of traditional, local and occupational recipes plus accessories and adult beachwear. An eligible coastline and a suitable temperature are required for beachwear. Child recipes have their own pools.
- Uniform definitions map each culture to a field cut, equipment layout, service and crew pieces, winter coat and climate palettes. Service insignia use dedicated miniature glyphs. Combat patches use subdued cloth colors.
- Adult and child UVs occupy paired atlas cells. The first 64 columns of a cell use Minecraft's modern skin islands for classic arms. The renderer converts those islands for slim arms. Extra geometry uses the remaining UV space. The portrait atlas retains the approved tucked bob, layered fringe, long sweep and waves. Gathered hair uses a short bun on the head joint or a ponytail or plait that continues over the rear torso texture.

A resource pack can override the wardrobe manifest and component atlas. Use the same data on clients that should show the same visual identity. Changing pool order or weights can alter outfit selections for saved seeds. Client resource definitions must include complete fallback pools and matching atlas indices.

## Inspection

Use a disposable world and compare populations from different cultures at the same temperature before comparing one culture across several climates. Check the four approved hair profiles from the front, side and back. Try stairs and vehicles for garments with geometry, and exercise both cosmetic headgear and equipped armor. Check a former save before and after reconnecting to a dedicated server.
