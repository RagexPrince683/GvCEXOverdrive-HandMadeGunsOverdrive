package hmggvcmob.military.client;

import net.minecraft.client.gui.Gui;

enum TravelMark {
    READY("ready", 0xFFBEE7A6, "...##", "....#", "..#.#", ".#...", "#...."),
    COOLDOWN("cooldown", 0xFFF6D08A, "#####", ".#.#.", "..#..", ".#.#.", "#####"),
    STANDING("standing", 0xFFF0A695, "..##.", ".#...", "#####", "#...#", "#####"),
    DISCOVERY("discovery", 0xFFACC5EB, ".###.", "#...#", "...#.", "..#..", "..#.."),
    SAFETY("safety", 0xFFF7AB77, "..#..", "..#..", "..#..", ".....", "..#.."),
    CLOSED("closed", 0xFFB8BCC1, "#...#", ".#.#.", "..#..", ".#.#.", "#...#");

    final String label;
    final int color;
    private final String[] icon;

    TravelMark(String label, int color, String... icon) {
        this.label = "travel_mark." + label;
        this.color = color;
        this.icon = icon;
    }

    static TravelMark forReason(String reason) {
        switch (reason) {
            case "travel_ready": case "travel_check": return READY;
            case "travel_cooldown": return COOLDOWN;
            case "travel_standing": case "travel_negative": case "travel_hostile": case "travel_cinder": return STANDING;
            case "travel_discover": return DISCOVERY;
            case "travel_closed": case "travel_uncontrolled": return CLOSED;
            default: return SAFETY;
        }
    }

    void draw(int x, int y) {
        Gui.drawRect(x - 4, y - 4, x + 5, y + 5, 0xFF192127);
        Gui.drawRect(x - 3, y - 4, x + 4, y - 3, color);
        Gui.drawRect(x - 3, y + 4, x + 4, y + 5, color);
        for (int dy = 0; dy < 5; dy++) for (int dx = 0; dx < 5; dx++) {
            if (icon[dy].charAt(dx) == '#') Gui.drawRect(x + dx - 2, y + dy - 2, x + dx - 1, y + dy - 1, color);
        }
    }
}
