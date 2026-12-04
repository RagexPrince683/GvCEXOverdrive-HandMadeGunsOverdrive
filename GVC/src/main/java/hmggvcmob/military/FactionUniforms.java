package hmggvcmob.military;

import java.util.UUID;

final class FactionUniforms {
    private FactionUniforms() {}

    static boolean femaleAppearance(UUID person) {
        return (person.getMostSignificantBits() & 1) != 0;
    }

    static int appearanceDetails(UUID person) {
        long bits = person.getLeastSignificantBits() ^ Long.rotateLeft(person.getMostSignificantBits(), 23);
        bits = (bits ^ bits >>> 33) * 0xff51afd7ed558ccdL;
        return (int)((bits ^ bits >>> 33) & 0xffff);
    }

    static int variant(String biome, UUID person) {
        return climate(biome) * 2 + (person.hashCode() & 1);
    }

    static int climate(String biome) {
        switch (biome) {
            case "snow": return 1;
            case "desert": case "mesa": return 2;
            case "jungle": case "swamp": return 3;
            case "taiga": case "forest": return 4;
            case "hills": return 5;
            case "savanna": return 6;
            case "coast": case "ocean": return 7;
            default: return 0;
        }
    }
}
