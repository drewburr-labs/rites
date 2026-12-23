package com.drewburr.rites.page;

import com.drewburr.rites.rite.AltarShape;
import com.drewburr.rites.rite.Point;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.block.data.type.Lectern;

/** A lectern between four bookshelves with candles on them, and a bell in reach. It is the same for every page. */
final class ReadingAltar {
    static final int RADIUS = 4;
    /** As bright as an open field on any night. */
    private static final int DARK = 4;

    private ReadingAltar() {}

    static Block candle(Block lectern, Point point) {
        return point.from(lectern, RADIUS).getRelative(0, 1, 0);
    }

    /** Whether someone has clearly started building one around this lectern, even at the wrong distance. */
    static boolean isBegun(Block lectern) {
        for (Point point : Point.values()) {
            for (int distance = 2; distance <= RADIUS + 1; distance++) {
                if (point.from(lectern, distance).getType() == Material.BOOKSHELF) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Whether it is night, or a room without light. Measured between the candles, where a single one hardly reaches. */
    static boolean isDark(Block lectern) {
        if (lectern.getRelative(0, 1, 0).getLightLevel() > DARK) {
            return false;
        }
        for (Point point : Point.values()) {
            if (point.from(lectern, RADIUS / 2).getRelative(0, 1, 0).getLightLevel() > DARK) {
                return false;
            }
        }
        return true;
    }

    /** The first thing wrong with it, in words for the player building it, or null if it is complete. */
    static String findProblem(Block lectern) {
        List<String> problems = findProblems(lectern);
        return problems.isEmpty() ? null : problems.getFirst();
    }

    /** Everything wrong with it. */
    static List<String> findProblems(Block lectern) {
        if (!(lectern.getBlockData() instanceof Lectern data)) {
            return List.of("The lectern is missing.");
        }
        List<String> problems = new ArrayList<>();
        for (Point point : Point.values()) {
            if (point.from(lectern, RADIUS).getType() != Material.BOOKSHELF) {
                problems.add("The " + point.label() + " bookshelf is missing, " + RADIUS + " blocks from the lectern.");
            } else if (!Tag.CANDLES.isTagged(candle(lectern, point).getType())) {
                problems.add("The " + point.label() + " bookshelf needs a candle on top.");
            }
        }
        if (!AltarShape.hasBell(lectern)) {
            problems.add("There is no bell within " + AltarShape.BELL_REACH + " blocks of the lectern.");
        }
        if (data.hasBook()) {
            problems.add("Another book lies on the lectern.");
        }
        return problems;
    }
}
