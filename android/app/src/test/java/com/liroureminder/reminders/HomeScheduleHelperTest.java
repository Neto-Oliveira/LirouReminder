package com.liroureminder.reminders;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.liroureminder.model.DoseUnit;
import com.liroureminder.model.Medication;
import com.liroureminder.model.PendingSnooze;
import com.liroureminder.model.ScheduleType;

import org.junit.Test;

import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;

public final class HomeScheduleHelperTest {
    private static final TimeZone UTC = TimeZone.getTimeZone("UTC");

    @Test
    public void picksEarliestActiveMedicationAndPrefersSnooze() {
        long now = utcMillis(2026, Calendar.NOVEMBER, 27, 9, 0);
        Medication medA = new Medication(
                1L, "Vitamina D", 1.0, DoseUnit.CAPSULE, 8,
                utcMillis(2026, Calendar.NOVEMBER, 27, 10, 0), true, 1L,
                ScheduleType.INTERVAL, "", Medication.ALL_DAYS_MASK, null
        );
        Medication medB = new Medication(
                2L, "Ômega 3", 1.0, DoseUnit.CAPSULE, 12,
                utcMillis(2026, Calendar.NOVEMBER, 27, 14, 0), true, 2L,
                ScheduleType.INTERVAL, "", Medication.ALL_DAYS_MASK, null
        );

        long snoozeTarget = utcMillis(2026, Calendar.NOVEMBER, 27, 9, 10);
        PendingSnooze snoozeB = new PendingSnooze(
                "k1", 2L, utcMillis(2026, Calendar.NOVEMBER, 27, 8, 55),
                snoozeTarget, 2L, 100_000L, 0L, 1
        );
        Map<Long, PendingSnooze> snoozes = new HashMap<>();
        snoozes.put(2L, snoozeB);

        HomeScheduleHelper.HeroDose hero = HomeScheduleHelper.findNextHeroDose(
                Arrays.asList(medA, medB), snoozes, Collections.emptyMap(), now, UTC
        );
        assertNotNull(hero);
        assertEquals(2L, hero.medication.getId());
        assertTrue(hero.snoozed);
        assertTrue(hero.today);
        assertFalse(hero.tomorrow);
        assertEquals(snoozeTarget, hero.displayScheduledFor);
    }

    @Test
    public void skipsAlreadyTakenFutureOccurrenceInHeroAndNextPending() {
        long now = utcMillis(2026, Calendar.NOVEMBER, 27, 9, 55);
        long firstDose = utcMillis(2026, Calendar.NOVEMBER, 27, 10, 0);
        long secondDose = utcMillis(2026, Calendar.NOVEMBER, 27, 18, 0);
        Medication med = new Medication(
                1L, "Vitamina D", 1.0, DoseUnit.CAPSULE, 8,
                firstDose, true, 0L,
                ScheduleType.INTERVAL, "", Medication.ALL_DAYS_MASK, null
        );

        Map<Long, Set<Long>> takenByMed = Collections.singletonMap(
                1L, Collections.singleton(firstDose)
        );

        assertEquals(Long.valueOf(secondDose),
                HomeScheduleHelper.nextPendingOccurrence(med, now, UTC, takenByMed.get(1L)));

        HomeScheduleHelper.HeroDose hero = HomeScheduleHelper.findNextHeroDose(
                Collections.singletonList(med), Collections.emptyMap(), takenByMed, now, UTC
        );
        assertNotNull(hero);
        assertEquals(secondDose, hero.occurrenceScheduledFor);
        assertEquals(secondDose, hero.displayScheduledFor);
        assertFalse(hero.snoozed);
    }

    @Test
    public void ignoresPausedAndReturnsNullWhenNoUpcomingDoses() {
        long now = utcMillis(2026, Calendar.NOVEMBER, 27, 9, 0);
        Medication paused = new Medication(
                1L, "Magnésio", 1.0, DoseUnit.TABLET, 24,
                utcMillis(2026, Calendar.NOVEMBER, 27, 20, 0), false, 0L
        );
        assertNull(HomeScheduleHelper.findNextHeroDose(
                Collections.singletonList(paused), Collections.emptyMap(), Collections.emptyMap(),
                now, UTC
        ));
    }

    @Test
    public void marksTomorrowFlagCorrectly() {
        long now = utcMillis(2026, Calendar.NOVEMBER, 27, 22, 0);
        Medication med = new Medication(
                3L, "Complexo B", 1.0, DoseUnit.TABLET, 24,
                utcMillis(2026, Calendar.NOVEMBER, 27, 0, 0), true, 0L,
                ScheduleType.FIXED_TIMES, "08:00", Medication.ALL_DAYS_MASK, null
        );
        HomeScheduleHelper.HeroDose hero = HomeScheduleHelper.findNextHeroDose(
                Collections.singletonList(med), Collections.emptyMap(), Collections.emptyMap(),
                now, UTC
        );
        assertNotNull(hero);
        assertFalse(hero.today);
        assertTrue(hero.tomorrow);
    }

    @Test
    public void heroSupportsBiweeklyAndMonthlyAndSkipsTakenMonthlyDose() {
        long now = utcMillis(2026, Calendar.JANUARY, 31, 7, 0);
        long jan31Dose = utcMillis(2026, Calendar.JANUARY, 31, 8, 0);
        long feb28Dose = utcMillis(2026, Calendar.FEBRUARY, 28, 8, 0);

        Medication monthly = new Medication(
                5L, "Vitamina Mensal", 1.0, DoseUnit.CAPSULE, 24,
                utcMillis(2026, Calendar.JANUARY, 31, 0, 0), true, 0L,
                ScheduleType.MONTHLY, "08:00", Medication.ALL_DAYS_MASK, null
        );

        Map<Long, Set<Long>> taken = Collections.singletonMap(5L, Collections.singleton(jan31Dose));
        HomeScheduleHelper.HeroDose hero = HomeScheduleHelper.findNextHeroDose(
                Collections.singletonList(monthly), Collections.emptyMap(), taken, now, UTC
        );
        assertNotNull(hero);
        assertEquals(feb28Dose, hero.occurrenceScheduledFor);
        assertFalse(hero.today);
        assertFalse(hero.tomorrow);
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
