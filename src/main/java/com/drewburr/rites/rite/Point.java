package com.drewburr.rites.rite;

import org.bukkit.Location;
import org.bukkit.block.Block;

/** The compass points of the circle, in the order offerings are given. */
public enum Point {
    NORTH(0, -1), EAST(1, 0), SOUTH(0, 1), WEST(-1, 0);

    private final int dx;
    private final int dz;

    Point(int dx, int dz) {
        this.dx = dx;
        this.dz = dz;
    }

    public Block from(Block centre, int distance) {
        return centre.getRelative(dx * distance, 0, dz * distance);
    }

    /** A place to stand on the floor of the circle. */
    public Location standing(Block centre, double distance) {
        return centre.getLocation().add(0.5 + dx * distance, 0, 0.5 + dz * distance);
    }

    public String label() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }
}
