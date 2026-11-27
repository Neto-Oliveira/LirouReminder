package com.liroureminder.reminders;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public final class SnoozeTimingTest {
    private static final long MIN = 60_000L;

    @Test
    public void sameBootPreservesElapsedTriggerEvenWhenWallClockShifts() {
        long storedElapsed = 500_000L + 10 * MIN;
        long storedWallTarget = 1_700_000_000_000L + 10 * MIN;
        long storedBootRef = 1_700_000_000_000L - 500_000L;

        // Clock jumped forward by 2 hours on the same boot
        long nowElapsed = 500_000L + 2 * MIN;
        long nowWall = 1_700_000_000_000L + 122 * MIN;

        SnoozeTiming.Result result = SnoozeTiming.reconcile(
                storedElapsed, storedWallTarget, storedBootRef, 4,
                nowWall, nowElapsed, 4, true, false
        );
        assertEquals(storedElapsed, result.getTriggerElapsedRealtime());
        assertEquals(4, result.getBootCount());
    }

    @Test
    public void newBootRecalculatesTriggerFromRemainingWallTime() {
        long storedElapsed = 500_000L + 10 * MIN;
        long storedWallTarget = 1_700_000_000_000L + 10 * MIN;
        long storedBootRef = 1_700_000_000_000L - 500_000L;

        long nowElapsed = 30_000L;
        long nowWall = 1_700_000_000_000L + 4 * MIN;

        SnoozeTiming.Result result = SnoozeTiming.reconcile(
                storedElapsed, storedWallTarget, storedBootRef, 4,
                nowWall, nowElapsed, 5, false, true
        );
        assertEquals(nowElapsed + 6 * MIN, result.getTriggerElapsedRealtime());
        assertEquals(5, result.getBootCount());
    }
}
