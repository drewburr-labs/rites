package com.drewburr.rites.rite.step;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class LapCounterTest {
    private final LapCounter counter = new LapCounter();

    private void walk(int from, int to) {
        int stride = to > from ? 10 : -10;
        for (int angle = from; angle != to + stride; angle += stride) {
            counter.moveTo(Math.sin(Math.toRadians(angle)) * 3, -Math.cos(Math.toRadians(angle)) * 3);
        }
    }

    @Test
    void northToEastCountsForwards() {
        walk(0, 1080);
        assertEquals(3, counter.laps(), 1e-6);
        assertEquals(0, counter.lost(), 1e-6);
    }

    @Test
    void turningBackLosesGround() {
        walk(0, 180);
        walk(180, 90);
        assertEquals(0.25, counter.laps(), 1e-6);
        assertEquals(90, counter.lost(), 1e-6);
    }

    @Test
    void crossingTheMiddleIsNotAWalk() {
        counter.moveTo(0, -3);
        counter.moveTo(0, 3);
        assertEquals(0, counter.laps(), 1e-6);
    }
}
