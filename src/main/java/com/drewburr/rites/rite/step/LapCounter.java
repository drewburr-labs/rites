package com.drewburr.rites.rite.step;

/** Measures how far someone has walked around a centre, sunwise: north, east, south, west. */
public final class LapCounter {
    private static final double LONGEST_STRIDE = 90;

    private Double last;
    private double degrees;
    private double furthest;

    /** Takes a position relative to the centre, where +x is east and +z is south. */
    public void moveTo(double x, double z) {
        double angle = Math.toDegrees(Math.atan2(x, -z));
        if (last != null) {
            double turn = Math.IEEEremainder(angle - last, 360);
            // Anything longer is a teleport or a cut across the middle, not a walk.
            if (Math.abs(turn) <= LONGEST_STRIDE) {
                degrees += turn;
                furthest = Math.max(furthest, degrees);
            }
        }
        last = angle;
    }

    /** Forgets the last position, so the way back into the ring doesn't count. */
    public void leave() {
        last = null;
    }

    public double laps() {
        return Math.max(0, degrees) / 360;
    }

    /** How many degrees have been undone by turning back. */
    public double lost() {
        return furthest - degrees;
    }
}
