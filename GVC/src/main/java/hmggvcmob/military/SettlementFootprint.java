package hmggvcmob.military;

/** Inclusive block bounds for a plot, building, trench section or other component. */
public final class SettlementFootprint {
    public final int minX, minY, minZ, maxX, maxY, maxZ;

    public SettlementFootprint(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        this.minX = minX;
        this.minY = minY;
        this.minZ = minZ;
        this.maxX = maxX;
        this.maxY = maxY;
        this.maxZ = maxZ;
    }

    public boolean contains(double x, double y, double z) {
        return x >= minX && x < maxX + 1.0 && y >= minY && y < maxY + 1.0 && z >= minZ && z < maxZ + 1.0;
    }

    public long volume() {
        return (maxX - minX + 1L) * (maxY - minY + 1L) * (maxZ - minZ + 1L);
    }

    public int[] coordinates() { return new int[]{minX, minY, minZ, maxX, maxY, maxZ}; }

    static SettlementFootprint read(int[] bounds) {
        if (bounds.length != 6 || bounds[0] < -30000000 || bounds[2] < -30000000 || bounds[1] < 0
                || bounds[3] > 30000000 || bounds[5] > 30000000 || bounds[4] > 255
                || bounds[3] < bounds[0] || bounds[4] < bounds[1] || bounds[5] < bounds[2]
                || bounds[3] - (long)bounds[0] > 512 || bounds[5] - (long)bounds[2] > 512) return null;
        return new SettlementFootprint(bounds[0], bounds[1], bounds[2], bounds[3], bounds[4], bounds[5]);
    }

    @Override public String toString() {
        return "[" + minX + "," + minY + "," + minZ + " .. " + maxX + "," + maxY + "," + maxZ + "]";
    }
}
