package com.drewburr.rites.soul;

import com.drewburr.rites.rite.Point;
import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;

/** Finds ground that a soul can stand on. */
final class Landing {
    private static final int TRIES = 32;
    /** How far a piece may lie from where it should, tried in this order. */
    private static final int[] SHIFTS = {0, -4, 4, -8, 8, -12, 12};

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

    /** One place in each direction, about this far away, or null if there is none in one of them. */
    static Map<Point, Location> each(Block centre, int distance) {
        Map<Point, Location> places = new EnumMap<>(Point.class);
        for (Point point : Point.values()) {
            for (int out : SHIFTS) {
                for (int side : SHIFTS) {
                    Block there = point.from(centre, distance + out);
                    // Sideways is along the axis that this direction doesn't use.
                    boolean isAlongX = there.getX() != centre.getX();
                    Location ground = at(centre.getWorld(), there.getX() + 0.5 + (isAlongX ? 0 : side), there.getZ() + 0.5 + (isAlongX ? side : 0));
                    if (ground != null) {
                        places.putIfAbsent(point, ground);
                    }
                }
            }
        }
        return places.size() == Point.values().length ? places : null;
    }

    /** The ground here, below any leaves, or null if nobody should be put on it. */
    static Location at(World world, double x, double z) {
        Block top = world.getHighestBlockAt((int) Math.floor(x), (int) Math.floor(z), HeightMap.MOTION_BLOCKING_NO_LEAVES);
        Block feet = top.getRelative(0, 1, 0);
        Location place = new Location(world, x, feet.getY(), z);
        // The top of a tree is no place to look for anything.
        boolean isGround = !top.isEmpty() && top.getType() != Material.LAVA && !Tag.LOGS.isTagged(top.getType());
        return isGround && feet.isPassable() && feet.getRelative(0, 1, 0).isPassable() && world.getWorldBorder().isInside(place) ? place : null;
    }
}
