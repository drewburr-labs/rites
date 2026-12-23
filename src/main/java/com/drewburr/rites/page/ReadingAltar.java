package com.drewburr.rites.page;

import com.drewburr.rites.rite.AltarShape;
import com.drewburr.rites.rite.Point;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.block.data.type.Lectern;

/** A lectern between four bookshelves with candles on them, and a bell in reach. It is the same for every page. */
final class ReadingAltar {
    static final int RADIUS = 2;

    private ReadingAltar() {}

    static Block candle(Block lectern, Point point) {
        return point.from(lectern, RADIUS).getRelative(0, 1, 0);
    }

    /** Whether someone has clearly started building one around this lectern. */
    static boolean isBegun(Block lectern) {
        for (Point point : Point.values()) {
            if (point.from(lectern, RADIUS).getType() == Material.BOOKSHELF) {
                return true;
            }
        }
        return false;
    }

    /** The first thing wrong with it, in words for the player building it, or null if it is complete. */
    static String findProblem(Block lectern) {
        if (!(lectern.getBlockData() instanceof Lectern data)) {
            return "The lectern is missing.";
        }
        for (Point point : Point.values()) {
            if (point.from(lectern, RADIUS).getType() != Material.BOOKSHELF) {
                return "The " + point.label() + " bookshelf is missing, " + RADIUS + " blocks from the lectern.";
            }
            if (!Tag.CANDLES.isTagged(candle(lectern, point).getType())) {
                return "The " + point.label() + " bookshelf needs a candle on top.";
            }
        }
        if (!AltarShape.hasBell(lectern)) {
            return "There is no bell within " + AltarShape.BELL_REACH + " blocks of the lectern.";
        }
        return data.hasBook() ? "Another book lies on the lectern." : null;
    }
}
