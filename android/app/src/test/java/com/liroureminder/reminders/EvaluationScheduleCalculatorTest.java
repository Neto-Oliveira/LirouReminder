package com.liroureminder.reminders;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import com.liroureminder.model.Evaluation;

import org.junit.Test;

import java.util.Calendar;
import java.util.TimeZone;

public final class EvaluationScheduleCalculatorTest {
    private static final TimeZone UTC = TimeZone.getTimeZone("UTC");

    @Test
    public void reminderTimeUsesCustomHourMinutesInsteadOfEvaluationTime() {
        // Avaliação dia 2026-12-20 às 15:45 UTC
        long examAt = utcMillis(2026, Calendar.DECEMBER, 20, 15, 45);

        // Padrão 09:00 (540 min)
        long sevenDaysDefault = EvaluationScheduleCalculator.reminderTimeMillis(
                examAt, 7, Evaluation.DEFAULT_REMINDER_HOUR_MINUTES, UTC
        );
        assertEquals(utcMillis(2026, Calendar.DECEMBER, 13, 9, 0), sevenDaysDefault);

        // Horário customizado 19:30 (1170 min)
        long threeDaysEvening = EvaluationScheduleCalculator.reminderTimeMillis(
                examAt, 3, 19 * 60 + 30, UTC
        );
        assertEquals(utcMillis(2026, Calendar.DECEMBER, 17, 19, 30), threeDaysEvening);

        // 1 dia antes às 08:15
        long oneDayMorning = EvaluationScheduleCalculator.reminderTimeMillis(
                examAt, 1, 8 * 60 + 15, UTC
        );
        assertEquals(utcMillis(2026, Calendar.DECEMBER, 19, 8, 15), oneDayMorning);
    }

    @Test
    public void fireWindowToleratesEarlyRtcWakeUpToSixtySeconds() {
        long scheduledFor = 1_700_000_000_000L;

        assertTrue(EvaluationScheduleCalculator.isWithinFireWindow(scheduledFor, scheduledFor));
        assertTrue(EvaluationScheduleCalculator.isWithinFireWindow(scheduledFor, scheduledFor + 5_000L));
        assertTrue(EvaluationScheduleCalculator.isWithinFireWindow(
                scheduledFor, scheduledFor - EvaluationScheduleCalculator.EARLY_WAKE_TOLERANCE_MILLIS
        ));
        assertFalse(EvaluationScheduleCalculator.isWithinFireWindow(
                scheduledFor, scheduledFor - EvaluationScheduleCalculator.EARLY_WAKE_TOLERANCE_MILLIS - 1L
        ));
    }

    @Test
    public void invalidArgumentsAreRejected() {
        assertIllegalArgument(new Runnable() {
            @Override
            public void run() {
                EvaluationScheduleCalculator.reminderTimeMillis(10_000L, 2, 540, UTC);
            }
        });
        assertIllegalArgument(new Runnable() {
            @Override
            public void run() {
                EvaluationScheduleCalculator.reminderTimeMillis(10_000L, 7, 1440, UTC);
            }
        });
        assertIllegalArgument(new Runnable() {
            @Override
            public void run() {
                EvaluationScheduleCalculator.reminderTimeMillis(10_000L, 7, -1, UTC);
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
