package hmggvcmob.military;

import java.util.UUID;

final class FactionUniforms {
    private FactionUniforms() {}

    static boolean femaleAppearance(UUID person) {
        return (person.getMostSignificantBits() & 1) != 0;
    }

    static int variant(String biome, UUID person) {
        int climate;
        switch (biome) {
            case "snow": climate = 1; break;
            case "desert": case "mesa": climate = 2; break;
            case "jungle": case "swamp": climate = 3; break;
            case "taiga": case "forest": climate = 4; break;
            case "hills": climate = 5; break;
            case "savanna": climate = 6; break;
            case "coast": case "ocean": climate = 7; break;
            default: climate = 0;
        }
        return climate * 2 + (person.hashCode() & 1);
    }
}
