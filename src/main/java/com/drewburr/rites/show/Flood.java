package com.drewburr.rites.show;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;

/** Works out where something spilled on a diamond runs: over all of it, over the edge, downhill, and around whatever is in the way. */
final class Flood {
    /** How many blocks past the edge it gets. */
    static final int OVERFLOW = 6;
    private static final int DEEPEST_FALL = 10;
    private static final BlockFace[] WAYS = {BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST};

    private Flood() {}

    /** The spaces it runs through, and how many steps from its source each is. Falls count as a space for each block. */
    static Map<Block, Integer> from(Block centre, int radius, List<Block> sources) {
        Map<Block, Integer> wet = new LinkedHashMap<>();
        Deque<Block> next = new ArrayDeque<>(sources);
        sources.forEach(source -> wet.put(source, 0));
        while (!next.isEmpty()) {
            Block here = next.poll();
            int far = wet.get(here) + 1;
            for (BlockFace way : WAYS) {
                Block space = here.getRelative(way);
                int beyond = Math.abs(space.getX() - centre.getX()) + Math.abs(space.getZ() - centre.getZ()) - radius;
                if (beyond > OVERFLOW || wet.containsKey(space) || !holds(space) || dries(beyond)) {
                    continue;
                }
                // Down to whatever it lands on
                int fall = 0;
                while (fall < DEEPEST_FALL && holds(space.getRelative(0, -1, 0)) && !wet.containsKey(space.getRelative(0, -1, 0))) {
                    wet.put(space, far + fall);
                    space = space.getRelative(0, -1, 0);
                    fall++;
                }
                if (fall == DEEPEST_FALL) {
                    // Into some depth, where nobody will see it land
                    continue;
                }
                wet.put(space, far + fall);
                next.add(space);
            }
        }
        sources.forEach(wet::remove);
        return wet;
    }

    /** It rests on water and lava, and runs through anything else that isn't solid. */
    private static boolean holds(Block block) {
        return block.isPassable() && !block.isLiquid();
    }

    /** The last few blocks don't all get wet, so that it ends in tongues instead of a line. */
    private static boolean dries(int beyond) {
        return beyond > OVERFLOW - 3 && ThreadLocalRandom.current().nextDouble() < 0.22 * (beyond - OVERFLOW + 3);
    }
}
