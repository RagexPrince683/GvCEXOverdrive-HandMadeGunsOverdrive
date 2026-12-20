package hmggvcmob.military;

import static hmggvcmob.military.ModularBuildings.Family;
import static hmggvcmob.military.ModularBuildings.Family.*;
import static hmggvcmob.military.SettlementDevelopment.District;
import static hmggvcmob.military.SettlementDevelopment.Grammar;

/** Parcel rules derived from founding culture, parcel program and allocated district. */
final class UrbanForm {
    enum Style { RURAL, HISTORIC, MODERN, INSTITUTIONAL, INDUSTRIAL }
    enum Program { HOME, SHOP, FLATS, OFFICE, HOTEL, WORKS, STORAGE, CIVIC, TERMINAL, SERVICE }
    enum Mass { RECTANGLE, SIDE_WING, REAR_WING, COURTYARD, SLAB, PODIUM, PAVILIONS }

    final Program program;
    final Style style;
    final Mass mass;
    final int floors, bay, sill, windowHeight, vestibule, canopy, balcony, seed;
    final boolean standard;

    UrbanForm(DistrictPlan plan, DistrictPlan.Area area, DistrictPlan.Piece piece) {
        Family family = piece.family;
        Grammar grammar = plan.grammar;
        program = program(family);
        boolean market = area.district == District.MARKET || area.district == District.ROWS;
        boolean tall = family == OFFICE_TOWER || family == TOWER_BLOCK;
        boolean rural = area.district == District.FARMS || area.district == District.GARDENS || family == FARMHOUSE;
        style = program == Program.WORKS || program == Program.STORAGE ? Style.INDUSTRIAL
                : program == Program.CIVIC || program == Program.TERMINAL ? Style.INSTITUTIONAL
                : rural ? Style.RURAL : area.district == District.BUSINESS || program == Program.OFFICE && !market
                || tall || program == Program.FLATS && (grammar == Grammar.BOARD || grammar == Grammar.MAHARLIKA)
                ? Style.MODERN : Style.HISTORIC;
        standard = piece.joined && (grammar == Grammar.BRICK || grammar == Grammar.LIANSHENG)
                || program == Program.FLATS && (grammar == Grammar.BOARD || grammar == Grammar.LIANSHENG)
                || grammar == Grammar.FRAME && style == Style.INDUSTRIAL;
        seed = standard ? 0 : piece.variant;
        int variation = Math.floorMod(seed, 4);
        int width = piece.width(), depth = piece.depth();
        int prosperity = plan.zone == SettlementDevelopment.Zone.HEARTLAND ? 2
                : plan.zone == SettlementDevelopment.Zone.INTERIOR ? 1 : 0;
        int highRise = area.district == District.BUSINESS && width >= 11 && depth >= 12
                && grammar != Grammar.BASTION && grammar != Grammar.QADIR ? 4 + prosperity * 2 + piece.size : 0;
        switch (program) {
            case FLATS: floors = tall && highRise > 0 ? highRise + variation / 2 : 3 + (piece.size + variation / 2); break;
            case OFFICE: floors = tall && highRise > 0 ? highRise + variation : 2 + piece.size + variation / 2; break;
            case HOTEL: floors = 2 + piece.size + (variation & 1); break;
            case CIVIC: floors = family == SCHOOL && piece.size == 0 ? 1 : 2 + (piece.size == 2 ? 1 : 0); break;
            case SHOP: floors = family == MIXED_USE || family == STORE && piece.joined ? 2 + variation / 2 : 1; break;
            case HOME: floors = family == COTTAGE ? 1 : 1 + (piece.joined || piece.size > 0 && variation != 0 ? 1 : 0); break;
            case SERVICE: floors = family == HEADQUARTERS || family == BARRACKS ? 2 : 0; break;
            default: floors = 1; break;
        }
        mass = shape(grammar, program, style, variation, piece.joined, width, depth);
        switch (program) {
            case OFFICE: bay = tall ? 3 : 5; sill = 1; windowHeight = 3; vestibule = 2; canopy = 2; balcony = 0; break;
            case SHOP: bay = 5; sill = 1; windowHeight = 3; vestibule = 1; canopy = 2; balcony = 0; break;
            case FLATS:
                bay = standard ? 5 : 4 + variation % 2; sill = 2; windowHeight = 2; vestibule = 2; canopy = 1;
                balcony = grammar == Grammar.BOARD || grammar == Grammar.MAHARLIKA || grammar == Grammar.BRICK ? 2 : 1; break;
            case HOTEL: bay = 4; sill = 2; windowHeight = 2; vestibule = 3; canopy = 2; balcony = 1; break;
            case CIVIC: bay = grammar == Grammar.IMPERIAL ? 5 : 6; sill = 2; windowHeight = 2; vestibule = 3; canopy = 2; balcony = 0; break;
            case WORKS: bay = 7 + variation % 2; sill = 4; windowHeight = 2; vestibule = 4; canopy = 0; balcony = 0; break;
            case STORAGE: bay = 8; sill = 5; windowHeight = 1; vestibule = 4; canopy = 1; balcony = 0; break;
            case TERMINAL: bay = 6; sill = 1; windowHeight = 3; vestibule = 5; canopy = 2; balcony = 0; break;
            default:
                bay = grammar == Grammar.QADIR || grammar == Grammar.AZHAR ? 5 : 3 + variation % 2;
                sill = 2; windowHeight = grammar == Grammar.TIMBER ? 2 : 1; vestibule = 1;
                canopy = grammar == Grammar.SHADE || grammar == Grammar.MAHARLIKA || grammar == Grammar.GALLERY ? 2 : 0;
                balcony = 0; break;
        }
    }

    private static Mass shape(Grammar grammar, Program program, Style style, int v, boolean joined, int w, int d) {
        if (joined || w < 11 || d < 12 || program == Program.TERMINAL) return Mass.RECTANGLE;
        switch (program) {
            case FLATS:
                return grammar == Grammar.BOARD || grammar == Grammar.LIANSHENG ? Mass.SLAB
                        : grammar == Grammar.AZHAR ? Mass.COURTYARD : v == 0 ? Mass.PODIUM : Mass.REAR_WING;
            case OFFICE: return v == 0 && grammar == Grammar.FRAME || v == 3 ? Mass.SIDE_WING : Mass.PODIUM;
            case CIVIC: return grammar == Grammar.IMPERIAL || grammar == Grammar.LIANSHENG ? Mass.PAVILIONS
                    : grammar == Grammar.AZHAR || grammar == Grammar.BASTION ? Mass.COURTYARD : Mass.REAR_WING;
            case WORKS: return grammar == Grammar.BASTION ? Mass.COURTYARD : v != 1 ? Mass.SIDE_WING : Mass.RECTANGLE;
            case STORAGE: return Mass.RECTANGLE;
            default:
                if (grammar == Grammar.AZHAR || grammar == Grammar.BASTION) return Mass.COURTYARD;
                if (grammar == Grammar.QADIR || grammar == Grammar.BRICK) return v == 1 ? Mass.SIDE_WING : Mass.REAR_WING;
                return style == Style.RURAL || v % 2 == 0 ? Mass.SIDE_WING : Mass.RECTANGLE;
        }
    }

    private static Program program(Family family) {
        switch (family) {
            case COTTAGE: case FARMHOUSE: case HOUSE: case TOWNHOUSE: return Program.HOME;
            case STORE: case MARKET: case CAFE: case WATERFRONT_MARKET: case MIXED_USE: return Program.SHOP;
            case TOWER_BLOCK: case APARTMENTS: return Program.FLATS;
            case OFFICE: case OFFICE_TOWER: return Program.OFFICE;
            case INN: case COASTAL_HOTEL: return Program.HOTEL;
            case FACTORY: case WORKSHOP: return Program.WORKS;
            case WAREHOUSE: case BARN: return Program.STORAGE;
            case TOWN_HALL: case SCHOOL: case LIBRARY: case COMMUNITY_HALL: return Program.CIVIC;
            case TERMINAL: return Program.TERMINAL;
            default: return Program.SERVICE;
        }
    }
}
