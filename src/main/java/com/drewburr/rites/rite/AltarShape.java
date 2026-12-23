package com.drewburr.rites.rite;

import java.util.Set;
import org.bukkit.Material;
import org.bukkit.block.Block;

/** A centre block ringed by four pedestals, with a bell in reach of the centre. */
public record AltarShape(Material centre, Set<Material> pedestals, Material base, int radius) {
    public static final int BELL_REACH = 2;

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
        return hasBell(centreBlock) ? null : "There is no bell within " + BELL_REACH + " blocks of the centre.";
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

    private static boolean hasBell(Block centreBlock) {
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
