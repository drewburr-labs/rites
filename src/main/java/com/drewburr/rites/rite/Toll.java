package com.drewburr.rites.rite;

import org.bukkit.Sound;
import org.bukkit.block.Block;

/** The sound of a rite beginning, loud enough for people nearby to wonder. */
public final class Toll {
    private Toll() {}

    public static void ring(Block centre) {
        centre.getWorld().playSound(centre.getLocation().toCenterLocation(), Sound.BLOCK_BELL_USE, 4, 0.5f);
        centre.getWorld().playSound(centre.getLocation().toCenterLocation(), Sound.BLOCK_BELL_RESONATE, 4, 0.5f);
    }
}
