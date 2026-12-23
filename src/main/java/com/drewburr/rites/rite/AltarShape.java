package com.drewburr.rites.rite;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import org.bukkit.Material;
import org.bukkit.block.Block;

/** A centre block ringed by four pedestals on a round floor, with a bell in reach of the centre. */
public record AltarShape(Material centre, Set<Material> pedestals, Material base, int radius) {
    public static final int BELL_REACH = 2;

    /** One block of the floor, counted from the centre. */
    public record Tile(int x, int z) {}

    /**
     * The blocks that make up the floor, nearest first. At radius 4 its rows are 5, 7, 9, 9, 9, 9, 9, 7 and 5 long.
     * What lies under the centre doesn't matter, as nobody could see it.
     */
    public static List<Tile> floor(int radius) {
        List<Tile> tiles = new ArrayList<>();
        for (int z = -radius; z <= radius; z++) {
            for (int x = -radius; x <= radius; x++) {
                int distance = x * x + z * z;
                if (distance > 0 && distance <= radius * radius + radius) {
                    tiles.add(new Tile(x, z));
                }
            }
        }
        tiles.sort(Comparator.comparingInt(tile -> tile.x * tile.x + tile.z * tile.z));
        return tiles;
    }

    /** The same for a diamond, whose rows are 1, 3, 5 and so on up to the middle, and back again. */
    public static List<Tile> diamond(int radius) {
        List<Tile> tiles = new ArrayList<>();
        for (int z = -radius; z <= radius; z++) {
            for (int x = -radius; x <= radius; x++) {
                int distance = Math.abs(x) + Math.abs(z);
                if (distance > 0 && distance <= radius) {
                    tiles.add(new Tile(x, z));
                }
            }
        }
        tiles.sort(Comparator.comparingInt(tile -> Math.abs(tile.x) + Math.abs(tile.z)));
        return tiles;
    }

    public boolean isComplete(Block centreBlock) {
        return findProblem(centreBlock) == null;
    }

    /** The first thing wrong with this altar, in words for the player building it, or null if it is complete. */
    public String findProblem(Block centreBlock) {
        if (centreBlock.getType() != centre) {
            return "The heart of the altar is missing.";
        }
        for (Point point : Point.values()) {
            Block top = point.from(centreBlock, radius);
            if (!pedestals.contains(top.getType())) {
                return "The " + point.label() + " pedestal is missing, " + radius + " blocks from the centre.";
            }
            if (top.getRelative(0, -1, 0).getType() != base) {
                return "The " + point.label() + " pedestal does not stand on " + base.getKey().getKey().replace('_', ' ') + ".";
            }
        }
        List<Tile> missing = floor(radius).stream()
                .filter(tile -> centreBlock.getRelative(tile.x, -1, tile.z).getType() != base).toList();
        if (!missing.isEmpty()) {
            return "The floor needs " + missing.size() + " more " + base.getKey().getKey().replace('_', ' ') + ": "
                    + describe(missing.getFirst()) + " of the centre.";
        }
        return hasBell(centreBlock) ? null : "There is no bell within " + BELL_REACH + " blocks of the centre.";
    }

    /** Everything wrong with this altar, for someone who knows what it should be. */
    public List<String> findProblems(Block centreBlock) {
        String heart = RiteBook.name(centre);
        List<String> problems = new ArrayList<>();
        for (Point point : Point.values()) {
            if (!pedestals.contains(point.from(centreBlock, radius).getType())) {
                problems.add("Missing " + RiteBook.name(pedestals.iterator().next()) + ", " + radius + " blocks " + point.label() + " of the " + heart + ".");
            }
        }
        String floor = findFloorProblem(centreBlock, centre, base, floor(radius));
        if (floor != null) {
            problems.add(floor);
        }
        return problems;
    }

    /** What is missing of a floor, or null if nothing is. */
    public static String findFloorProblem(Block centreBlock, Material centre, Material base, List<Tile> floor) {
        List<Tile> missing = floor.stream().filter(tile -> centreBlock.getRelative(tile.x, -1, tile.z).getType() != base).toList();
        return missing.isEmpty() ? null : "The " + RiteBook.name(base) + " floor is incomplete: " + missing.size() + " of " + floor.size()
                + " missing, the nearest " + describe(missing.getFirst()) + " of the " + RiteBook.name(centre) + ".";
    }

    /** "2 north, 1 east" */
    public static String describe(Tile tile) {
        List<String> parts = new ArrayList<>();
        if (tile.z != 0) {
            parts.add(Math.abs(tile.z) + (tile.z < 0 ? " north" : " south"));
        }
        if (tile.x != 0) {
            parts.add(Math.abs(tile.x) + (tile.x < 0 ? " west" : " east"));
        }
        return String.join(", ", parts);
    }

    /** Whether someone has clearly started building this altar. */
    public boolean isBegun(Block centreBlock) {
        if (centreBlock.getType() != centre) {
            return false;
        }
        for (Point point : Point.values()) {
            if (pedestals.contains(point.from(centreBlock, radius).getType())) {
                return true;
            }
        }
        return false;
    }

    public static boolean hasBell(Block centreBlock) {
        for (int x = -BELL_REACH; x <= BELL_REACH; x++) {
            for (int y = -1; y <= BELL_REACH; y++) {
                for (int z = -BELL_REACH; z <= BELL_REACH; z++) {
                    if (centreBlock.getRelative(x, y, z).getType() == Material.BELL) {
                        return true;
                    }
                }
            }
        }
        return false;
    }
}
