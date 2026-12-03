package com.liroureminder.reminders;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

import java.util.Calendar;
import java.util.TimeZone;

public final class RoutineScheduleCalculatorTest {
    private static final long MINUTE = 60_000L;
    private static final TimeZone UTC = TimeZone.getTimeZone("UTC");

    @Test
    public void everyMondayBasedWeekdayIsCalculatedIndependently() {
        long startOfWeek = utcMillis(2026, Calendar.NOVEMBER, 23, 0, 0);
        long monday = utcMillis(2026, Calendar.NOVEMBER, 23, 9, 0);

        for (int weekday = 1; weekday <= 7; weekday++) {
            long expected = monday + ((weekday - 1L) * 24L * 60L * MINUTE);
            long actual = RoutineScheduleCalculator.nextOccurrence(
                    weekday, 9 * 60, startOfWeek, UTC
            );
            assertEquals("weekday=" + weekday, expected, actual);
            Calendar calendar = Calendar.getInstance(UTC);
            calendar.setTimeInMillis(actual);
            int expectedCalendarDay = weekday == 7 ? Calendar.SUNDAY : weekday + 1;
            assertEquals(expectedCalendarDay, calendar.get(Calendar.DAY_OF_WEEK));
        }
    }

    @Test
    public void futureStartOnSameDayIsKept() {
        long now = utcMillis(2026, Calendar.NOVEMBER, 30, 8, 59) + 59_999L;
        long expected = utcMillis(2026, Calendar.NOVEMBER, 30, 9, 0);
        assertEquals(expected, RoutineScheduleCalculator.nextOccurrence(1, 9 * 60, now, UTC));
    }

    @Test
    public void startAtNowMovesExactlyOneWeekForward() {
        long now = utcMillis(2026, Calendar.NOVEMBER, 30, 9, 0);
        long expected = utcMillis(2026, Calendar.DECEMBER, 7, 9, 0);
        assertEquals(expected, RoutineScheduleCalculator.nextOccurrence(1, 9 * 60, now, UTC));
    }

    @Test
    public void pastStartRollsToNextWeekWithoutRetroactiveNotification() {
        long now = utcMillis(2026, Calendar.NOVEMBER, 30, 18, 0);
        long expected = utcMillis(2026, Calendar.DECEMBER, 7, 9, 0);
        long result = RoutineScheduleCalculator.nextOccurrence(1, 9 * 60, now, UTC);
        assertEquals(expected, result);
        assertTrue(result > now);
    }

    @Test
    public void sundayRollsAcrossWeekAndMonthBoundaries() {
        long now = utcMillis(2027, Calendar.JANUARY, 31, 23, 59); // Domingo.
        long expected = utcMillis(2027, Calendar.FEBRUARY, 7, 23, 59);
        assertEquals(expected, RoutineScheduleCalculator.nextOccurrence(7, 1439, now, UTC));
    }

    @Test
    public void occurrenceDateUsesLocalCivilDate() {
        long timestamp = utcMillis(2026, Calendar.DECEMBER, 1, 1, 30);
        TimeZone minusThree = TimeZone.getTimeZone("GMT-03:00");
        assertEquals(
                "2026-11-30",
                RoutineScheduleCalculator.occurrenceDate(timestamp, minusThree)
        );
        assertEquals("2026-12-01", RoutineScheduleCalculator.occurrenceDate(timestamp, UTC));
    }

    @Test
    public void occurrenceStartParsesDateAndTimeStrictly() {
        long expected = utcMillis(2026, Calendar.FEBRUARY, 28, 7, 5);
        assertEquals(
                expected,
                RoutineScheduleCalculator.occurrenceStartMillis("2026-02-28", 7 * 60 + 5, UTC)
        );
        assertIllegalArgument(new Runnable() {
            @Override
            public void run() {
                RoutineScheduleCalculator.occurrenceStartMillis("2026-02-30", 0, UTC);
            }
        });
    }

    @Test
    public void followUpAddsMinutesWithoutDriftingTheStart() {
        long start = utcMillis(2026, Calendar.NOVEMBER, 30, 9, 0);
        assertEquals(start + 30L * MINUTE, RoutineScheduleCalculator.followUpAt(start, 30));
    }

    @Test
    public void nextFollowUpCanStillUseTodayAfterStartHasPassed() {
        long now = utcMillis(2026, Calendar.NOVEMBER, 30, 9, 15);
        long expected = utcMillis(2026, Calendar.NOVEMBER, 30, 9, 30);
        assertEquals(
                expected,
                RoutineScheduleCalculator.nextFollowUpOccurrence(1, 9 * 60, 30, now, UTC)
        );
    }

    @Test
    public void elapsedFollowUpMovesOneWeekForwardInsteadOfFiringRetroactively() {
        long now = utcMillis(2026, Calendar.NOVEMBER, 30, 9, 30);
        long expected = utcMillis(2026, Calendar.DECEMBER, 7, 9, 30);
        long result = RoutineScheduleCalculator.nextFollowUpOccurrence(
                1, 9 * 60, 30, now, UTC
        );
        assertEquals(expected, result);
        assertTrue(result > now);
    }

    @Test
    public void invalidWeekdaysAndTimesAreRejected() {
        assertIllegalArgument(new Runnable() {
            @Override
            public void run() {
                RoutineScheduleCalculator.nextOccurrence(0, 0, 0L, UTC);
            }
        });
        assertIllegalArgument(new Runnable() {
            @Override
            public void run() {
                RoutineScheduleCalculator.nextOccurrence(8, 0, 0L, UTC);
            }
        });
        assertIllegalArgument(new Runnable() {
            @Override
            public void run() {
                RoutineScheduleCalculator.nextOccurrence(1, -1, 0L, UTC);
            }
        });
        assertIllegalArgument(new Runnable() {
            @Override
            public void run() {
                RoutineScheduleCalculator.nextOccurrence(1, 1440, 0L, UTC);
            }
        });
        assertIllegalArgument(new Runnable() {
            @Override
            public void run() {
                RoutineScheduleCalculator.followUpAt(0L, 0);
            }
        });
    }

    private static long utcMillis(int year, int month, int day, int hour, int minute) {
        Calendar calendar = Calendar.getInstance(UTC);
        calendar.clear();
        calendar.set(year, month, day, hour, minute, 0);
        return calendar.getTimeInMillis();
    }

    private static void assertIllegalArgument(Runnable runnable) {
        try {
            runnable.run();
            fail("Era esperada IllegalArgumentException.");
        } catch (IllegalArgumentException expected) {
            // Esperado.
        }
    }
}
