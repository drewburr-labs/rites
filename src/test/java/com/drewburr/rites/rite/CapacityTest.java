package com.drewburr.rites.rite;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class CapacityTest {
    private final Capacity capacity = new Capacity(2, 3, 0.5);

    @Test
    void everyTwoHelpersAllowOneMoreItem() {
        assertEquals(1, capacity.items(0));
        assertEquals(1, capacity.items(1));
        assertEquals(2, capacity.items(2));
        assertEquals(3, capacity.items(4));
        assertEquals(3, capacity.items(20));
    }

    @Test
    void extraItemsCostHalf() {
        assertEquals(16, capacity.cost(16, 1));
        assertEquals(24, capacity.cost(16, 2));
        assertEquals(32, capacity.cost(16, 3));
        assertEquals(2, capacity.cost(1, 2));
    }
}
