package com.drewburr.rites.rite;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.drewburr.rites.rite.AltarShape.Tile;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class DiamondTest {
    @Test
    void floorIsADiamond() {
        List<Tile> floor = AltarShape.diamond(4);
        assertEquals(List.of(1L, 3L, 5L, 7L, 8L, 7L, 5L, 3L, 1L), IntStream.rangeClosed(-4, 4)
                .mapToObj(z -> floor.stream().filter(tile -> tile.z() == z).count()).toList());
        assertTrue(floor.contains(new Tile(0, -4)));
        assertFalse(floor.contains(new Tile(0, 0)));
    }

    @Test
    void sizesNeedAsMuchFloorAsPromised() {
        assertEquals(List.of(112, 220, 364, 544), IntStream.of(7, 10, 13, 16).mapToObj(radius -> AltarShape.diamond(radius).size()).toList());
    }
}
