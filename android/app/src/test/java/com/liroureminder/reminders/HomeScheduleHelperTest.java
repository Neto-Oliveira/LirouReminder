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
        assertFalse(hero.actionableToday);
    }

    @Test
    public void takingTodaysOnlyDoseLocksHeroUntilTomorrowArrives() {
        long dayOneMorning = utcMillis(2026, Calendar.NOVEMBER, 27, 7, 30);
        long dayOneDose = utcMillis(2026, Calendar.NOVEMBER, 27, 8, 0);
        long dayTwoDose = utcMillis(2026, Calendar.NOVEMBER, 28, 8, 0);
        Medication med = new Medication(
                10L, "Vitamina D", 1.0, DoseUnit.TABLET, 24,
                utcMillis(2026, Calendar.NOVEMBER, 27, 0, 0), true, 0L,
                ScheduleType.FIXED_TIMES, "08:00", Medication.ALL_DAYS_MASK, null
        );

        // Before taking today's dose: actionable today.
        HomeScheduleHelper.HeroDose before = HomeScheduleHelper.findNextHeroDose(
                Collections.singletonList(med), Collections.emptyMap(), Collections.emptyMap(),
                dayOneMorning, UTC
        );
        assertNotNull(before);
        assertEquals(dayOneDose, before.occurrenceScheduledFor);
        assertTrue(before.today);
        assertTrue(before.actionableToday);

        // Immediately after taking today's dose: advances to tomorrow and is NOT actionable today.
        Map<Long, Set<Long>> takenDayOne = Collections.singletonMap(
                10L, Collections.singleton(dayOneDose)
        );
        HomeScheduleHelper.HeroDose afterToday = HomeScheduleHelper.findNextHeroDose(
                Collections.singletonList(med), Collections.emptyMap(), takenDayOne,
                dayOneMorning, UTC
        );
        assertNotNull(afterToday);
        assertEquals(dayTwoDose, afterToday.occurrenceScheduledFor);
        assertFalse(afterToday.today);
        assertTrue(afterToday.tomorrow);
        assertFalse(afterToday.actionableToday);

        // Once tomorrow arrives: becomes actionable again on the right day.
        long dayTwoMorning = utcMillis(2026, Calendar.NOVEMBER, 28, 7, 30);
        HomeScheduleHelper.HeroDose nextDay = HomeScheduleHelper.findNextHeroDose(
                Collections.singletonList(med), Collections.emptyMap(), takenDayOne,
                dayTwoMorning, UTC
        );
        assertNotNull(nextDay);
        assertEquals(dayTwoDose, nextDay.occurrenceScheduledFor);
        assertTrue(nextDay.today);
        assertFalse(nextDay.tomorrow);
        assertTrue(nextDay.actionableToday);
    }

    @Test
    public void multiDoseSameDayStaysActionableUntilAllOfTodaysDosesAreTaken() {
        long now = utcMillis(2026, Calendar.NOVEMBER, 27, 7, 45);
        long doseMorning = utcMillis(2026, Calendar.NOVEMBER, 27, 8, 0);
        long doseEvening = utcMillis(2026, Calendar.NOVEMBER, 27, 20, 0);
        long doseTomorrowMorning = utcMillis(2026, Calendar.NOVEMBER, 28, 8, 0);
        Medication med = new Medication(
                11L, "Amoxicilina", 1.0, DoseUnit.CAPSULE, 12,
                utcMillis(2026, Calendar.NOVEMBER, 27, 0, 0), true, 0L,
                ScheduleType.FIXED_TIMES, "08:00, 20:00", Medication.ALL_DAYS_MASK, null
        );

        // After taking 08:00, today's 20:00 is still scheduled today and actionable.
        Map<Long, Set<Long>> takenFirst = Collections.singletonMap(
                11L, Collections.singleton(doseMorning)
        );
        HomeScheduleHelper.HeroDose midDay = HomeScheduleHelper.findNextHeroDose(
                Collections.singletonList(med), Collections.emptyMap(), takenFirst, now, UTC
        );
        assertNotNull(midDay);
        assertEquals(doseEvening, midDay.occurrenceScheduledFor);
        assertTrue(midDay.today);
        assertTrue(midDay.actionableToday);

        // After taking BOTH 08:00 and 20:00, next is tomorrow 08:00 and NOT actionable today.
        Set<Long> bothTaken = new java.util.HashSet<>(Arrays.asList(doseMorning, doseEvening));
        HomeScheduleHelper.HeroDose allDone = HomeScheduleHelper.findNextHeroDose(
                Collections.singletonList(med), Collections.emptyMap(),
                Collections.singletonMap(11L, bothTaken), now, UTC
        );
        assertNotNull(allDone);
        assertEquals(doseTomorrowMorning, allDone.occurrenceScheduledFor);
        assertFalse(allDone.today);
        assertTrue(allDone.tomorrow);
        assertFalse(allDone.actionableToday);
    }

    @Test
    public void overduePendingDoseTodayIsActionableAndLocksAfterBeingTaken() {
        long dueAt = utcMillis(2026, Calendar.NOVEMBER, 27, 8, 0);
        long now = utcMillis(2026, Calendar.NOVEMBER, 27, 8, 15);
        long tomorrowAt = utcMillis(2026, Calendar.NOVEMBER, 28, 8, 0);
        Medication med = new Medication(
                12L, "Levotiroxina", 1.0, DoseUnit.TABLET, 24,
                utcMillis(2026, Calendar.NOVEMBER, 26, 0, 0), true, 0L,
                ScheduleType.FIXED_TIMES, "08:00", Medication.ALL_DAYS_MASK, null
        );

        Map<Long, Long> duePending = Collections.singletonMap(12L, dueAt);
        HomeScheduleHelper.HeroDose overdueHero = HomeScheduleHelper.findNextHeroDose(
                Collections.singletonList(med), Collections.emptyMap(), Collections.emptyMap(),
                duePending, now, UTC
        );
        assertNotNull(overdueHero);
        assertEquals(dueAt, overdueHero.occurrenceScheduledFor);
        assertTrue(overdueHero.today);
        assertTrue(overdueHero.actionableToday);

        // Once taken, overdue occurrence is no longer pending and Hero locks on tomorrow.
        Map<Long, Set<Long>> taken = Collections.singletonMap(12L, Collections.singleton(dueAt));
        HomeScheduleHelper.HeroDose completedHero = HomeScheduleHelper.findNextHeroDose(
                Collections.singletonList(med), Collections.emptyMap(), taken,
                Collections.emptyMap(), now, UTC
        );
        assertNotNull(completedHero);
        assertEquals(tomorrowAt, completedHero.occurrenceScheduledFor);
        assertFalse(completedHero.today);
        assertTrue(completedHero.tomorrow);
        assertFalse(completedHero.actionableToday);
    }

    @Test
    public void isActionableTodayRejectsFutureDaysAndAllowsSameOrOverdueDay() {
        long now = utcMillis(2026, Calendar.NOVEMBER, 27, 14, 0);
        assertTrue(HomeScheduleHelper.isActionableToday(
                utcMillis(2026, Calendar.NOVEMBER, 27, 8, 0), now, UTC
        ));
        assertTrue(HomeScheduleHelper.isActionableToday(
                utcMillis(2026, Calendar.NOVEMBER, 27, 23, 59), now, UTC
        ));
        assertFalse(HomeScheduleHelper.isActionableToday(
                utcMillis(2026, Calendar.NOVEMBER, 28, 0, 0), now, UTC
        ));
        assertFalse(HomeScheduleHelper.isActionableToday(
                utcMillis(2026, Calendar.DECEMBER, 4, 8, 0), now, UTC
        ));
    }

    @Test
    public void weeklyMedicationLocksAfterTakingAndReenablesOnNextScheduledWeekday() {
        // 2026-11-30 is Monday, 2026-12-07 is next Monday.
        long mondayMorning = utcMillis(2026, Calendar.NOVEMBER, 30, 7, 30);
        long mondayDose = utcMillis(2026, Calendar.NOVEMBER, 30, 8, 0);
        long nextMondayDose = utcMillis(2026, Calendar.DECEMBER, 7, 8, 0);
        int mondayMask = NextDoseCalculator.dayBit(Calendar.MONDAY);
        Medication weekly = new Medication(
                13L, "Vitamina D Semanal", 1.0, DoseUnit.CAPSULE, 24,
                utcMillis(2026, Calendar.NOVEMBER, 30, 0, 0), true, 0L,
                ScheduleType.SPECIFIC_DAYS, "08:00", mondayMask, null
        );

        Map<Long, Set<Long>> takenMonday = Collections.singletonMap(
                13L, Collections.singleton(mondayDose)
        );
        HomeScheduleHelper.HeroDose afterTaken = HomeScheduleHelper.findNextHeroDose(
                Collections.singletonList(weekly), Collections.emptyMap(), takenMonday,
                mondayMorning, UTC
        );
        assertNotNull(afterTaken);
        assertEquals(nextMondayDose, afterTaken.occurrenceScheduledFor);
        assertFalse(afterTaken.today);
        assertFalse(afterTaken.tomorrow);
        assertFalse(afterTaken.actionableToday);

        // On Tuesday (wrong day), still locked.
        long tuesdayMorning = utcMillis(2026, Calendar.DECEMBER, 1, 8, 0);
        HomeScheduleHelper.HeroDose wrongDay = HomeScheduleHelper.findNextHeroDose(
                Collections.singletonList(weekly), Collections.emptyMap(), takenMonday,
                tuesdayMorning, UTC
        );
        assertNotNull(wrongDay);
        assertEquals(nextMondayDose, wrongDay.occurrenceScheduledFor);
        assertFalse(wrongDay.actionableToday);

        // On next Monday (correct day), actionable again.
        long nextMondayMorning = utcMillis(2026, Calendar.DECEMBER, 7, 7, 30);
        HomeScheduleHelper.HeroDose correctDay = HomeScheduleHelper.findNextHeroDose(
                Collections.singletonList(weekly), Collections.emptyMap(), takenMonday,
                nextMondayMorning, UTC
        );
        assertNotNull(correctDay);
        assertEquals(nextMondayDose, correctDay.occurrenceScheduledFor);
        assertTrue(correctDay.today);
        assertTrue(correctDay.actionableToday);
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
