package com.drewburr.rites.tithe;

import com.drewburr.rites.rite.AltarShape;
import com.drewburr.rites.rite.AltarShape.Tile;
import com.drewburr.rites.rite.Point;
import com.drewburr.rites.rite.RiteBook;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.block.Block;

/** A centre block on a diamond floor, with a cauldron at each of its points and a bell in reach of the centre. */
public record DiamondAltar(Material centre, Material base) {
    /** How far above the floor the diamond reaches. */
    private static final int HEIGHT = 8;

    /** The blocks of the floor, nearest first, without the one under the centre. */
    public static List<Tile> floor(int radius) {
        return AltarShape.diamond(radius);
    }

    /** How far beyond the edge this is, in blocks. Zero or less is inside. */
    public static double beyond(Block centre, int radius, Location location) {
        if (!centre.getWorld().equals(location.getWorld())) {
            return Double.MAX_VALUE;
        }
        double height = location.getY() - centre.getY();
        double outside = Math.max(-1 - height, height - HEIGHT);
        double across = Math.abs(location.getX() - centre.getX() - 0.5) + Math.abs(location.getZ() - centre.getZ() - 0.5) - radius - 0.5;
        return Math.max(across, outside);
    }

    /** Whether this block is part of the altar or in the space above it. */
    public static boolean covers(Block centre, int radius, Block block) {
        int height = block.getY() - centre.getY();
        return centre.getWorld().equals(block.getWorld()) && height >= -1 && height <= HEIGHT
                && Math.abs(block.getX() - centre.getX()) + Math.abs(block.getZ() - centre.getZ()) <= radius;
    }

    static boolean isCauldron(Block block) {
        // Rain fills them, and that makes them a different block.
        return Tag.CAULDRONS.isTagged(block.getType());
    }

    int countCauldrons(Block centreBlock, int radius) {
        int count = 0;
        for (Point point : Point.values()) {
            count += isCauldron(point.from(centreBlock, radius)) ? 1 : 0;
        }
        return count;
    }

    /** Everything wrong with an altar this size, for someone who knows what it should be. */
    List<String> findProblems(Block centreBlock, int radius) {
        List<String> problems = new ArrayList<>();
        for (Point point : Point.values()) {
            if (!isCauldron(point.from(centreBlock, radius))) {
                problems.add("Missing Cauldron, " + radius + " blocks " + point.label() + " of the " + RiteBook.name(centre) + ".");
            }
        }
        String floor = AltarShape.findFloorProblem(centreBlock, centre, base, floor(radius));
        if (floor != null) {
            problems.add(floor);
        }
        return problems;
    }

    /** The first thing wrong with an altar this size, in words for the player building it, or null if it is complete. */
    public String findProblem(Block centreBlock, int radius) {
        if (centreBlock.getType() != centre) {
            return "The heart of the altar is missing.";
        }
        for (Point point : Point.values()) {
            if (!isCauldron(point.from(centreBlock, radius))) {
                return "The " + point.label() + " cauldron is missing, " + radius + " blocks from the centre.";
            }
        }
        List<Tile> missing = floor(radius).stream()
                .filter(tile -> centreBlock.getRelative(tile.x(), -1, tile.z()).getType() != base).toList();
        if (!missing.isEmpty()) {
            return "The floor needs " + missing.size() + " more " + base.getKey().getKey().replace('_', ' ') + ": "
                    + AltarShape.describe(missing.getFirst()) + " of the centre.";
        }
        return AltarShape.hasBell(centreBlock) ? null : "There is no bell within " + AltarShape.BELL_REACH + " blocks of the centre.";
    }
}
