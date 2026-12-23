package com.drewburr.rites.rite;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class AltarShapeTest {
    @Test
    void floorIsRound() {
        List<AltarShape.Tile> floor = AltarShape.floor(4);
        List<Long> rows = IntStream.rangeClosed(-4, 4)
                .mapToObj(z -> floor.stream().filter(tile -> tile.z() == z).count()).toList();
        assertEquals(List.of(5L, 7L, 9L, 9L, 8L, 9L, 9L, 7L, 5L), rows);
        assertEquals(68, floor.size());
    }

    @Test
    void pedestalsStandOnTheFloorAndTheCentreIsLeftOut() {
        for (int radius = 3; radius <= 12; radius++) {
            List<AltarShape.Tile> floor = AltarShape.floor(radius);
            assertTrue(floor.contains(new AltarShape.Tile(radius, 0)));
            assertTrue(floor.contains(new AltarShape.Tile(0, -radius)));
            assertFalse(floor.contains(new AltarShape.Tile(0, 0)));
        }
    }
}
