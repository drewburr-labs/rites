package com.drewburr.rites.rite;

import org.bukkit.block.Block;
import org.bukkit.block.data.Lightable;

/** Pedestals that can burn. */
public final class Candles {
    private Candles() {}

    public static boolean isLit(Block block) {
        return block.getBlockData() instanceof Lightable candle && candle.isLit();
    }

    public static void set(Block block, boolean lit) {
        if (block.getBlockData() instanceof Lightable candle && candle.isLit() != lit) {
            candle.setLit(lit);
            block.setBlockData(candle);
        }
    }

    static void setAll(Block centre, int radius, boolean lit) {
        for (Point point : Point.values()) {
            set(point.from(centre, radius), lit);
        }
    }
}
