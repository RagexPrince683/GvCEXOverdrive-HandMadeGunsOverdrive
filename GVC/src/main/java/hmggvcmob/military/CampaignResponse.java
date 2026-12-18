package hmggvcmob.military;

/** Bounded deployment policy shared by the server and the offline campaign simulator. */
public final class CampaignResponse {
    private CampaignResponse() {}

    public static int threat(double local, int participantCount, double ownedStrength, int forcePercent, int holdingsPercent) {
        double equipment = Math.max(0, local - participantCount * 3);
        return (int)Math.round(local * forcePercent / 100 + Math.min(equipment, ownedStrength) * holdingsPercent / 100);
    }

    public static int intensity(int threat, int stage) {
        int effective = Math.max(0, threat);
        // History changes the margins of an army's response, never the tier of an unescorted traveler.
        if (effective >= 8) effective += Math.min(4, Math.max(0, stage)) * 2;
        if (effective >= 60) return 4;
        if (effective >= 34) return 3;
        if (effective >= 18) return 2;
        return effective >= 8 ? 1 : 0;
    }

    public static Decision assault(int baseline, int maximumExtra, int objective, int threat, int stage,
                                   int progress, int deployed, int reserveWaves, int stock, int room) {
        int intensity = intensity(threat, stage);
        int significance = Math.max(0, Math.min(2, objective));
        int surge = Math.min(Math.max(0, maximumExtra), Math.max(0, intensity * 2 + significance - 2));
        int ceiling = Math.max(0, baseline);
        int requested = Math.min(ceiling, Math.max(ceiling == 0 ? 0 : 1, (ceiling + 1) / 2) + surge);
        int waves = Math.min(Math.max(0, reserveWaves), Math.max(0, 1 + significance / 2 + intensity
                + (progress >= 50 && intensity >= 2 ? 1 : 0) - deployed));
        return limit(requested, waves, stock, room, significance > 0 && intensity >= 2 ? 1 : 0,
                significance > 0 && intensity >= 2);
    }

    public static Decision counterattack(int threat, int objective, int maximumExtra, int stock, int room) {
        int intensity = intensity(threat, 0);
        int extra = Math.min(Math.max(0, maximumExtra), intensity * 2 + Math.max(0, objective - 1));
        int requested = 8 + extra;
        return limit(requested, 2, stock, room, intensity >= 2 ? 2 : 0, false);
    }

    private static Decision limit(int requested, int waves, int stock, int room, int specialists, boolean vehicle) {
        int capacity = Math.max(0, Math.min(stock, room));
        int permitted = waves > 0 ? Math.min(requested, capacity) : 0;
        String reason = waves <= 0 ? "wave_commitment" : stock <= 0 ? "stock" : room <= 0 ? "population" : "ready";
        return new Decision(requested, permitted, waves, Math.min(specialists, permitted / 3), vehicle && waves > 0 && capacity > 0,
                reason);
    }

    public static final class Decision {
        public final int requested, permitted, waves, specialists;
        public final boolean vehicle;
        public final String reason;

        private Decision(int requested, int permitted, int waves, int specialists, boolean vehicle, String reason) {
            this.requested = requested;
            this.permitted = permitted;
            this.waves = waves;
            this.specialists = specialists;
            this.vehicle = vehicle;
            this.reason = reason;
        }
    }
}
