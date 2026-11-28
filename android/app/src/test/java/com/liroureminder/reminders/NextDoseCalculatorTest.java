package com.liroureminder.reminders;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.liroureminder.model.DoseUnit;
import com.liroureminder.model.Medication;
import com.liroureminder.model.ScheduleType;

import org.junit.Test;

import java.util.Calendar;
import java.util.List;
import java.util.TimeZone;

public final class NextDoseCalculatorTest {
    private static final long HOUR = 60L * 60L * 1000L;
    private static final TimeZone UTC = TimeZone.getTimeZone("UTC");

    @Test
    public void futureFirstDoseIsReturnedWithoutChange() {
        long firstDose = 10L * HOUR;
        assertEquals(firstDose, NextDoseCalculator.nextOccurrence(firstDose, 8, 2L * HOUR));
    }

    @Test
    public void firstDoseAtNowMovesToNextIntervalBecauseResultIsStrictlyFuture() {
        long firstDose = 10L * HOUR;
        assertEquals(18L * HOUR, NextDoseCalculator.nextOccurrence(firstDose, 8, firstDose));
    }

    @Test
    public void pastFirstDoseAdvancesToNextBaseMultiple() {
        long firstDose = 8L * HOUR;
        long now = firstDose + 2L * HOUR + 1L;
        assertEquals(16L * HOUR, NextDoseCalculator.nextOccurrence(firstDose, 8, now));
    }

    @Test
    public void exactPastMultipleSkipsThatOccurrence() {
        long firstDose = 8L * HOUR;
        assertEquals(32L * HOUR, NextDoseCalculator.nextOccurrence(firstDose, 8, 24L * HOUR));
    }

    @Test
    public void oneMillisecondBeforeMultipleKeepsThatOccurrence() {
        long firstDose = 8L * HOUR;
        long expected = 24L * HOUR;
        assertEquals(expected, NextDoseCalculator.nextOccurrence(firstDose, 8, expected - 1L));
    }

    @Test
    public void longDelaySkipsElapsedDosesWithoutConfirmationDrift() {
        long firstDose = 6L * HOUR;
        long now = firstDose + (5L * 12L * HOUR) + 25L * 60L * 1000L;
        assertEquals(firstDose + 6L * 12L * HOUR,
                NextDoseCalculator.nextOccurrence(firstDose, 12, now));
    }

    @Test
    public void maximumIntegerIntervalCanBeConvertedToMillis() {
        long now = 0L;
        long expected = (long) Integer.MAX_VALUE * HOUR;
        assertEquals(expected, NextDoseCalculator.nextOccurrence(0L, Integer.MAX_VALUE, now));
    }

    @Test(expected = IllegalArgumentException.class)
    public void zeroIntervalIsRejected() {
        NextDoseCalculator.nextOccurrence(0L, 0, 0L);
    }

    @Test(expected = IllegalArgumentException.class)
    public void negativeIntervalIsRejectedEvenWhenFirstDoseIsFuture() {
        NextDoseCalculator.nextOccurrence(HOUR, -1, 0L);
    }

    @Test(expected = ArithmeticException.class)
    public void unrepresentableNextTimestampIsReported() {
        NextDoseCalculator.nextOccurrence(Long.MAX_VALUE, 1, Long.MAX_VALUE);
    }

    @Test
    public void intervalMedicationReturnsNullAfterDurationEnds() {
        long start = utcMillis(2026, Calendar.NOVEMBER, 27, 8, 0);
        Medication medication = new Medication(
                1L, "Antibiótico", 1.0, DoseUnit.CAPSULE, 8, start, true, 0L,
                ScheduleType.INTERVAL, "", Medication.ALL_DAYS_MASK, 2
        );
        long lastDose = utcMillis(2026, Calendar.NOVEMBER, 29, 0, 0);
        assertEquals(Long.valueOf(lastDose),
                NextDoseCalculator.nextOccurrence(medication, lastDose - 1L, UTC));
        assertNull(NextDoseCalculator.nextOccurrence(medication, lastDose, UTC));
    }

    @Test
    public void fixedTimesSchedulePicksNextTimeSameDayAndRollsToNextDay() {
        long start = utcMillis(2026, Calendar.NOVEMBER, 27, 0, 0);
        Medication medication = new Medication(
                2L, "Vitamina D", 1.0, DoseUnit.TABLET, 24, start, true, 0L,
                ScheduleType.FIXED_TIMES, "08:00, 14:30, 21:00", Medication.ALL_DAYS_MASK, null
        );

        long nowMorning = utcMillis(2026, Calendar.NOVEMBER, 27, 9, 0);
        assertEquals(Long.valueOf(utcMillis(2026, Calendar.NOVEMBER, 27, 14, 30)),
                NextDoseCalculator.nextOccurrence(medication, nowMorning, UTC));

        long nowNight = utcMillis(2026, Calendar.NOVEMBER, 27, 21, 0);
        assertEquals(Long.valueOf(utcMillis(2026, Calendar.NOVEMBER, 28, 8, 0)),
                NextDoseCalculator.nextOccurrence(medication, nowNight, UTC));
    }

    @Test
    public void specificDaysScheduleSkipsUnselectedWeekdays() {
        // 2026-11-27 is Friday; select Monday and Wednesday only.
        int monWedMask = NextDoseCalculator.dayBit(Calendar.MONDAY)
                | NextDoseCalculator.dayBit(Calendar.WEDNESDAY);
        long start = utcMillis(2026, Calendar.NOVEMBER, 27, 0, 0);
        Medication medication = new Medication(
                3L, "Suplemento", 2.0, DoseUnit.CAPSULE, 24, start, true, 0L,
                ScheduleType.SPECIFIC_DAYS, "09:00", monWedMask, null
        );

        long fridayNoon = utcMillis(2026, Calendar.NOVEMBER, 27, 12, 0);
        long expectedMonday = utcMillis(2026, Calendar.NOVEMBER, 30, 9, 0);
        assertEquals(Long.valueOf(expectedMonday),
                NextDoseCalculator.nextOccurrence(medication, fridayNoon, UTC));
    }

    @Test
    public void onceAWeekScheduleRepeatsEverySevenDays() {
        // 2026-11-30 is Monday
        int monMask = NextDoseCalculator.dayBit(Calendar.MONDAY);
        long start = utcMillis(2026, Calendar.NOVEMBER, 30, 0, 0);
        Medication medication = new Medication(
                10L, "Vitamina D 7000 UI", 1.0, DoseUnit.CAPSULE, 24, start, true, 0L,
                ScheduleType.SPECIFIC_DAYS, "09:30", monMask, null
        );

        long afterFirst = utcMillis(2026, Calendar.NOVEMBER, 30, 9, 30);
        assertEquals(Long.valueOf(utcMillis(2026, Calendar.DECEMBER, 7, 9, 30)),
                NextDoseCalculator.nextOccurrence(medication, afterFirst, UTC));
    }

    @Test
    public void biweeklyScheduleSkipsAlternateWeeksAcrossYearBoundary() {
        // 2026-12-21 is Monday; next biweekly Monday is 2027-01-04 (skipping 2026-12-28)
        int monMask = NextDoseCalculator.dayBit(Calendar.MONDAY);
        long start = utcMillis(2026, Calendar.DECEMBER, 21, 0, 0);
        Medication medication = new Medication(
                11L, "Injeção Quinzenal", 1.0, DoseUnit.MILLILITER, 24, start, true, 0L,
                ScheduleType.BIWEEKLY, "09:00", monMask, null
        );

        long afterDec21 = utcMillis(2026, Calendar.DECEMBER, 21, 9, 0);
        assertEquals(Long.valueOf(utcMillis(2027, Calendar.JANUARY, 4, 9, 0)),
                NextDoseCalculator.nextOccurrence(medication, afterDec21, UTC));

        // Off-week Dec 28 has no occurrences
        List<Long> offWeek = NextDoseCalculator.occurrencesForDay(
                medication,
                utcMillis(2026, Calendar.DECEMBER, 28, 0, 0),
                utcMillis(2026, Calendar.DECEMBER, 29, 0, 0),
                UTC
        );
        assertTrue(offWeek.isEmpty());

        // On-week Jan 4 has 09:00
        List<Long> onWeek = NextDoseCalculator.occurrencesForDay(
                medication,
                utcMillis(2027, Calendar.JANUARY, 4, 0, 0),
                utcMillis(2027, Calendar.JANUARY, 5, 0, 0),
                UTC
        );
        assertEquals(1, onWeek.size());
        assertEquals(Long.valueOf(utcMillis(2027, Calendar.JANUARY, 4, 9, 0)), onWeek.get(0));
    }

    @Test
    public void monthlyScheduleClampsDay31ForShortAndLeapMonths() {
        long start = utcMillis(2026, Calendar.JANUARY, 31, 0, 0);
        Medication medication = new Medication(
                12L, "Vitamina Mensal", 1.0, DoseUnit.CAPSULE, 24, start, true, 0L,
                ScheduleType.MONTHLY, "08:00", Medication.ALL_DAYS_MASK, null
        );

        // After Jan 31 08:00 -> Feb 28 2026 08:00
        long jan31 = utcMillis(2026, Calendar.JANUARY, 31, 8, 0);
        long feb28 = utcMillis(2026, Calendar.FEBRUARY, 28, 8, 0);
        assertEquals(Long.valueOf(feb28),
                NextDoseCalculator.nextOccurrence(medication, jan31, UTC));

        // After Feb 28 08:00 -> Mar 31 2026 08:00 (restores anchor day 31!)
        long mar31 = utcMillis(2026, Calendar.MARCH, 31, 8, 0);
        assertEquals(Long.valueOf(mar31),
                NextDoseCalculator.nextOccurrence(medication, feb28, UTC));

        // After Mar 31 08:00 -> Apr 30 2026 08:00
        long apr30 = utcMillis(2026, Calendar.APRIL, 30, 8, 0);
        assertEquals(Long.valueOf(apr30),
                NextDoseCalculator.nextOccurrence(medication, mar31, UTC));

        // After Apr 30 08:00 -> May 31 2026 08:00
        long may31 = utcMillis(2026, Calendar.MAY, 31, 8, 0);
        assertEquals(Long.valueOf(may31),
                NextDoseCalculator.nextOccurrence(medication, apr30, UTC));

        // Leap year 2028: after Jan 31 2028 08:00 -> Feb 29 2028 08:00
        long jan31_2028 = utcMillis(2028, Calendar.JANUARY, 31, 8, 0);
        long feb29_2028 = utcMillis(2028, Calendar.FEBRUARY, 29, 8, 0);
        assertEquals(Long.valueOf(feb29_2028),
                NextDoseCalculator.nextOccurrence(medication, jan31_2028, UTC));

        // occurrencesForDay on Feb 28 2026 returns 08:00
        List<Long> febDoses = NextDoseCalculator.occurrencesForDay(
                medication,
                utcMillis(2026, Calendar.FEBRUARY, 28, 0, 0),
                utcMillis(2026, Calendar.MARCH, 1, 0, 0),
                UTC
        );
        assertEquals(1, febDoses.size());
        assertEquals(Long.valueOf(feb28), febDoses.get(0));
    }

    @Test
    public void occurrencesForDayReturnsAllIntervalDosesInWindow() {
        long start = utcMillis(2026, Calendar.NOVEMBER, 27, 6, 0);
        Medication medication = new Medication(
                4L, "Dipirona", 20.0, DoseUnit.DROPS, 8, start, true, 0L,
                ScheduleType.INTERVAL, "", Medication.ALL_DAYS_MASK, null
        );
        long dayStart = utcMillis(2026, Calendar.NOVEMBER, 27, 0, 0);
        long dayEnd = utcMillis(2026, Calendar.NOVEMBER, 28, 0, 0);

        List<Long> doses = NextDoseCalculator.occurrencesForDay(medication, dayStart, dayEnd, UTC);
        assertEquals(3, doses.size());
        assertEquals(Long.valueOf(utcMillis(2026, Calendar.NOVEMBER, 27, 6, 0)), doses.get(0));
        assertEquals(Long.valueOf(utcMillis(2026, Calendar.NOVEMBER, 27, 14, 0)), doses.get(1));
        assertEquals(Long.valueOf(utcMillis(2026, Calendar.NOVEMBER, 27, 22, 0)), doses.get(2));
    }

    @Test
    public void parseAndFormatFixedTimesSortsAndDeduplicates() {
        int[] parsed = NextDoseCalculator.parseFixedTimes("20:00, 8:05, 08:05; 14:30");
        assertArrayEquals(new int[]{8 * 60 + 5, 14 * 60 + 30, 20 * 60}, parsed);
        assertEquals("08:05, 14:30, 20:00", NextDoseCalculator.formatFixedTimes(parsed));
    }

    @Test(expected = IllegalArgumentException.class)
    public void invalidFixedTimeIsRejected() {
        NextDoseCalculator.parseFixedTimes("25:00");
    }

    private static long utcMillis(int year, int month, int day, int hour, int minute) {
        Calendar cal = Calendar.getInstance(UTC);
        cal.set(Calendar.YEAR, year);
        cal.set(Calendar.MONTH, month);
        cal.set(Calendar.DAY_OF_MONTH, day);
        cal.set(Calendar.HOUR_OF_DAY, hour);
        cal.set(Calendar.MINUTE, minute);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        return cal.getTimeInMillis();
    }
}
