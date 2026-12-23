package com.drewburr.rites.rite;

import java.util.Set;
import org.bukkit.Material;
import org.bukkit.block.Block;

/** A centre block ringed by four pedestals, with a bell in reach of the centre. */
public record AltarShape(Material centre, Set<Material> pedestals, Material base, int radius) {
    public static final int BELL_REACH = 2;

    public boolean isComplete(Block centreBlock) {
        if (centreBlock.getType() != centre || !hasBell(centreBlock)) {
            return false;
        }
        for (Point point : Point.values()) {
            if (!hasPedestal(centreBlock, point)) {
                return false;
            }
        }
        return true;
    }

    /** Whether someone has clearly started building this altar. */
    public boolean isBegun(Block centreBlock) {
        if (centreBlock.getType() != centre) {
            return false;
        }
        for (Point point : Point.values()) {
            if (hasPedestal(centreBlock, point)) {
                return true;
            }
        }
        return false;
    }

    private boolean hasPedestal(Block centreBlock, Point point) {
        Block top = point.from(centreBlock, radius);
        return pedestals.contains(top.getType()) && top.getRelative(0, -1, 0).getType() == base;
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
