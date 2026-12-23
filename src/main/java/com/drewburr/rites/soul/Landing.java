package com.drewburr.rites.soul;

import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;

/** Finds ground for a soul to land on. */
final class Landing {
    private static final int TRIES = 32;

    private Landing() {}

    /** Somewhere this far from a place, or null if there is nothing but lava and void all around. */
    static Location around(Location middle, double distance) {
        double first = ThreadLocalRandom.current().nextDouble(2 * Math.PI);
        for (int i = 0; i < TRIES; i++) {
            double angle = first + 2 * Math.PI * i / TRIES;
            Location ground = at(middle.getWorld(), middle.getX() + Math.cos(angle) * distance, middle.getZ() + Math.sin(angle) * distance);
            if (ground != null) {
                return ground;
            }
        }
        return null;
    }

    /** The surface here, or null if nobody should be put on it. */
    static Location at(World world, double x, double z) {
        Block top = world.getHighestBlockAt((int) Math.floor(x), (int) Math.floor(z), HeightMap.MOTION_BLOCKING);
        Location place = new Location(world, x, top.getY() + 1, z);
        return top.isEmpty() || top.getType() == Material.LAVA || !world.getWorldBorder().isInside(place) ? null : place;
    }
}
